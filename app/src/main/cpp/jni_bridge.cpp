// ==============================================================================
// KIZUNA v3.2 — jni_bridge.cpp
// Zero-Copy JNI Bridge (AndroidBitmap / DirectByteBuffer / Token Stream Bus)
// Connects librog_brain.so <-> com.kizuna.agent.nativebridge.KizunaNativeBridge
// ==============================================================================

#include "avatar_rig_mapper.h"
#include "binary_inspector_engine.h"
#include "brain_engine.h"
#include "checkpoint_manager.h"
#include "container_manager.h"
#include "core_pinning.h"
#include "extension_slot_manager.h"
#include "game_asset_pipeline_engine.h"
#include "git_github_sync.h"
#include "hippocampus_rag.h"
#include "lua_plugin_vm.h"
#include "math_physics_engine.h"
#include "net_diagnostics_engine.h"
#include "polyglot_transpiler_engine.h"
#include "sleep_healer.h"
#include "soul_matrix.h"
#include "swarm_scheduler.h"
#include "vault_sodium.h"
#include "voice_engine.h"

#include <android/bitmap.h>
#include <jni.h>
#include <sstream>
#include <string>
#include <vector>

namespace {

std::string jstr_to_std(JNIEnv* env, jstring js) {
    if (!js) return {};
    const char* raw = env->GetStringUTFChars(js, nullptr);
    if (!raw) return {};
    std::string out(raw);
    env->ReleaseStringUTFChars(js, raw);
    return out;
}

jstring std_to_jstr(JNIEnv* env, const std::string& s) {
    return env->NewStringUTF(s.c_str());
}

void call_progress_listener(JNIEnv* env, jobject listener, int pct,
                            const std::string& stage, const std::string& detail) {
    if (!listener) return;
    jclass cls = env->GetObjectClass(listener);
    if (!cls) return;
    jmethodID mid = env->GetMethodID(cls, "onProgress", "(ILjava/lang/String;Ljava/lang/String;)V");
    if (mid) {
        jstring jstage = std_to_jstr(env, stage);
        jstring jdetail = std_to_jstr(env, detail);
        env->CallVoidMethod(listener, mid, static_cast<jint>(pct), jstage, jdetail);
        env->DeleteLocalRef(jstage);
        env->DeleteLocalRef(jdetail);
    }
    env->DeleteLocalRef(cls);
}

} // namespace

extern "C" {

// ------------------------------------------------------------------------------
// Lifecycle & Telemetry
// ------------------------------------------------------------------------------
JNIEXPORT jboolean JNICALL
Java_com_kizuna_agent_nativebridge_KizunaNativeBridge_nativeInit(
    JNIEnv* env, jobject /*thiz*/, jstring jFilesDir, jstring jNativeLibDir, jbyteArray jMasterKey32) {
    const std::string files_dir = jstr_to_std(env, jFilesDir);
    const std::string native_lib_dir = jstr_to_std(env, jNativeLibDir);

    kizuna::safety::CheckpointManager::instance().init(files_dir);
    kizuna::soul::SoulMatrix::instance().init(files_dir);
    kizuna::voice::VoiceEngine::instance().init(files_dir);
    kizuna::memory::HippocampusRag::instance().init(files_dir);
    kizuna::swarm::SwarmScheduler::instance().init(files_dir);
    kizuna::container::ContainerManager::instance().init(files_dir, native_lib_dir);
    kizuna::assets::GameAssetPipelineEngine::instance().init(files_dir);
    kizuna::git::GitGitHubSync::instance().init(files_dir + "/workspace");
    kizuna::lua::LuaPluginVm::instance().init();

    if (jMasterKey32 && env->GetArrayLength(jMasterKey32) == 32) {
        jbyte key_buf[32]{};
        env->GetByteArrayRegion(jMasterKey32, 0, 32, key_buf);
        kizuna::vault::VaultSodium::instance().init(
            files_dir, reinterpret_cast<const uint8_t*>(key_buf), 32);
        std::memset(key_buf, 0, sizeof(key_buf));
    }

    // Consume any crash flight-recorder report from previous run into Universal Gotchas
    kizuna::safety::CrashFlightRecord crash_rec{};
    if (kizuna::safety::CheckpointManager::instance().consume_crash_report(crash_rec)) {
        kizuna::memory::HippocampusRag::instance().record_gotcha(
            "crash_sig_" + std::to_string(crash_rec.signal_num),
            kizuna::safety::CheckpointManager::instance().format_crash_gotcha_rule(crash_rec),
            "Restored last_good_state.snap automatically on boot");
    }

    // Load strictly bundled libkizuna_ext_*.so extensions from read-only nativeLibraryDir
    kizuna::ext::ExtensionSlotManager::instance().scan_and_load_bundled(native_lib_dir);
    return JNI_TRUE;
}

JNIEXPORT jstring JNICALL
Java_com_kizuna_agent_nativebridge_KizunaNativeBridge_nativeGetTelemetryJson(
    JNIEnv* env, jobject /*thiz*/) {
    const auto som = kizuna::soul::SoulMatrix::instance().sample_somatic_sensors();
    const auto eval = kizuna::soul::SoulMatrix::instance().evaluate();
    const auto stats = kizuna::brain::BrainEngine::instance().last_stats();
    const auto rag = kizuna::memory::HippocampusRag::instance().stats();
    const int64_t rss_mb = kizuna::hw::read_process_rss_kb() / 1024;
    const int bg_threads = kizuna::hw::recommended_bg_worker_threads();
    const int llm_threads = kizuna::hw::recommended_llm_perf_threads();

    std::ostringstream oss;
    oss << "{\"battery_pct\":" << som.battery_percent
        << ",\"charging\":" << (som.is_charging ? "true" : "false")
        << ",\"soc_temp_c\":" << som.soc_temp_c
        << ",\"rss_mb\":" << rss_mb
        << ",\"perf_threads\":" << llm_threads
        << ",\"bg_threads\":" << bg_threads
        << ",\"active_n_ctx\":" << stats.active_n_ctx
        << ",\"tps\":" << stats.decode_tps
        << ",\"ttft_ms\":" << stats.ttft_ms
        << ",\"rag_chunks\":" << rag.chunk_count
        << ",\"gotchas\":" << rag.gotcha_count
        << ",\"archetype\":\"" << kizuna::soul::SoulMatrix::archetype_name(eval.archetype)
        << "\",\"mood\":\"" << eval.mood_name << "\"}";
    return std_to_jstr(env, oss.str());
}

// ------------------------------------------------------------------------------
// Primary LLM & Zero-Copy Vision (AndroidBitmap -> 512x512 RGB)
// ------------------------------------------------------------------------------
JNIEXPORT jboolean JNICALL
Java_com_kizuna_agent_nativebridge_KizunaNativeBridge_nativeLoadModel(
    JNIEnv* env, jobject /*thiz*/, jstring jModelPath, jstring jKvDir, jint nGpuLayers) {
    kizuna::brain::BrainConfig cfg{};
    cfg.model_path = jstr_to_std(env, jModelPath);
    cfg.kv_cache_dir = jstr_to_std(env, jKvDir);
    cfg.n_gpu_layers = nGpuLayers;
    return kizuna::brain::BrainEngine::instance().load_model(cfg) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jstring JNICALL
Java_com_kizuna_agent_nativebridge_KizunaNativeBridge_nativeGenerateSync(
    JNIEnv* env, jobject /*thiz*/, jstring jSysPrefix, jstring jUserPrompt, jint maxTokens, jboolean jsonEarlyStop) {
    const std::string sys = jstr_to_std(env, jSysPrefix);
    const std::string usr = jstr_to_std(env, jUserPrompt);
    const std::string raw = kizuna::brain::BrainEngine::instance().generate(
        sys, usr, maxTokens, jsonEarlyStop == JNI_TRUE, nullptr,
        kizuna::swarm::SwarmScheduler::instance().event_bus());
    const std::string cleaned = kizuna::soul::SoulMatrix::instance().process_and_strip_morph_tags(raw);
    return std_to_jstr(env, cleaned);
}

JNIEXPORT jstring JNICALL
Java_com_kizuna_agent_nativebridge_KizunaNativeBridge_nativePollSpscToken(
    JNIEnv* env, jobject /*thiz*/) {
    kizuna::rt::BusEventPacket pkt{};
    if (!kizuna::swarm::SwarmScheduler::instance().poll_bus_event(pkt)) {
        return nullptr;
    }
    return std_to_jstr(env, std::string(reinterpret_cast<const char*>(pkt.payload), pkt.length));
}

JNIEXPORT jboolean JNICALL
Java_com_kizuna_agent_nativebridge_KizunaNativeBridge_nativeConvertVisionBitmap(
    JNIEnv* env, jobject /*thiz*/, jobject bitmap, jobject outRgbDirectBuf) {
    if (!bitmap || !outRgbDirectBuf) return JNI_FALSE;
    AndroidBitmapInfo info{};
    if (AndroidBitmap_getInfo(env, bitmap, &info) != ANDROID_BITMAP_RESULT_SUCCESS) return JNI_FALSE;
    void* pixels = nullptr;
    if (AndroidBitmap_lockPixels(env, bitmap, &pixels) != ANDROID_BITMAP_RESULT_SUCCESS) return JNI_FALSE;

    std::vector<uint8_t> rgb512;
    const bool ok = kizuna::brain::BrainEngine::convert_rgba_to_rgb512(
        static_cast<const uint8_t*>(pixels),
        static_cast<int>(info.width),
        static_cast<int>(info.height),
        static_cast<int>(info.stride),
        rgb512);
    AndroidBitmap_unlockPixels(env, bitmap);

    if (!ok) return JNI_FALSE;
    auto* dst = static_cast<uint8_t*>(env->GetDirectBufferAddress(outRgbDirectBuf));
    const jlong cap = env->GetDirectBufferCapacity(outRgbDirectBuf);
    if (!dst || cap < static_cast<jlong>(rgb512.size())) return JNI_FALSE;
    std::memcpy(dst, rgb512.data(), rgb512.size());
    return JNI_TRUE;
}

// ------------------------------------------------------------------------------
// Zero-Copy Voice PCM Analysis & Avatar 144Hz Physics
// ------------------------------------------------------------------------------
JNIEXPORT jfloatArray JNICALL
Java_com_kizuna_agent_nativebridge_KizunaNativeBridge_nativeAnalyzeMicDirect(
    JNIEnv* env, jobject /*thiz*/, jobject directPcmBuf, jint sampleCount, jint sampleRate) {
    auto* ptr = static_cast<const int16_t*>(env->GetDirectBufferAddress(directPcmBuf));
    const auto f = kizuna::voice::VoiceEngine::instance().analyze_mic_pcm(
        ptr, static_cast<size_t>(sampleCount > 0 ? sampleCount : 0), sampleRate);
    jfloatArray out = env->NewFloatArray(5);
    const jfloat vals[5] = {f.rms, f.peak, f.pitch_variance, f.speech_rate, f.voice_detected ? 1.0f : 0.0f};
    env->SetFloatArrayRegion(out, 0, 5, vals);
    return out;
}

JNIEXPORT jfloatArray JNICALL
Java_com_kizuna_agent_nativebridge_KizunaNativeBridge_nativeStepAvatarPhysics(
    JNIEnv* env, jobject /*thiz*/, jfloat dtSec) {
    const auto eval = kizuna::soul::SoulMatrix::instance().evaluate();
    const auto frame = kizuna::avatar::AvatarRigMapper::instance().step_physics(dtSec, eval);
    jfloatArray out = env->NewFloatArray(16);
    const jfloat vals[16] = {
        frame.expr_happy, frame.expr_angry, frame.expr_sad, frame.expr_relaxed,
        frame.expr_blink_left, frame.expr_blink_right,
        frame.viseme_aa, frame.viseme_ih, frame.viseme_ou, frame.viseme_ee, frame.viseme_oh,
        frame.spine_breath_pitch_deg, frame.head_pitch_deg, frame.head_yaw_deg,
        frame.eye_look_x, frame.eye_look_y
    };
    env->SetFloatArrayRegion(out, 0, 16, vals);
    return out;
}

// ------------------------------------------------------------------------------
// Soul Matrix Controls
// ------------------------------------------------------------------------------
JNIEXPORT jstring JNICALL
Java_com_kizuna_agent_nativebridge_KizunaNativeBridge_nativeGetSoulJson(JNIEnv* env, jobject /*thiz*/) {
    return std_to_jstr(env, kizuna::soul::SoulMatrix::instance().to_json());
}

JNIEXPORT void JNICALL
Java_com_kizuna_agent_nativebridge_KizunaNativeBridge_nativeSetArchetype(
    JNIEnv* env, jobject /*thiz*/, jstring jTabName) {
    kizuna::soul::SoulMatrix::instance().apply_tab_default_archetype(jstr_to_std(env, jTabName));
}

// ------------------------------------------------------------------------------
// Blind Vault & GitHub OAuth Device Flow (Zero raw secret returned to UI/LLM)
// ------------------------------------------------------------------------------
JNIEXPORT jboolean JNICALL
Java_com_kizuna_agent_nativebridge_KizunaNativeBridge_nativeVaultStore(
    JNIEnv* env, jobject /*thiz*/, jstring jAlias, jstring jSecret, jstring jHostPin) {
    const std::string alias = jstr_to_std(env, jAlias);
    std::string secret = jstr_to_std(env, jSecret);
    const std::string host = jstr_to_std(env, jHostPin);
    const bool ok = kizuna::vault::VaultSodium::instance().store_secret(
        alias, secret.data(), secret.size(), "Authorization", "Bearer ", host);
    volatile char* p = secret.data();
    for (size_t i = 0; i < secret.size(); ++i) p[i] = 0;
    return ok ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jstring JNICALL
Java_com_kizuna_agent_nativebridge_KizunaNativeBridge_nativeVaultListAliasesJson(
    JNIEnv* env, jobject /*thiz*/) {
    const auto list = kizuna::vault::VaultSodium::instance().list_aliases();
    std::ostringstream oss;
    oss << "[";
    for (size_t i = 0; i < list.size(); ++i) {
        if (i > 0) oss << ",";
        oss << "{\"alias\":\"" << list[i].alias
            << "\",\"host\":\"" << list[i].allowed_host
            << "\",\"updated\":" << list[i].updated_at_sec << "}";
    }
    oss << "]";
    return std_to_jstr(env, oss.str());
}

JNIEXPORT jstring JNICALL
Java_com_kizuna_agent_nativebridge_KizunaNativeBridge_nativeGitHubStartDeviceFlow(
    JNIEnv* env, jobject /*thiz*/, jstring jClientId) {
    const auto ch = kizuna::git::GitGitHubSync::instance().start_device_flow(jstr_to_std(env, jClientId));
    std::ostringstream oss;
    oss << "{\"ok\":" << (ch.ok ? "true" : "false")
        << ",\"device_code\":\"" << ch.device_code
        << "\",\"user_code\":\"" << ch.user_code
        << "\",\"verification_uri\":\"" << ch.verification_uri
        << "\",\"interval\":" << ch.interval_sec
        << ",\"error\":\"" << ch.error << "\"}";
    return std_to_jstr(env, oss.str());
}

// ------------------------------------------------------------------------------
// RAG, Blackboard, Extensions, Lua, Math, Binary Inspector & Net Diagnostics
// ------------------------------------------------------------------------------
JNIEXPORT jstring JNICALL
Java_com_kizuna_agent_nativebridge_KizunaNativeBridge_nativeRagSearchJson(
    JNIEnv* env, jobject /*thiz*/, jstring jQuery, jint domainMask, jint topK) {
    const auto hits = kizuna::memory::HippocampusRag::instance().search_hybrid(
        jstr_to_std(env, jQuery), static_cast<uint32_t>(domainMask), static_cast<size_t>(topK));
    std::ostringstream oss;
    oss << "[";
    for (size_t i = 0; i < hits.size(); ++i) {
        if (i > 0) oss << ",";
        oss << "{\"title\":\"" << hits[i].title
            << "\",\"sdot\":" << hits[i].sdot_score
            << ",\"bm25\":" << hits[i].bm25_score
            << ",\"score\":" << hits[i].fused_score << "}";
    }
    oss << "]";
    return std_to_jstr(env, oss.str());
}

JNIEXPORT jstring JNICALL
Java_com_kizuna_agent_nativebridge_KizunaNativeBridge_nativeBlackboardJson(JNIEnv* env, jobject /*thiz*/) {
    return std_to_jstr(env, kizuna::swarm::SwarmScheduler::instance().blackboard_json());
}

JNIEXPORT jstring JNICALL
Java_com_kizuna_agent_nativebridge_KizunaNativeBridge_nativeListExtensionsJson(JNIEnv* env, jobject /*thiz*/) {
    return std_to_jstr(env, kizuna::ext::ExtensionSlotManager::instance().list_extensions_json());
}

JNIEXPORT jstring JNICALL
Java_com_kizuna_agent_nativebridge_KizunaNativeBridge_nativeEvalLua(
    JNIEnv* env, jobject /*thiz*/, jstring jCode) {
    const auto r = kizuna::lua::LuaPluginVm::instance().eval_script(jstr_to_std(env, jCode));
    return std_to_jstr(env, r.ok ? r.output : ("[LUA_ERROR] " + r.error));
}

JNIEXPORT jstring JNICALL
Java_com_kizuna_agent_nativebridge_KizunaNativeBridge_nativeEvalMath(
    JNIEnv* env, jobject /*thiz*/, jstring jExpr) {
    const auto r = kizuna::math::MathPhysicsEngine::instance().eval_expression(jstr_to_std(env, jExpr));
    std::ostringstream oss;
    if (r.ok) oss << r.value << " (" << r.latency_ns << " ns)";
    else oss << "ERROR: " << r.error;
    return std_to_jstr(env, oss.str());
}

JNIEXPORT jstring JNICALL
Java_com_kizuna_agent_nativebridge_KizunaNativeBridge_nativeInspectElfJson(
    JNIEnv* env, jobject /*thiz*/, jstring jPath) {
    return std_to_jstr(env, kizuna::inspector::BinaryInspectorEngine::instance()
                                .inspect_elf_file_json(jstr_to_std(env, jPath)));
}

JNIEXPORT jstring JNICALL
Java_com_kizuna_agent_nativebridge_KizunaNativeBridge_nativeHexDump(
    JNIEnv* env, jobject /*thiz*/, jstring jPath, jlong offset, jint length) {
    return std_to_jstr(env, kizuna::inspector::BinaryInspectorEngine::instance()
                                .hex_dump_file(jstr_to_std(env, jPath), static_cast<uint64_t>(offset),
                                               static_cast<size_t>(length)));
}

JNIEXPORT jstring JNICALL
Java_com_kizuna_agent_nativebridge_KizunaNativeBridge_nativeNetInterfacesJson(JNIEnv* env, jobject /*thiz*/) {
    return std_to_jstr(env, kizuna::netdiag::NetDiagnosticsEngine::instance().list_interfaces_json());
}

JNIEXPORT jstring JNICALL
Java_com_kizuna_agent_nativebridge_KizunaNativeBridge_nativeContainerExec(
    JNIEnv* env, jobject /*thiz*/, jstring jContainerId, jstring jCmd) {
    const auto r = kizuna::container::ContainerManager::instance().exec_in_container(
        jstr_to_std(env, jContainerId), jstr_to_std(env, jCmd));
    return std_to_jstr(env, r.ok ? r.output : ("[EXIT " + std::to_string(r.exit_code) + "] " + r.error + "\n" + r.output));
}

JNIEXPORT jboolean JNICALL
Java_com_kizuna_agent_nativebridge_KizunaNativeBridge_nativeRunFirstBootSetup(
    JNIEnv* env, jobject /*thiz*/, jobject listener) {
    kizuna::container::SetupOptions opts{};
    const bool ok = kizuna::container::ContainerManager::instance().run_first_boot_setup(
        opts, [&](int pct, const std::string& label, const std::string& detail) {
            call_progress_listener(env, listener, pct, label, detail);
        });
    return ok ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jstring JNICALL
Java_com_kizuna_agent_nativebridge_KizunaNativeBridge_nativeRunSleepRitual(
    JNIEnv* env, jobject /*thiz*/, jstring jFilesDir, jstring jRepoDir, jobject listener) {
    const auto rep = kizuna::sleep::SleepHealer::instance().run_sleep_ritual(
        jstr_to_std(env, jFilesDir),
        jstr_to_std(env, jRepoDir),
        [&](int pct, const std::string& stage, const std::string& detail) {
            call_progress_listener(env, listener, pct, stage, detail);
        });
    return std_to_jstr(env, rep.summary);
}

} // extern "C"
