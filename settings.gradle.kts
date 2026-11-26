pluginManagement {
    includeBuild("build-logic")
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode = RepositoriesMode.FAIL_ON_PROJECT_REPOS
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "fernweh"

// Ridge Light's engine comes from a checkout of the ridge_light repository next to this one (or the
// path in the Gradle property "ridgelight.dir"); "net.ridgelight:core" resolves to its :core project.
// Becomes a git submodule once ridge_light has a public remote (F-Droid builds need one repo).
includeBuild(providers.gradleProperty("ridgelight.dir").getOrElse("../ridge_light")) {
    dependencySubstitution {
        substitute(module("net.ridgelight:core")).using(project(":core"))
    }
}

include(
    ":androidApp",
    ":core",
    ":data",
    ":maps",
    ":plugin-api",
    ":plugin-host",
    ":designsystem",
    ":ui",
    ":plugins:ridgelight",
)

// Step-0 database spike (docs/adr/0005-database.md); removed once decided.
include(":spikes:db-room", ":spikes:db-sqldelight")
