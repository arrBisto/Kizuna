# Domain 2: Blender ARM64 Headless Rig & GLB Export
- Run with `BAS_SKIP_GPU=1 blender --background file.blend --python script.py`.
- Verify VRM/ARKit blendshape names (`eyeBlinkLeft`, `jawOpen`, `mouthSmileLeft`, etc.) before export.
- Apply scale/rotation transforms (`ctrl+a`) before exporting `.glb` to Google Filament.
- Prefer Draco or quantized attributes only when target runtime loader supports them.
