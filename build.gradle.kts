// Root build file. Plugin versions are pinned here and applied in :app.
plugins {
    // 8.13.x is the last AGP line before the 9.x breaking changes; needs Gradle 8.13+.
    id("com.android.application") version "8.13.2" apply false
    id("org.jetbrains.kotlin.android") version "2.2.21" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.2.21" apply false
    id("org.jetbrains.kotlin.plugin.serialization") version "2.2.21" apply false
    // KSP version must match the Kotlin version exactly.
    id("com.google.devtools.ksp") version "2.2.21-2.0.5" apply false
}