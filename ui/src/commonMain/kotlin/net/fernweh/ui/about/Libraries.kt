package net.fernweh.ui.about

import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/** A library in the app, with its licences, as the build listed it (docs/adr/0011-settings-and-about.md). */
data class OpenSourceLibrary(val name: String, val version: String?, val licences: List<Licence>, val website: String?)

data class Licence(val name: String, val url: String?)

@Serializable
private class LibraryFile(val libraries: List<LibraryEntry> = emptyList(), val licenses: Map<String, LicenceEntry> = emptyMap())

@Serializable
private class LibraryEntry(
    val uniqueId: String,
    val artifactVersion: String? = null,
    val name: String? = null,
    val website: String? = null,
    val licenses: List<String> = emptyList(),
)

@Serializable
private class LicenceEntry(val name: String, val url: String? = null)

/**
 * The libraries in the list the AboutLibraries Gradle plugin writes at build time, sorted by name
 * (a library without one shows its id); empty if there is no readable list.
 */
fun readLibraries(json: String): List<OpenSourceLibrary> {
    val file = try {
        lenient.decodeFromString<LibraryFile>(json)
    } catch (_: SerializationException) {
        return emptyList()
    } catch (_: IllegalArgumentException) {
        return emptyList()
    }
    return file.libraries.map { lib ->
        OpenSourceLibrary(
            name = lib.name?.takeIf { it.isNotBlank() } ?: lib.uniqueId,
            version = lib.artifactVersion,
            licences = lib.licenses.mapNotNull { id -> file.licenses[id]?.let { Licence(it.name, it.url) } },
            website = lib.website,
        )
    }.sortedBy { it.name.lowercase() }
}

private val lenient = Json { ignoreUnknownKeys = true }
