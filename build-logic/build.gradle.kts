plugins {
    `kotlin-dsl`
}

kotlin {
    jvmToolchain(21)
}

// Every Gradle plugin the project applies is on this classpath, so they share one class loader
// (KSP, Room and SQLDelight need to see the same Kotlin Gradle plugin as the modules).
dependencies {
    implementation(libs.gradle.kotlin)
    implementation(libs.gradle.compose.compiler)
    implementation(libs.gradle.compose)
    implementation(libs.gradle.android)
    implementation(libs.gradle.detekt)
    implementation(libs.gradle.kotlin.serialization)
    implementation(libs.gradle.ksp)
    implementation(libs.gradle.room3)
    implementation(libs.gradle.sqldelight)
}
