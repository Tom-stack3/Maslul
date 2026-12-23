package com.maslul.app

import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.ViewModelProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.rule.GrantPermissionRule
import com.maslul.app.data.AppLanguage
import com.maslul.app.data.Combine
import com.maslul.app.data.Itinerary
import com.maslul.app.data.Leg
import com.maslul.app.data.PastSearch
import com.maslul.app.data.Place
import com.maslul.app.data.Ranking
import com.maslul.app.data.StopCall
import com.maslul.app.data.TransitMode
import com.maslul.app.data.TransitRepository
import com.maslul.app.ui.AppNav
import com.maslul.app.ui.nav.RoutesModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant

/**
 * The routes screen with many buses: several lines and runs on each part, two changes, a time asked
 * for, and options the planner repeats. Made-up stops and lines throughout. Each case loads the
 * planner's answer, then the other buses between the same stops, as the app finds them.
 */
@RunWith(AndroidJUnit4::class)
class ManyBusesFlowTest {
    @get:Rule(order = 0)
    val permissions: GrantPermissionRule = GrantPermissionRule.grant(
        android.Manifest.permission.ACCESS_FINE_LOCATION,
        android.Manifest.permission.ACCESS_COARSE_LOCATION,
    )

    @get:Rule(order = 1)
    val rule = createAndroidComposeRule<MainActivity>()

    @Before
    fun setUp() {
        MaslulApp.instance.store.updateSettings { it.copy(language = AppLanguage.EN, simpleMode = false) }
    }

    private val now = Instant.now()
    private fun at(min: Int) = now.plusSeconds(min * 60L)

    // Stops along one street, by km: A 0.3, B 5.0, C 5.4 (400 m from B), D 9.0, E 9.0 (across from D), F 14.0.
    private val km = mapOf("A" to 0.3, "B" to 5.0, "C" to 5.4, "D" to 9.0, "E" to 9.05, "F" to 14.0)
    private fun stop(name: String) = StopCall("s$name", "Stop $name", null, 32.06 + km.getValue(name) / 111.195, 34.78, null, null)
    private fun spot(k: Double) = StopCall(null, "", null, 32.06 + k / 111.195, 34.78, null, null)

    private fun bus(line: String, from: String, to: String, start: Int, minutes: Int) = Leg(
        TransitMode.BUS, stop(from), stop(to), at(start), at(start + minutes), null, "Test terminal", line, null, null, null,
        null, "trip-$line-$from-$start", null, emptyList(), emptyList(),
    )

    private fun walk(from: Double, to: Double, start: Int, minutes: Int) = Leg(
        TransitMode.WALK, spot(from), spot(to), at(start), at(start + minutes), Math.abs(to - from) * 1000, null, null,
        null, null, null, null, null, null, emptyList(), emptyList(),
    )

    /** A 4-minute walk to the first bus, then [buses] with the walks between them, then [lastWalk] minutes on foot. */
    private fun way(vararg buses: Leg, lastWalk: Int = 3): Itinerary {
        val legs = ArrayList<Leg>()
        legs += walk(0.0, buses.first().from.let { km.getValue(it.name.removePrefix("Stop ")) }, minOf(buses.first()), 4)
        buses.forEachIndexed { i, b ->
            if (i > 0) {
                val prev = buses[i - 1]
                val a = km.getValue(prev.to.name.removePrefix("Stop "))
                val c = km.getValue(b.from.name.removePrefix("Stop "))
                val mins = Math.max(1, Math.round(Math.abs(c - a) * 1000 / 80).toInt())
                legs += walk(a, c, minOf(prev, end = true), mins)
            }
            legs += b
        }
        val last = buses.last()
        km.getValue(last.to.name.removePrefix("Stop ")).let { legs += walk(it, it + lastWalk * 0.08, minOf(last, end = true), lastWalk) }
        val id = buses.joinToString("+") { "${it.lineLabel}@${(it.start.epochSecond - now.epochSecond) / 60}" }
        return Itinerary(id, legs.first().start, legs.last().end, buses.size - 1, legs)
    }

    private fun minOf(l: Leg, end: Boolean = false) =
        (((if (end) l.end else l.start).epochSecond - now.epochSecond) / 60).toInt() - if (end) 0 else 4

    private fun show(raw: List<Itinerary>, buses: List<Leg>, time: Instant? = null, arriveBy: Boolean = false): RoutesModel {
        lateinit var model: RoutesModel
        rule.activityRule.scenario.onActivity {
            val nav = ViewModelProvider(it)[AppNav::class.java]
            val from = Place("Test start", 32.06, 34.78)
            val to = Place("Test end", 32.95, 34.78)
            model = RoutesModel(nav, from, to, PastSearch(from, to, now, time, arriveBy, itineraries = raw))
            nav.push(model)
        }
        rule.waitUntil(10_000) { rule.onAllNodes(hasTestTag("routes_list")).fetchSemanticsNodes().isNotEmpty() }
        val found = raw.flatMap { it.transitLegs }.associate { leg ->
            TransitRepository.rideBucket(leg) to buses.filter { Combine.sameRide(it, leg) }
        }
        rule.runOnIdle { model.foundRides(found) }
        rule.waitForIdle()
        return model
    }

    private fun Leg.min() = ((start.epochSecond - now.epochSecond) / 60).toInt()
    private fun describe(m: RoutesModel) = m.itineraries.joinToString(" | ") { i ->
        i.transitLegs.joinToString(" > ") { l -> "${l.lineLabel}@${l.min()} [${l.options.joinToString { o -> "${o.lineLabel}@${o.min()}" }}]" }
    }
    private fun firsts(m: RoutesModel) = m.itineraries.map { it.transitLegs.first().let { l -> "${l.lineLabel}@${l.min()}" } }

    @Test
    fun anotherLineBetweenTheSameStopsIsTheEarlierBus() {
        // Line 1 in 14 leaves under a minute to change; line 3 between the same stops in 9 makes it with time to spare.
        val planned = way(bus("1", "A", "B", 14, 16), bus("2", "C", "D", 36, 18))
        val buses = listOf(bus("1", "A", "B", 2, 16), bus("3", "A", "B", 9, 17), bus("1", "A", "B", 14, 16), bus("2", "C", "D", 36, 18))
        val m = show(listOf(planned), buses)
        assertEquals(describe(m), listOf("3@9"), firsts(m))
        assertEquals(planned.end, m.itineraries.single().end)
        assertNull(describe(m), Ranking.riskiest(m.itineraries.single()))
        Shots.take("many_buses_other_line")
    }

    @Test
    fun theSameWayTwiceAfterTheSwapIsOneRow() {
        // The planner also gave the earlier bus itself, comfortable: after the swap both are the same way.
        val planned = way(bus("1", "A", "B", 14, 16), bus("2", "C", "D", 36, 18))
        val comfy = way(bus("1", "A", "B", 6, 16), bus("2", "C", "D", 36, 18))
        val buses = listOf(bus("1", "A", "B", 6, 16), bus("1", "A", "B", 14, 16), bus("2", "C", "D", 36, 18))
        val m = show(listOf(planned, comfy), buses)
        assertEquals(describe(m), listOf("1@6"), firsts(m))
    }

    @Test
    fun aTightSecondChangeAloneLeavesTheFirstBus() {
        // Three buses: the first change is easy, the second (D to E, across the road) tight. Nothing earlier helps there.
        val planned = way(bus("1", "A", "B", 6, 16), bus("2", "C", "D", 32, 18), bus("4", "E", "F", 51, 12))
        val buses = listOf(bus("1", "A", "B", 6, 16), bus("2", "C", "D", 20, 18), bus("2", "C", "D", 32, 18), bus("4", "E", "F", 51, 12))
        val m = show(listOf(planned), buses)
        assertEquals(describe(m), listOf("1@6"), firsts(m))
        assertEquals(describe(m), 32, m.itineraries.single().transitLegs[1].min())
    }

    @Test
    fun twoChangesFirstTightTakesTheEarlierBusAndKeepsTheRest() {
        val planned = way(bus("1", "A", "B", 14, 16), bus("2", "C", "D", 36, 18), bus("4", "E", "F", 60, 12))
        val buses = listOf(
            bus("1", "A", "B", 6, 16), bus("1", "A", "B", 14, 16), bus("2", "C", "D", 36, 18), bus("2", "C", "D", 46, 18),
            bus("4", "E", "F", 60, 12), bus("4", "E", "F", 75, 12),
        )
        val m = show(listOf(planned), buses)
        val top = m.itineraries.first()
        assertEquals(describe(m), listOf(6, 36, 60), top.transitLegs.map { it.min() })
        assertEquals(planned.end, top.end)
        Shots.take("many_buses_two_changes")
    }

    @Test
    fun noBusToCatchInTimeStaysAsPlannedAndStillFoldsTheRepeat() {
        // The only earlier bus leaves in 1 minute, 4 minutes' walk away.
        val planned = way(bus("1", "A", "B", 14, 16), bus("2", "C", "D", 36, 18))
        val repeat = way(bus("1", "A", "B", 14, 16), bus("2", "C", "D", 50, 18))
        val buses = listOf(bus("1", "A", "B", 1, 16), bus("1", "A", "B", 14, 16), bus("2", "C", "D", 36, 18), bus("2", "C", "D", 50, 18))
        val m = show(listOf(planned, repeat), buses)
        assertEquals(describe(m), listOf("1@14"), firsts(m))
        assertNotNull(Ranking.riskiest(m.itineraries.single()))
        Shots.take("many_buses_none_to_catch")
    }

    @Test
    fun aDifferentSecondPartStaysItsOwnRow() {
        // From C, line 2 to D and a long walk, or line 5 on to F and a short one: neither is better in every way.
        // Both take the earlier first bus once it's swapped in, and both stay.
        val toD = way(bus("1", "A", "B", 14, 16), bus("2", "C", "D", 36, 18), lastWalk = 15)
        val toF = way(bus("1", "A", "B", 14, 16), bus("5", "C", "F", 36, 32))
        val buses = listOf(bus("1", "A", "B", 6, 16), bus("1", "A", "B", 14, 16), bus("2", "C", "D", 36, 18), bus("5", "C", "F", 36, 32))
        val m = show(listOf(toD, toF), buses)
        assertEquals(describe(m), 2, m.itineraries.size)
        assertTrue(describe(m), m.itineraries.all { it.transitLegs.first().min() == 6 })
    }

    @Test
    fun leavingLaterNeverOffersABusBeforeTheTimeAsked() {
        // Leaving in 30 minutes: line 1 at 44 is tight; at 32 is too soon after 30 (4 minutes' walk), at 37 is right.
        val planned = way(bus("1", "A", "B", 44, 16), bus("2", "C", "D", 66, 18))
        val buses = listOf(bus("1", "A", "B", 32, 16), bus("1", "A", "B", 37, 16), bus("1", "A", "B", 44, 16), bus("2", "C", "D", 66, 18))
        val m = show(listOf(planned), buses, time = at(30))
        assertEquals(describe(m), listOf("1@37"), firsts(m))
    }

    @Test
    fun arrivingByATimeStillTakesTheEarlierBus() {
        val planned = way(bus("1", "A", "B", 14, 16), bus("2", "C", "D", 36, 18))
        val buses = listOf(bus("1", "A", "B", 6, 16), bus("1", "A", "B", 14, 16), bus("2", "C", "D", 36, 18))
        val m = show(listOf(planned), buses, time = at(60), arriveBy = true)
        assertEquals(describe(m), listOf("1@6"), firsts(m))
    }

    @Test
    fun manyRunsAndLinesOnEachPart() {
        // Lines 1 and 3 every few minutes to B, lines 2 and 7 from C: the planner's three answers become one row
        // on a bus that leaves time to change, with the others offered on it.
        val planned = way(bus("1", "A", "B", 20, 16), bus("2", "C", "D", 42, 18))
        val alsoTight = way(bus("3", "A", "B", 21, 15), bus("7", "C", "D", 42, 20))
        val later = way(bus("1", "A", "B", 20, 16), bus("7", "C", "D", 50, 20))
        val buses = listOf(5, 10, 15, 20, 25).map { bus("1", "A", "B", it, 16) } + listOf(8, 13, 21).map { bus("3", "A", "B", it, 15) } +
            listOf(42, 52).map { bus("2", "C", "D", it, 18) } + listOf(42, 50).map { bus("7", "C", "D", it, 20) }
        val m = show(listOf(planned, alsoTight, later), buses)
        assertTrue(describe(m), m.itineraries.isNotEmpty())
        val top = m.itineraries.first()
        assertNull(describe(m), Ranking.riskiest(top))
        assertTrue(describe(m), top.transitLegs.first().min() in 13..15)
        assertEquals(describe(m), 1, m.itineraries.count { it.transitLegs.first().min() in 13..21 })
        Shots.take("many_buses_many_runs")
    }
}
