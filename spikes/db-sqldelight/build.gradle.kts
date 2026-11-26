// Step-0 spike: SQLDelight on bundled SQLite with FTS5, R*Tree and a migration (docs/adr/0005-database.md).

plugins {
    id("fernweh.kmp-library")
    id("fernweh.sqldelight")
}

kotlin {
    android {
        withDeviceTest { instrumentationRunner = "androidx.test.runner.AndroidJUnitRunner" }
    }
    sourceSets {
        commonMain.dependencies {
            implementation(libs.sqldelight.androidx.driver)
            implementation(libs.sqldelight.async)
            implementation(libs.androidx.sqlite.bundled)
            implementation(libs.coroutines.core)
        }
        jvmTest.dependencies {
            implementation(libs.coroutines.test)
        }
        getByName("androidDeviceTest").dependencies {
            implementation(kotlin("test"))
            implementation(libs.coroutines.test)
            implementation(libs.androidx.test.runner)
            implementation(libs.androidx.test.junit)
        }
    }
}

sqldelight {
    databases {
        register("SpikeDatabase") {
            packageName.set("net.fernweh.spikes.sqldelight")
            dialect("app.cash.sqldelight:sqlite-3-38-dialect:${libs.versions.sqldelight.asProvider().get()}")
            module("app.cash.sqldelight:sqlite-json-module:${libs.versions.sqldelight.asProvider().get()}")
            generateAsync.set(true)
        }
    }
}
