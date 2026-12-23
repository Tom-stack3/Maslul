package com.maslul.app.live

import kotlinx.coroutines.flow.updateAndGet
import kotlinx.coroutines.flow.update
import com.maslul.app.data.WakeUp
import android.os.VibratorManager
import android.os.Vibrator
import android.os.VibrationEffect
import android.os.Build
import android.media.RingtoneManager
import android.media.Ringtone
import com.maslul.app.data.languageOrDefault
import java.util.Locale
import android.speech.tts.TextToSpeech
import android.os.Bundle
import android.media.AudioAttributes
import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import com.maslul.app.MainActivity
import com.maslul.app.MaslulApp
import com.maslul.app.R
import com.maslul.app.data.Combine
import com.maslul.app.data.GeoPoint
import com.maslul.app.data.Itinerary
import com.maslul.app.data.Leg
import com.maslul.app.data.LiveCall
import com.maslul.app.ui.nav.rideName
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.time.Instant
import com.maslul.app.i18n.S

/** The trip being guided, shared with the UI (same process). */
object ActiveTrip {
    /** [wake]: an alarm before getting off a long ride ("wake me before my stop"); [speak]: the trip's alerts read out aloud. */
    data class Session(
        val itinerary: Itinerary,
        val destination: String,
        val state: GuideState? = null,
        val wake: Boolean = false,
        val speak: Boolean = false,
    )

    internal val _session = MutableStateFlow<Session?>(null)
    val session: StateFlow<Session?> = _session.asStateFlow()

    fun setWake(on: Boolean) = _session.update { it?.copy(wake = on) }

    /** The wake-up alarm is ringing. */
    internal val _ringing = MutableStateFlow(false)
    val ringing: StateFlow<Boolean> = _ringing.asStateFlow()

    fun setSpeak(on: Boolean) = _session.update { it?.copy(speak = on) }

    /** What was said aloud on this trip, the latest last (for the screen, and tests). */
    internal val _spoken = MutableStateFlow<List<String>>(emptyList())
    val spoken: StateFlow<List<String>> = _spoken.asStateFlow()
}

/**
 * Foreground service for live directions: follows location, keeps an ongoing notification
 * with the current step, and alerts when the ride is arriving and before your stop.
 */
class LiveTripService : LifecycleService() {
    private var loop: Job? = null
    private var pos: GeoPoint? = null
    private val fired = HashSet<String>()

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        if (intent?.action == ACTION_AWAKE) {
            quiet()
            return START_NOT_STICKY
        }
        if (intent?.action == ACTION_STOP) {
            stop()
            return START_NOT_STICKY
        }
        val session = ActiveTrip.session.value ?: run { stopSelf(); return START_NOT_STICKY }
        Notifs.ensureChannels(this)
        ServiceCompat.startForeground(
            this, NOTIF_ID, ongoing(S.startingLiveDirections, session.destination, 0f),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION,
        )
        // A new trip, or another way: not ringing for the one before.
        quiet()
        fired.clear()
        loop?.cancel()
        loop = lifecycleScope.launch { run(session) }
        lifecycleScope.launch {
            MaslulApp.instance.location.updates(4000).collect { pos = it }
        }
        return START_NOT_STICKY
    }

    private suspend fun run(session: ActiveTrip.Session) {
        val guide = TripGuide(session.itinerary, session.destination)
        val repo = MaslulApp.instance.repo
        val live = HashMap<Int, LiveCall>()
        var lastLive = Instant.EPOCH
        while (true) {
            val now = Instant.now()
            if (now.isAfter(lastLive.plusSeconds(30))) {
                lastLive = now
                session.itinerary.legs.forEachIndexed { i, leg ->
                    if (leg.mode.isTransit && leg.end.isAfter(now)) {
                        runCatching { repo.legLive(leg, now) }.getOrNull()?.let { live[i] = it }
                    }
                }
            }
            val state = guide.update(pos, now, live)
            // As it is now: the switches may have changed since the trip started.
            val current = ActiveTrip._session.updateAndGet { s -> (s?.takeIf { it.itinerary.id == session.itinerary.id } ?: session).copy(state = state) }!!
            // Off the ride, or past the stop: the alarm has done its job. Switched off: quiet too.
            if (ringingLeg != null && (ringingLeg != state.legIndex || !current.wake)) quiet()
            val leg = session.itinerary.legs[state.legIndex]
            if (current.wake && WakeUp.worth(leg) && WakeUp.due(state.stopsLeft, state.alightAt, now) && fired.add("wake-${state.legIndex}")) {
                wake(state.legIndex, leg)
            }
            if (current.speak) {
                Speech.say(said, state)?.let(::speak)
                said = state
            } else said = null
            NotificationManagerCompat.from(this).runCatching {
                notify(NOTIF_ID, ongoing(state.title, state.text, state.progress))
            }
            if (state.alert != null && state.alertKey != null && fired.add(state.alertKey)) alert(state)
            // A ride running late enough to miss the next one: say so, and offer the other ways from here.
            missedConnection(session.itinerary, now) { l -> session.itinerary.legs.indexOfFirst { it === l }.takeIf { it >= 0 }?.let(live::get) }
                ?.let { i -> if (fired.add("miss-$i")) alertMiss(session.itinerary.legs[i]) }
            if (state.finished) {
                delay(60_000)
                stop()
                return
            }
            // Give up an hour after the planned arrival.
            if (now.isAfter(session.itinerary.end.plusSeconds(3600))) { stop(); return }
            delay(5000)
        }
    }

    private fun ongoing(title: String, text: String, progress: Float): Notification {
        val stopPi = PendingIntent.getService(
            this, 1, Intent(this, LiveTripService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, Notifs.CH_TRIP)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setProgress(100, (progress * 100).toInt(), false)
            .setContentIntent(Notifs.openAppIntent(this))
            .addAction(0, S.otherWays, rerouteIntent(this))
            .addAction(0, S.endTrip, stopPi)
            .setCategory(NotificationCompat.CATEGORY_NAVIGATION)
            .build()
    }

    private fun alert(s: GuideState) {
        if (!Notifs.canPost(this)) return
        val n = NotificationCompat.Builder(this, Notifs.CH_ALERT)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(s.title)
            .setContentText(s.text)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_NAVIGATION)
            .setContentIntent(Notifs.openAppIntent(this))
            .setAutoCancel(true)
            .setTimeoutAfter(5 * 60_000)
            .build()
        runCatching { NotificationManagerCompat.from(this).notify(ALERT_ID, n) }
    }

    private fun alertMiss(leg: Leg) {
        if (!Notifs.canPost(this)) return
        val n = NotificationCompat.Builder(this, Notifs.CH_ALERT)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(S.mayMiss(rideName(leg)))
            .setContentText(S.tapForOtherWays)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_NAVIGATION)
            .setContentIntent(rerouteIntent(this))
            .setAutoCancel(true)
            .setTimeoutAfter(10 * 60_000)
            .build()
        runCatching { NotificationManagerCompat.from(this).notify(ALERT_ID, n) }
    }

    private var ringtone: Ringtone? = null
    private var ringingLeg: Int? = null
    private var ringEnd: Job? = null

    /** Rings like an alarm (on silent too) and vibrates, until "I'm awake", getting off, or [WakeUp.RING] has passed. */
    private fun wake(legIndex: Int, leg: Leg) {
        quiet()
        ringingLeg = legIndex
        ActiveTrip._ringing.value = true
        val attrs = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
        val uri = RingtoneManager.getActualDefaultRingtoneUri(this, RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        ringtone = runCatching { RingtoneManager.getRingtone(this, uri) }.getOrNull()?.apply {
            audioAttributes = attrs
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) isLooping = true
            runCatching { play() }
        }
        vibrator()?.let { v ->
            runCatching { v.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 800, 400, 800, 400), 0), attrs) }
        }
        if (Notifs.canPost(this)) {
            Notifs.ensureChannels(this)
            val awake = PendingIntent.getService(this, 3, Intent(this, LiveTripService::class.java).setAction(ACTION_AWAKE),
                PendingIntent.FLAG_IMMUTABLE)
            val n = NotificationCompat.Builder(this, Notifs.CH_ALERT)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(S.wakeUpTitle)
                .setContentText(S.wakeUpText(leg.to.name))
                .setPriority(NotificationCompat.PRIORITY_MAX)
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setContentIntent(Notifs.openAppIntent(this))
                .setDeleteIntent(awake)
                .addAction(0, S.imAwake, awake)
                .setOngoing(true)
                .build()
            runCatching { NotificationManagerCompat.from(this).notify(WAKE_ID, n) }
        }
        ringEnd = lifecycleScope.launch { delay(WakeUp.RING.toMillis()); quiet() }
    }

    /** Stops the wake-up alarm, if ringing. */
    private fun quiet() {
        ringEnd?.cancel()
        ringEnd = null
        ringtone?.runCatching { stop() }
        ringtone = null
        vibrator()?.runCatching { cancel() }
        ringingLeg = null
        ActiveTrip._ringing.value = false
        runCatching { NotificationManagerCompat.from(this).cancel(WAKE_ID) }
    }

    private fun vibrator(): Vibrator? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) getSystemService(VibratorManager::class.java)?.defaultVibrator
        else @Suppress("DEPRECATION") getSystemService(Vibrator::class.java)

    /** The state last read out from: what's said is what changed since (null: nothing yet, or read-out off). */
    private var said: GuideState? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private val pending = ArrayList<String>()

    /** Says [text] aloud, as navigation, lowering music meanwhile; the speech engine starts on first use. */
    private fun speak(text: String) {
        ActiveTrip._spoken.update { (it + text).takeLast(20) }
        if (tts == null) tts = TextToSpeech(applicationContext) { status ->
            ttsReady = status == TextToSpeech.SUCCESS
            if (ttsReady) {
                tts?.language = Locale.forLanguageTag(MaslulApp.instance.store.data.value.settings.languageOrDefault().code)
                tts?.setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                pending.forEach { say(it) }
            }
            pending.clear()
        }
        if (ttsReady) say(text) else pending += text
    }

    private fun say(text: String) {
        tts?.speak(text, TextToSpeech.QUEUE_ADD, Bundle().apply {
            putInt(TextToSpeech.Engine.KEY_PARAM_STREAM, android.media.AudioManager.STREAM_MUSIC)
        }, text.hashCode().toString())
    }

    override fun onDestroy() {
        quiet()
        tts?.shutdown()
        tts = null
        super.onDestroy()
    }

    private fun stop() {
        quiet()
        loop?.cancel()
        ActiveTrip._session.value = null
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    companion object {
        private const val NOTIF_ID = 41
        private const val ALERT_ID = 42
        const val WAKE_ID = 45
        const val ACTION_AWAKE = "awake"
        private const val ACTION_STOP = "stop"
        /** Opens the live trip on the other ways from here. */
        const val EXTRA_REROUTE = "reroute"

        fun rerouteIntent(ctx: Context): PendingIntent = PendingIntent.getActivity(
            ctx, 2,
            Intent(ctx, MainActivity::class.java).putExtra(EXTRA_REROUTE, true)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        /**
         * The leg of [itin] whose ride can't be caught any more as the rides before it are expected
         * to run ([liveOf]), if any. Only rides after the first: before boarding, walking faster helps.
         */
        fun missedConnection(itin: Itinerary, now: Instant, liveOf: (Leg) -> LiveCall?): Int? {
            val transit = itin.legs.indices.filter { itin.legs[it].mode.isTransit }
            return transit.drop(1).firstOrNull { i ->
                val leg = itin.legs[i]
                leg.start.isAfter(now.minusSeconds(60)) &&
                    !Combine.catchable(leg, liveOf(leg), Combine.reachBy(itin, i, now, liveOf = liveOf))
            }
        }

        fun start(ctx: Context, itinerary: Itinerary, destination: String) {
            // Another way on the same trip (from "other ways") keeps the switches as they were.
            val before = ActiveTrip.session.value
            if (before == null) ActiveTrip._spoken.value = emptyList()
            ActiveTrip._session.value = ActiveTrip.Session(itinerary, destination, wake = before?.wake == true, speak = before?.speak == true)
            ContextCompat.startForegroundService(ctx, Intent(ctx, LiveTripService::class.java))
        }

        fun stop(ctx: Context) {
            ctx.startService(Intent(ctx, LiveTripService::class.java).setAction(ACTION_STOP))
        }
    }
}
