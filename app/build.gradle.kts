plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("com.google.devtools.ksp")
}

android {
    namespace = "com.strata.remote"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.strata.remote"
        minSdk = 26
        targetSdk = 36
        versionCode = 3
        versionName = "0.2.1"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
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
    // Compose BOM 2025.09 (Compose 1.9.x): the last line that works with AGP 8.x
    // and compileSdk 36; newer BOMs need AGP 9.1+ / SDK 37.
    val composeBom = platform("androidx.compose:compose-bom:2025.09.00")
    implementation(composeBom)
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.4")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.4")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    // FragmentActivity: MainActivity's base class, and what BiometricPrompt needs.
    // Pinned high enough for the Activity Result APIs (lint: InvalidFragmentVersion...).
    implementation("androidx.fragment:fragment-ktx:1.8.5")
    implementation("androidx.core:core-ktx:1.13.1")

    // Networking + JSON (the OpenAI-compatible API of the Strata server)
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.9.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")

    // Biometric gate in front of sessions that use an API key.
    implementation("androidx.biometric:biometric:1.2.0-alpha05")

    // Markdown rendering for assistant answers (bold, italic, lists, code, emoji...).
    // 0.38.0 is the newest release built against Kotlin 2.2.x / Compose 1.9
    // (newer releases need AGP 9.1+ and compileSdk 37).
    implementation("com.mikepenz:multiplatform-markdown-renderer-m3:0.38.0")

    // Conversations in Room: queryable history instead of loose JSON files.
    implementation("androidx.room:room-runtime:2.8.5")
    implementation("androidx.room:room-ktx:2.8.5")
    ksp("androidx.room:room-compiler:2.8.5")
}