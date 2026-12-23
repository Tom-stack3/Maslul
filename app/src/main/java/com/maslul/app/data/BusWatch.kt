package com.maslul.app.data

import kotlinx.serialization.Serializable
import java.time.Instant

/**
 * "Tell me when it's close": one bus (a trip) at one stop, and how many minutes before it gets there
 * to say so. Followed with its live arrival time where it's tracked, else the timetable.
 */
@Serializable
data class BusWatch(
    val tripId: String,
    val stopId: String,
    val stopName: String,
    val line: String,
    val mode: TransitMode,
    val headsign: String,
    val leadMin: Int,
    /** The timetable time at the stop, in epoch seconds. */
    val scheduled: Long,
) {
    val key get() = "$tripId@$stopId"

    sealed interface Decision {
        /** Not yet: look again in [checkInSec]. */
        data class Wait(val eta: Instant, val checkInSec: Long) : Decision
        /** Say so now: it's [eta] away (live or not). */
        data class Now(val eta: Instant) : Decision
        /** Gone past, or no longer running: stop watching. */
        data object Over : Decision
    }

    companion object {
        /** The choices of how long before, in minutes. */
        val LEADS = listOf(2, 5, 10, 15)
        const val DEFAULT_LEAD = 5
        /** Only a bus this soon can be watched: a phone held awake for longer isn't worth it. */
        const val MAX_AHEAD_SEC = 90 * 60L
        /** A bus not seen this long after its time is taken to be gone. */
        const val GONE_AFTER_SEC = 3 * 60L
        const val FAST_CHECK_SEC = 30L
        const val SLOW_CHECK_SEC = 120L
        /** Further than this from its lead time, checks come slowly. */
        const val FAR_SEC = 15 * 60L

        fun of(d: Departure, leadMin: Int) = BusWatch(
            tripId = d.tripId, stopId = d.stop.stopId ?: "", stopName = d.stop.name, line = d.lineLabel,
            mode = d.mode, headsign = d.headsign, leadMin = leadMin, scheduled = d.scheduled.epochSecond,
        )

        /** Boarding [leg] (a ride with a trip) where it sets off. */
        fun of(leg: Leg, leadMin: Int) = BusWatch(
            tripId = leg.tripId ?: "", stopId = leg.from.stopId ?: "", stopName = leg.from.name, line = leg.lineLabel,
            mode = leg.mode, headsign = leg.headsign ?: "", leadMin = leadMin, scheduled = leg.start.epochSecond,
        )

        /** The leads that still make sense for a bus [eta] away: those it isn't already within, or the shortest. */
        fun leadsFor(eta: Instant, now: Instant): List<Int> =
            LEADS.filter { eta.epochSecond - now.epochSecond > it * 60L }.ifEmpty { listOf(LEADS.first()) }
    }

    /**
     * What to do at [now], with the bus's time at the stop [eta] (live, else the timetable; null when it's
     * no longer on the stop's board).
     */
    fun decide(eta: Instant?, now: Instant): Decision {
        val at = eta ?: Instant.ofEpochSecond(scheduled)
        val left = at.epochSecond - now.epochSecond
        // Well past its time (live, or the timetable once off the board): it's gone.
        if (left < -GONE_AFTER_SEC) return Decision.Over
        if (left <= leadMin * 60L) return Decision.Now(at)
        val toLead = left - leadMin * 60L
        val check = if (toLead > FAR_SEC) SLOW_CHECK_SEC else FAST_CHECK_SEC
        return Decision.Wait(at, check.coerceAtMost(toLead.coerceAtLeast(5)))
    }
}
