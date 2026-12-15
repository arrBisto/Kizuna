# Domain 6: Linux proot & Isolated Build Sandbox
- `libproot.so` executes from `applicationInfo.nativeLibraryDir` (`jniLibs.useLegacyPackaging = true`).
- `debian-arm64/` holds the primary dev workspace; `sandbox_jail/` is a clean offline build snapshot.
- Guard custom `tar.gz` / archive imports against zip-slip (`..` segments, absolute paths, symlink escapes).
- Configure `/etc/resolv.conf` explicitly when provisioning rootfs DNS resolution.
