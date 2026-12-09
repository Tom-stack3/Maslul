package com.maslul.app

import android.content.ContentValues
import android.net.Uri
import android.provider.CalendarContract
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.ViewModelProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import com.maslul.app.data.AppLanguage
import com.maslul.app.data.GeoMath
import com.maslul.app.data.GeoPoint
import com.maslul.app.data.IsraelZone
import com.maslul.app.data.UserData
import com.maslul.app.ui.AppNav
import com.maslul.app.ui.nav.NavHomeModel
import com.maslul.app.ui.nav.RoutesModel
import com.maslul.app.ui.nav.SettingsModel
import com.maslul.app.ui.nav.TimeMode
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

/** The home screen says when to leave for the next event in the calendar (live services, a calendar of the test's own). */
@RunWith(AndroidJUnit4::class)
class CalendarFlowTest {
    @get:Rule(order = 0)
    val permissions: GrantPermissionRule = GrantPermissionRule.grant(
        android.Manifest.permission.ACCESS_FINE_LOCATION,
        android.Manifest.permission.ACCESS_COARSE_LOCATION,
        android.Manifest.permission.READ_CALENDAR,
        android.Manifest.permission.WRITE_CALENDAR,
    )

    @get:Rule(order = 1)
    val rule = createAndroidComposeRule<MainActivity>()

    private val ctx get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val store get() = MaslulApp.instance.store
    private lateinit var saved: UserData
    private var calendarId = -1L

    /** Tomorrow 08:30, Israel time: buses run, whatever the time of the test. */
    private val morning = LocalDate.now(IsraelZone).plusDays(1).atTime(LocalTime.of(8, 30)).atZone(IsraelZone).toInstant()
    private val telAviv = GeoPoint(32.0853, 34.7818)

    private fun syncUri(uri: Uri) = uri.buildUpon()
        .appendQueryParameter(CalendarContract.CALLER_IS_SYNCADAPTER, "true")
        .appendQueryParameter(CalendarContract.Calendars.ACCOUNT_NAME, ACCOUNT)
        .appendQueryParameter(CalendarContract.Calendars.ACCOUNT_TYPE, CalendarContract.ACCOUNT_TYPE_LOCAL).build()

    @Before
    fun setUp() {
        saved = store.data.value
        store.updateSettings { it.copy(language = AppLanguage.EN, simpleMode = false, calendar = true) }
        InstrumentationRegistry.getInstrumentation().uiAutomation
            .executeShellCommand("cmd location set-location-enabled true").close()
        // A local calendar of the test's own, removed after.
        ctx.contentResolver.delete(syncUri(CalendarContract.Calendars.CONTENT_URI), "${CalendarContract.Calendars.ACCOUNT_NAME} = ?", arrayOf(ACCOUNT))
        calendarId = ctx.contentResolver.insert(syncUri(CalendarContract.Calendars.CONTENT_URI), ContentValues().apply {
            put(CalendarContract.Calendars.ACCOUNT_NAME, ACCOUNT)
            put(CalendarContract.Calendars.ACCOUNT_TYPE, CalendarContract.ACCOUNT_TYPE_LOCAL)
            put(CalendarContract.Calendars.NAME, ACCOUNT)
            put(CalendarContract.Calendars.CALENDAR_DISPLAY_NAME, ACCOUNT)
            put(CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL, CalendarContract.Calendars.CAL_ACCESS_OWNER)
            put(CalendarContract.Calendars.OWNER_ACCOUNT, ACCOUNT)
            put(CalendarContract.Calendars.VISIBLE, 1)
            put(CalendarContract.Calendars.SYNC_EVENTS, 1)
        })!!.lastPathSegment!!.toLong()
    }

    @After
    fun tearDown() {
        ctx.contentResolver.delete(syncUri(CalendarContract.Calendars.CONTENT_URI), "${CalendarContract.Calendars.ACCOUNT_NAME} = ?", arrayOf(ACCOUNT))
        store.restore(saved)
    }

    private fun event(title: String, start: Instant, location: String) {
        ctx.contentResolver.insert(CalendarContract.Events.CONTENT_URI, ContentValues().apply {
            put(CalendarContract.Events.CALENDAR_ID, calendarId)
            put(CalendarContract.Events.TITLE, title)
            put(CalendarContract.Events.EVENT_LOCATION, location)
            put(CalendarContract.Events.DTSTART, start.toEpochMilli())
            put(CalendarContract.Events.DTEND, start.plusSeconds(3600).toEpochMilli())
            put(CalendarContract.Events.EVENT_TIMEZONE, "Asia/Jerusalem")
        })
    }

    private fun poll(ms: Long, done: () -> Boolean) {
        val until = System.currentTimeMillis() + ms
        while (!done()) {
            check(System.currentTimeMillis() < until) { "not done in $ms ms" }
            Thread.sleep(200)
        }
    }

    private fun exists(tag: String) = rule.onAllNodes(hasTestTag(tag)).fetchSemanticsNodes().isNotEmpty()

    /** The home screen, its time set to [now], looking again. */
    private fun home(now: Instant = morning): Pair<AppNav, NavHomeModel> {
        lateinit var nav: AppNav
        rule.activityRule.scenario.onActivity { nav = ViewModelProvider(it)[AppNav::class.java] }
        val model = nav.current as NavHomeModel
        model.clock = { now }
        // Off and on: the screen looks again at once, by the new time.
        store.updateSettings { it.copy(calendar = false) }
        rule.waitForIdle()
        store.updateSettings { it.copy(calendar = true) }
        return nav to model
    }

    @Test
    fun saysWhenToLeaveForTheNextEventAndOpensTheWaysThere() {
        event("Dentist", morning.plusSeconds(90 * 60), "Tel Aviv University")
        event("Stand-up", morning.plusSeconds(30 * 60), "https://zoom.us/j/123456789")
        val (nav, model) = home()
        rule.waitUntil(60_000) { exists("event_card") }
        val t = model.eventTrip!!
        assertEquals("Dentist", t.event.title)
        assertTrue("found ${t.place.name}", GeoMath.distance(t.place.point, GeoPoint(32.1133, 34.8044)) < 1_500)
        assertEquals(morning.plusSeconds(85 * 60), t.arriveBy)
        val way = t.way!!
        assertTrue(!way.end.isAfter(t.arriveBy))
        assertTrue(way.start.isAfter(morning))
        rule.onNodeWithTag("event_card").performScrollTo()
        Shots.take("calendar_card")
        rule.onNodeWithTag("event_card").performClick()
        // Polled without driving Compose's test clock: the routes list scrolls on its first layout,
        // which the test clock's own layout pass trips over ("Iteration already started").
        poll(5_000) { nav.current is RoutesModel }
        val routes = nav.current as RoutesModel
        assertEquals(TimeMode.ARRIVE, routes.timeMode)
        assertEquals(t.arriveBy, routes.time!!.toInstant())
        assertEquals(t.place.name, routes.to.name)
        poll(90_000) { !routes.loading && routes.itineraries.isNotEmpty() }
        Shots.take("calendar_routes")
    }

    @Test
    fun onlyOnlineEventsSayNothing() {
        event("Call", morning.plusSeconds(60 * 60), "Microsoft Teams Meeting")
        event("Webinar", morning.plusSeconds(120 * 60), "")
        val (_, model) = home()
        Thread.sleep(8_000)
        rule.waitForIdle()
        assertNull(model.eventTrip)
        assertFalse(exists("event_card"))
    }

    @Test
    fun aPlaceThatCantBeFoundSaysNothing() {
        event("Somewhere", morning.plusSeconds(60 * 60), "Qzxwv Plorkville 99999")
        val (_, model) = home()
        Thread.sleep(15_000)
        rule.waitForIdle()
        assertNull(model.eventTrip)
    }

    @Test
    fun tooLateToMakeItSaysSo() {
        // Ten minutes to get across town to Haifa: no way.
        event("Meeting", morning.plusSeconds(15 * 60), "Haifa Center HaShmona")
        val (_, model) = home()
        rule.waitUntil(90_000) { exists("event_card") }
        assertNull(model.eventTrip!!.way)
        rule.onNodeWithTag("event_card").performScrollTo()
        Shots.take("calendar_late")
    }

    @Test
    fun offInSettingsNothingIsRead() {
        event("Dentist", morning.plusSeconds(90 * 60), "Tel Aviv University")
        val (nav, model) = home()
        rule.waitUntil(60_000) { exists("event_card") }
        // Switched off in Settings: the card goes.
        rule.runOnUiThread { nav.push(SettingsModel(nav)) }
        rule.onNodeWithTag("calendar_switch").performScrollTo().performClick()
        assertFalse(store.data.value.settings.calendar)
        rule.runOnUiThread { nav.pop() }
        rule.waitUntil(10_000) { model.eventTrip == null && !exists("event_card") }
        // And on again (allowed already): back.
        rule.runOnUiThread { nav.push(SettingsModel(nav)) }
        rule.onNodeWithTag("calendar_switch").performScrollTo().performClick()
        assertTrue(store.data.value.settings.calendar)
        rule.runOnUiThread { nav.pop() }
        rule.waitUntil(60_000) { exists("event_card") }
    }

    private companion object {
        const val ACCOUNT = "maslul-test"
    }
}
