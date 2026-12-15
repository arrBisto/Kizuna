# KIZUNA (`com.kizuna.agent`) — v3.2

A pure `#000000` OLED frosted-neon Android companion workspace and developer suite built with **Kotlin / Jetpack Compose (Material 3)**, **C++17 / ARM64 NEON**, and **Rust (`cargo-ndk`)**. Engineered primarily for `arm64-v8a` devices (targeted at the ASUS ROG Phone 5s: Snapdragon 888+, 12GB LPDDR5, Adreno 660, 144Hz AMOLED, Ultrasonic AirTriggers).

---

## Features & Screens

1. **First-Boot Setup Wizard** — One-tap permission walkthrough (`MANAGE_EXTERNAL_STORAGE`, Mic, Camera, Notifications, optional Accessibility Service), collapsible provisioning modules, live progress bar, and ETA.
2. **Symmetrical 2×5 Launcher Grid** — Pure OLED frosted-glass hub with live hardware telemetry (SoC temperature, RAM, battery, core allocation, active archetype/mood, and native bridge status).
3. **Chat (`S1` / `S2·ECC`)** — Hybrid prompt routing with mode badges, expandable `+` action tray (zero-permission Photo Picker vision queue, Avatar, Lab, Sleep), duplex mic lock, and a modal **BLAKE3 Blackboard Scratchpad** viewer.
4. **3D Avatar Stage** — Google Filament (`1.57.1`) `.glb` / `.gltf` / `.vrm` viewport with `OpenDocument` loader, animated 2.5D portrait fallback, lip-sync equalizer, and After-Hours emote dock.
5. **Swarm (`1→2→3→4`)** — Custom worker bot builder (local GGUF or brokered online API alias) with sequential single-active-model mutex queue.
6. **Terminal & Build Sandbox** — Debian 12 ARM64 `proot` manager, `#FF3B30`-bordered isolated `sandbox-jail` mode with network toggle, custom rootfs archive importer, and setup wizard re-runner.
7. **Skills** — JIT-loaded playbooks (ECC eval-first loop, code/security review, Blender rig QA, Godot 4 headless check, AST re-indexer, ELF diagnostics).
8. **Plugins & Lua 5.4** — Sandboxed Lua 5.4 script editor (`kizuna.*` Host API), read-only `libkizuna_ext_*.so` native extension inspector, and microkernel plugin toggles.
9. **Memory & RAG** — 9-domain bitmask explorer (`Self-Harness+ECC`, `Godot`, `Blender`, `UI`, `Code`, `ASM`, `Linux`, `Math`, `Vault`), `[CORE_BOND]`, `[SHARED_CULTURE]`, `[UNIVERSAL_GOTCHAS]`, and Game Asset Vault notes.
10. **Vault & GitHub Sync** — Write-only `XChaCha20-Poly1305` secret alias manager (Keystore TEE backed; raw values are never displayed or exposed to LLM/Lua/extensions) and GitHub OAuth Device Flow controls.
11. **Senses & Lab** — Live Eyes/Ears status, math/physics expression evaluator, read-only ELF/Hex inspector, and network/USB-OTG interface diagnostics.
12. **Settings** — Live dynamic neon accent switcher (5 presets), Adreno GPU layer slider (`0..12`), tone slider, Sleep trigger, and all **24 Soul Matrix sliders**, each with a plain-English description.
13. **Sleep & Self-Heal** — Pure `#000000` ritual screen with an animated pulsing wireframe neural brain Canvas and `0% → 100%` consolidation progress.

---

## Security & Architecture Boundaries

- **Read-only Extension Loading (Android 14+ SELinux safe):** `extension_slot_manager.cpp` scans only `applicationInfo.nativeLibraryDir` for bundled `libkizuna_ext_*.so` libraries.
- **Zero Raw Secret Exposure:** Secrets are encrypted under Android Keystore TEE inside `vault_sodium.cpp` and injected solely inside TLS-enforced, optionally host-pinned `brokered_http_request` calls (`mlock` + `sodium_memzero`).
- **Read-Only Binary Tooling:** ELF/DWARF inspection (`binary_inspector_engine.cpp` + `rust_core`) and network interface telemetry (`net_diagnostics_engine.cpp`) are strictly diagnostic/read-only.
- **No Committed Secrets:** `local.properties`, `.env`, keystores, `google-services.json`, and runtime models/containers are excluded via `.gitignore`.

---

## Project Structure

```text
app/src/main/
├── AndroidManifest.xml          # Permissions, FGS (specialUse/mic/camera), Accessibility, USB OTG
├── assets/
│   ├── cheat_sheets/            # 9-domain RAG seed markdown packs
│   └── grammars/                # Base GBNF JSON schemas (tool calls & swarm handoffs)
├── cpp/                         # C++17 / ARM64 NEON native engine sources & CMakeLists.txt
├── rust_core/                   # Unified Rust staticlib crate (librog_rust_core.a via cargo-ndk)
├── java/com/example/            # Template entry Activity extending KizunaHostActivity
├── kotlin/com/kizuna/agent/     # Compose UI screens, ViewModel, microkernel harness, services, JNI bridge
└── res/                         # Custom cyberpunk adaptive launcher icon, PNG mipmaps, portrait asset, XML configs
```

---

## Building

### Option A — Android Studio / Standard Gradle Build (Kotlin & Compose UI)
Open the project in Android Studio (or run `./gradlew :app:assembleDebug`).  
When Android NDK r27 / `cargo-ndk` are **not** present on the build machine, `app/build.gradle.kts` automatically skips native compilation and the app runs cleanly using live Android/JVM fallbacks in `KizunaNativeBridge.kt`.

### Option B — Full Native ARM64 Build (C++17 + ARM64 NEON + Rust)
Requirements:
- **Android NDK r27** (`27.0.12077973`) & **CMake 3.22.1+**
- **Rust** + **`cargo-ndk`** with target `aarch64-linux-android`
- Optional prebuilt/vendored native dependencies linked by `app/src/main/cpp/CMakeLists.txt` (`llama.cpp`, `sherpa-onnx`, `libsodium`, `libcurl`, `libgit2`, `Z3`, `Capstone`, `Eigen3`, `OpenSSL`, `SQLCipher`, `Lua 5.4`, `libarchive`, `libuv`, `nghttp2`, `libyuv`, `Tree-sitter`, `mimalloc`)

Trigger explicitly with:
```bash
./gradlew :app:assembleDebug -PenableNativeBuild=true
```
(Or it enables automatically when an NDK is detected under `ANDROID_SDK_ROOT/ndk/`.)

### Environment Variables
Copy `.env.example` to `.env` only if you intend to supply optional build-time API keys. Never commit `.env` or signing keystores.

---

## License / Ownership
Private project scaffold prepared for GitHub sync. Third-party native libraries referenced conditionally in `CMakeLists.txt` retain their respective upstream licenses.
