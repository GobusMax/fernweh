package net.fernweh.core.track

import kotlin.math.abs

enum class SectionKind { CLIMB, DESCENT, FLAT }

/** A stretch of a trail that mostly climbs, descends or stays level, with its smoothed height changes. */
data class Section(
    val kind: SectionKind,
    val fromM: Double,
    val toM: Double,
    val startEleM: Double,
    val endEleM: Double,
    val ascentM: Double,
    val descentM: Double,
) {
    val lengthM: Double get() = toM - fromM

    /** Average gradient from start to end, in percent (negative downhill). */
    val gradePercent: Double get() = if (lengthM > 0) (endEleM - startEleM) / lengthM * PERCENT else 0.0

    private companion object {
        const val PERCENT = 100.0
    }
}

/**
 * Splits a trail into climbs, descents and flat stretches, for the accessible section list and
 * for time estimates (docs/plans/m1-step4-design.md).
 *
 * 1. **Turning points:** peaks and valleys with [TURN_M] hysteresis (a zigzag filter). A change
 *    counts only once it reaches 5 m, the same threshold as the ascent in [TrackStats], so GPS
 *    noise makes no sections. Points without elevation are skipped.
 * 2. **Runs** between turning points are FLAT below [FLAT_GRADE], otherwise CLIMB or DESCENT.
 * 3. **Merging:** neighbouring runs of the same kind merge; runs shorter than [MIN_LENGTH_M]
 *    merge into their longer neighbour and are classified again by their overall gradient.
 *
 * Parts of the trail are split separately and never joined. Sections cover each part from its
 * first to its last point.
 */
object Sections {
    const val TURN_M = 5.0
    const val FLAT_GRADE = 0.03
    const val MIN_LENGTH_M = 200.0

    fun of(profile: Profile): List<Section> =
        profile.points.groupBy { it.part }.values.flatMap { part -> ofPart(part) }

    private class Vertex(val distanceM: Double, val ele: Double)

    private fun ofPart(points: List<ProfilePoint>): List<Section> {
        val vertices = turningPoints(points)
        if (vertices.isEmpty()) return emptyList()
        // Cover the whole part, even where its first or last points have no elevation.
        val first = Vertex(points.first().distanceM, vertices.first().ele)
        val last = Vertex(points.last().distanceM, vertices.last().ele)
        val all = listOf(first) + vertices.drop(1).dropLast(1) + last
        val runs = if (all.size == 1 || all.last().distanceM <= all.first().distanceM) {
            listOf(run(listOf(first, Vertex(points.last().distanceM, first.ele))))
        } else {
            all.zipWithNext { a, b -> run(listOf(a, b)) }
        }
        return mergeShort(mergeSameKind(runs)).map { it.toSection() }
    }

    /** The first and last points with elevation, and the peaks and valleys between them. */
    @Suppress("CyclomaticComplexMethod", "NestedBlockDepth")
    private fun turningPoints(points: List<ProfilePoint>): List<Vertex> {
        val withEle = points.filter { it.ele != null }.map { Vertex(it.distanceM, it.ele!!) }
        if (withEle.isEmpty()) return emptyList()
        val out = mutableListOf(withEle.first())
        var direction = 0
        var low = withEle.first()
        var high = withEle.first()
        for (p in withEle.drop(1)) {
            when (direction) {
                0 -> {
                    if (p.ele <= low.ele) low = p
                    if (p.ele >= high.ele) high = p
                    if (p.ele - low.ele >= TURN_M) {
                        if (low !== out.last()) out += low
                        direction = 1
                        high = p
                    } else if (high.ele - p.ele >= TURN_M) {
                        if (high !== out.last()) out += high
                        direction = -1
                        low = p
                    }
                }
                1 -> if (p.ele >= high.ele) {
                    high = p
                } else if (high.ele - p.ele >= TURN_M) {
                    out += high
                    direction = -1
                    low = p
                }
                else -> if (p.ele <= low.ele) {
                    low = p
                } else if (p.ele - low.ele >= TURN_M) {
                    out += low
                    direction = 1
                    high = p
                }
            }
        }
        val pending = if (direction == 1) high else if (direction == -1) low else null
        if (pending != null && pending !== out.last()) out += pending
        if (withEle.last() !== out.last()) out += withEle.last()
        return out
    }

    private class Run(val vertices: List<Vertex>) {
        val from get() = vertices.first().distanceM
        val to get() = vertices.last().distanceM
        val length get() = to - from
        val kind: SectionKind = run {
            val rise = vertices.last().ele - vertices.first().ele
            when {
                length <= 0 || abs(rise) / length < FLAT_GRADE -> SectionKind.FLAT
                rise > 0 -> SectionKind.CLIMB
                else -> SectionKind.DESCENT
            }
        }

        fun toSection(): Section {
            val steps = vertices.zipWithNext { a, b -> b.ele - a.ele }
            return Section(
                kind, from, to, vertices.first().ele, vertices.last().ele,
                ascentM = steps.filter { it > 0 }.sum(),
                descentM = -steps.filter { it < 0 }.sum(),
            )
        }
    }

    private fun run(vertices: List<Vertex>) = Run(vertices)

    private fun join(a: Run, b: Run) = Run(a.vertices + b.vertices.drop(1))

    private fun mergeSameKind(runs: List<Run>): List<Run> = runs.fold(mutableListOf()) { acc, r ->
        if (acc.isNotEmpty() && acc.last().kind == r.kind) acc[acc.lastIndex] = join(acc.last(), r) else acc += r
        acc
    }

    private fun mergeShort(runs: List<Run>): List<Run> {
        var current = runs
        while (current.size > 1) {
            val shortest = current.indices.filter { current[it].length < MIN_LENGTH_M }.minByOrNull { current[it].length } ?: break
            val left = current.getOrNull(shortest - 1)
            val right = current.getOrNull(shortest + 1)
            val merged = current.toMutableList()
            if (right == null || (left != null && left.length >= right.length)) {
                merged[shortest - 1] = join(left!!, current[shortest])
                merged.removeAt(shortest)
            } else {
                merged[shortest] = join(current[shortest], right)
                merged.removeAt(shortest + 1)
            }
            current = mergeSameKind(merged)
        }
        return current
    }
}
