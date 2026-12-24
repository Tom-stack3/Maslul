package com.maslul.app

import com.maslul.app.data.Itinerary
import com.maslul.app.data.Place
import com.maslul.app.data.PlaceKind
import com.maslul.app.ui.nav.canSwap
import com.maslul.app.ui.nav.walkArrival
import com.maslul.app.ui.nav.walkGoesFirst
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class PlanningFieldsTest {
    private val a = Place("Stop A", 32.0, 34.8)
    private val b = Place("Stop B", 32.05, 34.8)
    private val onBus = Place("On bus 1", 32.01, 34.8, kind = PlaceKind.ON_BOARD, tripId = "trip-1")
    private val here = Place("Current location", 0.0, 0.0, kind = PlaceKind.CURRENT_LOCATION)

    @Test
    fun ordinaryPlacesSwap() {
        assertTrue(canSwap(a, b))
        assertTrue(canSwap(here, b))
        assertTrue(canSwap(null, b))
    }

    @Test
    fun theBusYoureOnNeverBecomesTheDestination() {
        assertFalse(canSwap(onBus, null))
        assertFalse(canSwap(onBus, b))
        assertFalse(canSwap(a, onBus))
    }

    private val now = Instant.parse("2026-12-24T15:28:00Z")
    // A 21-minute walk planned to get in by 17:43 on Saturday.
    private val walk = Itinerary("walk", Instant.parse("2026-12-26T15:22:00Z"), Instant.parse("2026-12-26T15:43:00Z"), 0, emptyList())

    @Test
    fun leavingNowTheWalkGetsInAWalkFromNow() {
        assertEquals(now.plusSeconds(21 * 60), walkArrival(walk, now, leavingNow = true))
    }

    @Test
    fun atATimeAskedForTheWalkGetsInWhenPlanned() {
        assertEquals(walk.end, walkArrival(walk, now, leavingNow = false))
    }

    private fun bus(startMin: Long, endMin: Long) = Itinerary("bus", now.plusSeconds(startMin * 60), now.plusSeconds(endMin * 60), 0, emptyList())

    @Test
    fun leavingNowAWalkSlowerThanTheBestBusGoesUnderIt() {
        // Walking gets in at +21 min; the bus at +13.
        assertFalse(walkGoesFirst(walk, bus(4, 13), now, leavingNow = true, arriveBy = false))
    }

    @Test
    fun leavingNowAWalkAsQuickAsTheBestBusGoesFirst() {
        assertTrue(walkGoesFirst(walk, bus(5, 21), now, leavingNow = true, arriveBy = false))
        assertTrue(walkGoesFirst(walk, bus(10, 30), now, leavingNow = true, arriveBy = false))
    }

    @Test
    fun withNothingElseTheWalkGoesFirst() {
        assertTrue(walkGoesFirst(walk, null, now, leavingNow = true, arriveBy = false))
    }

    private val sat = Instant.parse("2026-12-26T15:00:00Z")
    private fun busOnSat(startMin: Long, endMin: Long) = Itinerary("bus", sat.plusSeconds(startMin * 60), sat.plusSeconds(endMin * 60), 0, emptyList())

    @Test
    fun departingLaterAWalkGoesFirstOnlyIfItGetsInNoLater() {
        // The walk planned for then gets in at 15:43 UTC.
        assertTrue(walkGoesFirst(walk, busOnSat(30, 50), now, leavingNow = false, arriveBy = false))
        assertFalse(walkGoesFirst(walk, busOnSat(25, 40), now, leavingNow = false, arriveBy = false))
    }

    @Test
    fun arrivingByATimeAWalkGoesFirstOnlyIfYouLeaveNoEarlier() {
        // The walk leaves at 15:22 UTC to get in on time.
        assertTrue(walkGoesFirst(walk, busOnSat(15, 40), now, leavingNow = false, arriveBy = true))
        assertFalse(walkGoesFirst(walk, busOnSat(28, 41), now, leavingNow = false, arriveBy = true))
    }
}
