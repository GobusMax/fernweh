plugins {
    id("fernweh.plugin-module")
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation(project(":plugin-api"))
            implementation(project(":designsystem"))
            implementation(libs.ridgelight.core)
        }
        // Dates, times and the worker pool through java.time and java.util.concurrent.
        androidMain { kotlin.srcDir("src/jvmShared/kotlin") }
        // The full-screen pages' system bar icons (WindowCompat).
        androidMain.dependencies { implementation(libs.androidx.core) }
        jvmMain { kotlin.srcDir("src/jvmShared/kotlin") }
        jvmTest.dependencies {
            implementation(libs.coroutines.test)
            implementation(libs.compose.ui.test)
            // The skiko (Skia) runtime for the machine running the tests.
            implementation(compose.desktop.currentOs)
        }
    }
}

compose.resources {
    packageOfResClass = "net.fernweh.plugins.ridgelight.resources"
}
