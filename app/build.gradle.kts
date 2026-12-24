plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("com.google.devtools.ksp")
}

android {
    namespace = "com.strata.remote"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.strata.remote"
        minSdk = 26
        targetSdk = 35
        versionCode = 2
        versionName = "0.2.0"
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
        // Versions are pinned deliberately to the AGP 8.7.3 / compileSdk 35 line;
        // newer androidx releases chase compileSdk 36. Revisit when AGP is bumped.
        disable += "GradleDependency"
        disable += "OldTargetApi"
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.09.03")
    implementation(composeBom)
    implementation("androidx.activity:activity-compose:1.9.2")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.6")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.6")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    // FragmentActivity: MainActivity's base class, and what BiometricPrompt needs.
    // Pinned high enough for the Activity Result APIs (lint: InvalidFragmentVersion...).
    implementation("androidx.fragment:fragment-ktx:1.8.5")
    implementation("androidx.core:core-ktx:1.13.1")

    // Networking + JSON (the OpenAI-compatible API of the Strata server)
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")

    // Biometric gate in front of sessions that use an API key.
    implementation("androidx.biometric:biometric:1.2.0-alpha05")

    // Markdown rendering for assistant answers (bold, italic, lists, code, emoji...).
    // Pinned to 0.27.0: the last line built against the Kotlin 2.0.x / Compose 1.7
    // stack this app uses; newer releases need Kotlin 2.1+.
    implementation("com.mikepenz:multiplatform-markdown-renderer-m3:0.27.0")

    // Conversations in Room: queryable history instead of loose JSON files.
    implementation("androidx.room:room-runtime:2.6.1")
    implementation("androidx.room:room-ktx:2.6.1")
    ksp("androidx.room:room-compiler:2.6.1")
}