package com.maslul.app

import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.lifecycle.ViewModelProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.rule.GrantPermissionRule
import com.maslul.app.data.AppLanguage
import com.maslul.app.data.IsraelZone
import com.maslul.app.data.LastWay
import com.maslul.app.data.Place
import com.maslul.app.data.UserData
import com.maslul.app.ui.AppNav
import com.maslul.app.ui.nav.RoutesModel
import com.maslul.app.ui.nav.TimeMode
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.TemporalAdjusters

/** Going out, the routes say when the last way back home leaves (against the live services). */
@RunWith(AndroidJUnit4::class)
class WayBackFlowTest {
    @get:Rule(order = 0)
    val permissions: GrantPermissionRule = GrantPermissionRule.grant(
        android.Manifest.permission.ACCESS_FINE_LOCATION,
        android.Manifest.permission.ACCESS_COARSE_LOCATION,
    )

    @get:Rule(order = 1)
    val rule = createAndroidComposeRule<MainActivity>()

    private val store get() = MaslulApp.instance.store
    private lateinit var saved: UserData

    private val home = Place("Dizengoff Center", 32.0753, 34.7748)
    private val jerusalem = Place("Way back test: Jerusalem", 31.7890, 35.2030)
    private val haifa = Place("Way back test: Haifa", 32.7940, 34.9896)

    @Before
    fun setUp() {
        saved = store.data.value
        store.updateSettings { it.copy(language = AppLanguage.EN, simpleMode = false, wayBack = true) }
        store.setHome(home)
    }

    @After
    fun tearDown() = store.restore(saved)

    private fun exists(tag: String) = rule.onAllNodes(hasTestTag(tag)).fetchSemanticsNodes().isNotEmpty()

    private fun routes(from: Place, to: Place, day: LocalDate, time: LocalTime): Pair<AppNav, RoutesModel> {
        lateinit var nav: AppNav
        lateinit var model: RoutesModel
        rule.activityRule.scenario.onActivity {
            nav = ViewModelProvider(it)[AppNav::class.java]
            model = RoutesModel(nav, from, to)
            model.setTime(TimeMode.DEPART, day.atTime(time).atZone(IsraelZone))
            nav.push(model)
        }
        return nav to model
    }

    private fun next(day: DayOfWeek) = LocalDate.now(IsraelZone).plusDays(1).with(TemporalAdjusters.nextOrSame(day))

    /** Waits for the search and its follow-up lookups to settle. */
    private fun settle(model: RoutesModel) {
        rule.waitUntil(60_000) { !model.loading && model.itineraries.isNotEmpty() }
        Thread.sleep(25_000)
        rule.waitForIdle()
    }

    @Test
    fun aFridayInJerusalemSaysTheLastWayBackBeforeShabbat() {
        val (nav, model) = routes(home, jerusalem, next(DayOfWeek.FRIDAY), LocalTime.of(10, 0))
        rule.waitUntil(120_000) { exists("way_back") }
        val last = (model.wayBack as LastWay.Back.Last).way
        val leaves = last.start.atZone(IsraelZone)
        assertEquals(DayOfWeek.FRIDAY, leaves.dayOfWeek)
        assertTrue("leaves at $leaves", leaves.toLocalTime() in LocalTime.of(12, 0)..LocalTime.of(17, 30))
        assertTrue(LastWay.beforeShabbat(last))
        rule.onNodeWithTag("routes_list").performScrollToNode(hasTestTag("way_back"))
        Shots.take("way_back_friday")
        // Tapping it: the ways home from Jerusalem, leaving then.
        rule.onNodeWithTag("way_back").performClick()
        rule.waitUntil(5_000) { nav.current !== model }
        val back = nav.current as RoutesModel
        assertEquals(jerusalem.name, back.from.name)
        assertEquals(home.lat, back.to.lat, 1e-6)
        assertEquals(TimeMode.DEPART, back.timeMode)
        assertEquals(last.start.epochSecond / 60, back.time!!.toInstant().epochSecond / 60)
    }

    @Test
    fun anEveningInHaifaSaysTheLastWayBackTonight() {
        val (_, model) = routes(home, haifa, next(DayOfWeek.TUESDAY), LocalTime.of(18, 0))
        rule.waitUntil(120_000) { exists("way_back") }
        val last = (model.wayBack as LastWay.Back.Last).way
        val leaves = last.start.atZone(IsraelZone)
        // Late in the evening or past midnight, after getting there.
        assertTrue("leaves at $leaves", leaves.toLocalTime() >= LocalTime.of(21, 0) || leaves.toLocalTime() < LocalTime.of(4, 0))
        assertTrue(last.start.isAfter(model.itineraries.filter { it.firstTransit != null }.minOf { it.end }))
        assertTrue(last.firstTransit != null)
        // Home tonight, not a crawl through the night into the morning.
        assertTrue("home at ${last.end.atZone(IsraelZone)}", !last.end.isAfter(LastWay.serviceEnd(last.start).plusSeconds(3600)))
        rule.onNodeWithTag("routes_list").performScrollToNode(hasTestTag("way_back"))
        Shots.take("way_back_evening")
        // One short line, in every language, taking little of the screen.
        for (lang in listOf(AppLanguage.EN, AppLanguage.HE, AppLanguage.RU)) {
            store.updateSettings { it.copy(language = lang) }
            rule.waitForIdle()
            rule.onNodeWithTag("routes_list").performScrollToNode(hasTestTag("way_back"))
            oneLine(lang.name)
        }
        Shots.take("way_back_ru")
    }

    /** The note's text is on one line and not cut short, and the note is no taller than a line needs. */
    private fun oneLine(why: String) {
        val node = rule.onNodeWithTag("way_back").fetchSemanticsNode()
        val heightDp = node.boundsInRoot.height / rule.activity.resources.displayMetrics.density
        assertTrue("$why: ${heightDp}dp tall", heightDp <= 40f)
        val texts = rule.onAllNodes(androidx.compose.ui.test.hasAnyAncestor(hasTestTag("way_back")) and
            androidx.compose.ui.test.hasText("", substring = true), useUnmergedTree = true).fetchSemanticsNodes()
        texts.forEach { t ->
            val layouts = ArrayList<androidx.compose.ui.text.TextLayoutResult>()
            t.config.getOrElseNullable(androidx.compose.ui.semantics.SemanticsActions.GetTextLayoutResult) { null }?.action?.invoke(layouts)
            layouts.forEach { l ->
                assertEquals("$why: lines", 1, l.lineCount)
                assertTrue("$why: cut short: ${l.layoutInput.text}", !l.isLineEllipsized(0))
            }
        }
    }

    @Test
    fun offUnlessTurnedOnInSettings() {
        assertTrue(!com.maslul.app.data.Settings().wayBack)
        store.updateSettings { it.copy(wayBack = false) }
        val (_, model) = routes(home, haifa, next(DayOfWeek.TUESDAY), LocalTime.of(18, 0))
        settle(model)
        assertNull(model.wayBack)
        assertTrue(!exists("way_back"))
        rule.runOnUiThread { model.nav.pop() }
        // Turned on in the advanced settings.
        rule.onNodeWithContentDescription("Settings").performClick()
        assertTrue(!store.data.value.settings.wayBack)
        rule.onNodeWithTag("way_back_switch").performScrollTo().performClick()
        rule.waitUntil(5_000) { store.data.value.settings.wayBack }
        rule.onNodeWithText("The last way home").assertIsDisplayed()
    }

    @Test
    fun fridayEveningThereIsNoWayBackTillShabbatEnds() {
        val (_, model) = routes(home, jerusalem, next(DayOfWeek.FRIDAY), LocalTime.of(13, 30))
        rule.waitUntil(120_000) { exists("way_back") || (!model.loading && model.itineraries.isEmpty()) }
        // Getting there around 15:00: either the last bus back is just after, or none is left.
        when (val b = model.wayBack) {
            is LastWay.Back.Last -> assertTrue(LastWay.beforeShabbat(b.way))
            LastWay.Back.None -> Shots.take("way_back_none")
            null -> throw AssertionError("nothing said, with ${model.itineraries.size} ways there")
        }
    }

    @Test
    fun notOnTheWayToWorkInTheMorning() {
        val (_, model) = routes(home, haifa, next(DayOfWeek.TUESDAY), LocalTime.of(7, 0))
        settle(model)
        assertNull(model.wayBack)
        assertTrue(!exists("way_back"))
    }

    @Test
    fun notGoingHomeNorWithNoHome() {
        val (_, model) = routes(jerusalem, Place("Near home", 32.0780, 34.7760), next(DayOfWeek.TUESDAY), LocalTime.of(18, 0))
        settle(model)
        assertNull(model.wayBack)
        store.setHome(null)
        val (_, other) = routes(home, haifa, next(DayOfWeek.TUESDAY), LocalTime.of(18, 0))
        settle(other)
        assertNull(other.wayBack)
    }

    @Test
    fun aNewSearchForgetsTheOldWayBack() {
        val (_, model) = routes(home, haifa, next(DayOfWeek.TUESDAY), LocalTime.of(18, 0))
        rule.waitUntil(120_000) { model.wayBack != null }
        rule.runOnUiThread { model.setTime(TimeMode.DEPART, next(DayOfWeek.TUESDAY).atTime(LocalTime.of(7, 0)).atZone(IsraelZone)) }
        rule.waitUntil(5_000) { model.wayBack == null }
        settle(model)
        assertNull(model.wayBack)
    }
}
