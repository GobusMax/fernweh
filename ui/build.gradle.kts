plugins {
    id("fernweh.compose-library")
    id("fernweh.serialization")
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation(project(":designsystem"))
            implementation(project(":maps"))
            implementation(project(":plugin-host"))
            // The plugins the app ships, and Ridge Light's own panel (first-party, @InternalPluginApi).
            implementation(project(":plugins:ridgelight"))
            api(project(":data"))
            // AppGraph takes a platform NetworkMonitor.
            api(project(":net"))
            implementation(libs.jb.navigation3.ui)
            implementation(libs.jb.navigationevent.compose)
            implementation(libs.jb.lifecycle.viewmodel.compose)
            implementation(libs.jb.lifecycle.runtime.compose)
            implementation(libs.jb.lifecycle.viewmodel.navigation3)
            implementation(libs.serialization.json)
        }
        // Number and date formatting through java.text / java.time on Android and desktop.
        androidMain { kotlin.srcDir("src/jvmShared/kotlin") }
        jvmMain { kotlin.srcDir("src/jvmShared/kotlin") }
        jvmTest.dependencies {
            implementation(libs.coroutines.test)
            implementation(libs.ktor.client.mock)
        }
    }
}

compose.resources {
    packageOfResClass = "net.fernweh.ui.resources"
}
