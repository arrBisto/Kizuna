# Domain 8: Game Asset Vault & Media Pipeline
- Store user-owned `.vrm`, `.glb`, `.gltf`, `.blend`, `.tscn`, and PBR textures under `/Download/Avatars/` or app vault.
- Index file hash (BLAKE3), vertex/material metadata, and format tags for fast domain-bitmask retrieval.
- Normalize texture sizes to power-of-two before mobile Filament upload to minimize Adreno VRAM pressure.
- Never overwrite source assets in place; export normalized builds to a staging directory.
