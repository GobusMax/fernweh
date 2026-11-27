plugins {
    id("fernweh.compose-library")
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            api(project(":net"))
            api(project(":core"))
            api(libs.maplibre.compose)
            implementation(libs.androidx.sqlite.bundled)
            implementation(libs.serialization.json)
        }
        jvmTest.dependencies {
            implementation(libs.coroutines.test)
            implementation(libs.ktor.client.mock)
        }
    }
}

compose.resources {
    packageOfResClass = "net.fernweh.maps.resources"
}
