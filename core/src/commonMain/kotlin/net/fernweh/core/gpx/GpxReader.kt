package net.fernweh.core.gpx

import nl.adaptivity.xmlutil.EventType
import nl.adaptivity.xmlutil.XmlReader
import nl.adaptivity.xmlutil.elementToFragment
import nl.adaptivity.xmlutil.xmlStreaming
import kotlin.time.Instant

/**
 * Reads GPX 1.0 and 1.1. Lenient where real files are sloppy (missing namespaces, odd time
 * formats, a byte-order mark, Latin-1), strict about coordinates.
 */
object GpxReader {

    fun read(bytes: ByteArray): GpxDocument = read(decode(bytes))

    fun read(text: String): GpxDocument = try {
        val reader = xmlStreaming.newGenericReader(text)
        if (!reader.toRoot()) throw GpxException(GpxException.Reason.NOT_GPX, "Not an XML document")
        if (reader.localName != "gpx") throw GpxException(GpxException.Reason.NOT_GPX, "Root element is <${reader.localName}>, not <gpx>")
        reader.readGpx()
    } catch (e: GpxException) {
        throw e
    } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
        // The parser reports broken XML as XmlException or IllegalStateException ("Unexpected EOF").
        throw GpxException(GpxException.Reason.NOT_GPX, "Not well-formed XML: ${e.message}", e)
    }

    /** UTF-8 (with or without byte-order mark); falls back to Latin-1 for bytes that are not UTF-8. */
    private fun decode(bytes: ByteArray): String {
        val start = if (bytes.startsWith(UTF8_BOM)) UTF8_BOM.size else 0
        return try {
            bytes.decodeToString(start, bytes.size, throwOnInvalidSequence = true)
        } catch (_: CharacterCodingException) {
            String(CharArray(bytes.size - start) { (bytes[start + it].toInt() and BYTE_MASK).toChar() })
        }
    }

    private fun ByteArray.startsWith(prefix: ByteArray) = size >= prefix.size && prefix.indices.all { this[it] == prefix[it] }

    private val UTF8_BOM = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte())
    private const val BYTE_MASK = 0xFF
    private const val MAX_LAT = 90.0
    private const val MAX_LON = 180.0

    private fun XmlReader.toRoot(): Boolean {
        while (hasNext()) if (next() == EventType.START_ELEMENT) return true
        return false
    }

    private fun XmlReader.readGpx(): GpxDocument {
        val creator = getAttributeValue(null, "creator")
        val schemaLocation = getAttributeValue(GpxNamespaces.XSI, "schemaLocation")
        val namespaces = namespaceDecls.filter { it.prefix.isNotEmpty() && it.prefix != "xsi" }.associate { it.prefix to it.namespaceURI }
        var metadata: GpxMetadata? = null
        val waypoints = mutableListOf<GpxWaypoint>()
        val routes = mutableListOf<GpxRoute>()
        val tracks = mutableListOf<GpxTrack>()
        var rest: RawXml? = null
        // GPX 1.0 has name and desc directly under <gpx>.
        var name: String? = null
        var desc: String? = null
        forEachChild {
            when (localName) {
                "metadata" -> metadata = readMetadata()
                "wpt" -> waypoints += readWaypoint()
                "rte" -> routes += readRoute()
                "trk" -> tracks += readTrack()
                "name" -> name = readText()
                "desc" -> desc = readText()
                else -> rest += raw()
            }
        }
        if (metadata == null && (name != null || desc != null)) metadata = GpxMetadata(name, desc)
        return GpxDocument(creator, metadata, waypoints, routes, tracks, namespaces, schemaLocation, rest)
    }

    private fun XmlReader.readMetadata(): GpxMetadata {
        var name: String? = null
        var desc: String? = null
        var rest: RawXml? = null
        forEachChild {
            when (localName) {
                "name" -> name = readText()
                "desc" -> desc = readText()
                else -> rest += raw()
            }
        }
        return GpxMetadata(name, desc, rest)
    }

    private fun XmlReader.readTrack(): GpxTrack {
        var track = GpxTrack()
        val segments = mutableListOf<GpxSegment>()
        var rest: RawXml? = null
        forEachChild {
            when (localName) {
                "name" -> track = track.copy(name = readText())
                "desc" -> track = track.copy(desc = readText())
                "type" -> track = track.copy(type = readText())
                "trkseg" -> segments += readSegment()
                else -> rest += raw()
            }
        }
        return track.copy(segments = segments, rest = rest)
    }

    private fun XmlReader.readSegment(): GpxSegment {
        val points = mutableListOf<GpxPoint>()
        var rest: RawXml? = null
        forEachChild { if (localName == "trkpt") points += readPoint() else rest += raw() }
        return GpxSegment(points, rest)
    }

    private fun XmlReader.readRoute(): GpxRoute {
        var route = GpxRoute()
        val points = mutableListOf<GpxPoint>()
        var rest: RawXml? = null
        forEachChild {
            when (localName) {
                "name" -> route = route.copy(name = readText())
                "desc" -> route = route.copy(desc = readText())
                "type" -> route = route.copy(type = readText())
                "rtept" -> points += readPoint()
                else -> rest += raw()
            }
        }
        return route.copy(points = points, rest = rest)
    }

    private fun XmlReader.readWaypoint(): GpxWaypoint {
        var waypoint: GpxWaypoint? = null
        val point = readPoint { child ->
            when (child) {
                "name" -> { waypoint = (waypoint ?: GpxWaypoint(DUMMY)).copy(name = readText()); true }
                "desc" -> { waypoint = (waypoint ?: GpxWaypoint(DUMMY)).copy(desc = readText()); true }
                "sym" -> { waypoint = (waypoint ?: GpxWaypoint(DUMMY)).copy(sym = readText()); true }
                "type" -> { waypoint = (waypoint ?: GpxWaypoint(DUMMY)).copy(type = readText()); true }
                else -> false
            }
        }
        return (waypoint ?: GpxWaypoint(DUMMY)).copy(point = point)
    }

    /** A position; [extra] may consume further known children (returns true when it did). */
    private fun XmlReader.readPoint(extra: XmlReader.(String) -> Boolean = { false }): GpxPoint {
        val lat = getAttributeValue(null, "lat")?.trim()?.toDoubleOrNull()
        val lon = getAttributeValue(null, "lon")?.trim()?.toDoubleOrNull()
        if (lat == null || lon == null || !isPosition(lat, lon)) {
            throw GpxException(GpxException.Reason.BAD_COORDINATES, "Bad coordinates lat=$lat lon=$lon")
        }
        var ele: Double? = null
        var time: Long? = null
        var rest: RawXml? = null
        forEachChild {
            when (val child = localName) {
                "ele" -> ele = readText().trim().toDoubleOrNull()
                "time" -> {
                    val fragment = raw()
                    time = parseTime(fragment.xml)
                    // A time the app cannot read is kept as written.
                    if (time == null) rest += fragment
                }
                else -> if (!extra(child)) rest += raw()
            }
        }
        return GpxPoint(lat, lon, ele, time, rest)
    }

    private fun isPosition(lat: Double, lon: Double) = lat in -MAX_LAT..MAX_LAT && lon in -MAX_LON..MAX_LON

    /**
     * Calls [block] at the start of each child element; [block] must consume that element (end on
     * its end tag). Start and end tags of an element report the same depth.
     */
    private inline fun XmlReader.forEachChild(block: XmlReader.() -> Unit) {
        val parentDepth = depth
        while (hasNext()) {
            when (next()) {
                EventType.START_ELEMENT -> block()
                EventType.END_ELEMENT -> if (depth <= parentDepth) return
                else -> Unit
            }
        }
    }

    /** The text content of the current element, consuming it. */
    private fun XmlReader.readText(): String {
        val text = StringBuilder()
        val elementDepth = depth
        while (hasNext()) {
            when (next()) {
                EventType.TEXT, EventType.CDSECT, EventType.ENTITY_REF, EventType.IGNORABLE_WHITESPACE -> text.append(this.text)
                EventType.END_ELEMENT -> if (depth <= elementDepth) return text.toString().trim()
                else -> Unit
            }
        }
        return text.toString().trim()
    }

    /** The current element, verbatim, consuming it. The default (GPX) namespace is not recorded. */
    private fun XmlReader.raw(): RawXml {
        val fragment = elementToFragment()
        val namespaces = fragment.namespaces.filter { it.prefix.isNotEmpty() }.associate { it.prefix to it.namespaceURI }
        return RawXml(fragment.contentString, namespaces)
    }

    private fun parseTime(xml: String): Long? {
        val text = xml.substringAfter('>').substringBeforeLast('<').trim()
        return runCatching { Instant.parse(text).toEpochMilliseconds() }.getOrNull()
            ?: runCatching { Instant.parse(text + "Z").toEpochMilliseconds() }.getOrNull()
    }

    private val DUMMY = GpxPoint(0.0, 0.0)
}

private operator fun RawXml?.plus(other: RawXml): RawXml = this?.plus(other) ?: other
