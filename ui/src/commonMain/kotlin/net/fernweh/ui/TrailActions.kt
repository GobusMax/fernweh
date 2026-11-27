package net.fernweh.ui

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import net.fernweh.data.ExportResult
import net.fernweh.data.Library
import net.fernweh.maps.AreaKind
import net.fernweh.maps.AreaPlan
import net.fernweh.maps.AreaStatus
import net.fernweh.maps.CorridorLayer
import net.fernweh.maps.OfflineAreas
import net.fernweh.net.Gateway

/** Something to tell the user once after a trail action (a snackbar). */
sealed interface TrailMessage {
    data object NothingLeftToShare : TrailMessage
    data class OfflineStarted(val name: String) : TrailMessage
    data class TooLargeForOffline(val approxBytes: Long) : TrailMessage
    data object WorkOfflineOn : TrailMessage
}

/**
 * "Make available offline" for [name], about [approxBytes] to download ([alreadyStored]: nothing
 * to download), waiting for the user's yes.
 */
data class OfflineOffer(val trailId: String, val name: String, val approxBytes: Long, val alreadyStored: Boolean = false)

/** An offer with the plan it would download. */
data class PendingOffline(val offer: OfflineOffer, val plan: AreaPlan)

sealed interface OfflineOfferResult {
    data class Offer(val pending: PendingOffline) : OfflineOfferResult
    data class TooLarge(val approxBytes: Long) : OfflineOfferResult
    data object WorkOffline : OfflineOfferResult
    data object NoGeometry : OfflineOfferResult
}

/**
 * What can be done with one trail, wherever it is shown (library list, trail page): share, rename,
 * delete, and its offline map. Deleting or renaming a trail follows to its offline corridor.
 */
class TrailActions(
    private val library: Library,
    private val offline: OfflineAreas,
    private val files: PlatformFiles,
    private val gateway: Gateway,
    private val pluginLayers: List<CorridorLayer>,
) {
    /** Each trail's offline map state, by trail id. */
    val offlineStatus: Flow<Map<String, AreaStatus>> = offline.summary.map { summary ->
        summary?.areas.orEmpty().mapNotNull { area -> area.record.trailId?.let { it to area.status } }.toMap()
    }

    /** Offers the trail as GPX to other apps; a message when nothing is left after "share safely". */
    suspend fun share(id: String, safely: Boolean): TrailMessage? = when (val result = library.export(id, safely)) {
        is ExportResult.Gpx -> {
            files.share(result.fileName, GPX_MIME, result.bytes)
            null
        }
        ExportResult.NothingLeft -> TrailMessage.NothingLeftToShare
        ExportResult.NotFound -> null
    }

    suspend fun rename(id: String, name: String) {
        library.rename(id, name)
        offline.renameTrail(id, name)
    }

    suspend fun delete(id: String) {
        library.delete(id)
        offline.deleteTrail(id)
    }

    /** Works out the trail's corridor, or why it cannot be downloaded. */
    suspend fun offerOffline(id: String, name: String): OfflineOfferResult {
        if (gateway.offline.value) return OfflineOfferResult.WorkOffline
        val lines = library.document(id)?.lines()?.filter { it.isNotEmpty() }.orEmpty()
        if (lines.isEmpty()) return OfflineOfferResult.NoGeometry
        val plan = offline.planTrail(lines, pluginLayers)
        if (!plan.toFetch.withinLimits) return OfflineOfferResult.TooLarge(plan.toFetch.approxBytes)
        val offer = OfflineOffer(id, name, plan.toFetch.approxBytes, alreadyStored = plan.toFetch.tiles == 0)
        return OfflineOfferResult.Offer(PendingOffline(offer, plan))
    }

    suspend fun startOffline(pending: PendingOffline): TrailMessage {
        offline.start(pending.plan, pending.offer.name, AreaKind.TRAIL, pending.offer.trailId)
        return TrailMessage.OfflineStarted(pending.offer.name)
    }

    suspend fun removeOffline(id: String) = offline.deleteTrail(id)

    fun workOnline() {
        gateway.offline.value = false
    }

    companion object {
        const val GPX_MIME = "application/gpx+xml"
    }
}
