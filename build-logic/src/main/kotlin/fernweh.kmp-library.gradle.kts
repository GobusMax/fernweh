// A Kotlin Multiplatform library: Android (AGP 9's KMP library plugin) plus JVM, which runs the
// common tests quickly on the build machine and keeps a desktop target possible.

plugins {
    id("org.jetbrains.kotlin.multiplatform")
    id("com.android.kotlin.multiplatform.library")
    id("fernweh.quality")
}

kotlin {
    jvmToolchain(21)
    jvm()
    android {
        namespace = "net.fernweh." + path.removePrefix(":").replace(':', '.').replace('-', '.')
        compileSdk = 37
        minSdk = 26
    }
    sourceSets {
        commonTest.dependencies {
            implementation(kotlin("test"))
        }
    }
}
