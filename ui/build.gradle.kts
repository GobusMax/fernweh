plugins {
    id("fernweh.compose-library")
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation(project(":designsystem"))
        }
    }
}

compose.resources {
    packageOfResClass = "net.fernweh.ui.resources"
}
