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

// Code compiles for Java 21 (Android-friendly bytecode); JVM tests run on a newer JDK because
// maplibre-compose's desktop artifact is built for Java 25+ (class file 69). 27 is the JDK
// installed here (docs/adr/0001-stack.md).
val testJdk = providers.gradleProperty("fernweh.testJdk").getOrElse("27").toInt()
tasks.withType<Test>().configureEach {
    javaLauncher = javaToolchains.launcherFor { languageVersion = JavaLanguageVersion.of(testJdk) }
}
