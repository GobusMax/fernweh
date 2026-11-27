package net.fernweh.core.geo

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sqrt

/** Line simplification for drawing. */
object Simplify {
    private const val METRES_PER_DEGREE = 111_320.0
    private const val DEGREES_HALF_TURN = 180.0

    /**
     * Douglas–Peucker: drops points closer than [toleranceM] to the simplified line, measured in a
     * local plane (equirectangular at the line's middle latitude). Keeps the first and last point.
     */
    fun rdp(points: List<LatLon>, toleranceM: Double): List<LatLon> {
        if (points.size < 3) return points
        val kx = METRES_PER_DEGREE * cos(points[points.size / 2].lat * PI / DEGREES_HALF_TURN)
        val xs = DoubleArray(points.size) { points[it].lon * kx }
        val ys = DoubleArray(points.size) { points[it].lat * METRES_PER_DEGREE }
        val keep = BooleanArray(points.size).also { it[0] = true; it[points.lastIndex] = true }
        val stack = ArrayDeque<Pair<Int, Int>>().apply { add(0 to points.lastIndex) }
        while (stack.isNotEmpty()) {
            val (a, b) = stack.removeLast()
            var worst = -1
            var worstDistance = toleranceM
            for (i in a + 1 until b) {
                val d = distanceToSegment(xs[i], ys[i], xs[a], ys[a], xs[b], ys[b])
                if (d > worstDistance) {
                    worst = i
                    worstDistance = d
                }
            }
            if (worst >= 0) {
                keep[worst] = true
                stack.add(a to worst)
                stack.add(worst to b)
            }
        }
        return points.filterIndexed { i, _ -> keep[i] }
    }

    private fun distanceToSegment(px: Double, py: Double, ax: Double, ay: Double, bx: Double, by: Double): Double {
        val dx = bx - ax
        val dy = by - ay
        val len2 = dx * dx + dy * dy
        val t = if (len2 == 0.0) 0.0 else (((px - ax) * dx + (py - ay) * dy) / len2).coerceIn(0.0, 1.0)
        val ex = ax + dx * t - px
        val ey = ay + dy * t - py
        return sqrt(ex * ex + ey * ey)
    }
}
