package com.maslul.app.data

import java.time.Duration
import java.time.Instant

/** "Wake me before my stop": an alarm on a long ride, in time to wake up and get off. */
object WakeUp {
    /** Rides at least this long are ones to doze off on. */
    val LONG_RIDE: Duration = Duration.ofMinutes(15)

    /** Rung this many stops before getting off (by where the phone is)... */
    const val STOPS_BEFORE = 2

    /** ...or this long before (by the live or timetable time), whichever comes first. */
    val BEFORE: Duration = Duration.ofMinutes(4)

    /** Rings at most this long, unless stopped. */
    val RING: Duration = Duration.ofSeconds(90)

    fun worth(leg: Leg): Boolean = leg.mode.isTransit && leg.durationSec >= LONG_RIDE.seconds

    /** Whether [it] has a ride worth waking for. */
    fun worth(it: Itinerary): Boolean = it.legs.any(::worth)

    /** Whether it's time to wake, with [stopsLeft] still to go (null: not known) and getting off at [alightAt]. */
    fun due(stopsLeft: Int?, alightAt: Instant?, now: Instant): Boolean =
        (stopsLeft != null && stopsLeft <= STOPS_BEFORE) || (alightAt != null && !now.isBefore(alightAt.minus(BEFORE)))
}
