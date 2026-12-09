package com.maslul.app

import com.maslul.app.data.CalEvent
import com.maslul.app.data.Itinerary
import com.maslul.app.data.Leg
import com.maslul.app.data.NextEvent
import com.maslul.app.data.StopCall
import com.maslul.app.data.TransitMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant

class NextEventTest {
    private val now = Instant.parse("2026-12-09T10:00:00Z")
    private fun at(min: Long) = now.plusSeconds(min * 60)
    private fun ev(id: Long, inMin: Long, location: String = "Herzl 10, Ramat Gan", allDay: Boolean = false) =
        CalEvent(id, "Event $id", at(inMin), location, allDay)
    private val stop = StopCall(null, "a", null, 32.0, 34.8, null, null)
    private fun way(id: String, startMin: Long, endMin: Long, mode: TransitMode = TransitMode.BUS) =
        Itinerary(id, at(startMin), at(endMin), 0, listOf(Leg(mode, stop, stop, at(startMin), at(endMin), null, null, null, null, null,
            null, null, null, null, emptyList(), emptyList())))

    @Test
    fun aPlaceIsAnAddressNotALinkOrACall() {
        assertEquals("Herzl 10, Ramat Gan", NextEvent.place("Herzl 10, Ramat Gan"))
        assertEquals("עזריאלי, תל אביב", NextEvent.place("עזריאלי, תל אביב"))
        // The first line of a long one.
        assertEquals("Sourasky Medical Center", NextEvent.place("\nSourasky Medical Center,\nWeizmann 6, Tel Aviv"))
        assertNull(NextEvent.place(""))
        assertNull(NextEvent.place("  "))
        assertNull(NextEvent.place("https://zoom.us/j/123456"))
        assertNull(NextEvent.place("Microsoft Teams Meeting"))
        assertNull(NextEvent.place("meet.google.com/abc-defg-hij"))
        assertNull(NextEvent.place("Online"))
        assertNull(NextEvent.place("זום"))
        assertNull(NextEvent.place("+972 54-123-4567"))
        assertNull(NextEvent.place("ab"))
    }

    @Test
    fun theNextEventWithAPlaceWithinTwelveHours() {
        val events = listOf(
            ev(1, -30),                       // begun already
            ev(2, 20, location = "Zoom"),     // online
            ev(3, 40, allDay = true),         // all day: no time to be there
            ev(4, 90),
            ev(5, 60),
            ev(6, 13 * 60),                   // tomorrow morning
        )
        assertEquals(5L, NextEvent.pick(events, now)?.id)
        assertNull(NextEvent.pick(listOf(ev(6, 13 * 60), ev(2, 20, location = "")), now))
        assertNull(NextEvent.pick(emptyList(), now))
    }

    @Test
    fun beThereFiveMinutesEarly() {
        assertEquals(at(55), NextEvent.arriveBy(ev(1, 60)))
    }

    @Test
    fun theWayThatLeavesLastAndStillGetsThereOnTime() {
        val ways = listOf(way("early", 5, 40), way("last", 20, 54), way("late", 30, 62), way("same-start-slower", 20, 55))
        assertEquals("last", NextEvent.way(ways, at(55), now)?.id)
        // Walking may be it.
        assertEquals("walk", NextEvent.way(listOf(way("late", 30, 62), way("walk", 25, 50, TransitMode.WALK)), at(55), now)?.id)
        assertNull(NextEvent.way(listOf(way("late", 30, 62)), at(55), now))
        // Arriving by a time, the planner offers ways that left already: not those.
        assertNull(NextEvent.way(listOf(way("gone", -20, 10)), at(15), now))
        assertEquals("now", NextEvent.way(listOf(way("gone", -20, 10), way("now", 0, 14)), at(15), now.plusSeconds(20))?.id)
    }

    @Test
    fun minutesToLeave() {
        assertEquals(12L, NextEvent.minutesToLeave(way("a", 12, 40), now))
        assertEquals(0L, NextEvent.minutesToLeave(way("a", 0, 40), now.plusSeconds(20)))
        assertEquals(-1L, NextEvent.minutesToLeave(way("a", 0, 40), now.plusSeconds(30)))
    }
}
