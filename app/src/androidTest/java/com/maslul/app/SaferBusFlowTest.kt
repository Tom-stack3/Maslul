package com.maslul.app

import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.ViewModelProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.rule.GrantPermissionRule
import com.maslul.app.data.AppLanguage
import com.maslul.app.data.Itinerary
import com.maslul.app.data.Leg
import com.maslul.app.data.PastSearch
import com.maslul.app.data.Place
import com.maslul.app.data.StopCall
import com.maslul.app.data.TransitMode
import com.maslul.app.data.TransitRepository
import com.maslul.app.ui.AppNav
import com.maslul.app.ui.nav.RoutesModel
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant

/**
 * The routes screen on a made-up planner answer: a tight first change, and the same way again with
 * the next bus for the second part. Once the other buses on those rides are known, the earlier bus is offered and the
 * repeat is folded in.
 */
@RunWith(AndroidJUnit4::class)
class SaferBusFlowTest {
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
    private fun stop(name: String, km: Double, id: String? = "s$name") = StopCall(id, name, null, 32.06 + km / 111.195, 34.78, null, null)

    private fun bus(line: String, from: String, fromKm: Double, to: String, toKm: Double, start: Int, end: Int) = Leg(
        TransitMode.BUS, stop(from, fromKm), stop(to, toKm), at(start), at(end), null, "Test terminal", line, null, null, null,
        null, "trip-$line-$start", null, emptyList(), emptyList(),
    )

    private fun walk(fromKm: Double, toKm: Double, start: Int, end: Int) = Leg(
        TransitMode.WALK, stop("w", fromKm, null), stop("w2", toKm, null), at(start), at(end), (toKm - fromKm) * 1000, null, null,
        null, null, null, null, null, null, emptyList(), emptyList(),
    )

    private fun first(start: Int) = bus("1", "Stop A", 0.3, "Stop B", 5.0, start, start + 16)
    private fun second(start: Int) = bus("2", "Stop C", 5.4, "Stop D", 9.0, start, start + 18)

    /** Line 1 at [a], a 400 m walk, line 2 at [b]. */
    private fun way(a: Int, b: Int): Itinerary {
        val legs = listOf(
            walk(0.0, 0.3, a - 4, a), first(a), walk(5.0, 5.4, a + 16, a + 21), second(b), walk(9.0, 9.2, b + 18, b + 21),
        )
        return Itinerary("1@$a+2@$b", legs.first().start, legs.last().end, 1, legs)
    }

    @Test
    fun takesTheEarlierBusAndShowsTheWayOnce() {
        // As the planner answers: line 1 in 14 minutes, with under a minute to change to line 2; and the same
        // line 1, changing to the next line 2. Both read "line 1 in 14 minutes, then line 2".
        val planned = way(14, 36)
        val next = way(14, 50)
        lateinit var model: RoutesModel
        rule.activityRule.scenario.onActivity {
            val nav = ViewModelProvider(it)[AppNav::class.java]
            val from = Place("Test start", 32.0573, 34.78)
            val to = Place("Test end", 32.143, 34.78)
            model = RoutesModel(nav, from, to, PastSearch(from, to, now, itineraries = listOf(planned, next)))
            nav.push(model)
        }
        rule.waitUntil(10_000) { rule.onAllNodes(hasTestTag("routes_list")).fetchSemanticsNodes().isNotEmpty() }
        Shots.take("safer_bus_before")

        // The other buses between the same stops: line 1 also in 6 minutes, line 2 also at 50.
        val ones = listOf(first(6), first(14))
        val twos = listOf(second(36), second(50))
        val found = (planned.transitLegs + next.transitLegs).associate { leg ->
            TransitRepository.rideBucket(leg) to if (leg.lineLabel == "1") ones else twos
        }
        rule.runOnIdle { model.foundRides(found) }
        rule.waitForIdle()
        Shots.take("safer_bus_after")

        val shown = model.itineraries.joinToString(" | ") { i ->
            i.id + ": " + i.transitLegs.joinToString { l -> l.lineLabel + "@" + l.start + " opts=" + l.options.map { it.tripId } }
        }
        assertEquals(shown, 1, model.itineraries.size)
        val top = model.itineraries.single()
        assertEquals(at(6), top.firstTransit!!.start)
        assertEquals(planned.end, top.end)
    }
}
