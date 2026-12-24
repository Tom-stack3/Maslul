package com.maslul.app

import com.maslul.app.data.Place
import com.maslul.app.data.PlaceKind
import com.maslul.app.ui.nav.canSwap
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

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
}
