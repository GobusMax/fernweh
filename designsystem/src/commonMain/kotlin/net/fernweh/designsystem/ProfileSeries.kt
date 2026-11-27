package net.fernweh.designsystem

/**
 * A trail's elevation against distance, ready to draw. [elevationsM] holds `NaN` where a point has
 * no elevation; [partStarts] are the indices where a new part (track segment) begins, so the line
 * never joins across a gap. [sectionStartsM] are where sections begin, for "next section" actions.
 */
class ProfileSeries(
    val distancesM: DoubleArray,
    val elevationsM: DoubleArray,
    val partStarts: IntArray,
    val sectionStartsM: DoubleArray,
) {
    val lengthM: Double get() = distancesM.lastOrNull() ?: 0.0
}
