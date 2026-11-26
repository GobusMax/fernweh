// A Fernweh plugin. It may depend only on :plugin-api, :designsystem and its own engines, and must
// not open network connections itself: all requests go through the host's gateway. In-process
// Kotlin cannot be sandboxed, so the boundary is enforced here, at build time
// (docs/adr/0002-plugin-api.md).

plugins {
    id("fernweh.compose-library")
}

val declared = objects.listProperty(String::class.java)
configurations.configureEach {
    dependencies.configureEach {
        when (this) {
            is ProjectDependency -> declared.add("project ${this.path}")
            is ExternalModuleDependency -> declared.add("module ${this.group}:${this.name}")
        }
    }
}

val checkPluginBoundary = tasks.register<PluginBoundaryCheck>("checkPluginBoundary") {
    declaredDependencies.set(declared)
    allowedProjects.set(setOf(":plugin-api", ":designsystem"))
    forbiddenGroups.set(PluginBoundaryCheck.NETWORK_GROUPS)
    forbiddenImports.set(PluginBoundaryCheck.NETWORK_IMPORTS)
    sources.from(fileTree("src") { include("**/*.kt") })
}

tasks.named("check") { dependsOn(checkPluginBoundary) }
