package net.fernweh.app

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.location.altitude.AltitudeConverter
import android.os.Build
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import net.fernweh.core.record.FixDecision
import net.fernweh.core.record.GpsFix
import net.fernweh.core.record.PointFilter
import net.fernweh.core.record.recordingTimeMs
import net.fernweh.core.track.TrackStats
import net.fernweh.data.ActiveRecording
import net.fernweh.data.RecordingState
import net.fernweh.data.parts
import net.fernweh.ui.AppGraph
import net.fernweh.ui.record.NotificationTexts
import net.fernweh.ui.record.RecorderStatus
import net.fernweh.ui.record.clockText
import net.fernweh.ui.record.notificationTexts
import java.io.IOException

/**
 * Records the track (docs/plans/m1-step5-design.md): a foreground service of type location that
 * follows the recording in the database. While it records, the GPS delivers a fix a second; the
 * accepted ones are written at once. Paused, it keeps its notification but not the GPS; without a
 * recording, it stops. Started only from the app on screen; a restart by the system in the
 * background is refused (Android doesn't allow location then), so an interrupted recording waits
 * in the database for the user.
 */
@Suppress("TooManyFunctions")
class RecordingService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val graph: AppGraph get() = (application as FernwehApplication).graph
    private val host: AndroidRecorderHost get() = (application as FernwehApplication).recorder
    private val locations by lazy { getSystemService(LocationManager::class.java) }
    private val altitudes by lazy { if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) AltitudeConverter() else null }
    private lateinit var texts: NotificationTexts
    private var running = false
    private var listening = false
    private var watchdog: Job? = null
    private var lastFixAt = 0L

    /** Set when the recording ended: nothing may post the notification again afterwards. */
    private var stopped = false

    /** When the previous fix arrived (any fix, kept or not), for telling a GPS gap from standing still. */
    private var previousFixTime: Long? = null

    /** The last point kept, for the filter; fixes are handled one at a time. */
    private var last: GpsFix? = null
    private val handling = Mutex()

    private val listener = object : LocationListener {
        override fun onLocationChanged(location: Location) {
            scope.launch { handle(location) }
        }

        override fun onProviderDisabled(provider: String) {
            host.status.value = RecorderStatus.LOCATION_OFF
        }

        override fun onProviderEnabled(provider: String) {
            host.status.value = RecorderStatus.WAITING_FOR_FIX
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        texts = runBlocking { notificationTexts() }
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, texts.channel, NotificationManager.IMPORTANCE_LOW).apply { setSound(null, null) },
        )
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent == null) {
            // Restarted by the system with the app in the background: location isn't allowed now.
            stopSelf()
            return START_NOT_STICKY
        }
        if (!running) {
            try {
                ServiceCompat.startForeground(this, NOTIFICATION, notification(null, 0.0), ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
            } catch (_: SecurityException) {
                // Location permission gone: Android refuses the service; the panel says location is off.
                host.status.value = RecorderStatus.LOCATION_OFF
                stopSelf()
                return START_NOT_STICKY
            }
            running = true
            follow()
        }
        when (intent.action) {
            ACTION_PAUSE -> scope.launch { graph.recordings.pause() }
            ACTION_RESUME -> scope.launch { graph.recordings.resume() }
        }
        return START_NOT_STICKY
    }

    /** Follows the recording: GPS on while recording, off while paused, the service gone without one. */
    @OptIn(ExperimentalCoroutinesApi::class)
    private fun follow() {
        val recordings = graph.recordings
        scope.launch {
            recordings.active.distinctUntilChangedBy { it?.state to it?.id }.collectLatest { active ->
                when (active?.state) {
                    null -> stop()
                    RecordingState.RECORDING -> listen()
                    RecordingState.PAUSED -> quiet()
                }
            }
        }
        scope.launch {
            val withPoints = recordings.active.flatMapLatest { a ->
                if (a == null) flowOf(null) else recordings.points(a.id).map { a to TrackStats.of(it.parts()).distanceM }
            }
            combine(withPoints, recordings.active) { p, _ -> p }.collectLatest { p ->
                if (p != null) notify(p.first, p.second)
            }
        }
    }

    private suspend fun listen() {
        if (listening) return
        last = graph.recordings.lastPoint()?.let { GpsFix(it.lat, it.lon, it.ele, it.time, null) }
        previousFixTime = null
        val allowed = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (!allowed) {
            host.status.value = RecorderStatus.LOCATION_OFF
            return
        }
        listening = true
        lastFixAt = System.currentTimeMillis()
        host.status.value = if (locations.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
            RecorderStatus.WAITING_FOR_FIX
        } else {
            RecorderStatus.LOCATION_OFF
        }
        locations.requestLocationUpdates(LocationManager.GPS_PROVIDER, INTERVAL_MS, 0f, listener, Looper.getMainLooper())
        watchdog = scope.launch {
            while (isActive) {
                delay(WATCH_MS)
                val quiet = System.currentTimeMillis() - lastFixAt >= LOST_MS
                if (quiet && host.status.value == RecorderStatus.RECORDING) host.status.value = RecorderStatus.GPS_LOST
            }
        }
    }

    private fun quiet() {
        if (listening) locations.removeUpdates(listener)
        listening = false
        watchdog?.cancel()
        host.status.value = RecorderStatus.RECORDING
    }

    /**
     * A fix: sea-level elevation (Android 14+), the filter, and the database — one fix at a time,
     * in the order they arrived (the lock comes before the slow elevation lookup).
     */
    private suspend fun handle(location: Location) {
        lastFixAt = System.currentTimeMillis()
        host.status.value = RecorderStatus.RECORDING
        handling.withLock {
            val ele = withContext(Dispatchers.Default) { seaLevel(location) }
            val accuracy = location.accuracy.toDouble().takeIf { location.hasAccuracy() }
            val fix = GpsFix(location.latitude, location.longitude, ele, location.time, accuracy)
            when (PointFilter.decide(fix, last, previousFixTime)) {
                FixDecision.SKIP -> Unit
                FixDecision.KEEP -> keep(fix, newSegment = false)
                FixDecision.KEEP_NEW_SEGMENT -> keep(fix, newSegment = true)
            }
            previousFixTime = maxOf(previousFixTime ?: fix.time, fix.time)
        }
    }

    private suspend fun keep(fix: GpsFix, newSegment: Boolean) {
        graph.recordings.append(fix, newSegment)
        last = fix
    }

    /** Height above sea level; null below Android 14 (the GPS's own altitude is about 50 m off in the Alps). */
    private fun seaLevel(location: Location): Double? {
        val converter = altitudes ?: return null
        if (!location.hasAltitude() || Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return null
        return try {
            converter.addMslAltitudeToLocation(this, location)
            location.mslAltitudeMeters.takeIf { location.hasMslAltitude() }
        } catch (_: IOException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    private fun notify(active: ActiveRecording, distanceM: Double) {
        if (stopped) return
        getSystemService(NotificationManager::class.java).notify(NOTIFICATION, notification(active, distanceM))
    }

    private fun notification(active: ActiveRecording?, distanceM: Double) = NotificationCompat.Builder(this, CHANNEL).apply {
        val recording = active?.state != RecordingState.PAUSED
        val now = System.currentTimeMillis()
        val elapsed = active?.let { recordingTimeMs(it.activeMs, it.segmentStartedAt, now) } ?: 0L
        setSmallIcon(R.drawable.ic_recording)
        setOngoing(true)
        setOnlyAlertOnce(true)
        setSilent(true)
        setCategory(NotificationCompat.CATEGORY_WORKOUT)
        setContentTitle(if (recording) texts.recording else texts.paused)
        setContentText(if (recording) texts.distance(distanceM) else "${clockText(elapsed)}  ${texts.distance(distanceM)}")
        setUsesChronometer(recording)
        setShowWhen(recording)
        setWhen(now - elapsed)
        val open = Intent(this@RecordingService, MainActivity::class.java)
        setContentIntent(PendingIntent.getActivity(this@RecordingService, 0, open, FLAGS))
        val action = if (recording) ACTION_PAUSE else ACTION_RESUME
        val label = if (recording) texts.pause else texts.resume
        val intent = Intent(this@RecordingService, RecordingService::class.java).setAction(action)
        addAction(0, label, PendingIntent.getService(this@RecordingService, 1, intent, FLAGS))
        setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
    }.build()

    private fun stop() {
        stopped = true
        quiet()
        host.status.value = RecorderStatus.STOPPED
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        if (listening) locations.removeUpdates(listener)
        host.status.value = RecorderStatus.STOPPED
        scope.cancel()
        super.onDestroy()
    }

    private companion object {
        const val CHANNEL = "recording"
        const val NOTIFICATION = 1
        const val ACTION_PAUSE = "net.fernweh.app.PAUSE"
        const val ACTION_RESUME = "net.fernweh.app.RESUME"
        const val INTERVAL_MS = 1_000L
        const val WATCH_MS = 5_000L
        const val LOST_MS = 30_000L
        const val FLAGS = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    }
}
