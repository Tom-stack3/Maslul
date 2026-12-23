package com.maslul.app

import com.maslul.app.data.GeoPoint
import com.maslul.app.data.Itinerary
import com.maslul.app.data.Leg
import com.maslul.app.data.StopCall
import com.maslul.app.data.TransitMode
import com.maslul.app.data.WakeUp
import com.maslul.app.live.TripGuide
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class WakeUpTest {
    private val kmLat = 1000.0 / 111_195.0
    private fun pt(km: Double) = GeoPoint(32.0 + km * kmLat, 34.8)
    private val t0 = Instant.parse("2026-12-09T20:00:00Z")
    private fun min(m: Long) = t0.plusSeconds(m * 60)
    private fun call(name: String, km: Double, m: Long) = StopCall("s$name", name, null, pt(km).lat, pt(km).lon, min(m), min(m))

    // A 40-minute bus with a stop every 5 km, every 5 minutes: A (0) … I (40 km, at 40 min).
    private val names = "ABCDEFGHI"
    private val bus = Leg(
        TransitMode.BUS, call("A", 0.0, 0), call("I", 40.0, 40), min(0), min(40), null, "I", "480", null, null, null, "Egged", "t",
        "il-Israel-MOT_1", (1..7).map { call(names[it].toString(), it * 5.0, it * 5L) }, listOf(pt(0.0), pt(40.0)),
    )
    private val itin = Itinerary("x", min(0), min(40), 0, listOf(bus))
    private fun walk(m: Long) = Leg(TransitMode.WALK, call("A", 0.0, 0), call("B", 1.0, m), min(0), min(m), 900.0, null, null, null,
        null, null, null, null, null, emptyList(), emptyList())

    @Test
    fun onlyALongRideIsWorthWakingFor() {
        assertTrue(WakeUp.worth(bus))
        assertTrue(WakeUp.worth(itin))
        val short = bus.copy(end = min(12))
        assertFalse(WakeUp.worth(short))
        // A long walk isn't a ride to sleep on.
        assertFalse(WakeUp.worth(walk(30)))
        assertFalse(WakeUp.worth(Itinerary("w", min(0), min(30), 0, listOf(walk(30)))))
    }

    @Test
    fun twoStopsOrFourMinutesBeforeWhicheverFirst() {
        assertFalse(WakeUp.due(5, min(40), min(20)))
        assertTrue(WakeUp.due(2, min(40), min(20)))
        assertTrue(WakeUp.due(0, null, min(20)))
        // By the clock, stops not known (no location).
        assertFalse(WakeUp.due(null, min(40), min(35)))
        assertTrue(WakeUp.due(null, min(40), min(36)))
        assertTrue(WakeUp.due(9, min(40), min(37)))
        assertFalse(WakeUp.due(null, null, min(39)))
    }

    @Test
    fun theGuideSaysHowManyStopsAndWhenToGetOff() {
        val g = TripGuide(itin, "Home")
        // At 12 km, 12 minutes in: D, E, F, G, H, I still to come.
        val s = g.update(pt(12.0), min(12), emptyMap())
        assertEquals(6, s.stopsLeft)
        assertEquals(min(40), s.alightAt)
        assertFalse(WakeUp.due(s.stopsLeft, s.alightAt, min(12)))
        // At 31 km: H and I left, two stops: wake up.
        val near = g.update(pt(31.0), min(31), emptyMap())
        assertEquals(2, near.stopsLeft)
        assertTrue(WakeUp.due(near.stopsLeft, near.alightAt, min(31)))
    }

    @Test
    fun withoutLocationTheTimetableSays() {
        val g = TripGuide(itin, "Home")
        val s = g.update(null, min(26), emptyMap())
        // G at 30, H at 35, I at 40: the stops still due by the timetable. Not yet.
        assertEquals(3, s.stopsLeft)
        assertFalse(WakeUp.due(s.stopsLeft, s.alightAt, min(26)))
        val later = g.update(null, min(31), emptyMap())
        assertEquals(2, later.stopsLeft)
        assertTrue(WakeUp.due(later.stopsLeft, later.alightAt, min(31)))
        // Walking to the stop: nothing to wake for yet.
        assertNull(TripGuide(Itinerary("w", min(0), min(30), 0, listOf(walk(30), bus.copy(start = min(30), end = min(70)))), "Home")
            .update(null, min(5), emptyMap()).stopsLeft)
    }
}
