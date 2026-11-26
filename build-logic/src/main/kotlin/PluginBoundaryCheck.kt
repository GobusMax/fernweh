import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.provider.ListProperty
import org.gradle.api.provider.SetProperty
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction

/**
 * Fails when a plugin module depends on another project than the allowed ones, on a network
 * client library, or imports networking APIs. Plugins reach the network only through the host.
 */
abstract class PluginBoundaryCheck : DefaultTask() {
    @get:Input abstract val declaredDependencies: ListProperty<String>
    @get:Input abstract val allowedProjects: SetProperty<String>
    @get:Input abstract val forbiddenGroups: SetProperty<String>
    @get:Input abstract val forbiddenImports: ListProperty<String>

    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val sources: ConfigurableFileCollection

    @TaskAction
    fun check() {
        val problems = mutableListOf<String>()
        for (dependency in declaredDependencies.get().distinct()) {
            val (kind, id) = dependency.split(' ', limit = 2)
            when (kind) {
                "project" -> if (id !in allowedProjects.get()) problems += "depends on project $id"
                "module" -> if (id.substringBefore(':') in forbiddenGroups.get()) problems += "depends on network library $id"
            }
        }
        val imports = forbiddenImports.get()
        for (file in sources.files) {
            file.useLines { lines ->
                lines.forEachIndexed { i, line ->
                    val trimmed = line.trim()
                    if (trimmed.startsWith("import ") && imports.any { trimmed.removePrefix("import ").startsWith(it) }) {
                        problems += "${file.name}:${i + 1} imports ${trimmed.removePrefix("import ")}"
                    }
                }
            }
        }
        if (problems.isNotEmpty()) {
            throw GradleException(
                "Plugin boundary violated (plugins may use only :plugin-api, :designsystem and their engines, " +
                    "and reach the network only through the host):\n" + problems.joinToString("\n") { "  - $it" },
            )
        }
    }

    companion object {
        val NETWORK_GROUPS = setOf(
            "io.ktor", "com.squareup.okhttp3", "com.squareup.retrofit2", "org.apache.httpcomponents",
            "com.android.volley", "io.netty",
        )
        val NETWORK_IMPORTS = listOf(
            "java.net.", "javax.net.", "io.ktor.", "okhttp3.", "retrofit2.", "android.net.http.",
            "java.nio.channels.", "kotlinx.io.net.",
        )
    }
}
