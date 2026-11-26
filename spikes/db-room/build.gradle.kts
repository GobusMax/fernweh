// Step-0 spike: Room 3 on bundled SQLite with FTS5, R*Tree and a migration (docs/adr/0005-database.md).

plugins {
    id("fernweh.kmp-library")
    id("fernweh.room")
}

kotlin {
    android {
        withDeviceTest { instrumentationRunner = "androidx.test.runner.AndroidJUnitRunner" }
    }
    sourceSets {
        commonMain.dependencies {
            implementation(libs.room3.runtime)
            implementation(libs.androidx.sqlite.bundled)
            implementation(libs.coroutines.core)
        }
        jvmTest.dependencies {
            implementation(libs.coroutines.test)
            implementation(libs.room3.testing)
        }
        getByName("androidDeviceTest").dependencies {
            implementation(kotlin("test"))
            implementation(libs.coroutines.test)
            implementation(libs.room3.testing)
            implementation(libs.androidx.test.runner)
            implementation(libs.androidx.test.junit)
        }
    }
}

room3 {
    schemaDirectory("$projectDir/schemas")
}

dependencies {
    add("kspJvm", libs.room3.compiler)
    add("kspAndroid", libs.room3.compiler)
}
