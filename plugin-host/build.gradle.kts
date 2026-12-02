// The plugin host (docs/adr/0002-plugin-api.md, 0010-plugin-host.md): registry, fault containment,
// connectors on top of the gateway, consent, terrain and storage. Plugins never see this module.

plugins {
    id("fernweh.kmp-library")
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            api(project(":plugin-api"))
            api(project(":net"))
            implementation(project(":core"))
        }
        jvmTest.dependencies {
            implementation(libs.coroutines.test)
            implementation(libs.ktor.client.mock)
            // WebP for ImageIO, to decode real Mapterhorn tiles in tests (Android has its own decoder).
            implementation(libs.twelvemonkeys.webp)
            // The engine's own tile planner, to check that the host plans the same tiles.
            implementation(libs.ridgelight.core)
        }
    }
}
