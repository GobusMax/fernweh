plugins {
    id("fernweh.compose-library")
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation(project(":designsystem"))
            implementation(project(":maps"))
        }
    }
}

compose.resources {
    packageOfResClass = "net.fernweh.ui.resources"
}
