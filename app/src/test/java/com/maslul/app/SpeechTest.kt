package com.maslul.app

import com.maslul.app.data.GeoPoint
import com.maslul.app.data.Itinerary
import com.maslul.app.data.Leg
import com.maslul.app.data.StopCall
import com.maslul.app.data.TransitMode
import com.maslul.app.live.GuideState
import com.maslul.app.live.Speech
import com.maslul.app.live.TripGuide
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant

class SpeechTest {
    private val kmLat = 1000.0 / 111_195.0
    private fun pt(km: Double) = GeoPoint(32.0 + km * kmLat, 34.8)
    private val t0 = Instant.parse("2026-09-27T18:00:00Z")
    private fun call(name: String, km: Double, sec: Long) =
        StopCall("s$name", name, null, pt(km).lat, pt(km).lon, t0.plusSeconds(sec), t0.plusSeconds(sec))

    // Walk 300 m to stop A, then a bus A → E with stops every km (as in TripGuideTest).
    private val walk = Leg(
        TransitMode.WALK, StopCall(null, "", null, pt(-0.3).lat, pt(-0.3).lon, null, null), call("A", 0.0, 240),
        t0, t0.plusSeconds(240), 300.0, null, null, null, null, null, null, null, null, emptyList(), listOf(pt(-0.3), pt(0.0)),
    )
    private val bus = Leg(
        TransitMode.BUS, call("A", 0.0, 300), call("E", 4.0, 780), t0.plusSeconds(300), t0.plusSeconds(780), null,
        "E", "5", null, null, null, "Dan", "t", "il-Israel-MOT_1",
        listOf(call("B", 1.0, 420), call("C", 2.0, 540), call("D", 3.0, 660)), listOf(pt(0.0), pt(4.0)),
    )
    private val itin = Itinerary("x", t0, t0.plusSeconds(780), 0, listOf(walk, bus))

    /** Follows the trip through [points] (km along, seconds), saying what changes. */
    private fun ride(vararg points: Pair<Double, Long>): List<String?> {
        val g = TripGuide(itin, "Home")
        var before: GuideState? = null
        return points.map { (km, sec) ->
            val now = g.update(pt(km), t0.plusSeconds(sec), emptyMap())
            Speech.say(before, now).also { before = now }
        }
    }

    @Test
    fun eachNextStopOnceThenWhenToGetOff() {
        assertEquals(
            listOf(
                "Bus 5 in 2 min",                    // walking to A, the bus near: the board alert
                "Next stop: B",                      // on board
                null,                                // still before B
                "Next stop: C",                      // passed B
                "Next stop: D",
                "Get off at the next stop, E",       // passed D
                null,
                "You've arrived",
            ),
            ride(-0.1 to 180, 0.3 to 330, 0.6 to 380, 1.2 to 430, 2.2 to 550, 3.2 to 680, 3.5 to 720, 3.995 to 780),
        )
    }

    @Test
    fun theGuideKnowsTheNextStop() {
        val g = TripGuide(itin, "Home")
        assertNull(g.update(pt(-0.2), t0, emptyMap()).nextStop)
        assertEquals("B", g.update(pt(0.5), t0.plusSeconds(360), emptyMap()).nextStop)
        assertEquals("D", g.update(pt(2.5), t0.plusSeconds(600), emptyMap()).nextStop)
        assertEquals("E", g.update(pt(3.3), t0.plusSeconds(700), emptyMap()).nextStop)
    }

    @Test
    fun startedMidRideSaysTheNextStopAtOnce() {
        val g = TripGuide(itin, "Home")
        assertEquals("Next stop: C", Speech.say(null, g.update(pt(1.5), t0.plusSeconds(480), emptyMap())))
    }
}
