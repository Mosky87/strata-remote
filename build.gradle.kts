// Root build file. Plugin versions are pinned here and applied in :app.
plugins {
    // AGP 9.x: built-in Kotlin support (no org.jetbrains.kotlin.android plugin).
    id("com.android.application") version "9.5.3" apply false
    // Declaring these aligns the built-in Kotlin Gradle plugin to 2.5.0.
    id("org.jetbrains.kotlin.plugin.compose") version "2.5.0" apply false
    id("org.jetbrains.kotlin.plugin.serialization") version "2.5.0" apply false
    // Since KSP 2.3.0 the version is no longer tied to a Kotlin release.
    id("com.google.devtools.ksp") version "2.3.16" apply false
}