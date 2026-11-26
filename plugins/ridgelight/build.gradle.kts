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
    }
}
