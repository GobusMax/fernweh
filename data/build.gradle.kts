plugins {
    id("fernweh.kmp-library")
    id("fernweh.room")
    id("fernweh.serialization")
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            api(project(":core"))
            api(libs.room3.runtime)
            implementation(libs.androidx.sqlite.bundled)
            implementation(libs.serialization.json)
            implementation(libs.coroutines.core)
        }
        // File access, hashing and ZIP on the JVM-based targets (Android and desktop); iOS gets its own.
        androidMain { kotlin.srcDir("src/jvmShared/kotlin") }
        jvmMain { kotlin.srcDir("src/jvmShared/kotlin") }
        jvmTest.dependencies {
            implementation(libs.coroutines.test)
            implementation(libs.turbine)
            implementation(libs.room3.testing)
        }
        // The GPX corpus lives with :core's tests.
        jvmTest { resources.srcDir("../core/src/jvmTest/resources") }
    }
}
