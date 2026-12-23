package com.maslul.app.data

import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.LocalTime

/**
 * The last way there today: when the buses stop for the night, or on Friday for Shabbat. Found by
 * asking for ways that get there by [serviceEnd], then checking nothing leaves later still (a night
 * bus that gets in after it).
 */
object LastWay {
    /** Said when the last way leaves within this of the time asked... */
    val SOON: Duration = Duration.ofHours(3)

    /** ...or any time that day when it leaves before this: Friday's, a holiday eve's, a quiet line's. */
    val EARLY: LocalTime = LocalTime.of(20, 0)

    /** The night's quiet hour, 04:00 Israel time, after [at]: leaving before then is leaving today. */
    fun serviceEnd(at: Instant): Instant {
        val local = at.atZone(IsraelZone)
        val end = local.toLocalDate().atTime(END).atZone(IsraelZone)
        return (if (local.toLocalTime() < END) end else end.plusDays(1)).toInstant()
    }

    /**
     * The longest a last way may take when the usual way takes [usualSec]: a way that takes far
     * longer (six buses round a city whose own have stopped for Shabbat) isn't one anyone takes.
     */
    fun longest(usualSec: Long): Long = usualSec * 3 / 2 + 20 * 60

    /** Of [found], the way by bus or train that leaves last, after [after] and before [end], taking at most [maxSec]. */
    fun latest(found: List<Itinerary>, after: Instant, end: Instant, maxSec: Long = Long.MAX_VALUE, home: Instant = Instant.MAX): Itinerary? =
        found.filter { it.firstTransit != null && !it.start.isBefore(after) && it.start.isBefore(end) && it.durationSec <= maxSec && !it.end.isAfter(home) }
            .maxByOrNull { it.start }

    /** Whether [last], the last way there, is worth saying when asked to leave at [asked]: soon, or early in the day. */
    fun worthSaying(last: Itinerary, asked: Instant): Boolean {
        if (last.start.isBefore(asked)) return false
        if (Duration.between(asked, last.start) <= SOON) return true
        val leaves = last.start.atZone(IsraelZone)
        return leaves.toLocalDate() == asked.atZone(IsraelZone).toLocalDate() && leaves.toLocalTime() < EARLY
    }

    /**
     * The last way there today after [asked], if worth saying: [plan] asks for ways (arriving by, or
     * leaving at, a time); the usual way takes [usualSec]. Null when it has gone already, is hours
     * off, or can't be found.
     */
    suspend fun find(asked: Instant, usualSec: Long, plan: suspend (time: Instant, arriveBy: Boolean) -> List<Itinerary>): Itinerary? =
        search(asked, usualSec, plan)?.takeIf { worthSaying(it, asked) }

    /** The last way today after [asked], however far off: see [find]. */
    private suspend fun search(
        asked: Instant, usualSec: Long, plan: suspend (time: Instant, arriveBy: Boolean) -> List<Itinerary>, home: Instant = Instant.MAX,
    ): Itinerary? {
        val end = serviceEnd(asked)
        val max = longest(usualSec)
        var last = latest(plan(end, true), asked, end, max, home)
        // A night bus leaving later may get in after the hour: look past the last one found (or the time asked).
        for (i in 1..LOOK_LATER) {
            val from = last?.start?.plusSeconds(60) ?: asked
            last = latest(plan(from, false), from, end, max, home) ?: break
        }
        return last
    }

    /** The way back home from an outing: the last one today, or that there's none left. */
    sealed interface Back {
        data class Last(val way: Itinerary) : Back
        data object None : Back
    }

    /** Going out (getting there at [arrive]) in the afternoon or evening: when the way back matters. */
    val OUTING: LocalTime = LocalTime.of(14, 0)

    /**
     * Whether [last], the last way back home, is worth saying to someone getting there at [arrive]:
     * out in the afternoon or evening, before Shabbat, or when it leaves soon after. Not on the way
     * to work in the morning, when it's hours off.
     */
    fun worthSayingBack(last: Itinerary, arrive: Instant): Boolean {
        if (last.start.isBefore(arrive)) return false
        val at = arrive.atZone(IsraelZone).toLocalTime()
        return beforeShabbat(last) || at >= OUTING || at < END || Duration.between(arrive, last.start) <= SOON
    }

    /**
     * The way back home from somewhere you get to at [arrive], if worth saying: [plan] asks for ways
     * home. [Back.None] when there's none left today (on Friday afternoon, or out past the last bus)
     * though the planner finds later ones; null when it can't tell, or it's nothing to mention.
     */
    suspend fun findBack(arrive: Instant, plan: suspend (time: Instant, arriveBy: Boolean) -> List<Itinerary>): Back? {
        val end = serviceEnd(arrive)
        // Home by an hour after the night's end: a way that crawls on through the night into the morning is the morning's.
        val home = end.plus(HOME_BY)
        val after = plan(arrive, false).filter { it.firstTransit != null && !it.start.isBefore(arrive) }
        if (after.isEmpty()) return null
        val tonight = after.filter { it.start.isBefore(end) && !it.end.isAfter(home) }
        if (tonight.isEmpty()) {
            // Only later ones (tomorrow's, after Shabbat): no way back today. Not said at night, when it's plain.
            val at = arrive.atZone(IsraelZone).toLocalTime()
            return Back.None.takeIf { at >= NOON }
        }
        val last = search(arrive, tonight.minOf { it.durationSec }, plan, home) ?: return null
        return Back.Last(last).takeIf { worthSayingBack(last, arrive) }
    }

    /** Whether [last] is Friday afternoon's: the buses stop for Shabbat, not for the night. */
    fun beforeShabbat(last: Itinerary): Boolean =
        last.start.atZone(IsraelZone).let { it.dayOfWeek == DayOfWeek.FRIDAY && it.hour >= 12 }

    private val END: LocalTime = LocalTime.of(4, 0)
    private val NOON: LocalTime = LocalTime.of(12, 0)
    private val HOME_BY: Duration = Duration.ofHours(1)
    private const val LOOK_LATER = 2
}
