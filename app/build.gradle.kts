import java.io.FileInputStream
import java.util.Properties

plugins {
    id("com.android.application")
    // No kotlin-android plugin: AGP 9 compiles Kotlin itself (built-in Kotlin).
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("com.google.devtools.ksp")
}

// Release signing (Play Store upload key). Credentials live in keystore.properties
// at the repo root, which is gitignored; keystore.properties.example shows the shape.
// Without that file the release build stays unsigned, so CI and fresh checkouts
// keep working exactly as before.
val keystoreProperties = Properties().apply {
    val f = rootProject.file("keystore.properties")
    if (f.exists()) FileInputStream(f).use { load(it) }
}
val hasKeystore = keystoreProperties.isNotEmpty()

android {
    namespace = "com.strata.remote"
    compileSdk = 37
    // Compose 1.13 needs the Android 17 QPR platform (API 37.1).
    compileSdkMinor = 1

    defaultConfig {
        applicationId = "com.strata.remote"
        minSdk = 26
        targetSdk = 37
        versionCode = 4
        versionName = "0.3.0"
    }

    signingConfigs {
        if (hasKeystore) {
            create("release") {
                storeFile = rootProject.file(keystoreProperties.getProperty("storeFile"))
                storePassword = keystoreProperties.getProperty("storePassword")
                keyAlias = keystoreProperties.getProperty("keyAlias")
                keyPassword = keystoreProperties.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            if (hasKeystore) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    // No kotlinOptions block: with built-in Kotlin the jvmTarget defaults to
    // compileOptions.targetCompatibility above.
    buildFeatures {
        compose = true
    }

    lint {
        // Newer library versions keep appearing; the pins below are the deliberate
        // baseline, so don't warn about merely-newer releases.
        disable += "GradleDependency"
        // False positive on local.properties (machine-local SDK path, already escaped).
        disable += "PropertyEscape"
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2026.12.00")
    implementation(composeBom)
    implementation("androidx.activity:activity-compose:1.13.1")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.11.1")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.11.1")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    // FragmentActivity: MainActivity's base class, and what BiometricPrompt needs.
    implementation("androidx.fragment:fragment-ktx:1.9.2")
    implementation("androidx.core:core-ktx:1.20.0")

    // Networking + JSON (the OpenAI-compatible API of the Strata server).
    // OkHttp stays on 4.x on purpose: 5.x is a major with behavior changes.
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.13.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.11.0")

    // Biometric gate in front of sessions that use an API key.
    implementation("androidx.biometric:biometric:1.4.0")

    // Markdown rendering for assistant answers (bold, italic, lists, code, emoji...).
    implementation("com.mikepenz:multiplatform-markdown-renderer-m3:0.46.0")

    // QR scan for fast connects: CameraX preview + ML Kit on-device decoder
    // (the bundled artifact, no Google Play services required).
    implementation("androidx.camera:camera-core:1.4.2")
    implementation("androidx.camera:camera-camera2:1.4.2")
    implementation("androidx.camera:camera-lifecycle:1.4.2")
    implementation("androidx.camera:camera-view:1.4.0")
    implementation("com.google.mlkit:barcode-scanning:17.3.0")

    // Conversations in Room: queryable history instead of loose JSON files.
    implementation("androidx.room:room-runtime:2.8.5")
    implementation("androidx.room:room-ktx:2.8.5")
    ksp("androidx.room:room-compiler:2.8.5")
}