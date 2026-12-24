// Root build file. Plugin versions are pinned here and applied in :app.
plugins {
    // 8.7.x is the first AGP line tested with compileSdk 35.
    id("com.android.application") version "8.7.3" apply false
    id("org.jetbrains.kotlin.android") version "2.0.20" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.0.20" apply false
    id("org.jetbrains.kotlin.plugin.serialization") version "2.0.20" apply false
    // KSP version must match the Kotlin version exactly.
    id("com.google.devtools.ksp") version "2.0.20-1.0.25" apply false
}