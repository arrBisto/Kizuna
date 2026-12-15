# Domain 3: Android Jetpack Compose OLED UI
- Pure `#000000` OLED surface with frosted neon borders (`1.dp`) and API 31+ `RenderEffect` backdrop blur.
- Apply `statusBarsPadding()`, `navigationBarsPadding()`, and `imePadding()` for safe edge-to-edge layout.
- Enforce `48.dp` minimum touch target, `Modifier.testTag(...)` (snake_case), and `contentDescription`.
- Collect `StateFlow` with `collectAsStateWithLifecycle()` and avoid blocking work on the Main thread.
