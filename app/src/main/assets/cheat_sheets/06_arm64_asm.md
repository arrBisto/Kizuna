# Domain 5: ARM64 NEON Assembly & Core Pinning
- Target: Snapdragon 888+ (Kryo 680, ARMv8.2-A + `dotprod` + `fp16`).
- Use `sdot v0.4s, v1.16b, v2.16b` for 4x int8 dot-product accumulation inside RAG scans.
- Use `fmla v0.4s, v1.4s, v2.4s` for fp32 Kokoro speaker-vector timbre blending.
- Pin primary inference threads to Cores 4-7 and background consolidation/RAG/I/O to Cores 0-3.
