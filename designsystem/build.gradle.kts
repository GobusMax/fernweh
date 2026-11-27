plugins {
    id("fernweh.compose-library")
}

kotlin {
    sourceSets {
        jvmTest.dependencies {
            implementation(libs.compose.ui.test)
            // The skiko (Skia) runtime for the machine running the tests.
            implementation(compose.desktop.currentOs)
        }
    }
}
