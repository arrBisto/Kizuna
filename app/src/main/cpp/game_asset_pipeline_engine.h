#pragma once

// ==============================================================================
// KIZUNA v3.2 — game_asset_pipeline_engine.h
// User-Owned Source Asset Normalizer & Game Asset Vault Indexer
// Converts & indexes .blend, .fbx, .obj, .glb, .gltf, .gdshader, .gd, .wav, .ogg
// via headless Blender CLI (BAS_SKIP_GPU=1) and Godot 4 headless CLI.
// ==============================================================================

#include <cstdint>
#include <string>
#include <vector>

namespace kizuna::assets {

struct VaultAssetEntry {
    std::string id_blake3;
    std::string name;
    std::string category;     // Mesh, Shader, Script, Audio, Texture
    std::string source_path;
    std::string glb_path;
    std::string thumb_path;
    uint64_t    size_bytes = 0;
};

class GameAssetPipelineEngine {
public:
    static GameAssetPipelineEngine& instance() noexcept;

    bool init(const std::string& files_dir) noexcept;

    // Scans a user-selected directory for owned source assets and indexes them
    size_t scan_and_index_directory(const std::string& source_dir);

    // Builds the headless Blender CLI command to normalize .blend/.fbx/.obj -> .glb + 256x256 thumb
    std::string build_blender_normalize_command(const std::string& input_path,
                                                const std::string& out_glb_path,
                                                const std::string& out_thumb_png) const;

    // Builds the headless Godot 4 CLI command for scene/GDScript validation
    std::string build_godot_check_command(const std::string& project_dir) const;

    std::vector<VaultAssetEntry> list_assets() const;
    std::string list_assets_json() const;

    static std::string classify_extension(const std::string& path);

private:
    GameAssetPipelineEngine() = default;
    std::string vault_dir_;
    std::vector<VaultAssetEntry> entries_;
};

} // namespace kizuna::assets
