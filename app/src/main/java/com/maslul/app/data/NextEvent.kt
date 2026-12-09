package com.maslul.app.data

import java.time.Duration
import java.time.Instant

/** An event in the phone's calendar. */
data class CalEvent(val id: Long, val title: String, val start: Instant, val location: String, val allDay: Boolean = false)

/** When to leave for the next event in the calendar that has a place to go to. */
object NextEvent {
    /** Events up to this far ahead: today's and tonight's. */
    val AHEAD: Duration = Duration.ofHours(12)

    /** Getting there this early, to find the door. */
    val EARLY: Duration = Duration.ofMinutes(5)

    /** Already there: no way to take. */
    const val THERE_M = 300.0

    // Places that aren't: a call, a link, "online".
    private val ONLINE = Regex(
        """https?://|www\.|\.(com|co\.il|org|net)\b|zoom|teams|meet\.google|google meet|webex|skype|whatsapp|online|virtual|""" +
            "אונליין|זום|וירטואלי|טלפוני|онлайн|зум",
        RegexOption.IGNORE_CASE,
    )
    private val PHONE = Regex("""^[+\d][\d\s()-]{6,}$""")

    /** The place to look up for [location], as written in the event; null when it isn't one (blank, a link, a call). */
    fun place(location: String): String? {
        val text = location.lines().firstOrNull { it.isNotBlank() }?.trim()?.trimEnd(',', ';') ?: return null
        if (text.length < 3 || ONLINE.containsMatchIn(location) || PHONE.matches(text)) return null
        return text
    }

    /** The next event of [events] after [now] and within [AHEAD] that has a place: not all-day, not online. */
    fun pick(events: List<CalEvent>, now: Instant): CalEvent? =
        events.filter { !it.allDay && it.start.isAfter(now) && !it.start.isAfter(now.plus(AHEAD)) && place(it.location) != null }
            .minByOrNull { it.start }

    /** When to be there for [e]. */
    fun arriveBy(e: CalEvent): Instant = e.start.minus(EARLY)

    /**
     * Of the ways [found] (by bus or train, or on foot), the one that leaves last and still gets
     * there by [by], not gone by [now] (arriving by a time, the planner offers ways that have left);
     * null when none does.
     */
    fun way(found: List<Itinerary>, by: Instant, now: Instant): Itinerary? =
        found.filter { !it.end.isAfter(by) && !it.start.isBefore(now.minusSeconds(30)) }
            .maxWithOrNull(compareBy<Itinerary> { it.start }.thenBy { -it.durationSec })

    /** Minutes until leaving on [way] at [now], to the nearest: 0 is now (up to half a minute after), negative is late. */
    fun minutesToLeave(way: Itinerary, now: Instant): Long = Math.floorDiv(way.start.epochSecond - now.epochSecond + 29, 60L)
}
