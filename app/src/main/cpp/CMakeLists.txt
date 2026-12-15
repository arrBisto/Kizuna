# ==============================================================================
# KIZUNA (com.kizuna.agent) v3.2 — Native C++17 / ARM64 NEON / Rust CMake Build
# Target: ASUS ROG Phone 5s (arm64-v8a, Snapdragon 888+, Adreno 660, 12GB RAM)
# Toolchain: Android NDK r27+, CMake 3.22.1+, C++17, Rust cargo-ndk
# ==============================================================================
cmake_minimum_required(VERSION 3.22.1)

project(kizuna_native LANGUAGES C CXX ASM)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
set(CMAKE_CXX_EXTENSIONS OFF)
set(CMAKE_C_STANDARD 11)
set(CMAKE_C_STANDARD_REQUIRED ON)
set(CMAKE_POSITION_INDEPENDENT_CODE ON)
set(CMAKE_EXPORT_COMPILE_COMMANDS ON)

# Enforce arm64-v8a hardware tuning flags (Cortex-X1 + Cortex-A78 + Cortex-A55)
set(KIZUNA_ARM64_FLAGS
    -O3
    -march=armv8.2-a+dotprod+fp16
    -ffast-math
    -fno-finite-math-only
    -fvisibility=hidden
    -funwind-tables
    -fdata-sections
    -ffunction-sections
    -Wall
    -Wextra
    -Wno-unused-parameter
    -Wno-missing-field-initializers
)

add_compile_options(
    "$<$<COMPILE_LANGUAGE:C>:${KIZUNA_ARM64_FLAGS}>"
    "$<$<COMPILE_LANGUAGE:CXX>:${KIZUNA_ARM64_FLAGS};-fexceptions;-frtti>"
    "$<$<COMPILE_LANGUAGE:ASM>:-march=armv8.2-a+dotprod+fp16>"
)

add_link_options(
    "-Wl,--gc-sections"
    "-Wl,-z,max-page-size=16384"
    "-Wl,--as-needed"
)

# Feature & strict dependency gates
option(KIZUNA_REQUIRE_ALL_DEPS "Fail configure if any vendored/prebuilt native dependency is missing" OFF)
option(KIZUNA_ENABLE_MIMALLOC "Link mimalloc as global C/C++ lock-free allocator override" ON)
option(KIZUNA_ENABLE_VULKAN "Enable Adreno 660 GGML_VULKAN prefill acceleration" ON)
option(KIZUNA_BUILD_SAMPLE_EXTENSION "Build sample bundled libkizuna_ext_sample.so extension" OFF)

set(KIZUNA_CPP_DIR "${CMAKE_CURRENT_SOURCE_DIR}")
set(KIZUNA_PREBUILT_DIR "${KIZUNA_CPP_DIR}/prebuilt/${ANDROID_ABI}")
set(KIZUNA_THIRD_PARTY_DIR "${KIZUNA_CPP_DIR}/third_party")

# Helper macro to resolve either a vendored CMake source tree or a prebuilt static/shared library
macro(kizuna_resolve_dep DEP_NAME DEFINE_FLAG)
    if(NOT ${ARGN})
        if(KIZUNA_REQUIRE_ALL_DEPS)
            message(FATAL_ERROR "Required KIZUNA native dependency missing: ${DEP_NAME}")
        else()
            message(WARNING "[KIZUNA] Optional/vendored dependency not present yet: ${DEP_NAME} (${DEFINE_FLAG}=0)")
        endif()
    endif()
endmacro()

# ------------------------------------------------------------------------------
# 1. Android System Libraries
# ------------------------------------------------------------------------------
find_library(ANDROID_LIB android REQUIRED)
find_library(LOG_LIB log REQUIRED)
find_library(JNIGRAPHICS_LIB jnigraphics REQUIRED)
find_library(OPENSLES_LIB OpenSLES REQUIRED)
find_library(AAUDIO_LIB aaudio REQUIRED)
find_library(ZLIB_LIB z REQUIRED)
find_library(DL_LIB dl REQUIRED)
find_library(M_LIB m REQUIRED)
find_library(VULKAN_LIB vulkan)

set(KIZUNA_LINK_LIBS
    ${ANDROID_LIB}
    ${LOG_LIB}
    ${JNIGRAPHICS_LIB}
    ${OPENSLES_LIB}
    ${AAUDIO_LIB}
    ${ZLIB_LIB}
    ${DL_LIB}
    ${M_LIB}
)

set(KIZUNA_INCLUDE_DIRS
    "${KIZUNA_CPP_DIR}"
    "${KIZUNA_THIRD_PARTY_DIR}/include"
)

set(KIZUNA_COMPILE_DEFS
    KIZUNA_VERSION_NAME="3.2.0"
    KIZUNA_TARGET_ARM64=1
    ANDROID_NDK_R27=1
)

# ------------------------------------------------------------------------------
# 2. mimalloc (Global Lock-Free C/C++ Allocator Override: MI_OVERRIDE=ON)
# ------------------------------------------------------------------------------
if(KIZUNA_ENABLE_MIMALLOC)
    set(MIMALLOC_DIR "${KIZUNA_THIRD_PARTY_DIR}/mimalloc")
    if(EXISTS "${MIMALLOC_DIR}/CMakeLists.txt")
        set(MI_OVERRIDE ON CACHE BOOL "" FORCE)
        set(MI_BUILD_SHARED OFF CACHE BOOL "" FORCE)
        set(MI_BUILD_STATIC ON CACHE BOOL "" FORCE)
        set(MI_BUILD_OBJECT OFF CACHE BOOL "" FORCE)
        set(MI_BUILD_TESTS OFF CACHE BOOL "" FORCE)
        set(MI_SECURE OFF CACHE BOOL "" FORCE)
        add_subdirectory("${MIMALLOC_DIR}" "${CMAKE_BINARY_DIR}/mimalloc" EXCLUDE_FROM_ALL)
        list(APPEND KIZUNA_LINK_LIBS mimalloc-static)
        list(APPEND KIZUNA_INCLUDE_DIRS "${MIMALLOC_DIR}/include")
        list(APPEND KIZUNA_COMPILE_DEFS KIZUNA_HAS_MIMALLOC=1 MI_OVERRIDE=1)
        message(STATUS "[KIZUNA] Linked mimalloc-static with MI_OVERRIDE=ON")
    else()
        kizuna_resolve_dep("mimalloc" "KIZUNA_HAS_MIMALLOC" FALSE)
    endif()
endif()

# ------------------------------------------------------------------------------
# 3. llama.cpp (Hybrid Adreno 660 Vulkan Prefill + ARM64 dotprod Decode)
# ------------------------------------------------------------------------------
if(EXISTS "${KIZUNA_CPP_DIR}/llama.cpp/CMakeLists.txt")
    set(LLAMA_BUILD_TESTS OFF CACHE BOOL "" FORCE)
    set(LLAMA_BUILD_EXAMPLES OFF CACHE BOOL "" FORCE)
    set(LLAMA_BUILD_SERVER OFF CACHE BOOL "" FORCE)
    set(LLAMA_BUILD_COMMON ON CACHE BOOL "" FORCE)
    set(GGML_NATIVE OFF CACHE BOOL "" FORCE)
    set(GGML_OPENMP OFF CACHE BOOL "" FORCE)
    if(KIZUNA_ENABLE_VULKAN AND VULKAN_LIB)
        set(GGML_VULKAN ON CACHE BOOL "" FORCE)
        list(APPEND KIZUNA_LINK_LIBS ${VULKAN_LIB})
        list(APPEND KIZUNA_COMPILE_DEFS KIZUNA_HAS_VULKAN=1)
    else()
        set(GGML_VULKAN OFF CACHE BOOL "" FORCE)
    endif()
    add_subdirectory("${KIZUNA_CPP_DIR}/llama.cpp" "${CMAKE_BINARY_DIR}/llama.cpp" EXCLUDE_FROM_ALL)
    list(APPEND KIZUNA_LINK_LIBS llama ggml common)
    list(APPEND KIZUNA_INCLUDE_DIRS
        "${KIZUNA_CPP_DIR}/llama.cpp/include"
        "${KIZUNA_CPP_DIR}/llama.cpp/ggml/include"
        "${KIZUNA_CPP_DIR}/llama.cpp/common"
    )
    list(APPEND KIZUNA_COMPILE_DEFS KIZUNA_HAS_LLAMA=1)
else()
    kizuna_resolve_dep("llama.cpp" "KIZUNA_HAS_LLAMA" FALSE)
endif()

# ------------------------------------------------------------------------------
# 4. sherpa-onnx (Kokoro-82M TTS + Phoneme Timestamps + Silero VAD)
# ------------------------------------------------------------------------------
if(EXISTS "${KIZUNA_PREBUILT_DIR}/libsherpa-onnx-c-api.so")
    add_library(sherpa_onnx_c_api SHARED IMPORTED)
    set_target_properties(sherpa_onnx_c_api PROPERTIES
        IMPORTED_LOCATION "${KIZUNA_PREBUILT_DIR}/libsherpa-onnx-c-api.so"
    )
    list(APPEND KIZUNA_LINK_LIBS sherpa_onnx_c_api)
    list(APPEND KIZUNA_INCLUDE_DIRS "${KIZUNA_CPP_DIR}/sherpa-onnx/include")
    list(APPEND KIZUNA_COMPILE_DEFS KIZUNA_HAS_SHERPA_ONNX=1)
elseif(EXISTS "${KIZUNA_CPP_DIR}/sherpa-onnx/CMakeLists.txt")
    set(SHERPA_ONNX_ENABLE_PYTHON OFF CACHE BOOL "" FORCE)
    set(SHERPA_ONNX_ENABLE_TESTS OFF CACHE BOOL "" FORCE)
    set(SHERPA_ONNX_ENABLE_PORTAUDIO OFF CACHE BOOL "" FORCE)
    set(SHERPA_ONNX_ENABLE_C_API ON CACHE BOOL "" FORCE)
    add_subdirectory("${KIZUNA_CPP_DIR}/sherpa-onnx" "${CMAKE_BINARY_DIR}/sherpa-onnx" EXCLUDE_FROM_ALL)
    list(APPEND KIZUNA_LINK_LIBS sherpa-onnx-c-api)
    list(APPEND KIZUNA_INCLUDE_DIRS "${KIZUNA_CPP_DIR}/sherpa-onnx")
    list(APPEND KIZUNA_COMPILE_DEFS KIZUNA_HAS_SHERPA_ONNX=1)
else()
    kizuna_resolve_dep("sherpa-onnx" "KIZUNA_HAS_SHERPA_ONNX" FALSE)
endif()

# ------------------------------------------------------------------------------
# 5. Lua 5.4 VM (Sandboxed kizuna.* Plugin Runtime)
# ------------------------------------------------------------------------------
file(GLOB KIZUNA_LUA_SOURCES "${KIZUNA_CPP_DIR}/lua/src/*.c")
if(KIZUNA_LUA_SOURCES)
    list(FILTER KIZUNA_LUA_SOURCES EXCLUDE REGEX ".*/(lua|luac|onelua)\\.c$")
    add_library(lua54_static STATIC ${KIZUNA_LUA_SOURCES})
    target_include_directories(lua54_static PUBLIC "${KIZUNA_CPP_DIR}/lua/src")
    target_compile_definitions(lua54_static PRIVATE LUA_USE_POSIX LUA_USE_DLOPEN)
    list(APPEND KIZUNA_LINK_LIBS lua54_static)
    list(APPEND KIZUNA_INCLUDE_DIRS "${KIZUNA_CPP_DIR}/lua/src")
    list(APPEND KIZUNA_COMPILE_DEFS KIZUNA_HAS_LUA54=1)
else()
    kizuna_resolve_dep("lua-5.4" "KIZUNA_HAS_LUA54" FALSE)
endif()

# ------------------------------------------------------------------------------
# 6. Tree-sitter (Multi-Language Incremental AST Parser + Grammars)
# ------------------------------------------------------------------------------
if(EXISTS "${KIZUNA_CPP_DIR}/tree-sitter/lib/src/lib.c")
    add_library(treesitter_static STATIC "${KIZUNA_CPP_DIR}/tree-sitter/lib/src/lib.c")
    target_include_directories(treesitter_static
        PUBLIC "${KIZUNA_CPP_DIR}/tree-sitter/lib/include"
        PRIVATE "${KIZUNA_CPP_DIR}/tree-sitter/lib/src"
    )
    list(APPEND KIZUNA_LINK_LIBS treesitter_static)
    list(APPEND KIZUNA_INCLUDE_DIRS "${KIZUNA_CPP_DIR}/tree-sitter/lib/include")
    list(APPEND KIZUNA_COMPILE_DEFS KIZUNA_HAS_TREESITTER=1)
else()
    kizuna_resolve_dep("tree-sitter" "KIZUNA_HAS_TREESITTER" FALSE)
endif()

# ------------------------------------------------------------------------------
# 7. Prebuilt Static / Shared Third-Party Developer Libraries (arm64-v8a)
#    libsodium, libcurl, libgit2, Z3, Capstone, OpenSSL, SQLCipher,
#    libarchive, libuv, nghttp2, libyuv, Eigen3 (header-only), ExprTk (header-only)
# ------------------------------------------------------------------------------
function(kizuna_import_prebuilt TARGET_NAME LIB_FILENAME DEFINE_NAME HEADER_SUBDIR)
    set(LIB_PATH "${KIZUNA_PREBUILT_DIR}/${LIB_FILENAME}")
    if(EXISTS "${LIB_PATH}")
        if(LIB_FILENAME MATCHES "\\.so$")
            add_library(${TARGET_NAME} SHARED IMPORTED)
        else()
            add_library(${TARGET_NAME} STATIC IMPORTED)
        endif()
        set_target_properties(${TARGET_NAME} PROPERTIES IMPORTED_LOCATION "${LIB_PATH}")
        list(APPEND KIZUNA_LINK_LIBS ${TARGET_NAME})
        set(KIZUNA_LINK_LIBS "${KIZUNA_LINK_LIBS}" PARENT_SCOPE)
        if(EXISTS "${KIZUNA_THIRD_PARTY_DIR}/${HEADER_SUBDIR}")
            list(APPEND KIZUNA_INCLUDE_DIRS "${KIZUNA_THIRD_PARTY_DIR}/${HEADER_SUBDIR}")
            set(KIZUNA_INCLUDE_DIRS "${KIZUNA_INCLUDE_DIRS}" PARENT_SCOPE)
        endif()
        list(APPEND KIZUNA_COMPILE_DEFS "${DEFINE_NAME}=1")
        set(KIZUNA_COMPILE_DEFS "${KIZUNA_COMPILE_DEFS}" PARENT_SCOPE)
        message(STATUS "[KIZUNA] Imported ${TARGET_NAME}: ${LIB_PATH}")
    else()
        kizuna_resolve_dep("${TARGET_NAME} (${LIB_FILENAME})" "${DEFINE_NAME}" FALSE)
    endif()
endfunction()

kizuna_import_prebuilt(sodium_prebuilt     "libsodium.a"    "KIZUNA_HAS_SODIUM"     "libsodium/include")
kizuna_import_prebuilt(curl_prebuilt       "libcurl.a"      "KIZUNA_HAS_CURL"       "curl/include")
kizuna_import_prebuilt(git2_prebuilt       "libgit2.a"      "KIZUNA_HAS_LIBGIT2"    "libgit2/include")
kizuna_import_prebuilt(z3_prebuilt         "libz3.a"        "KIZUNA_HAS_Z3"         "z3/include")
kizuna_import_prebuilt(capstone_prebuilt   "libcapstone.a"  "KIZUNA_HAS_CAPSTONE"   "capstone/include")
kizuna_import_prebuilt(ssl_prebuilt        "libssl.a"       "KIZUNA_HAS_OPENSSL"    "openssl/include")
kizuna_import_prebuilt(crypto_prebuilt     "libcrypto.a"    "KIZUNA_HAS_CRYPTO"     "openssl/include")
kizuna_import_prebuilt(sqlcipher_prebuilt  "libsqlcipher.a" "KIZUNA_HAS_SQLCIPHER"  "sqlcipher/include")
kizuna_import_prebuilt(archive_prebuilt    "libarchive.a"   "KIZUNA_HAS_LIBARCHIVE" "libarchive/include")
kizuna_import_prebuilt(uv_prebuilt         "libuv.a"        "KIZUNA_HAS_LIBUV"      "libuv/include")
kizuna_import_prebuilt(nghttp2_prebuilt    "libnghttp2.a"   "KIZUNA_HAS_NGHTTP2"    "nghttp2/include")
kizuna_import_prebuilt(yuv_prebuilt        "libyuv.a"       "KIZUNA_HAS_LIBYUV"     "libyuv/include")

# Header-only math libraries (Eigen3 + ExprTk)
if(EXISTS "${KIZUNA_THIRD_PARTY_DIR}/eigen3/Eigen/Dense")
    list(APPEND KIZUNA_INCLUDE_DIRS "${KIZUNA_THIRD_PARTY_DIR}/eigen3")
    list(APPEND KIZUNA_COMPILE_DEFS KIZUNA_HAS_EIGEN3=1)
else()
    kizuna_resolve_dep("Eigen3" "KIZUNA_HAS_EIGEN3" FALSE)
endif()

if(EXISTS "${KIZUNA_THIRD_PARTY_DIR}/exprtk/exprtk.hpp")
    list(APPEND KIZUNA_INCLUDE_DIRS "${KIZUNA_THIRD_PARTY_DIR}/exprtk")
    list(APPEND KIZUNA_COMPILE_DEFS KIZUNA_HAS_EXPRTK=1)
else()
    kizuna_resolve_dep("ExprTk" "KIZUNA_HAS_EXPRTK" FALSE)
endif()

# ------------------------------------------------------------------------------
# 8. Unified Rust Core Static Library (librog_rust_core.a from cargo-ndk)
#    Exports C-ABI functions for Craft Anything QA & read-only goblin/object ELF/DWARF
# ------------------------------------------------------------------------------
set(RUST_CORE_LIB "${KIZUNA_PREBUILT_DIR}/librog_rust_core.a")
if(EXISTS "${RUST_CORE_LIB}")
    add_library(rog_rust_core STATIC IMPORTED)
    set_target_properties(rog_rust_core PROPERTIES IMPORTED_LOCATION "${RUST_CORE_LIB}")
    list(APPEND KIZUNA_LINK_LIBS rog_rust_core)
    list(APPEND KIZUNA_COMPILE_DEFS KIZUNA_HAS_RUST_CORE=1)
    message(STATUS "[KIZUNA] Linked Rust static crate: ${RUST_CORE_LIB}")
else()
    kizuna_resolve_dep("librog_rust_core.a" "KIZUNA_HAS_RUST_CORE" FALSE)
endif()

# ------------------------------------------------------------------------------
# 9. Primary Shared Library: librog_brain.so
# ------------------------------------------------------------------------------
set(KIZUNA_CORE_SOURCES
    # ARM64 NEON assembly kernels
    "${KIZUNA_CPP_DIR}/neon_math.s"

    # Low-level runtime, crash recovery, and extension host
    "${KIZUNA_CPP_DIR}/checkpoint_manager.cpp"
    "${KIZUNA_CPP_DIR}/extension_slot_manager.cpp"

    # Security vault (brokered proxy) & GitHub sync
    "${KIZUNA_CPP_DIR}/vault_sodium.cpp"
    "${KIZUNA_CPP_DIR}/git_github_sync.cpp"

    # Primary hybrid inference, Soul Matrix v4, Voice DSP, and Avatar physics
    "${KIZUNA_CPP_DIR}/brain_engine.cpp"
    "${KIZUNA_CPP_DIR}/soul_matrix.cpp"
    "${KIZUNA_CPP_DIR}/voice_engine.cpp"
    "${KIZUNA_CPP_DIR}/avatar_rig_mapper.cpp"

    # 3-Tier Hippocampus memory, 9-domain sdot RAG & Sleep self-heal
    "${KIZUNA_CPP_DIR}/hippocampus_rag.cpp"
    "${KIZUNA_CPP_DIR}/sleep_healer.cpp"

    # Specialized developer analytical engines
    "${KIZUNA_CPP_DIR}/math_physics_engine.cpp"
    "${KIZUNA_CPP_DIR}/binary_inspector_engine.cpp"
    "${KIZUNA_CPP_DIR}/net_diagnostics_engine.cpp"
    "${KIZUNA_CPP_DIR}/polyglot_transpiler_engine.cpp"
    "${KIZUNA_CPP_DIR}/game_asset_pipeline_engine.cpp"

    # Orchestration, proot Linux containers, MCP, Lua VM & JNI bridge
    "${KIZUNA_CPP_DIR}/swarm_scheduler.cpp"
    "${KIZUNA_CPP_DIR}/container_manager.cpp"
    "${KIZUNA_CPP_DIR}/mcp_bridge.cpp"
    "${KIZUNA_CPP_DIR}/lua_plugin_vm.cpp"
    "${KIZUNA_CPP_DIR}/jni_bridge.cpp"
)

add_library(rog_brain SHARED ${KIZUNA_CORE_SOURCES})

target_include_directories(rog_brain PRIVATE ${KIZUNA_INCLUDE_DIRS})
target_compile_definitions(rog_brain PRIVATE ${KIZUNA_COMPILE_DEFS})
target_link_libraries(rog_brain PRIVATE ${KIZUNA_LINK_LIBS})

# Ensure exported JNI symbols remain visible while internal symbols stay hidden
set_target_properties(rog_brain PROPERTIES
    CXX_VISIBILITY_PRESET hidden
    VISIBILITY_INLINES_HIDDEN ON
    ANDROID_STL c++_shared
)

# ------------------------------------------------------------------------------
# 10. Optional Bundled Native Extension Example (libkizuna_ext_*.so)
#     Packaged into jniLibs/arm64-v8a/ -> loaded via nativeLibraryDir (SELinux safe)
# ------------------------------------------------------------------------------
if(KIZUNA_BUILD_SAMPLE_EXTENSION AND EXISTS "${KIZUNA_CPP_DIR}/extensions/sample_ext.cpp")
    add_library(kizuna_ext_sample SHARED "${KIZUNA_CPP_DIR}/extensions/sample_ext.cpp")
    target_include_directories(kizuna_ext_sample PRIVATE "${KIZUNA_CPP_DIR}")
    target_link_libraries(kizuna_ext_sample PRIVATE ${LOG_LIB})
endif()
