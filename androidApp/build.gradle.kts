// The Android entry point: activity, (later) the recording service, file intents and signing.
// All shared code lives in the multiplatform modules (AGP 9 keeps the application separate).

plugins {
    id("fernweh.android-app")
}

android {
    namespace = "net.fernweh.app"
    compileSdk = 37

    defaultConfig {
        applicationId = "net.fernweh.app"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0-dev"
    }

    buildTypes {
        release {
            // Signing and shrinking come with release preparation (M1 step 8).
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    // One APK per CPU type: MapLibre's native libraries make a universal APK about 56 MB.
    // (Per-ABI version codes come with release preparation, M1 step 8.)
    splits {
        abi {
            isEnable = true
            reset()
            include("arm64-v8a", "armeabi-v7a", "x86_64")
            isUniversalApk = false
        }
    }

    // F-Droid asks for this: no dependency metadata blob in the APK.
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }
}

dependencies {
    implementation(project(":ui"))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.core)
    runtimeOnly(libs.maplibre.runtime.opengl)
}
