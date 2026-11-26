plugins {
    id("fernweh.kmp-library")
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation(libs.xmlutil.core)
            implementation(libs.coroutines.core)
        }
        jvmTest.dependencies {
            implementation(libs.coroutines.test)
        }
    }
}
