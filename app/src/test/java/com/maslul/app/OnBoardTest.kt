package com.maslul.app

import com.maslul.app.data.Departure
import com.maslul.app.data.GeoPoint
import com.maslul.app.data.LineRoute
import com.maslul.app.data.Motion
import com.maslul.app.data.OnBoard
import com.maslul.app.data.StopCall
import com.maslul.app.data.TransitMode
import com.maslul.app.data.TripTimeline
import com.maslul.app.data.Vehicle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class OnBoardTest {
    private val now = Instant.parse("2026-10-05T07:30:00Z")
    private fun at(min: Int) = now.plusSeconds(min * 60L)
    private fun p(km: Double) = GeoPoint(32.0 + km / 111.195, 34.8)

    /** Stops every 1 km northward, one minute apart, starting at minute [first]. */
    private fun calls(first: Int, n: Int = 6) = (0 until n).map { i ->
        StopCall("s$i", "Stop $i", "$i", p(i.toDouble()).lat, 34.8, at(first + i), at(first + i))
    }

    private fun timeline(c: List<StopCall>) = TripTimeline(c.map { it.point }, LongArray(c.size) { it * 60L }, c.map { it.point })

    @Test
    fun nextStopIsTheOneAheadOfWhereYouAre() {
        val c = calls(-3)
        // 2.4 km along: past stop 2, so stop 3 is next — whatever the timetable says.
        assertEquals(3, OnBoard.nextStop(c, timeline(c), p(2.4), null, now))
        // Pulling in to a stop counts as there: plan from the one after.
        assertEquals(3, OnBoard.nextStop(c, timeline(c), p(1.99), null, now))
        assertEquals(2, OnBoard.nextStop(c, timeline(c), p(1.9), null, now))
    }

    @Test
    fun withoutAFixOnTheRouteItFallsBackToTheTimetable() {
        val c = calls(-3)
        // Far off the route (a bad fix): by time, stops 0–3 are due by now, so stop 4 is next.
        assertEquals(4, OnBoard.nextStop(c, timeline(c), GeoPoint(31.0, 35.5), null, now))
        assertEquals(4, OnBoard.nextStop(c, null, null, null, now))
        // After the last stop's time, the last stop.
        assertEquals(5, OnBoard.nextStop(c, null, null, null, at(30)))
    }

    private fun vehicle(km: Double, line: String = "100", journey: String = "1001", ageSec: Long = 30) = Vehicle(
        line, journey, Instant.parse("2026-10-05T07:00:00Z"), p(km).lat, p(km).lon, null, null, now.minusSeconds(ageSec), null, null, "v$journey",
    )

    private fun departure(trip: String, line: String, scheduled: Instant, stopKm: Double = 0.2) = Departure(
        tripId = trip, routeId = "il-Israel-MOT_$line", mode = TransitMode.BUS, lineLabel = line, headsign = "Haifa", agency = null,
        routeColor = null, scheduled = scheduled, stop = StopCall("x", "Here", null, p(stopKm).lat, 34.8, null, scheduled),
    )

    @Test
    fun aRideTrackedFarAwayIsntYours() {
        val trip = "20261005_10:00_il-Israel-MOT_1001_051026"
        val far = mapOf("100" to listOf(vehicle(20.0)))
        val near = mapOf("100" to listOf(vehicle(0.3)))
        assertTrue(OnBoard.fromDepartures(p(0.0), listOf(200.0 to departure(trip, "100", at(-2))), far, now).isEmpty())
        val c = OnBoard.fromDepartures(p(0.0), listOf(200.0 to departure(trip, "100", at(-2))), near, now).single()
        assertTrue(c.live)
        assertEquals(300.0, c.distanceM, 5.0)
    }

    @Test
    fun timetableRidesMustBeDueAroundNow() {
        val deps = listOf(
            200.0 to departure("20261005_10:00_il-Israel-MOT_1_051026", "7", at(-5)),
            200.0 to departure("20261005_10:00_il-Israel-MOT_2_051026", "8", at(-60)),
            200.0 to departure("20261005_10:00_il-Israel-MOT_3_051026", "9", at(40)),
            1500.0 to departure("20261005_10:00_il-Israel-MOT_4_051026", "10", at(0)),
        )
        val out = OnBoard.fromDepartures(p(0.0), deps, emptyMap(), now)
        assertEquals(listOf("7"), out.map { it.lineLabel })
        assertNull(out.single().vehicle)
    }

    @Test
    fun liveVehiclesNearestFirstThenTheTimetable() {
        val deps = listOf(
            100.0 to departure("20261005_10:00_il-Israel-MOT_1_051026", "7", at(0)),
            300.0 to departure("20261005_10:00_il-Israel-MOT_1001_051026", "100", at(-1)),
        )
        val ranked = OnBoard.rank(OnBoard.fromDepartures(p(0.0), deps, mapOf("100" to listOf(vehicle(0.4))), now), now)
        assertEquals(listOf("100", "7"), ranked.map { it.lineLabel })
    }

    @Test
    fun oldPositionsReachFurther() {
        // A position two minutes old may be a kilometre and a half behind the bus you're on.
        val fresh = vehicle(0.0, ageSec = 10)
        val old = vehicle(0.0, ageSec = 120)
        assertTrue(OnBoard.reach(old, now) > OnBoard.reach(fresh, now) + 1000)
        val byLine = mapOf("1" to listOf(vehicle(1.5, "1", "a", ageSec = 120)), "2" to listOf(vehicle(1.5, "2", "b", ageSec = 5)))
        assertEquals(listOf("1"), OnBoard.nearVehicles(p(0.0), byLine, now).map { it.lineRef })
    }

    @Test
    fun triesEveryStopLeftOnAShortRideAndASpreadOnALongOne() {
        val short = calls(0, 8)
        assertEquals(listOf(3, 4, 5, 6, 7), OnBoard.alightStops(short, 2, p(100.0)))
        val long = calls(0, 40)
        val picks = OnBoard.alightStops(long, 1, p(23.2))
        assertTrue(picks.size <= 12)
        assertTrue(23 in picks)
        assertEquals(39, picks.last())
        assertTrue(picks.all { it > 1 })
    }

    @Test
    fun stayingOnIsTheTripBetweenTwoOfItsStops() {
        val c = calls(0, 6)
        val trip = com.maslul.app.data.Leg(TransitMode.BUS, c.first(), c.last(), at(0), at(5), null, "Haifa", "480", null, null, null,
            null, "trip-480", null, c.subList(1, 5), c.map { it.point })
        val ride = OnBoard.ride(trip, c, timeline(c), 2, 4)
        assertEquals("Stop 2", ride.from.name)
        assertEquals("Stop 4", ride.to.name)
        assertEquals(at(2), ride.start)
        assertEquals(at(4), ride.end)
        assertEquals(listOf("Stop 3"), ride.intermediateStops.map { it.name })
        assertEquals("trip-480", ride.tripId)
        val itin = OnBoard.compose(ride, null)
        assertEquals(0, itin.transfers)
        assertEquals(at(4), itin.end)
    }

    @Test
    fun theBusIsAtLeastAsFarAsItsLastReport() {
        val c = calls(-3)
        val t = timeline(c)
        // Your fix matches just before stop 2; the bus last reported past stop 3.
        val progress = TripTimeline.Progress(vehicle(3.5), 3500.0, 0, 3, List(c.size) { null }, false)
        assertEquals(4, OnBoard.nextStop(c, t, p(1.5), progress, now))
        // And when your fix is the further one, it wins.
        assertEquals(5, OnBoard.nextStop(c, t, p(4.5), progress, now))
    }

    @Test
    fun aTrainSignedWithItsNumberHasNoDestination() {
        assertEquals("", OnBoard.placeName("785"))
        assertEquals("Haifa", OnBoard.placeName("Haifa"))
    }

    /** A light rail stopping at [stop], due at [due], whose next stop is [nextKm] along (north is +, south is −). */
    private fun tram(trip: String, headsign: String, due: Instant, nextKm: Double) = departure(trip, "1", due).copy(
        mode = TransitMode.LIGHT_RAIL, headsign = headsign,
        next = StopCall("n", "Next", null, p(0.2 + nextKm).lat, 34.8, null, due.plusSeconds(120)),
    )

    @Test
    fun ridesGoingTheOtherWayComeLast() {
        // Both directions stop here minutes apart; the one going south is due sooner.
        val south = "20261005_10:00_il-Israel-MOT_11_051026"
        val north = "20261005_10:00_il-Israel-MOT_12_051026"
        val deps = listOf(
            200.0 to tram(south, "South end", at(-1), -1.0),
            200.0 to tram(north, "North end", at(-3), 1.0),
        )
        val found = OnBoard.fromDepartures(p(0.0), deps, emptyMap(), now)
        assertEquals(0f, found.first { it.tripId == north }.bearing!!, 1f)
        assertEquals("Next", found.first().nextStopName)
        // Not knowing which way you're going: the nearest in time first, as before.
        assertEquals(south, OnBoard.rank(found, now).first().tripId)
        // Heading north: the northbound one, and the other is marked as going the other way.
        val ranked = OnBoard.rank(found, now, heading = 10f)
        assertEquals(listOf(north, south), ranked.map { it.tripId })
        assertTrue(OnBoard.against(ranked.last(), 10f))
        assertFalse(OnBoard.against(ranked.first(), 10f))
        // Heading south it's the other way round; a ride whose direction isn't known is never "the other way".
        assertEquals(listOf(south, north), OnBoard.rank(found, now, heading = 185f).map { it.tripId })
        assertFalse(OnBoard.against(found.first().copy(bearing = null), 185f))
    }

    @Test
    fun aLiveVehicleGoesTheWayItsHeading() {
        val trip = "20261005_10:00_il-Israel-MOT_1001_051026"
        val v = vehicle(0.3).copy(bearing = 180f)
        val c = OnBoard.fromDepartures(p(0.0), listOf(200.0 to departure(trip, "100", at(-2))), mapOf("100" to listOf(v)), now).single()
        assertEquals(180f, c.bearing!!, 0.1f)
        assertTrue(OnBoard.against(c, 0f))
        // A live vehicle going the other way still comes after a timetable ride going yours.
        val mine = c.copy(tripId = "mine", vehicle = null, bearing = 0f)
        assertEquals(listOf("mine", trip), OnBoard.rank(listOf(c, mine), now, heading = 0f).map { it.tripId })
    }

    private fun fix(km: Double, sec: Long, bearing: Float? = null, speed: Float? = null, accuracy: Float? = 10f) =
        Motion.Fix(p(km), sec * 1000, bearing, speed, accuracy)

    @Test
    fun headingFromTheFixesBearingWhenMoving() {
        assertEquals(90f, Motion.heading(listOf(fix(0.0, 100, 90f, 12f)), 105_000)!!, 0.1f)
        // Standing still, a fix's bearing is noise.
        assertNull(Motion.heading(listOf(fix(0.0, 100, 90f, 0.5f)), 105_000))
        // An old fix says nothing about now.
        assertNull(Motion.heading(listOf(fix(0.0, 100, 90f, 12f)), 200_000))
        assertNull(Motion.heading(emptyList(), 0))
    }

    @Test
    fun headingFromWhereYouWereWhenTheFixHasNone() {
        // 600 m north over a minute, now stopped at a station: still heading north.
        val moving = listOf(fix(0.0, 0), fix(0.3, 30), fix(0.6, 60), fix(0.6, 90, speed = 0f))
        assertEquals(0f, Motion.heading(moving, 95_000)!!, 1f)
        // Southward the same way.
        assertEquals(180f, Motion.heading(listOf(fix(0.6, 0), fix(0.0, 60)), 65_000)!!, 1f)
        // Fixes jumping about within their own uncertainty (underground) aren't movement.
        val jitter = listOf(fix(0.0, 0, accuracy = 80f), fix(0.15, 20, accuracy = 80f))
        assertNull(Motion.heading(jitter, 25_000))
        // Nor is a fix that jumped 2 km in 10 s (a cell tower's position, underground).
        assertNull(Motion.heading(listOf(fix(0.0, 20), fix(2.0, 30)), 32_000))
        // Nor is drifting slower than walking pace.
        assertNull(Motion.heading(listOf(fix(0.0, 0), fix(0.1, 110)), 115_000))
    }

    @Test
    fun aBusOnTheHighwayReachesFurther() {
        // 90 s old at 100 km/h: 2.5 km behind the bus you're on, beyond what town traffic would cover.
        val highway = vehicle(2.4, ageSec = 90).copy(velocityKmh = 100)
        assertEquals(listOf("100"), OnBoard.nearVehicles(p(0.0), mapOf("100" to listOf(highway)), now).map { it.lineRef })
        assertTrue(OnBoard.nearVehicles(p(0.0), mapOf("100" to listOf(highway.copy(velocityKmh = 30))), now).isEmpty())
        // However old, not more than a few kilometres.
        assertTrue(OnBoard.reach(highway.copy(recordedAt = now.minusSeconds(600)), now) < 5000)
    }

    @Test
    fun lineNumbersAreFoundAnywhere() {
        assertTrue(OnBoard.isLineNumber("125"))
        assertTrue(OnBoard.isLineNumber("1א"))
        assertFalse(OnBoard.isLineNumber("Haifa"))
        assertFalse(OnBoard.isLineNumber("א"))
        assertFalse(OnBoard.isLineNumber(""))
    }

    private fun route(lineRef: Long, label: String = "125") = LineRoute(
        lineRef * 10, lineRef, 3, label, "Origin-City<->Destination-City-1#", "1", "1", "#", "Agency", TransitMode.BUS, "2026-10-05",
    )

    @Test
    fun aLinesVehiclesWhereverTheyAreNearestFirst() {
        val byLine = mapOf(
            "1" to listOf(vehicle(30.0, "1", "a"), vehicle(8.0, "1", "b")),
            "2" to listOf(vehicle(50.0, "2", "c")),
            "3" to listOf(vehicle(0.1, "3", "d")),
        )
        val out = OnBoard.ofLine(p(0.0), listOf(route(1), route(1), route(2)), byLine)
        assertEquals(listOf("b", "a", "c"), out.map { it.vehicle!!.journeyRef })
        assertTrue(out.all { it.tripId == null && it.lineLabel == "125" && it.live })
        assertEquals(8000.0, out.first().distanceM, 50.0)
    }

    @Test
    fun pastTheLastStopTheLastStopIsNext() {
        val c = calls(-10)
        assertEquals(5, OnBoard.nextStop(c, timeline(c), p(5.6), null, now))
        assertEquals(5, OnBoard.nextStop(c, timeline(c), p(4.99), null, now))
    }

    @Test
    fun oneRowPerTripAtItsLikeliestStop() {
        // The same trip listed at two stops around you: the one due nearer now (and nearer you).
        val due = at(1)
        val rows = OnBoard.fromDepartures(p(0.0), listOf(
            0.6 to departure("t1", "5", at(-12), stopKm = 0.6),
            0.1 to departure("t1", "5", due, stopKm = 0.1),
        ), emptyMap(), now)
        assertEquals(1, rows.size)
        assertEquals(due, rows[0].stopTime)
    }

    @Test
    fun lineNumbersAndNotLineNumbers() {
        assertTrue(OnBoard.isLineNumber("5"))
        assertTrue(OnBoard.isLineNumber("1א"))
        assertFalse(OnBoard.isLineNumber(""))
        assertFalse(OnBoard.isLineNumber("א"))
        assertFalse(OnBoard.isLineNumber("Haifa 1"))
        assertFalse(OnBoard.isLineNumber("1 "))
    }

    @Test
    fun aLateBusGetsYouOffLate() {
        val c = calls(-3)
        fun progress(delay: Long, stale: Boolean = false) = TripTimeline.Progress(vehicle(2.5), 2500.0, delay, 2, List(c.size) { null }, stale)
        assertEquals(0L, OnBoard.delay(null))
        assertEquals(21 * 60L, OnBoard.delay(progress(21 * 60L)))
        // An old report says little about now.
        assertEquals(0L, OnBoard.delay(progress(21 * 60L, stale = true)))
        // A wild estimate is kept within reason.
        assertEquals(90 * 60L, OnBoard.delay(progress(5 * 3600L)))
        assertEquals(-5 * 60L, OnBoard.delay(progress(-20 * 60L)))
    }
}
