package com.maslul.app.live

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import com.maslul.app.MaslulApp
import com.maslul.app.R
import com.maslul.app.data.BusWatch
import com.maslul.app.data.LiveStatus
import com.maslul.app.i18n.S
import com.maslul.app.ui.nav.rideName
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant

/** The buses being watched ("tell me when it's close"), shared with the stop board. */
object BusWatches {
    private val _all = MutableStateFlow<List<BusWatch>>(emptyList())
    val all: StateFlow<List<BusWatch>> = _all.asStateFlow()

    /** Starts watching [w] (instead of the same bus at the same stop before). */
    fun start(ctx: Context, w: BusWatch) {
        _all.update { list -> list.filterNot { it.key == w.key } + w }
        ContextCompat.startForegroundService(ctx, Intent(ctx, BusWatchService::class.java))
    }

    fun stop(ctx: Context, key: String) {
        _all.update { list -> list.filterNot { it.key == key } }
        // The service sees the change and stops itself once nothing is left.
        if (_all.value.isEmpty()) ctx.startService(Intent(ctx, BusWatchService::class.java).setAction(BusWatchService.ACTION_STOP_ALL))
    }

    internal fun done(key: String) = _all.update { list -> list.filterNot { it.key == key } }
    internal fun clear() = _all.update { emptyList() }
}

/**
 * Follows watched buses' live arrival at their stops (every half a minute as it nears, every two
 * minutes before) and says when one is close. In the foreground: Android holds back alarms for
 * minutes at a time while the phone sleeps, too late for a bus a few minutes away.
 */
class BusWatchService : LifecycleService() {
    private var loop: Job? = null
    /** The last line of the ongoing notification per bus, e.g. "Bus 18 · 7 min away". */
    private val status = LinkedHashMap<String, String>()

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        if (intent?.action == ACTION_STOP_ALL) { BusWatches.clear(); finish(); return START_NOT_STICKY }
        Notifs.ensureChannels(this)
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC else 0
        ServiceCompat.startForeground(this, ONGOING_ID, ongoing(), type)
        if (BusWatches.all.value.isEmpty()) { finish(); return START_NOT_STICKY }
        if (loop?.isActive != true) loop = lifecycleScope.launch { watch() }
        return START_NOT_STICKY
    }

    private suspend fun watch() {
        val repo = MaslulApp.instance.repo
        while (true) {
            val watches = BusWatches.all.value
            if (watches.isEmpty()) break
            var next = BusWatch.SLOW_CHECK_SEC
            // One look at each stop serves every bus watched there.
            for ((stopId, here) in watches.groupBy { it.stopId }) {
                val board = try { repo.stopBoard(stopId) } catch (e: CancellationException) { throw e } catch (e: Exception) { null }
                val now = Instant.now()
                for (w in here) {
                    // No answer (no network): keep to the timetable until the next look.
                    val entry = board?.firstOrNull { it.departure.tripId == w.tripId }
                    val live = entry?.live?.takeIf { it.status == LiveStatus.LIVE }
                    val eta = live?.best ?: entry?.departure?.scheduled ?: if (board == null) Instant.ofEpochSecond(w.scheduled) else null
                    when (val d = w.decide(eta, now)) {
                        is BusWatch.Decision.Now -> { alert(w, d.eta, now, live != null); BusWatches.done(w.key); status.remove(w.key) }
                        BusWatch.Decision.Over -> { BusWatches.done(w.key); status.remove(w.key) }
                        is BusWatch.Decision.Wait -> {
                            status[w.key] = S.busAway(rideName(w.mode, w.line), minutesUntil(d.eta, now)) +
                                if (live != null) " (${S.liveLower})" else ""
                            next = minOf(next, d.checkInSec)
                        }
                    }
                }
            }
            status.keys.retainAll(BusWatches.all.value.map { it.key }.toSet())
            if (BusWatches.all.value.isEmpty()) break
            runCatching { NotificationManagerCompat.from(this).notify(ONGOING_ID, ongoing()) }
            // Wake early when a watch is added or cancelled.
            val before = BusWatches.all.value
            val until = System.currentTimeMillis() + next * 1000
            while (System.currentTimeMillis() < until && BusWatches.all.value === before) delay(1_000)
        }
        finish()
    }

    private fun minutesUntil(t: Instant, now: Instant) = ((t.epochSecond - now.epochSecond + 30) / 60).coerceAtLeast(0).toInt()

    private fun ongoing() = NotificationCompat.Builder(this, Notifs.CH_TRIP)
        .setSmallIcon(R.drawable.ic_notification)
        .setContentTitle(BusWatches.all.value.let { w ->
            if (w.size == 1) S.watchingBus(rideName(w[0].mode, w[0].line), w[0].stopName) else S.watchingBuses(w.size)
        })
        .setContentText(status.values.joinToString(" · ").ifEmpty { S.busWatchStarting })
        .setOngoing(true)
        .setSilent(true)
        .setContentIntent(Notifs.openAppIntent(this))
        .addAction(0, S.stopWatching, PendingIntent.getService(
            this, 1, Intent(this, BusWatchService::class.java).setAction(ACTION_STOP_ALL),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        ))
        .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
        .build()

    /** "Bus 18 is 4 min away", loud: time to go to the stop. */
    private fun alert(w: BusWatch, eta: Instant, now: Instant, live: Boolean) {
        if (!Notifs.canPost(this)) return
        val ride = rideName(w.mode, w.line)
        val min = minutesUntil(eta, now)
        val title = if (min <= 0) S.busArriving(ride) else S.busClose(ride, min)
        val text = S.busCloseText(w.headsign, w.stopName) + if (live) " · ${S.liveLower}" else " · ${S.scheduledLower}"
        val n = NotificationCompat.Builder(this, Notifs.CH_ALERT)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(Notifs.openAppIntent(this))
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setTimeoutAfter(20 * 60_000L)
            .build()
        runCatching { NotificationManagerCompat.from(this).notify(alertId(w), n) }
    }

    private fun finish() {
        loop?.cancel()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    companion object {
        const val ACTION_STOP_ALL = "com.maslul.app.BUS_WATCH_STOP"
        const val ONGOING_ID = 44
        fun alertId(w: BusWatch) = 5_000 + (w.key.hashCode() and 0xFFF)
    }
}
