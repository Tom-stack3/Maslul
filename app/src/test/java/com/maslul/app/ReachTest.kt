package com.maslul.app

import com.maslul.app.data.AppJson
import com.maslul.app.data.GeoPoint
import com.maslul.app.data.OneToAllDto
import com.maslul.app.data.Place
import com.maslul.app.data.PlaceKind
import com.maslul.app.data.Reach
import com.maslul.app.data.Reachable
import com.maslul.app.data.Settings
import com.maslul.app.data.TransitRepository
import com.maslul.app.ui.nav.ReachModel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReachTest {
    private fun stop(id: String, name: String = "Stop $id") = Place(name, 32.0, 34.8, kind = PlaceKind.STOP, stopId = id)
    private fun r(id: String, min: Int, rides: Int = 1, name: String = "Stop $id") = Reachable(stop(id, name), min, rides)

    @Test
    fun fifteenMinuteBands() {
        assertEquals(0, Reach.band(1))
        assertEquals(0, Reach.band(15))
        assertEquals(1, Reach.band(16))
        assertEquals(1, Reach.band(30))
        assertEquals(2, Reach.band(45))
        assertEquals(3, Reach.band(60))
        assertEquals(0, Reach.band(0))
        // Each band its own colour, the furthest shared beyond an hour.
        assertNotEquals(ReachModel.colorOf(15), ReachModel.colorOf(16))
        assertEquals(ReachModel.colorOf(60), ReachModel.colorOf(75))
    }

    @Test
    fun withinKeepsTheQuickestOfEachStopInOrder() {
        val all = listOf(r("a", 25), r("b", 12), r("a", 18, rides = 2), r("c", 40), r("d", 12, name = "Alpha"))
        val in30 = Reach.within(all, 30)
        assertEquals(listOf("d", "b", "a"), in30.map { it.place.stopId })
        assertEquals(18, in30.last().minutes)
        // A shorter time is a filter of the longer one's stops.
        assertEquals(listOf("d", "b"), Reach.within(all, 15).map { it.place.stopId })
        assertEquals(4, Reach.within(all, 60).size)
    }

    @Test
    fun aStopWithNoNameIsNoPlaceToGo() {
        assertEquals(listOf("b"), Reach.within(listOf(r("a", 5, name = " "), r("b", 6)), 30).map { it.place.stopId })
    }

    @Test
    fun readsTransitousOneToAll() {
        val json = """{"one":{"name":"","lat":32.08,"lon":34.78},"all":[
            {"place":{"name":"אבא הלל","stopId":"il-Israel-MOT_48531","lat":32.08,"lon":34.80,"stopCode":"21452","vertexType":"TRANSIT"},"duration":12,"k":1},
            {"place":{"name":"","lat":32.09,"lon":34.81,"vertexType":"NORMAL"},"duration":5,"k":0}]}"""
        val all = AppJson.decodeFromString<OneToAllDto>(json).all.mapNotNull { it.toDomain() }
        assertEquals(1, all.size)
        val s = all.single()
        assertEquals("אבא הלל", s.place.name)
        assertEquals("il-Israel-MOT_48531", s.place.stopId)
        assertEquals(PlaceKind.STOP, s.place.kind)
        assertEquals(12, s.minutes)
        assertEquals(1, s.rides)
        assertNull(AppJson.decodeFromString<OneToAllDto>("""{"all":[{"duration":3}]}""").all.single().toDomain())
    }

    @Test
    fun liveFromTelAvivInHalfAnHour() = runBlocking {
        // Against Transitous: central Tel Aviv reaches a hundred stops or more in 30 minutes, even at night, none further.
        val reach = TransitRepository().reach(GeoPoint(32.0853, 34.7818), 30, Settings())
        assertTrue("only ${reach.size}", reach.size > 100)
        assertTrue(reach.all { it.minutes in 0..30 })
        assertEquals(reach.sortedBy { it.minutes }.map { it.minutes }, reach.map { it.minutes })
        assertEquals(reach.size, reach.map { it.place.stopId }.toSet().size)
        // Less time, fewer stops.
        val quarter = TransitRepository().reach(GeoPoint(32.0853, 34.7818), 15, Settings())
        assertTrue(quarter.size in 1 until reach.size)
    }
}
