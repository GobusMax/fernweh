package net.fernweh.ui

import net.fernweh.ui.about.Licence
import net.fernweh.ui.about.OpenSourceLibrary
import net.fernweh.ui.about.readLibraries
import kotlin.test.Test
import kotlin.test.assertEquals

class LibrariesTest {
    // The format the AboutLibraries Gradle plugin writes (15.x), trimmed.
    private val generated = """
        {"libraries":[
          {"uniqueId":"org.maplibre.compose:maplibre-compose","artifactVersion":"0.20.0","name":"maplibre-compose",
           "website":"https://github.com/maplibre/maplibre-compose","licenses":["BSD-3-Clause"]},
          {"uniqueId":"androidx.activity:activity","artifactVersion":"1.13.0","name":"Activity","description":"…",
           "website":"https://developer.android.com/jetpack/androidx/releases/activity#1.13.0","licenses":["Apache-2.0"]},
          {"uniqueId":"org.bytedeco:javacpp","artifactVersion":"1.5.12","name":"JavaCPP",
           "licenses":["db19","Apache-2.0"]},
          {"uniqueId":"x:no-name","licenses":[]}
        ],
        "licenses":{
          "Apache-2.0":{"name":"Apache-2.0","url":"https://opensource.org/licenses/Apache-2.0","hash":"Apache-2.0"},
          "BSD-3-Clause":{"name":"BSD-3-Clause","url":"https://opensource.org/license/bsd-3-clause","hash":"BSD-3-Clause"},
          "db19":{"name":"GNU General Public License (GPL) version 2, or any later version","url":"http://www.gnu.org/licenses/","hash":"db19"}
        }}
    """.trimIndent()

    private val gpl2 = "GNU General Public License (GPL) version 2, or any later version"

    @Test
    fun librariesAreReadFromTheBuildList() {
        val apache = Licence("Apache-2.0", "https://opensource.org/licenses/Apache-2.0")
        assertEquals(
            listOf(
                OpenSourceLibrary(
                    "Activity", "1.13.0", listOf(apache), "https://developer.android.com/jetpack/androidx/releases/activity#1.13.0",
                ),
                OpenSourceLibrary(
                    "JavaCPP", "1.5.12",
                    listOf(Licence(gpl2, "http://www.gnu.org/licenses/"), apache),
                    null,
                ),
                OpenSourceLibrary(
                    "maplibre-compose", "0.20.0", listOf(Licence("BSD-3-Clause", "https://opensource.org/license/bsd-3-clause")),
                    "https://github.com/maplibre/maplibre-compose",
                ),
                OpenSourceLibrary("x:no-name", null, emptyList(), null),
            ),
            readLibraries(generated),
            "sorted by name; a library without a name shows its id",
        )
    }

    @Test
    fun noListNoLibraries() = assertEquals(emptyList(), readLibraries("not json"))
}
