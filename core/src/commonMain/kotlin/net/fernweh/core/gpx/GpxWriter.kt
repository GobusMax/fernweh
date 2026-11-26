package net.fernweh.core.gpx

import kotlin.math.abs
import kotlin.math.roundToLong
import kotlin.time.Instant

/**
 * Writes GPX 1.1. Known elements come first, in schema order; kept [RawXml] follows them
 * unchanged. Every namespace prefix used anywhere is declared on the root element.
 */
object GpxWriter {

    fun write(doc: GpxDocument): String = buildString {
        append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
        root(doc)
        doc.metadata?.let { metadata(it) }
        doc.waypoints.forEach { waypoint(it) }
        doc.routes.forEach { route(it) }
        doc.tracks.forEach { track(it) }
        doc.rest?.let { append(it.xml).append('\n') }
        append("</gpx>\n")
    }

    private fun StringBuilder.root(doc: GpxDocument) {
        append("<gpx version=\"1.1\" creator=\"").appendEscaped(doc.creator ?: "Fernweh").append('"')
        append(" xmlns=\"").append(GpxNamespaces.GPX_1_1).append('"')
        for ((prefix, uri) in namespacesOf(doc)) append(" xmlns:").append(prefix).append("=\"").appendEscaped(uri).append('"')
        doc.schemaLocation?.let {
            append(" xmlns:xsi=\"").append(GpxNamespaces.XSI).append("\" xsi:schemaLocation=\"").appendEscaped(it).append('"')
        }
        append(">\n")
    }

    private fun StringBuilder.metadata(m: GpxMetadata) {
        append(" <metadata>")
        element("name", m.name)
        element("desc", m.desc)
        m.rest?.let { append(it.xml) }
        append("</metadata>\n")
    }

    private fun StringBuilder.waypoint(w: GpxWaypoint) {
        append(" ")
        point("wpt", w.point) {
            element("name", w.name)
            element("desc", w.desc)
            element("sym", w.sym)
            element("type", w.type)
        }
        append('\n')
    }

    private fun StringBuilder.route(r: GpxRoute) {
        append(" <rte>")
        element("name", r.name)
        element("desc", r.desc)
        element("type", r.type)
        r.rest?.let { append(it.xml) }
        for (p in r.points) {
            append("\n  ")
            point("rtept", p)
        }
        append("\n </rte>\n")
    }

    private fun StringBuilder.track(t: GpxTrack) {
        append(" <trk>")
        element("name", t.name)
        element("desc", t.desc)
        element("type", t.type)
        t.rest?.let { append(it.xml) }
        for (s in t.segments) {
            append("\n  <trkseg>")
            for (p in s.points) {
                append("\n   ")
                point("trkpt", p)
            }
            s.rest?.let { append(it.xml) }
            append("\n  </trkseg>")
        }
        append("\n </trk>\n")
    }

    /** Prefixes declared on the source root plus every prefix the kept XML uses (first declaration wins). */
    private fun namespacesOf(doc: GpxDocument): Map<String, String> {
        val all = LinkedHashMap(doc.namespaces)
        fun add(raw: RawXml?) = raw?.namespaces?.forEach { (prefix, uri) ->
            if (prefix.isNotEmpty() && prefix != "xsi") all.getOrPut(prefix) { uri }
        }
        add(doc.rest)
        add(doc.metadata?.rest)
        doc.waypoints.forEach { add(it.point.rest) }
        doc.routes.forEach { r -> add(r.rest); r.points.forEach { add(it.rest) } }
        doc.tracks.forEach { t -> add(t.rest); t.segments.forEach { s -> add(s.rest); s.points.forEach { add(it.rest) } } }
        all.remove("xsi")
        return all
    }

    private inline fun StringBuilder.point(tag: String, p: GpxPoint, known: StringBuilder.() -> Unit = {}) {
        append('<').append(tag).append(" lat=\"").append(decimal(p.lat, COORDINATE_DECIMALS))
            .append("\" lon=\"").append(decimal(p.lon, COORDINATE_DECIMALS)).append('"')
        val hasChildren = p.ele != null || p.time != null || p.rest != null
        val start = length
        append('>')
        p.ele?.let { append("<ele>").append(decimal(it, ELEVATION_DECIMALS)).append("</ele>") }
        p.time?.let { append("<time>").append(Instant.fromEpochMilliseconds(it).toString()).append("</time>") }
        known()
        p.rest?.let { append(it.xml) }
        if (!hasChildren && length == start + 1) {
            setLength(start)
            append("/>")
        } else {
            append("</").append(tag).append('>')
        }
    }

    private fun StringBuilder.element(tag: String, text: String?) {
        if (text.isNullOrEmpty()) return
        append('<').append(tag).append('>').appendEscaped(text).append("</").append(tag).append('>')
    }

    private fun StringBuilder.appendEscaped(text: String): StringBuilder {
        for (c in text) {
            when (c) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                else -> append(c)
            }
        }
        return this
    }

    /** [value] with at most [decimals] decimals, without trailing zeros. */
    internal fun decimal(value: Double, decimals: Int): String {
        var factor = 1L
        repeat(decimals) { factor *= DECIMAL_BASE }
        val scaled = (abs(value) * factor).roundToLong()
        val whole = scaled / factor
        var fraction = (scaled % factor).toString().padStart(decimals, '0').trimEnd('0')
        if (decimals == 0) fraction = ""
        val sign = if (value < 0 && scaled != 0L) "-" else ""
        return if (fraction.isEmpty()) "$sign$whole" else "$sign$whole.$fraction"
    }

    private const val DECIMAL_BASE = 10
    private const val COORDINATE_DECIMALS = 7
    private const val ELEVATION_DECIMALS = 2
}
