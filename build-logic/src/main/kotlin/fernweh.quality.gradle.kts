// Static analysis shared by all modules. detekt 1.23 is built with Kotlin 2.0, so its own
// classpath is pinned to that compiler; it only parses sources and needs no type resolution here.

plugins {
    id("io.gitlab.arturbosch.detekt")
}

val libs = the<VersionCatalogsExtension>().named("libs")
val detektKotlin = libs.findVersion("detekt-kotlin").get().requiredVersion

detekt {
    buildUponDefaultConfig = true
    config.setFrom(isolated.rootProject.projectDirectory.file("config/detekt/detekt.yml"))
    source.setFrom(fileTree("src") { include("**/*.kt", "**/*.kts") })
    parallel = true
}

configurations.matching { it.name == "detekt" }.configureEach {
    resolutionStrategy.eachDependency {
        if (requested.group == "org.jetbrains.kotlin") useVersion(detektKotlin)
    }
}
