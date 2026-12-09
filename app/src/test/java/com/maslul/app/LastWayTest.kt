package com.maslul.app

import com.maslul.app.data.Itinerary
import com.maslul.app.data.LastWay
import com.maslul.app.data.Leg
import com.maslul.app.data.StopCall
import com.maslul.app.data.TransitMode
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.OffsetDateTime

class LastWayTest {
    /** The usual way there: an hour. */
    private val USUAL = 60 * 60L

    /** Israel time, as "2026-12-08T22:00" (a Tuesday; winter time, UTC+2). */
    private fun il(local: String) = OffsetDateTime.parse("$local:00+02:00").toInstant()
    private val stop = StopCall(null, "a", null, 32.0, 34.8, null, null)
    private fun leg(mode: TransitMode, start: Instant, min: Int) =
        Leg(mode, stop, stop, start, start.plusSeconds(min * 60L), null, null, null, null, null, null, null, null, null,
            emptyList(), emptyList())
    private fun bus(id: String, start: String, min: Int = 40) =
        Itinerary(id, il(start), il(start).plusSeconds(min * 60L), 0, listOf(leg(TransitMode.BUS, il(start), min)))
    private fun walk(id: String, start: String, min: Int) =
        Itinerary(id, il(start), il(start).plusSeconds(min * 60L), 0, listOf(leg(TransitMode.WALK, il(start), min)))

    /** A planner over a day's [ways], as Transitous answers: arriving by a time, the latest first; leaving at one, the next. */
    private class Planner(val ways: List<Itinerary>) {
        val asked = mutableListOf<Pair<Instant, Boolean>>()
        suspend fun plan(t: Instant, arriveBy: Boolean): List<Itinerary> {
            asked += t to arriveBy
            return if (arriveBy) ways.filter { !it.end.isAfter(t) }.sortedByDescending { it.end }.take(3)
            else ways.filter { !it.start.isBefore(t) }.sortedBy { it.start }.take(3)
        }
    }

    private fun find(asked: Instant, vararg ways: Itinerary) = runBlocking { LastWay.find(asked, USUAL, Planner(ways.toList())::plan) }

    @Test
    fun theServiceDayEndsAtFourInTheMorning() {
        assertEquals(il("2026-12-09T04:00"), LastWay.serviceEnd(il("2026-12-08T22:00")))
        assertEquals(il("2026-12-09T04:00"), LastWay.serviceEnd(il("2026-12-09T01:30")))
        assertEquals(il("2026-12-10T04:00"), LastWay.serviceEnd(il("2026-12-09T04:00")))
        assertEquals(il("2026-12-09T04:00"), LastWay.serviceEnd(il("2026-12-08T00:00").plusSeconds(86_399)))
    }

    @Test
    fun theServiceDayFollowsTheClocksWhenTheyChange() {
        // Summer time ends at 02:00 on 25 October 2026: 04:00 is then UTC+2, the evening before UTC+3.
        val evening = OffsetDateTime.parse("2026-10-24T22:00:00+03:00").toInstant()
        assertEquals(OffsetDateTime.parse("2026-10-25T04:00:00+02:00").toInstant(), LastWay.serviceEnd(evening))
    }

    @Test
    fun saysTheNightsLastWayWhenItLeavesWithinThreeHours() {
        val ways = arrayOf(bus("a", "2026-12-08T23:10"), bus("last", "2026-12-09T00:27"), bus("b", "2026-12-08T23:45"),
            bus("morning", "2026-12-09T05:10"))
        assertEquals("last", find(il("2026-12-08T22:00"), *ways)?.id)
        // In the afternoon it's hours off: nothing to say.
        assertNull(find(il("2026-12-08T17:00"), *ways))
        // Already gone: the search shows tomorrow's ways, and says so by their day.
        assertNull(find(il("2026-12-09T01:00"), *ways))
    }

    @Test
    fun aNightBusThatGetsInAfterFourIsStillTheLast() {
        // Arriving by 04:00 finds the 00:27; the 03:30 gets in at 04:20, so only looking later finds it.
        val ways = arrayOf(bus("midnight", "2026-12-09T00:27"), bus("night", "2026-12-09T03:30", 50))
        val p = Planner(ways.toList())
        val last = runBlocking { LastWay.find(il("2026-12-09T01:00"), USUAL, p::plan) }
        assertEquals("night", last?.id)
        assertEquals(il("2026-12-09T04:00") to true, p.asked.first())
        // The 00:27 had gone by 01:00: it looks on from then.
        assertEquals(il("2026-12-09T01:00") to false, p.asked[1])
    }

    @Test
    fun aNightBusLeavingAfterTheOneFoundIsTheLast() {
        // A 90-minute trip: 23:30 gets in at 01:00; the 01:50 night bus, slower, at 04:10, after the hour.
        val ways = arrayOf(bus("evening", "2026-12-08T23:30", 90), bus("night", "2026-12-09T01:50", 140))
        val p = Planner(ways.toList())
        assertEquals("night", runBlocking { LastWay.find(il("2026-12-08T23:00"), 90 * 60L, p::plan) }?.id)
        assertEquals(il("2026-12-08T23:31") to false, p.asked[1])
    }

    @Test
    fun aRoundaboutWayIsNoLastWay() {
        // Friday: the usual 480 at 15:49, then a six-bus way at 16:43 on lines that run into Shabbat, 4 hours long.
        val roundabout = Itinerary("roundabout", il("2026-12-11T16:43"), il("2026-12-11T20:45"), 5,
            (0 until 6).map { leg(TransitMode.BUS, il("2026-12-11T16:43").plusSeconds(it * 40 * 60L), 40) })
        assertEquals("480", find(il("2026-12-11T08:00"), bus("480", "2026-12-11T15:49", 64), roundabout)?.id)
        // Up to half as long again and 20 minutes more still counts: a slower last bus is still the last bus.
        assertEquals(110 * 60L, LastWay.longest(60 * 60L))
        assertEquals("slow", find(il("2026-12-08T22:00"), bus("slow", "2026-12-08T23:30", 110))?.id)
        assertNull(find(il("2026-12-08T22:00"), bus("slower", "2026-12-08T23:30", 111)))
    }

    @Test
    fun theMorningsFirstBusIsNotTonightsLast() {
        val ways = arrayOf(bus("last", "2026-12-08T23:30"), bus("first", "2026-12-09T04:45"))
        assertEquals("last", find(il("2026-12-08T22:00"), *ways)?.id)
    }

    @Test
    fun onFridayItsSaidAllDay() {
        val last = find(il("2026-12-11T08:00"), bus("early", "2026-12-11T14:10"), bus("last", "2026-12-11T15:49"))
        assertEquals("last", last?.id)
        assertTrue(LastWay.beforeShabbat(last!!))
        // A Thursday night's last bus is just the night's.
        val thursday = find(il("2026-12-10T21:00"), bus("t", "2026-12-10T23:30"))
        assertEquals("t", thursday?.id)
        assertFalse(LastWay.beforeShabbat(thursday!!))
        // Friday evening, after the last one: nothing until Saturday night.
        assertNull(find(il("2026-12-11T18:00"), bus("last", "2026-12-11T15:49"), bus("motzash", "2026-12-12T19:30")))
    }

    @Test
    fun aLineThatStopsEarlyIsSaidAllDay() {
        // A village's last bus at 17:15, asked at 08:00 on a Tuesday (or a holiday eve's at 14:00).
        assertEquals("village", find(il("2026-12-08T08:00"), bus("village", "2026-12-08T17:15"))?.id)
        // One running until 21:00 isn't worth saying in the morning.
        assertNull(find(il("2026-12-08T08:00"), bus("town", "2026-12-08T21:00")))
        assertFalse(LastWay.beforeShabbat(bus("village", "2026-12-08T17:15")))
    }

    @Test
    fun onlyBusesAndTrainsCount() {
        // A walk all the way isn't a last bus, even when it's later.
        assertEquals("bus", find(il("2026-12-08T22:00"), walk("walk", "2026-12-08T23:50", 90), bus("bus", "2026-12-08T23:00"))?.id)
        assertNull(find(il("2026-12-08T22:00"), walk("walk", "2026-12-08T23:50", 90)))
    }

    @Test
    fun nothingAtAllIsNothingToSay() {
        assertNull(find(il("2026-12-08T22:00")))
    }

    @Test
    fun aFailedLookupIsTheCallersToCatch() {
        val failed = runCatching { runBlocking { LastWay.find(il("2026-12-08T22:00"), USUAL) { _, _ -> throw java.io.IOException("offline") } } }
        assertTrue(failed.exceptionOrNull() is java.io.IOException)
    }

    private fun back(arrive: Instant, vararg ways: Itinerary) = runBlocking { LastWay.findBack(arrive, Planner(ways.toList())::plan) }

    @Test
    fun anEveningOutSaysTheLastWayBackHome() {
        // Getting there at 19:30 on a Tuesday: the last bus home tonight is at 00:15.
        val ways = arrayOf(bus("a", "2026-12-08T20:00"), bus("b", "2026-12-08T22:30"), bus("last", "2026-12-09T00:15"),
            bus("morning", "2026-12-09T05:30"))
        assertEquals(LastWay.Back.Last(ways[2]), back(il("2026-12-08T19:30"), *ways))
        // Also in the afternoon, when you plan the evening.
        assertEquals(LastWay.Back.Last(ways[2]), back(il("2026-12-08T14:00"), *ways))
    }

    @Test
    fun notOnTheWayToWorkInTheMorning() {
        val ways = arrayOf(bus("a", "2026-12-08T09:00"), bus("last", "2026-12-09T00:15"))
        assertNull(back(il("2026-12-08T08:30"), *ways))
        // Unless it leaves soon after all (a quiet line that stops at noon).
        val quiet = arrayOf(bus("a", "2026-12-08T09:00"), bus("last", "2026-12-08T11:00"), bus("next", "2026-12-09T09:00"))
        assertEquals(LastWay.Back.Last(quiet[1]), back(il("2026-12-08T08:30"), *quiet))
    }

    @Test
    fun fridayMorningSaysTheLastWayBackBeforeShabbat() {
        // Friday 11 December 2026, getting there at 10:00; the buses stop at 16:00 till Saturday night.
        val ways = arrayOf(bus("a", "2026-12-11T12:00"), bus("last", "2026-12-11T15:40"), bus("sat", "2026-12-12T19:30"))
        val b = back(il("2026-12-11T10:00"), *ways)
        assertEquals(LastWay.Back.Last(ways[1]), b)
        assertTrue(LastWay.beforeShabbat((b as LastWay.Back.Last).way))
    }

    @Test
    fun outPastTheLastBusThereIsNoWayBackToday() {
        // Friday 17:00: nothing home until Saturday night.
        val ways = arrayOf(bus("gone", "2026-12-11T15:40"), bus("sat", "2026-12-12T19:30"))
        assertEquals(LastWay.Back.None, back(il("2026-12-11T17:00"), *ways))
        // The planner finds nothing at all (no route): it can't tell, so says nothing.
        assertNull(back(il("2026-12-11T17:00")))
        // At 02:00, after the night's last bus, it's plain: nothing said.
        val night = arrayOf(bus("morning", "2026-12-09T05:30"))
        assertNull(back(il("2026-12-09T02:00"), *night))
    }

    @Test
    fun aWayBackOnFootOnlyIsNoWayBack() {
        // Only walking home tonight (the planner offers it): the buses are tomorrow's.
        val ways = arrayOf(walk("walk", "2026-12-08T20:00", 70), bus("morning", "2026-12-09T05:30"))
        assertEquals(LastWay.Back.None, back(il("2026-12-08T20:00"), *ways))
    }

    @Test
    fun theLastWayBackMayLeaveRightAsYouGetThere() {
        val ways = arrayOf(bus("last", "2026-12-11T15:35"), bus("sat", "2026-12-12T19:30"))
        assertEquals(LastWay.Back.Last(ways[0]), back(il("2026-12-11T15:30"), *ways))
    }

    @Test
    fun aWayBackThatGetsInInTheMorningIsntTonights() {
        // Haifa, a weekday evening: a night train way at 03:54 gets home at 06:17. The 23:10 is tonight's last.
        val ways = arrayOf(bus("a", "2026-12-08T22:00", 110), bus("last", "2026-12-08T23:10", 110),
            bus("overnight", "2026-12-09T03:54", 143), bus("morning", "2026-12-09T05:00", 110))
        assertEquals(LastWay.Back.Last(ways[1]), back(il("2026-12-08T20:00"), *ways))
        // A night bus home by 05:00 still counts.
        val night = arrayOf(bus("a", "2026-12-08T22:00", 60), bus("night", "2026-12-09T03:30", 80))
        assertEquals(LastWay.Back.Last(night[1]), back(il("2026-12-08T20:00"), *night))
    }
}
