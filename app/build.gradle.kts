import com.google.gms.googleservices.GoogleServicesPlugin.MissingGoogleServicesStrategy

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.google.devtools.ksp)
    alias(libs.plugins.secrets)
    alias(libs.plugins.google.services)
}

// Detect whether the host machine has Android NDK r27 + CMake + native C++ sources ready.
// Allows clean compilation both in cloud preview environments (without NDK/Rust)
// and in local/GitHub CI builds targeting the ASUS ROG Phone 5s (arm64-v8a).
val forceNativeBuild: Boolean =
    providers.gradleProperty("enableNativeBuild").map { it.toBoolean() }.getOrElse(false)
val sdkRootPath: String? = System.getenv("ANDROID_SDK_ROOT") ?: System.getenv("ANDROID_HOME")
val ndk27Version = "27.0.12077973"
val hasNdkToolchain: Boolean =
    sdkRootPath != null &&
        file("$sdkRootPath/ndk").let { ndkDir -> ndkDir.exists() && !ndkDir.listFiles().isNullOrEmpty() }
val hasCMakeLists: Boolean = file("src/main/cpp/CMakeLists.txt").exists()
val hasRustCargo: Boolean = file("src/main/rust_core/Cargo.toml").exists()
val enableNativeBuild: Boolean = forceNativeBuild || (hasNdkToolchain && hasCMakeLists)

android {
    namespace = "com.example"
    // Kept at SDK 36 to match the container toolchain; standalone GitHub CI may pin to 35 if preferred.
    compileSdk { version = release(36) { minorApiLevel = 1 } }

    if (hasNdkToolchain) {
        ndkVersion = ndk27Version
    }

    defaultConfig {
        applicationId = "com.kizuna.agent"
        minSdk = 31 // Android 12+ required for native RenderEffect frosted-glass blur
        targetSdk = 36
        versionCode = 1
        versionName = "3.2.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        ndk {
            abiFilters += listOf("arm64-v8a")
        }

        if (enableNativeBuild) {
            externalNativeBuild {
                cmake {
                    cppFlags += listOf(
                        "-std=c++17",
                        "-O3",
                        "-march=armv8.2-a+dotprod+fp16",
                        "-ffast-math",
                        "-fno-finite-math-only",
                        "-fexceptions",
                        "-frtti"
                    )
                    arguments += listOf(
                        "-DANDROID_STL=c++_shared",
                        "-DANDROID_PLATFORM=android-31",
                        "-DANDROID_ABI=arm64-v8a",
                        "-DANDROID_ARM_NEON=TRUE",
                        "-DMI_OVERRIDE=ON",
                        "-DGGML_VULKAN=ON",
                        "-DGGML_NATIVE=OFF"
                    )
                }
            }
        }
    }

    if (enableNativeBuild) {
        externalNativeBuild {
            cmake {
                path = file("src/main/cpp/CMakeLists.txt")
                version = "3.22.1+"
            }
        }
    }

    // Do not remove or modify these signingConfigs. They are necessary for building, installing,
    // and updating Android apps in AI Studio.
    signingConfigs {
        create("release") {
            val keystorePath = System.getenv("KEYSTORE_PATH") ?: "${rootDir}/my-upload-key.jks"
            storeFile = file(keystorePath)
            storePassword = System.getenv("STORE_PASSWORD")
            keyAlias = "upload"
            keyPassword = System.getenv("KEY_PASSWORD")
        }
        create("debugConfig") {
            storeFile = file("${rootDir}/debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    buildTypes {
        release {
            isCrunchPngs = false
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // Do not remove or modify this signingConfig assignment. It is necessary for Android apps in
            // AI Studio.
            signingConfig = signingConfigs.getByName("release")
        }
        debug {
            // Do not remove or modify this signingConfig assignment. It is necessary for Android apps in
            // AI Studio.
            signingConfig = signingConfigs.getByName("debugConfig")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        jniLibs {
            // Legacy packaging extracts libproot.so and bundled libkizuna_ext_*.so
            // into applicationInfo.nativeLibraryDir with +x executable permissions (Android 14+ SELinux safe).
            useLegacyPackaging = true
            pickFirsts += listOf(
                "lib/arm64-v8a/libc++_shared.so"
            )
        }
        resources {
            excludes += listOf(
                "/META-INF/{AL2.0,LGPL2.1}",
                "/META-INF/DEPENDENCIES",
                "/META-INF/LICENSE*",
                "/META-INF/NOTICE*"
            )
        }
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
        }
    }

    dependenciesInfo {
        includeInApk = false
        includeInBundle = true
    }
}

// Rust cargo-ndk static library build hook (produces librog_rust_core.a for arm64-v8a).
val buildRustCore = tasks.register<Exec>("buildRustCore") {
    group = "build"
    description = "Compiles src/main/rust_core via cargo-ndk into librog_rust_core.a (aarch64-linux-android)"
    workingDir = file("src/main/rust_core")
    onlyIf {
        enableNativeBuild && hasRustCargo &&
            providers.exec {
                commandLine("sh", "-c", "command -v cargo-ndk >/dev/null 2>&1")
                isIgnoreExitValue = true
            }.result.get().exitValue == 0
    }
    commandLine(
        "cargo", "ndk",
        "--target", "aarch64-linux-android",
        "--platform", "31",
        "--output-dir", "../jniLibs",
        "build", "--release", "--lib"
    )
    doLast {
        val rustStaticLib = file("src/main/rust_core/target/aarch64-linux-android/release/librog_rust_core.a")
        val destDir = file("src/main/cpp/prebuilt/arm64-v8a")
        if (rustStaticLib.exists()) {
            destDir.mkdirs()
            rustStaticLib.copyTo(file("$destDir/librog_rust_core.a"), overwrite = true)
        }
    }
}

if (enableNativeBuild) {
    tasks.matching { it.name.startsWith("configureCMake") }.configureEach {
        dependsOn(buildRustCore)
    }
}

// Configure the Secrets Gradle Plugin to use .env and .env.example files
// to match the convention used in Web projects.
secrets {
    propertiesFileName = ".env"
    defaultPropertiesFileName = ".env.example"
    ignoreList.add("FIREBASE_APPCHECK_DEBUG_TOKEN")
}

googleServices {
    missingGoogleServicesStrategy = MissingGoogleServicesStrategy.WARN
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(platform(libs.firebase.bom))

    // Permissions & Core AndroidX
    implementation(libs.accompanist.permissions)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.security.crypto)

    // CameraX (EyesPlugin zero-copy vision frames)
    implementation(libs.androidx.camera.core)
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.camera.view)

    // Jetpack Compose Material 3 & Icons
    implementation(libs.androidx.compose.material.icons.core)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)

    // 3D Avatar Rendering (Google Filament for .vrm / .glb / .gltf at 144Hz)
    implementation(libs.filament.android)
    implementation(libs.gltfio.android)
    implementation(libs.filament.utils.android)

    // Encrypted Local Persistence (SQLCipher + AndroidX SQLite + Room)
    implementation(libs.sqlcipher.android)
    implementation(libs.androidx.sqlite)
    implementation(libs.androidx.room.ktx)
    implementation(libs.androidx.room.runtime)

    // Media & Networking
    implementation(libs.coil.compose)
    implementation(libs.converter.moshi)
    implementation(libs.logging.interceptor)
    implementation(libs.moshi.kotlin)
    implementation(libs.okhttp)
    implementation(libs.retrofit)

    // Coroutines
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.coroutines.core)

    // Firebase template bindings (retained for AI Studio container compatibility)
    implementation(libs.firebase.ai)
    // implementation(libs.firebase.firestore)
    // implementation(libs.firebase.auth)
    // implementation(libs.androidx.credentials)
    // implementation(libs.androidx.credentials.play.services)
    // implementation(libs.googleid)
    implementation(libs.firebase.appcheck.recaptcha)
    implementation(libs.firebase.appcheck.debug)

    // Testing
    testImplementation(libs.androidx.compose.ui.test.junit4)
    testImplementation(libs.androidx.core)
    testImplementation(libs.androidx.junit)
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.robolectric)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.runner)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)

    "ksp"(libs.androidx.room.compiler)
    "ksp"(libs.moshi.kotlin.codegen)
}
