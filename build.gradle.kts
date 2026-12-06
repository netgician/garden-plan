// Versions are pinned here and in app/build.gradle.kts.
plugins {
    id("com.android.application") version "9.5.3" apply false
    // AGP 9 compiles Kotlin itself; declaring KGP here only pins its version.
    id("org.jetbrains.kotlin.android") version "2.4.21" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.4.21" apply false
    id("io.github.takahirom.roborazzi") version "1.81.0" apply false
}
