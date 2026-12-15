#pragma once

/* ==============================================================================
 * KIZUNA v3.2 — kizuna_ext_abi.h
 * Pure C-ABI contract for bundled native extensions (libkizuna_ext_*.so).
 *
 * SECURITY BOUNDARIES:
 *   1. Extensions MUST be packaged inside jniLibs/arm64-v8a/ and loaded strictly
 *      from applicationInfo.nativeLibraryDir (Android 14+ SELinux compliant,
 *      zero writable-storage Dynamic Code Loading).
 *   2. Extensions NEVER receive raw decrypted Vault secrets. All authenticated
 *      HTTPS requests go through KizunaHostApi::brokered_http_request(), which
 *      injects headers inside librog_brain.so and wipes memory immediately.
 * ============================================================================== */

#include <stddef.h>
#include <stdint.h>

#ifdef __cplusplus
extern "C" {
#endif

#define KIZUNA_EXT_ABI_VERSION 1u

typedef struct KizunaExtManifest {
    uint32_t    abi_version;    /* Must equal KIZUNA_EXT_ABI_VERSION */
    const char* ext_id;         /* Unique snake_case ID */
    const char* display_name;   /* Human-readable label */
    const char* version;        /* SemVer string */
    const char* description;    /* 1-line plain-English summary */
    uint32_t    domain_mask;    /* Associated RAG domain bitmask */
} KizunaExtManifest;

typedef struct KizunaHostApi {
    uint32_t abi_version;
    void*    host_ctx;

    /* Writes a delta entry to the typed BLAKE3 Blackboard Scratchpad */
    int (*scratchpad_write)(void* host_ctx,
                            const char* slot_type,
                            const char* key,
                            const char* value_utf8);

    /* Queries the 9-domain int8 SDOT + BM25 RAG store (writes JSON to out_buf) */
    int (*rag_query)(void* host_ctx,
                     const char* query_utf8,
                     uint32_t domain_mask,
                     uint32_t top_k,
                     char* out_buf,
                     size_t out_cap);

    /* Emits a structured event packet onto the lock-free SPSC bus */
    int (*spsc_emit)(void* host_ctx,
                     uint16_t kind,
                     const uint8_t* data,
                     uint16_t len);

    /* Brokered HTTPS request: vault_alias is resolved strictly inside vault_sodium.cpp */
    int (*brokered_http_request)(void* host_ctx,
                                 const char* vault_alias,
                                 const char* url,
                                 const char* method,
                                 const char* content_type,
                                 const char* body_utf8,
                                 char* out_body_buf,
                                 size_t out_body_cap,
                                 int32_t* out_http_status);

    /* Structured diagnostic logging */
    void (*log_message)(void* host_ctx, int level, const char* msg);
} KizunaHostApi;

/* Required 4 exported symbols in every libkizuna_ext_*.so */
typedef const KizunaExtManifest* (*KizunaExtManifestFn)(void);
typedef int  (*KizunaExtInitFn)(const KizunaHostApi* host_api);
typedef int  (*KizunaExtExecFn)(const char* action_json, char* out_json, size_t out_cap);
typedef void (*KizunaExtShutdownFn)(void);

#define KIZUNA_EXT_EXPORT __attribute__((visibility("default")))

#ifdef __cplusplus
}
#endif
