package com.maslul.app

import com.maslul.app.data.Itinerary
import com.maslul.app.data.Place
import com.maslul.app.data.PlaceKind
import com.maslul.app.ui.nav.canSwap
import com.maslul.app.ui.nav.walkArrival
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
}
