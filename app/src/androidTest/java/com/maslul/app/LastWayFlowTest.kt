package com.maslul.app

import androidx.compose.ui.test.assert
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performClick
import androidx.lifecycle.ViewModelProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.rule.GrantPermissionRule
import com.maslul.app.data.AppLanguage
import com.maslul.app.data.IsraelZone
import com.maslul.app.data.Place
import com.maslul.app.ui.AppNav
import com.maslul.app.ui.nav.RouteDetailModel
import com.maslul.app.ui.nav.RoutesModel
import com.maslul.app.ui.nav.TimeMode
import com.maslul.app.ui.simple.SimpleRoutesModel
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.TemporalAdjusters

/** The routes say when the last way there leaves, before the night or Shabbat (against the live services). */
@RunWith(AndroidJUnit4::class)
class LastWayFlowTest {
    @get:Rule(order = 0)
    val permissions: GrantPermissionRule = GrantPermissionRule.grant(
        android.Manifest.permission.ACCESS_FINE_LOCATION,
        android.Manifest.permission.ACCESS_COARSE_LOCATION,
    )

    @get:Rule(order = 1)
    val rule = createAndroidComposeRule<MainActivity>()

    private val telAviv = Place("Last way test start", 32.0853, 34.7818)
    private val jerusalem = Place("Last way test end", 31.7890, 35.2030)

    private val store get() = MaslulApp.instance.store
    private lateinit var saved: com.maslul.app.data.Settings

    @Before
    fun setUp() {
        saved = store.data.value.settings
        store.updateSettings { it.copy(lastWay = true) }
    }

    @After
    fun tearDown() = store.updateSettings { saved }

    private fun exists(tag: String) = rule.onAllNodes(hasTestTag(tag)).fetchSemanticsNodes().isNotEmpty()

    private fun routesAt(day: LocalDate, time: LocalTime): Pair<AppNav, RoutesModel> {
        lateinit var nav: AppNav
        lateinit var model: RoutesModel
        rule.activityRule.scenario.onActivity {
            nav = ViewModelProvider(it)[AppNav::class.java]
            model = RoutesModel(nav, telAviv, jerusalem)
            model.setTime(TimeMode.DEPART, day.atTime(time).atZone(IsraelZone))
            nav.push(model)
        }
        return nav to model
    }

    @Test
    fun fridayMorningSaysTheLastWayBeforeShabbat() {
        val friday = LocalDate.now(IsraelZone).plusDays(1).with(TemporalAdjusters.nextOrSame(DayOfWeek.FRIDAY))
        val (nav, model) = routesAt(friday, LocalTime.of(9, 0))
        rule.waitUntil(120_000) { exists("last_way") }
        rule.onNodeWithTag("last_way").assert(hasText("before Shabbat", substring = true))
        // Leaving in the early afternoon, as the buses stop for Shabbat.
        val leaves = model.lastWay!!.start.atZone(IsraelZone)
        assertTrue("last way $leaves", leaves.toLocalDate() == friday && leaves.hour in 12..17)
        Shots.take("last_way_friday")
        // Tapping it opens that way.
        rule.onNodeWithTag("last_way").performClick()
        rule.waitUntil(5_000) { nav.current is RouteDetailModel }
    }

    @Test
    fun lateOnAWeekdaySaysTheNightsLastWay() {
        // Half past midnight on a weeknight: the last night bus to Jerusalem is within the hour or two.
        val night = next(DayOfWeek.WEDNESDAY)
        val (_, model) = routesAt(night, LocalTime.of(0, 30))
        rule.waitUntil(120_000) { exists("last_way") }
        rule.onNodeWithTag("last_way").assert(hasText("The last way there today", substring = true))
        Shots.take("last_way_night")
        val leaves = model.lastWay!!.start.atZone(IsraelZone)
        assertTrue("last way $leaves", leaves.toLocalDate() == night && leaves.hour < 4)
    }

    @Test
    fun midMorningOnAWeekdaySaysNothing() {
        val tuesday = LocalDate.now(IsraelZone).plusDays(1).with(TemporalAdjusters.nextOrSame(DayOfWeek.TUESDAY))
        routesAt(tuesday, LocalTime.of(10, 0))
        rule.waitUntil(60_000) { exists("routes_list") }
        // The lookup runs alongside the other ways: give it time to (not) show.
        Thread.sleep(15_000)
        rule.waitForIdle()
        assertTrue(!exists("last_way"))
    }

    private fun next(day: DayOfWeek) = LocalDate.now(IsraelZone).plusDays(1).with(TemporalAdjusters.nextOrSame(day))

    /** The options show, and the last way's lookup has had time to (not) turn up. */
    private fun settled() {
        rule.waitUntil(60_000) { exists("routes_list") }
        Thread.sleep(15_000)
        rule.waitForIdle()
    }

    @Test
    fun arrivingByATimeSaysNothing() {
        // Arriving by 23:00, the question is when to leave, not when the buses stop.
        lateinit var model: RoutesModel
        rule.activityRule.scenario.onActivity {
            val nav = ViewModelProvider(it)[AppNav::class.java]
            model = RoutesModel(nav, telAviv, jerusalem)
            model.setTime(TimeMode.ARRIVE, next(DayOfWeek.TUESDAY).atTime(23, 0).atZone(IsraelZone))
            nav.push(model)
        }
        settled()
        assertTrue(!exists("last_way"))
        assertTrue(model.lastWay == null)
    }

    @Test
    fun inHebrewItSaysShabbat() {
        val app = MaslulApp.instance
        val before = app.store.data.value.settings.language
        app.store.updateSettings { it.copy(language = AppLanguage.HE) }
        try {
            routesAt(next(DayOfWeek.FRIDAY), LocalTime.of(9, 0))
            rule.waitUntil(120_000) { exists("last_way") }
            rule.onNodeWithTag("last_way").assert(hasText("לפני שבת", substring = true))
        Shots.take("last_way_hebrew")
        } finally {
            app.store.updateSettings { it.copy(language = before) }
        }
    }

    @Test
    fun simpleMaslulSaysItInBigType() {
        rule.activityRule.scenario.onActivity {
            val nav = ViewModelProvider(it)[AppNav::class.java]
            val simple = SimpleRoutesModel(nav, jerusalem, "Jerusalem")
            simple.planner.setTime(TimeMode.DEPART, next(DayOfWeek.FRIDAY).atTime(9, 0).atZone(IsraelZone))
            nav.push(simple)
        }
        rule.waitUntil(120_000) { exists("simple_last_way") }
        rule.onNodeWithTag("simple_last_way").assert(hasText("before Shabbat", substring = true))
        Shots.take("last_way_simple")
    }

    @Test
    fun onUnlessTurnedOffInSettings() {
        assertTrue(com.maslul.app.data.Settings().lastWay)
        // Turned off in the advanced settings: no last way, nor a lookup for it.
        rule.onNodeWithContentDescription("Settings").performClick()
        rule.onNodeWithText("The last way there").performScrollTo().assertIsDisplayed()
        rule.onNodeWithTag("last_way_switch").performScrollTo().performClick()
        rule.waitUntil(5_000) { !store.data.value.settings.lastWay }
        val (_, model) = routesAt(next(DayOfWeek.FRIDAY), LocalTime.of(9, 0))
        settled()
        Thread.sleep(20_000)
        rule.waitForIdle()
        assertTrue(!exists("last_way"))
        assertTrue(model.lastWay == null)
    }
}
