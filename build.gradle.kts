// Top-level build file for KIZUNA (com.kizuna.agent)
// Uses AGP 9.1.1 (built-in Kotlin 2.4.21 support) from gradle/libs.versions.toml
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.google.devtools.ksp) apply false
    alias(libs.plugins.secrets) apply false
    alias(libs.plugins.google.services) apply false
}
