# Domain 1: Godot 4 Headless Pipeline
- CLI check: `godot4 --headless --path <proj> --quit` validates resource references and GDScript syntax.
- Export pack: `godot4 --headless --export-release "Linux/ARM64" out/app.pck`.
- Avoid mutating scene `.tscn` UIDs manually; let Godot regenerate import metadata.
- Keep physics ticks fixed (60Hz) and separate visual interpolation for 144Hz OLED displays.
