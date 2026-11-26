// The Android application module.

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("fernweh.quality")
}

kotlin {
    jvmToolchain(21)
}
