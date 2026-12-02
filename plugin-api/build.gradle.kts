import org.jetbrains.kotlin.gradle.dsl.abi.ExperimentalAbiValidation

// The contract between Fernweh and its plugins. Plain data, suspend functions and flows only, so
// the same contract can later be served by add-on apps or sandboxed plugins
// (docs/adr/0002-plugin-api.md). Its public ABI is recorded in api/ and checked on every build.

plugins {
    id("fernweh.kmp-library")
}

kotlin {
    explicitApi()
    sourceSets {
        // Flow is part of the contract (analysis progress and results).
        commonMain.dependencies { api(libs.coroutines.core) }
    }
    @OptIn(ExperimentalAbiValidation::class)
    abiValidation()
}

tasks.named("check") { dependsOn("checkKotlinAbi") }
