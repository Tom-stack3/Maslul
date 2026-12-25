package com.maslul.app

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.ViewModelProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.maslul.app.data.AppLanguage
import com.maslul.app.data.Place
import com.maslul.app.ui.AppNav
import com.maslul.app.ui.components.Fmt
import com.maslul.app.ui.lines.LineModel
import com.maslul.app.ui.lines.TripModel
import com.maslul.app.ui.lines.mapId
import com.maslul.app.ui.nav.RouteDetailModel
import com.maslul.app.ui.nav.RoutesModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant

/** When a bus last reported its location: shown on the map without a tap, for the bus tapped last. */
@RunWith(AndroidJUnit4::class)
class LiveCardFlowTest {
    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    @Before
    fun english() = MaslulApp.instance.store.updateSettings { it.copy(language = AppLanguage.EN, simpleMode = false) }

    private fun nav(): AppNav {
        lateinit var n: AppNav
        rule.activityRule.scenario.onActivity { n = ViewModelProvider(it)[AppNav::class.java] }
        return n
    }

    /** All the live card's text, or "" when there's no card. */
    private fun card(): String =
        rule.onAllNodes(hasAnyAncestor(hasTestTag("live_card")) and hasText("", substring = true), useUnmergedTree = true)
            .fetchSemanticsNodes().joinToString(" ") { n ->
                n.config.getOrElseNullable(SemanticsProperties.Text) { null }.orEmpty().joinToString(" ")
            }

    @Test
    fun aRouteSaysWhenItsBusLastReportedWithoutATap() {
        val nav = nav()
        val routes = RoutesModel(nav, Place("Dizengoff Center", 32.0753, 34.7748), Place("Tel Aviv Savidor Center", 32.0838, 34.7980))
        rule.runOnUiThread { nav.push(routes) }
        rule.waitUntil(120_000) { !routes.loading && routes.itineraries.isNotEmpty() }
        // A way with a bus already reporting.
        var model: RouteDetailModel? = null
        for (way in routes.itineraries.take(6)) {
            rule.runOnUiThread { routes.open(way) }
            rule.waitUntil(5_000) { nav.current is RouteDetailModel }
            val m = nav.current as RouteDetailModel
            if (runCatching { rule.waitUntil(30_000) { m.liveBuses(Instant.now()).isNotEmpty() } }.isSuccess) {
                model = m
                break
            }
            rule.runOnUiThread { nav.pop() }
        }
        assumeTrue("no bus reporting on any way now (night?)", model != null)
        val m = model!!

        // Nothing tapped, and the card is there.
        rule.waitUntil(10_000) { card().contains("Updated") }
        assertFalse(m.following)
        val shown = m.focusedBus(Instant.now())!!
        assertTrue(card(), card().contains("${shown.first.lineLabel} live location"))
        if (Shots.on) Thread.sleep(3_000) // The map settled, for the picture.
        Shots.take("live_card_route")
        // The next ride's own bus, when it's reporting.
        val now = Instant.now()
        val own = m.itinerary.legs.filter { it.mode.isTransit && it.end.isAfter(now) }
            .firstOrNull { l -> m.liveBuses(now).any { it.first.rideKey == l.rideKey } }
        if (own != null) assertEquals(own.rideKey, shown.first.rideKey)

        // Tapping another bus (what its marker does) shows that one's card, and follows it.
        val other = m.liveBuses(Instant.now()).firstOrNull { it.first.lineLabel != shown.first.lineLabel }
        if (other != null) {
            rule.runOnUiThread { m.follow(other.first) }
            rule.waitUntil(5_000) { card().contains("${other.first.lineLabel} live location") }
            assertTrue(m.following)
            assertEquals(other.first.rideKey, m.focusedBus(Instant.now())!!.first.rideKey)
            rule.waitForIdle()
            if (Shots.on) Thread.sleep(3_000)
            Shots.take("live_card_tapped")
        }
    }

    @Test
    fun aLineSaysWhenABusLastReportedAndTappingAnotherSwitches() {
        rule.onNodeWithTag("tab_lines").performClick()
        rule.onNodeWithTag("line_search").performTextInput("480")
        rule.waitUntil(20_000) { rule.onAllNodes(hasText("480")).fetchSemanticsNodes().size >= 2 }
        rule.onAllNodes(hasText("480"))[1].performClick()
        rule.waitUntil(30_000) { nav().current is LineModel }
        val m = nav().current as LineModel
        assumeTrue("no bus reporting on the line now (night?)",
            runCatching { rule.waitUntil(60_000) { m.vehicles.isNotEmpty() } }.isSuccess)

        // Nothing tapped, and the card is there.
        rule.waitUntil(10_000) { card().contains("Updated") }
        assertNull(m.following)
        if (Shots.on) Thread.sleep(3_000) // The map settled, for the picture.
        Shots.take("live_card_line")

        val first = m.focusedVehicle()!!
        val other = m.vehicles.firstOrNull { it.mapId != first.mapId }
        if (other != null) {
            rule.runOnUiThread { m.followVehicle(other.mapId) }
            rule.waitForIdle()
            assertEquals(other.mapId, m.focusedVehicle()!!.mapId)
            assertEquals(other.mapId, m.following)
            other.ride?.let { r -> rule.waitUntil(5_000) { card().contains(Fmt.time(r.departure)) } }
        }
    }

    @Test
    fun aBusOnAnEnlargedMapSaysWhenItLastReported() {
        rule.onNodeWithTag("tab_lines").performClick()
        rule.onNodeWithTag("line_search").performTextInput("480")
        rule.waitUntil(20_000) { rule.onAllNodes(hasText("480")).fetchSemanticsNodes().size >= 2 }
        rule.onAllNodes(hasText("480"))[1].performClick()
        rule.waitUntil(30_000) { nav().current is LineModel }
        val line = nav().current as LineModel
        assumeTrue("no bus reporting on the line now (night?)",
            runCatching { rule.waitUntil(60_000) { line.vehicles.any { it.ride != null } } }.isSuccess)
        rule.runOnUiThread { line.openRide(line.vehicles.firstNotNullOf { it.ride }) }
        rule.waitUntil(30_000) { nav().current is TripModel }
        val model = nav().current as TripModel
        rule.waitUntil(30_000) { model.progress != null }

        // With the stops in view the row over them says it; with the map on its own, a card does.
        rule.waitForIdle()
        assertEquals("", card())
        rule.onNodeWithTag("trip_map_expand").performClick()
        rule.waitUntil(10_000) { card().contains("Updated") }
        assertFalse(model.following)
        if (Shots.on) Thread.sleep(3_000)
        Shots.take("live_card_enlarged")
        rule.onNodeWithTag("trip_map_expand").performClick()
        rule.waitUntil(10_000) { card() == "" }
    }
}
