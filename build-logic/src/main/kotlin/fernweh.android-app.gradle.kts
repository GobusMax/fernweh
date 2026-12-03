// The Android application module.

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("fernweh.quality")
    // The open-source libraries in About: listed from the release build's dependencies, as a raw resource.
    id("com.mikepenz.aboutlibraries.plugin.android")
}

aboutLibraries {
    // Built from the dependencies' own metadata only: no network at build time (F-Droid, reproducible).
    offlineMode = true
    collect {
        fetchRemoteLicense = false
        fetchRemoteFunding = false
    }
    export {
        excludeFields.addAll("developers", "funding", "organization", "scm")
    }
}

kotlin {
    jvmToolchain(21)
}
