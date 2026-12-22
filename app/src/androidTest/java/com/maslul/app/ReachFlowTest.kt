package com.maslul.app

import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.lifecycle.ViewModelProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.rule.GrantPermissionRule
import com.maslul.app.data.AppLanguage
import com.maslul.app.data.GeoPoint
import com.maslul.app.data.PlaceKind
import com.maslul.app.ui.AppNav
import com.maslul.app.ui.nav.ReachModel
import com.maslul.app.ui.nav.RoutesModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** "How far?": every stop reached from here in a given time, against the live services. */
@RunWith(AndroidJUnit4::class)
class ReachFlowTest {
    @get:Rule(order = 0)
    val permissions: GrantPermissionRule = GrantPermissionRule.grant(
        android.Manifest.permission.ACCESS_FINE_LOCATION,
        android.Manifest.permission.ACCESS_COARSE_LOCATION,
    )

    @get:Rule(order = 1)
    val rule = createAndroidComposeRule<MainActivity>()

    @Before
    fun english() = MaslulApp.instance.store.updateSettings { it.copy(language = AppLanguage.EN, simpleMode = false) }

    private fun exists(tag: String) = rule.onAllNodes(hasTestTag(tag)).fetchSemanticsNodes().isNotEmpty()

    private fun nav(): AppNav {
        lateinit var nav: AppNav
        rule.activityRule.scenario.onActivity { nav = ViewModelProvider(it)[AppNav::class.java] }
        return nav
    }

    /** Opens "How far?" from the advanced settings, and waits for the stops. */
    private fun open(): ReachModel {
        rule.waitUntil(20_000) { exists("home_screen") }
        rule.onNodeWithContentDescription("Settings").performClick()
        rule.waitUntil(10_000) { exists("how_far") }
        rule.onNodeWithTag("how_far").performScrollTo().performClick()
        rule.waitUntil(20_000) { exists("reach_screen") }
        rule.waitUntil(60_000) { exists("reach_count") }
        return nav().current as ReachModel
    }

    @Test
    fun notOnTheHomeScreenButInSettings() {
        rule.waitUntil(20_000) { exists("home_screen") }
        assertTrue("on the home screen", !exists("how_far"))
        assertTrue(rule.onAllNodes(androidx.compose.ui.test.hasText("How far?")).fetchSemanticsNodes().isEmpty())
        rule.onNodeWithContentDescription("Settings").performClick()
        rule.waitUntil(10_000) { exists("how_far") }
        rule.onNodeWithTag("how_far").performScrollTo()
        rule.onNodeWithText("A map of every stop you reach in a given time").assertExists()
        Shots.take("reach_in_settings")
    }

    @Test
    fun fromHereInHalfAnHour() {
        val model = open()
        assertEquals(PlaceKind.CURRENT_LOCATION, model.from.kind)
        assertEquals(30, model.minutes)
        // Hundreds by day; fewer after midnight, when few buses run.
        assertTrue("only ${model.stops.size} stops", model.stops.size > 100)
        assertTrue(model.stops.all { it.minutes <= 30 })
        Thread.sleep(4_000) // the map's tiles
        Shots.take("reach_30")
    }

    @Test
    fun lessTimeIsAFilterMoreTimeLooksFurther() {
        val model = open()
        val in30 = model.stops.size
        rule.onNodeWithTag("reach_15").performClick()
        // Fewer, at once: no need to ask again.
        rule.waitForIdle()
        assertTrue(!model.loading)
        assertTrue(model.stops.size in 1 until in30)
        assertTrue(model.stops.all { it.minutes <= 15 })
        rule.onNodeWithTag("reach_45").performClick()
        rule.waitUntil(60_000) { !model.loading && model.minutes == 45 && model.stops.size > in30 }
        assertTrue(model.stops.any { it.minutes > 30 })
        rule.waitForIdle()
        Thread.sleep(4_000)
        Shots.take("reach_45")
    }

    @Test
    fun aStopTappedShowsHowLongAndTheWaysThere() {
        val model = open()
        // A stop 20-odd minutes away.
        val stop = model.stops.first { it.minutes in 18..28 }
        rule.runOnUiThread { model.select(stop.place.stopId!!) }
        rule.waitUntil(5_000) { exists("reach_selected") }
        Thread.sleep(4_000)
        Shots.take("reach_selected")
        rule.onNodeWithTag("reach_ways_there").performClick()
        rule.waitUntil(5_000) { nav().current is RoutesModel }
        val routes = nav().current as RoutesModel
        assertEquals(stop.place.name, routes.to.name)
        assertEquals(PlaceKind.CURRENT_LOCATION, routes.from.kind)
    }

    @Test
    fun longPressingTheMapStartsThere() {
        val model = open()
        val herzliya = GeoPoint(32.1663, 34.8436)
        rule.runOnUiThread { model.startAt(herzliya) }
        rule.waitUntil(60_000) { !model.loading && model.origin == herzliya && model.stops.isNotEmpty() }
        assertEquals(PlaceKind.PIN, model.from.kind)
        // Its own stops: the nearest within a short walk of Herzliya, not Tel Aviv's.
        val first = model.stops.first().place.point
        assertTrue(com.maslul.app.data.GeoMath.distance(first, herzliya) < 1_500)
    }
}
