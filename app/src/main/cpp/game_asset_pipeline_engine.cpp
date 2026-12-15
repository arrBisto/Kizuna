// ==============================================================================
// KIZUNA v3.2 — game_asset_pipeline_engine.cpp
// User-Owned Source Asset Normalizer & Game Asset Vault Indexer
// ==============================================================================

#include "game_asset_pipeline_engine.h"
#include "checkpoint_manager.h"
#include "hippocampus_rag.h"

#include <algorithm>
#include <cctype>
#include <dirent.h>
#include <mutex>
#include <sstream>
#include <sys/stat.h>

namespace kizuna::assets {

namespace {

std::mutex g_vault_asset_mutex;

std::string lower_ext(const std::string& path) {
    const size_t dot = path.rfind('.');
    if (dot == std::string::npos) return {};
    std::string ext = path.substr(dot);
    std::transform(ext.begin(), ext.end(), ext.begin(),
                   [](unsigned char c) { return static_cast<char>(std::tolower(c)); });
    return ext;
}

std::string basename_of(const std::string& path) {
    const size_t slash = path.find_last_of("/\\");
    return (slash == std::string::npos) ? path : path.substr(slash + 1);
}

std::string shell_quote(const std::string& s) {
    std::string out = "'";
    for (char c : s) {
        if (c == '\'') out += "'\\''";
        else out.push_back(c);
    }
    out.push_back('\'');
    return out;
}

} // namespace

GameAssetPipelineEngine& GameAssetPipelineEngine::instance() noexcept {
    static GameAssetPipelineEngine inst;
    return inst;
}

bool GameAssetPipelineEngine::init(const std::string& files_dir) noexcept {
    std::lock_guard<std::mutex> lock(g_vault_asset_mutex);
    vault_dir_ = files_dir + "/game_vault";
    ::mkdir(vault_dir_.c_str(), 0700);
    ::mkdir((vault_dir_ + "/glb").c_str(), 0700);
    ::mkdir((vault_dir_ + "/thumbs").c_str(), 0700);
    return true;
}

std::string GameAssetPipelineEngine::classify_extension(const std::string& path) {
    const std::string ext = lower_ext(path);
    if (ext == ".blend" || ext == ".fbx" || ext == ".obj" || ext == ".glb" || ext == ".gltf" || ext == ".vrm") {
        return "Mesh";
    }
    if (ext == ".gdshader" || ext == ".glsl" || ext == ".frag" || ext == ".vert") {
        return "Shader";
    }
    if (ext == ".gd" || ext == ".cs" || ext == ".tscn" || ext == ".tres") {
        return "Script";
    }
    if (ext == ".wav" || ext == ".ogg" || ext == ".flac" || ext == ".mp3") {
        return "Audio";
    }
    if (ext == ".png" || ext == ".jpg" || ext == ".tga" || ext == ".ktx2") {
        return "Texture";
    }
    return {};
}

size_t GameAssetPipelineEngine::scan_and_index_directory(const std::string& source_dir) {
    DIR* dir = ::opendir(source_dir.c_str());
    if (!dir) return 0;
    size_t added = 0;
    struct dirent* ent = nullptr;
    while ((ent = ::readdir(dir)) != nullptr) {
        const std::string name = ent->d_name;
        if (name == "." || name == "..") continue;
        const std::string full = source_dir + "/" + name;
        struct stat st{};
        if (::stat(full.c_str(), &st) != 0) continue;
        if (S_ISDIR(st.st_mode)) {
            added += scan_and_index_directory(full);
            continue;
        }
        if (!S_ISREG(st.st_mode)) continue;
        const std::string cat = classify_extension(full);
        if (cat.empty()) continue;

        const std::string hash = kizuna::safety::blake3_file_hex(full);
        if (hash.empty()) continue;
        const std::string short_id = hash.substr(0, 16);
        const std::string ext = lower_ext(full);

        VaultAssetEntry entry{};
        entry.id_blake3 = short_id;
        entry.name = basename_of(full);
        entry.category = cat;
        entry.source_path = full;
        entry.size_bytes = static_cast<uint64_t>(st.st_size);
        entry.glb_path = (ext == ".glb" || ext == ".vrm")
                             ? full
                             : (vault_dir_ + "/glb/" + short_id + ".glb");
        entry.thumb_path = vault_dir_ + "/thumbs/" + short_id + ".png";

        {
            std::lock_guard<std::mutex> lock(g_vault_asset_mutex);
            auto it = std::find_if(entries_.begin(), entries_.end(),
                                   [&](const VaultAssetEntry& e) { return e.id_blake3 == short_id; });
            if (it == entries_.end()) {
                entries_.push_back(entry);
                ++added;
            }
        }

        // Index descriptor into RAG DOMAIN_GAME_VAULT
        std::ostringstream doc;
        doc << "ASSET=" << entry.name << " CATEGORY=" << entry.category
            << " SIZE=" << entry.size_bytes << " BLAKE3=" << short_id
            << " PATH=" << entry.source_path;
        kizuna::memory::HippocampusRag::instance().add_document_chunk(
            kizuna::memory::DOMAIN_GAME_VAULT, full, entry.name, doc.str());
    }
    ::closedir(dir);
    return added;
}

std::string GameAssetPipelineEngine::build_blender_normalize_command(const std::string& input_path,
                                                                     const std::string& out_glb_path,
                                                                     const std::string& out_thumb_png) const {
    std::ostringstream py;
    py << "import bpy; "
       << "bpy.ops.wm.read_factory_settings(use_empty=True); ";
    const std::string ext = lower_ext(input_path);
    if (ext == ".blend") {
        py << "bpy.ops.wm.open_mainfile(filepath=" << shell_quote(input_path) << "); ";
    } else if (ext == ".fbx") {
        py << "bpy.ops.import_scene.fbx(filepath=" << shell_quote(input_path) << "); ";
    } else if (ext == ".obj") {
        py << "bpy.ops.wm.obj_import(filepath=" << shell_quote(input_path) << "); ";
    } else if (ext == ".glb" || ext == ".gltf" || ext == ".vrm") {
        py << "bpy.ops.import_scene.gltf(filepath=" << shell_quote(input_path) << "); ";
    }
    py << "bpy.ops.export_scene.gltf(filepath=" << shell_quote(out_glb_path)
       << ", export_format='GLB', export_apply=True); "
       << "bpy.context.scene.render.resolution_x=256; "
       << "bpy.context.scene.render.resolution_y=256; "
       << "bpy.context.scene.render.filepath=" << shell_quote(out_thumb_png) << "; "
       << "bpy.ops.render.render(write_still=True);";

    return "BAS_SKIP_GPU=1 blender --background --python-expr " + shell_quote(py.str());
}

std::string GameAssetPipelineEngine::build_godot_check_command(const std::string& project_dir) const {
    return "godot4 --headless --path " + shell_quote(project_dir) + " --quit --check-only";
}

std::vector<VaultAssetEntry> GameAssetPipelineEngine::list_assets() const {
    std::lock_guard<std::mutex> lock(g_vault_asset_mutex);
    return entries_;
}

std::string GameAssetPipelineEngine::list_assets_json() const {
    const auto list = list_assets();
    std::ostringstream oss;
    oss << "[";
    for (size_t i = 0; i < list.size(); ++i) {
        if (i > 0) oss << ",";
        const auto& e = list[i];
        oss << "{\"id\":\"" << e.id_blake3
            << "\",\"name\":\"" << e.name
            << "\",\"category\":\"" << e.category
            << "\",\"size_bytes\":" << e.size_bytes
            << ",\"source_path\":\"" << e.source_path
            << "\",\"glb_path\":\"" << e.glb_path << "\"}";
    }
    oss << "]";
    return oss.str();
}

} // namespace kizuna::assets
