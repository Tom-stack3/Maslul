package com.maslul.app

import com.maslul.app.data.AppJson
import com.maslul.app.data.BusWatch
import com.maslul.app.data.BusWatch.Decision
import com.maslul.app.data.Departure
import com.maslul.app.data.StopCall
import com.maslul.app.data.TransitMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class BusWatchTest {
    private val now = Instant.parse("2026-12-09T08:00:00Z")
    private fun at(min: Double) = now.plusSeconds((min * 60).toLong())
    private fun watch(lead: Int = 5, scheduledMin: Double = 12.0) =
        BusWatch("trip1", "stop1", "Dizengoff Center", "18", TransitMode.BUS, "Bat Yam", lead, at(scheduledMin).epochSecond)

    @Test
    fun waitsSlowlyWhenFarAndQuicklyWhenNear() {
        // 40 min away, 5 before: 35 to go, checked every two minutes.
        assertEquals(Decision.Wait(at(40.0), BusWatch.SLOW_CHECK_SEC), watch().decide(at(40.0), now))
        // 12 min away: 7 to go, every half a minute.
        assertEquals(Decision.Wait(at(12.0), BusWatch.FAST_CHECK_SEC), watch().decide(at(12.0), now))
        // 5 min 20 s away: the next look comes as it gets within 5, not 30 s later.
        assertEquals(Decision.Wait(at(5 + 20 / 60.0), 20), watch().decide(at(5 + 20 / 60.0), now))
    }

    @Test
    fun saysSoWithinTheLead() {
        assertEquals(Decision.Now(at(5.0)), watch().decide(at(5.0), now))
        assertEquals(Decision.Now(at(1.0)), watch().decide(at(1.0), now))
        assertEquals(Decision.Now(at(9.0)), watch(lead = 10).decide(at(9.0), now))
        // Arriving now, or just a moment late, still says so.
        assertEquals(Decision.Now(at(-1.0)), watch().decide(at(-1.0), now))
    }

    @Test
    fun aLateBusIsFollowedByItsLiveTime() {
        // Due at 12 by the timetable, but live at 20: not yet, and the timetable doesn't fire it.
        val w = watch(scheduledMin = 6.0)
        assertTrue(w.decide(at(20.0), now) is Decision.Wait)
    }

    @Test
    fun offTheBoardItKeepsToTheTimetableThenGivesUp() {
        // Not on the board yet (over an hour away): its timetable time.
        assertEquals(Decision.Wait(at(12.0), BusWatch.FAST_CHECK_SEC), watch().decide(null, now))
        assertEquals(Decision.Now(at(4.0)), watch(scheduledMin = 4.0).decide(null, now))
        // Gone well past its time.
        assertEquals(Decision.Over, watch(scheduledMin = -4.0).decide(null, now))
        assertEquals(Decision.Over, watch().decide(at(-3.5), now))
    }

    @Test
    fun onlyLeadsItIsntAlreadyWithin() {
        assertEquals(listOf(2, 5, 10, 15), BusWatch.leadsFor(at(20.0), now))
        assertEquals(listOf(2, 5, 10), BusWatch.leadsFor(at(15.0), now))
        assertEquals(listOf(2, 5), BusWatch.leadsFor(at(8.0), now))
        assertEquals(listOf(2), BusWatch.leadsFor(at(3.0), now))
        // Already here: the shortest, which says so at once.
        assertEquals(listOf(2), BusWatch.leadsFor(at(1.0), now))
    }

    @Test
    fun fromADepartureAndBack() {
        val d = Departure("trip9", "r1", TransitMode.BUS, "480", "Jerusalem", "Egged", null, at(7.0),
            StopCall("s1", "Arlozorov Terminal", "123", 32.08, 34.79, null, at(7.0)))
        val w = BusWatch.of(d, 5)
        assertEquals("trip9@s1", w.key)
        assertEquals(at(7.0).epochSecond, w.scheduled)
        assertEquals("Arlozorov Terminal", w.stopName)
        // Kept as JSON as is.
        assertEquals(w, AppJson.decodeFromString<BusWatch>(AppJson.encodeToString(BusWatch.serializer(), w)))
    }
}
