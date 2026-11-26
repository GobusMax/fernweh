package net.fernweh.core

import net.fernweh.core.gpx.GpxDocument
import net.fernweh.core.gpx.GpxException
import net.fernweh.core.gpx.GpxReader
import net.fernweh.core.gpx.GpxWriter
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

fun fixture(name: String): ByteArray = requireNotNull(GpxTest::class.java.getResource("/gpx/$name")) { name }.readBytes()

class GpxTest {
    private val corpus = listOf("lauterbrunnen-synthetic.gpx", "rigi.gpx", "garmin.gpx", "osmand.gpx", "gpx10.gpx")

    @Test
    fun everyFileSurvivesARoundTripUnchangedInContent() {
        for (name in corpus) {
            val read = GpxReader.read(fixture(name))
            val written = GpxWriter.write(read)
            val again = GpxReader.read(written)
            assertEquals(read, again, "round trip of $name")
            assertEquals(written, GpxWriter.write(again), "writing $name twice gives the same text")
        }
    }

    @Test
    fun readsWhatTheAppShows() {
        val osmand = GpxReader.read(fixture("osmand.gpx"))
        assertEquals("Two-day tour", osmand.title)
        assertEquals(listOf("Hut", "Start"), osmand.waypoints.map { it.name })
        assertEquals("Overnight <booked>", osmand.waypoints[0].desc)
        assertEquals("Accommodation", osmand.waypoints[0].type)
        assertEquals("Flag, Blue", osmand.waypoints[1].sym)
        assertEquals(listOf(2, 1), osmand.tracks.map { it.segments.size })
        assertEquals(2, osmand.routes.single().points.size)

        val garmin = GpxReader.read(fixture("garmin.gpx"))
        assertEquals("Morning hike & coffee", garmin.title)
        val points = garmin.tracks.single().segments.single().points
        assertEquals(812.4, points[0].ele)
        // 08:02:21.250+02:00 is 06:02:21.250 UTC.
        assertEquals(points[0].time!! + 10_250, points[1].time)
    }

    @Test
    fun keepsExtensionsAndUnknownElementsVerbatim() {
        val written = GpxWriter.write(GpxReader.read(fixture("garmin.gpx")))
        assertTrue("<ns3:hr>92</ns3:hr>" in written && "<ns3:cad>48</ns3:cad>" in written, written)
        assertTrue("<hdop>2.1</hdop>" in written)
        assertTrue("xmlns:ns3=\"http://www.garmin.com/xmlschemas/TrackPointExtension/v1\"" in written)
        assertTrue("<link href=\"connect.garmin.com\">" in written)

        val osmand = GpxWriter.write(GpxReader.read(fixture("osmand.gpx")))
        assertTrue("<osmand:icon>tourism_alpine_hut</osmand:icon>" in osmand)
        assertTrue("<osmand:show_arrows>true</osmand:show_arrows>" in osmand)
        assertTrue("<rtept lat=\"46.61\" lon=\"7.93\"><name>Pass</name></rtept>" in osmand, osmand)
    }

    @Test
    fun convertsGpx10() {
        val doc = GpxReader.read(fixture("gpx10.gpx"))
        assertEquals("Old style", doc.title)
        assertEquals("GPX 1.0 file", doc.metadata?.desc)
        val written = GpxWriter.write(doc)
        assertTrue("version=\"1.1\"" in written && "GPX/1/1" in written)
        assertTrue("<speed>1.2</speed>" in written, "unknown 1.0 elements are kept")
    }

    @Test
    fun rejectsWhatIsNotGpx() {
        assertEquals(GpxException.Reason.NOT_GPX, assertFailsWith<GpxException> { GpxReader.read("hello") }.reason)
        assertEquals(GpxException.Reason.NOT_GPX, assertFailsWith<GpxException> { GpxReader.read("<kml><Document/></kml>") }.reason)
        val bad = """<gpx version="1.1"><wpt lat="91" lon="8"/></gpx>"""
        assertEquals(GpxException.Reason.BAD_COORDINATES, assertFailsWith<GpxException> { GpxReader.read(bad) }.reason)
    }

    @Test
    fun readsLatin1AndByteOrderMarks() {
        val latin1 = "<gpx version=\"1.1\"><metadata><name>Grünten</name></metadata></gpx>".map { it.code.toByte() }.toByteArray()
        assertEquals("Grünten", GpxReader.read(latin1).title)
        val bom = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + "<gpx version=\"1.1\"/>".encodeToByteArray()
        assertNotNull(GpxReader.read(bom))
    }

    @Test
    fun formatsNumbersWithoutNoise() {
        assertEquals("46.5985", GpxWriter.decimal(46.5985, 7))
        assertEquals("-0.0000001", GpxWriter.decimal(-0.0000001, 7))
        assertEquals("812.4", GpxWriter.decimal(812.4, 2))
        assertEquals("1640", GpxWriter.decimal(1640.0, 2))
        assertEquals("0", GpxWriter.decimal(-0.000000001, 7))
    }

    @Test
    fun writesAnEmptyDocument() {
        val doc = GpxReader.read(GpxWriter.write(GpxDocument()))
        assertEquals(GpxDocument(creator = "Fernweh"), doc)
    }
}
