// ==============================================================================
// KIZUNA v3.2 — neon_math.s
// Custom ARM64 NEON Assembly Kernels (ARMv8.2-A + DOTPROD + FP16)
// Target: ASUS ROG Phone 5s (Cortex-X1 / Cortex-A78 / Cortex-A55)
//
// Exported C-ABI symbols:
//   int32_t kizuna_dot_i8_sdot(const int8_t* a, const int8_t* b, size_t n);
//   float   kizuna_cosine_i8_sdot(const int8_t* a, const int8_t* b, size_t n);
//   void    kizuna_batch_scan_i8_sdot(const int8_t* query,
//                                     const int8_t* matrix,
//                                     const uint32_t* domain_masks,
//                                     uint32_t required_mask,
//                                     size_t count,
//                                     size_t dim,
//                                     int32_t* out_scores);
//   float   kizuna_dot_f32_fmla(const float* a, const float* b, size_t n);
//   void    kizuna_blend_vec_f32(float* dst, const float* src, float weight, size_t n);
//   void    kizuna_quantize_f32_to_i8(const float* src, int8_t* dst, size_t n, float inv_scale);
// ==============================================================================

#if defined(__aarch64__)

.arch armv8.2-a+dotprod+fp16
.text
.align 4

// ------------------------------------------------------------------------------
// int32_t kizuna_dot_i8_sdot(const int8_t* a [x0], const int8_t* b [x1], size_t n [x2])
// Processes 64 bytes per loop iteration using 4x unrolled SDOT accumulators.
// ------------------------------------------------------------------------------
.global kizuna_dot_i8_sdot
.type   kizuna_dot_i8_sdot, %function
kizuna_dot_i8_sdot:
    movi    v0.4s, #0
    movi    v1.4s, #0
    movi    v2.4s, #0
    movi    v3.4s, #0

    cmp     x2, #64
    b.lo    .Ldot_i8_vec16

.Ldot_i8_loop64:
    ld1     {v16.16b, v17.16b, v18.16b, v19.16b}, [x0], #64
    ld1     {v20.16b, v21.16b, v22.16b, v23.16b}, [x1], #64
    sdot    v0.4s, v16.16b, v20.16b
    sdot    v1.4s, v17.16b, v21.16b
    sdot    v2.4s, v18.16b, v22.16b
    sdot    v3.4s, v19.16b, v23.16b
    sub     x2, x2, #64
    cmp     x2, #64
    b.hs    .Ldot_i8_loop64

.Ldot_i8_vec16:
    add     v0.4s, v0.4s, v1.4s
    add     v2.4s, v2.4s, v3.4s
    add     v0.4s, v0.4s, v2.4s

    cmp     x2, #16
    b.lo    .Ldot_i8_reduce

.Ldot_i8_loop16:
    ld1     {v16.16b}, [x0], #16
    ld1     {v20.16b}, [x1], #16
    sdot    v0.4s, v16.16b, v20.16b
    sub     x2, x2, #16
    cmp     x2, #16
    b.hs    .Ldot_i8_loop16

.Ldot_i8_reduce:
    addv    s0, v0.4s
    fmov    w3, s0

    cbz     x2, .Ldot_i8_done
.Ldot_i8_tail:
    ldrsb   w4, [x0], #1
    ldrsb   w5, [x1], #1
    madd    w3, w4, w5, w3
    subs    x2, x2, #1
    b.ne    .Ldot_i8_tail

.Ldot_i8_done:
    mov     w0, w3
    ret
.size kizuna_dot_i8_sdot, .-kizuna_dot_i8_sdot

// ------------------------------------------------------------------------------
// float kizuna_cosine_i8_sdot(const int8_t* a [x0], const int8_t* b [x1], size_t n [x2])
// Computes dot(a,b) / sqrt(dot(a,a) * dot(b,b)) in a single memory pass.
// ------------------------------------------------------------------------------
.global kizuna_cosine_i8_sdot
.type   kizuna_cosine_i8_sdot, %function
kizuna_cosine_i8_sdot:
    movi    v0.4s, #0           // dot_ab
    movi    v1.4s, #0           // norm_aa
    movi    v2.4s, #0           // norm_bb

    cmp     x2, #16
    b.lo    .Lcos_i8_reduce

.Lcos_i8_loop16:
    ld1     {v16.16b}, [x0], #16
    ld1     {v17.16b}, [x1], #16
    sdot    v0.4s, v16.16b, v17.16b
    sdot    v1.4s, v16.16b, v16.16b
    sdot    v2.4s, v17.16b, v17.16b
    sub     x2, x2, #16
    cmp     x2, #16
    b.hs    .Lcos_i8_loop16

.Lcos_i8_reduce:
    addv    s0, v0.4s
    addv    s1, v1.4s
    addv    s2, v2.4s
    fmov    w3, s0              // dot_ab
    fmov    w4, s1              // norm_aa
    fmov    w5, s2              // norm_bb

    cbz     x2, .Lcos_i8_finalize
.Lcos_i8_tail:
    ldrsb   w6, [x0], #1
    ldrsb   w7, [x1], #1
    madd    w3, w6, w7, w3
    madd    w4, w6, w6, w4
    madd    w5, w7, w7, w5
    subs    x2, x2, #1
    b.ne    .Lcos_i8_tail

.Lcos_i8_finalize:
    scvtf   s0, w3              // float(dot_ab)
    scvtf   s1, w4              // float(norm_aa)
    scvtf   s2, w5              // float(norm_bb)
    fmul    s3, s1, s2
    fcmp    s3, #0.0
    b.le    .Lcos_i8_zero
    fsqrt   s3, s3
    fdiv    s0, s0, s3
    ret

.Lcos_i8_zero:
    fmov    s0, wzr
    ret
.size kizuna_cosine_i8_sdot, .-kizuna_cosine_i8_sdot

// ------------------------------------------------------------------------------
// void kizuna_batch_scan_i8_sdot(
//     const int8_t* query [x0],
//     const int8_t* matrix [x1],
//     const uint32_t* domain_masks [x2],
//     uint32_t required_mask [w3],
//     size_t count [x4],
//     size_t dim [x5],
//     int32_t* out_scores [x6]
// )
// Domain-bitmask gated batch dot-product scan over mmap-aligned int8 embeddings.
// Non-matching entries receive INT32_MIN (-2147483648).
// ------------------------------------------------------------------------------
.global kizuna_batch_scan_i8_sdot
.type   kizuna_batch_scan_i8_sdot, %function
kizuna_batch_scan_i8_sdot:
    cbz     x4, .Lscan_done
    mov     w15, #0x80000000    // INT32_MIN sentinel for masked-out domains

.Lscan_row_loop:
    // Bitmask gate (skip memory read of vector row if domain doesn't match)
    cbz     x2, .Lscan_compute
    ldr     w7, [x2], #4
    cbz     w3, .Lscan_compute
    tst     w7, w3
    b.eq    .Lscan_skip

.Lscan_compute:
    mov     x9, x0              // query pointer
    mov     x10, x1             // row pointer
    mov     x11, x5             // remaining dim
    movi    v0.4s, #0
    movi    v1.4s, #0

    cmp     x11, #32
    b.lo    .Lscan_vec16

.Lscan_loop32:
    ld1     {v16.16b, v17.16b}, [x9], #32
    ld1     {v18.16b, v19.16b}, [x10], #32
    sdot    v0.4s, v16.16b, v18.16b
    sdot    v1.4s, v17.16b, v19.16b
    sub     x11, x11, #32
    cmp     x11, #32
    b.hs    .Lscan_loop32

.Lscan_vec16:
    add     v0.4s, v0.4s, v1.4s
    cmp     x11, #16
    b.lo    .Lscan_reduce

.Lscan_loop16:
    ld1     {v16.16b}, [x9], #16
    ld1     {v18.16b}, [x10], #16
    sdot    v0.4s, v16.16b, v18.16b
    sub     x11, x11, #16
    cmp     x11, #16
    b.hs    .Lscan_loop16

.Lscan_reduce:
    addv    s0, v0.4s
    fmov    w12, s0
    cbz     x11, .Lscan_store

.Lscan_tail:
    ldrsb   w13, [x9], #1
    ldrsb   w14, [x10], #1
    madd    w12, w13, w14, w12
    subs    x11, x11, #1
    b.ne    .Lscan_tail

.Lscan_store:
    str     w12, [x6], #4
    add     x1, x1, x5
    subs    x4, x4, #1
    b.ne    .Lscan_row_loop
    ret

.Lscan_skip:
    str     w15, [x6], #4
    add     x1, x1, x5
    subs    x4, x4, #1
    b.ne    .Lscan_row_loop

.Lscan_done:
    ret
.size kizuna_batch_scan_i8_sdot, .-kizuna_batch_scan_i8_sdot

// ------------------------------------------------------------------------------
// float kizuna_dot_f32_fmla(const float* a [x0], const float* b [x1], size_t n [x2])
// ------------------------------------------------------------------------------
.global kizuna_dot_f32_fmla
.type   kizuna_dot_f32_fmla, %function
kizuna_dot_f32_fmla:
    movi    v0.4s, #0
    movi    v1.4s, #0
    cmp     x2, #8
    b.lo    .Ldot_f32_vec4

.Ldot_f32_loop8:
    ld1     {v16.4s, v17.4s}, [x0], #32
    ld1     {v18.4s, v19.4s}, [x1], #32
    fmla    v0.4s, v16.4s, v18.4s
    fmla    v1.4s, v17.4s, v19.4s
    sub     x2, x2, #8
    cmp     x2, #8
    b.hs    .Ldot_f32_loop8

.Ldot_f32_vec4:
    fadd    v0.4s, v0.4s, v1.4s
    cmp     x2, #4
    b.lo    .Ldot_f32_reduce
    ld1     {v16.4s}, [x0], #16
    ld1     {v18.4s}, [x1], #16
    fmla    v0.4s, v16.4s, v18.4s
    sub     x2, x2, #4

.Ldot_f32_reduce:
    faddp   v0.4s, v0.4s, v0.4s
    faddp   s0, v0.2s
    cbz     x2, .Ldot_f32_done

.Ldot_f32_tail:
    ldr     s1, [x0], #4
    ldr     s2, [x1], #4
    fmadd   s0, s1, s2, s0
    subs    x2, x2, #1
    b.ne    .Ldot_f32_tail

.Ldot_f32_done:
    ret
.size kizuna_dot_f32_fmla, .-kizuna_dot_f32_fmla

// ------------------------------------------------------------------------------
// void kizuna_blend_vec_f32(float* dst [x0], const float* src [x1], float weight [s0], size_t n [x2])
// Performs dst[i] += weight * src[i] using NEON FMLA (Kokoro timbre morphing).
// ------------------------------------------------------------------------------
.global kizuna_blend_vec_f32
.type   kizuna_blend_vec_f32, %function
kizuna_blend_vec_f32:
    dup     v2.4s, v0.s[0]
    cmp     x2, #4
    b.lo    .Lblend_tail_check

.Lblend_loop4:
    ld1     {v16.4s}, [x0]
    ld1     {v17.4s}, [x1], #16
    fmla    v16.4s, v17.4s, v2.4s
    st1     {v16.4s}, [x0], #16
    sub     x2, x2, #4
    cmp     x2, #4
    b.hs    .Lblend_loop4

.Lblend_tail_check:
    cbz     x2, .Lblend_done
.Lblend_tail:
    ldr     s1, [x0]
    ldr     s3, [x1], #4
    fmadd   s1, s3, s0, s1
    str     s1, [x0], #4
    subs    x2, x2, #1
    b.ne    .Lblend_tail

.Lblend_done:
    ret
.size kizuna_blend_vec_f32, .-kizuna_blend_vec_f32

// ------------------------------------------------------------------------------
// void kizuna_quantize_f32_to_i8(const float* src [x0], int8_t* dst [x1], size_t n [x2], float inv_scale [s0])
// Symmetric quantization with round-to-nearest-away-from-zero and saturation to [-127, 127].
// ------------------------------------------------------------------------------
.global kizuna_quantize_f32_to_i8
.type   kizuna_quantize_f32_to_i8, %function
kizuna_quantize_f32_to_i8:
    dup     v2.4s, v0.s[0]
    cmp     x2, #4
    b.lo    .Lq_tail_check

.Lq_loop4:
    ld1     {v16.4s}, [x0], #16
    fmul    v16.4s, v16.4s, v2.4s
    fcvtas  v16.4s, v16.4s
    sqxtn   v16.4h, v16.4s
    sqxtn   v16.8b, v16.8h
    st1     {v16.s}[0], [x1], #4
    sub     x2, x2, #4
    cmp     x2, #4
    b.hs    .Lq_loop4

.Lq_tail_check:
    cbz     x2, .Lq_done
.Lq_tail:
    ldr     s1, [x0], #4
    fmul    s1, s1, s0
    fcvtas  w3, s1
    mov     w4, #127
    cmp     w3, #127
    b.gt    .Lq_clamp_hi
    cmn     w3, #127
    b.lt    .Lq_clamp_lo
    strb    w3, [x1], #1
    subs    x2, x2, #1
    b.ne    .Lq_tail
    ret
.Lq_clamp_hi:
    strb    w4, [x1], #1
    subs    x2, x2, #1
    b.ne    .Lq_tail
    ret
.Lq_clamp_lo:
    mov     w4, #-127
    strb    w4, [x1], #1
    subs    x2, x2, #1
    b.ne    .Lq_tail
.Lq_done:
    ret
.size kizuna_quantize_f32_to_i8, .-kizuna_quantize_f32_to_i8

#endif // __aarch64__
