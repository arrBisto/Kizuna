# Domain 4: Systems Code (C++17 / Rust / Kotlin)
- C++17: `-O3 -march=armv8.2-a+dotprod+fp16`, RAII everywhere, zero raw owning pointers, lock-free SPSC rings.
- Rust: staticlib `librog_rust_core.a`, wrap every `extern "C"` FFI entry in `std::panic::catch_unwind`.
- Kotlin: preserve `namespace = "com.example"` when template uses it; guard JNI loads against `UnsatisfiedLinkError`.
- Keep all native extensions inside read-only `applicationInfo.nativeLibraryDir` (Android 14+ SELinux safe).
