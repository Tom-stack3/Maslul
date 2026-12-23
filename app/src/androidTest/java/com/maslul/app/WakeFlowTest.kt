package com.maslul.app

import android.app.NotificationManager
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.lifecycle.ViewModelProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import com.maslul.app.data.AppLanguage
import com.maslul.app.data.GeoPoint
import com.maslul.app.data.Itinerary
import com.maslul.app.data.Leg
import com.maslul.app.data.Place
import com.maslul.app.data.StopCall
import com.maslul.app.data.TransitMode
import com.maslul.app.live.ActiveTrip
import com.maslul.app.live.LiveTripService
import com.maslul.app.ui.AppNav
import com.maslul.app.ui.nav.RouteDetailModel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import com.maslul.app.data.WakeUp
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant

/** "Wake me before my stop": a real live trip on a made-up ride, ringing as it nears the stop. */
@RunWith(AndroidJUnit4::class)
class WakeFlowTest {
    @get:Rule(order = 0)
    val permissions: GrantPermissionRule = GrantPermissionRule.grant(
        android.Manifest.permission.ACCESS_FINE_LOCATION,
        android.Manifest.permission.ACCESS_COARSE_LOCATION,
        android.Manifest.permission.POST_NOTIFICATIONS,
    )

    @get:Rule(order = 1)
    val rule = createAndroidComposeRule<MainActivity>()

    private val ctx get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val nm get() = ctx.getSystemService(NotificationManager::class.java)

    @Before
    fun setUp() {
        MaslulApp.instance.store.updateSettings { it.copy(language = AppLanguage.EN, simpleMode = false) }
        nm.cancelAll()
    }

    @After
    fun tearDown() {
        LiveTripService.stop(ctx)
        poll(10_000) { ActiveTrip.session.value == null }
        nm.cancelAll()
    }

    private fun poll(ms: Long, done: () -> Boolean): Boolean {
        val until = System.currentTimeMillis() + ms
        while (!done()) {
            if (System.currentTimeMillis() > until) return false
            Thread.sleep(250)
        }
        return true
    }

    private fun call(name: String, km: Double, at: Instant) =
        StopCall("s$name", name, null, 31.80 + km / 111.0, 35.10, at, at)

    /** A bus from Jerusalem way that started [ridMin] minutes ago and gets off in [leftMin] (far from the phone, so by the clock). */
    private fun ride(ridMin: Long, leftMin: Long): Itinerary {
        val now = Instant.now()
        val start = now.minusSeconds(ridMin * 60)
        val end = now.plusSeconds(leftMin * 60)
        val stops = (1..5).map { call("Stop $it", it * 4.0, start.plusSeconds((end.epochSecond - start.epochSecond) * it / 6)) }
        val leg = Leg(TransitMode.BUS, call("Board", 0.0, start), call("Ramot", 24.0, end), start, end, null, "Ramot", "480", null, null,
            null, "Egged", "wake-test-trip", null, stops, listOf(GeoPoint(31.80, 35.10), GeoPoint(31.80 + 24.0 / 111.0, 35.10)))
        return Itinerary("wake-test-${System.nanoTime()}", start, end, 0, listOf(leg))
    }

    private fun wakeShown() = nm.activeNotifications.firstOrNull { it.id == LiveTripService.WAKE_ID }

    @Test
    fun ringsBeforeTheStopUntilAwake() {
        LiveTripService.start(ctx, ride(30, 3), "Home")
        ActiveTrip.setWake(true)
        assertTrue("never rang", poll(20_000) { ActiveTrip.ringing.value && wakeShown() != null })
        val n = wakeShown()!!.notification
        assertEquals("Wake up: your stop is coming", n.extras.getString("android.title"))
        assertEquals("Get off at Ramot", n.extras.getString("android.text"))
        assertEquals("I'm awake", n.actions.single().title.toString())
        if (Shots.on) {
            InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand("cmd statusbar expand-notifications").close()
            Thread.sleep(1500)
            Shots.take("wake_ringing")
            InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand("cmd statusbar collapse").close()
        }
        // "I'm awake": quiet, and it doesn't ring again on this ride.
        n.actions.single().actionIntent.send()
        assertTrue(poll(5_000) { !ActiveTrip.ringing.value && wakeShown() == null })
        Thread.sleep(12_000)
        assertFalse(ActiveTrip.ringing.value)
    }

    @Test
    fun notWithTheSwitchOff() {
        LiveTripService.start(ctx, ride(30, 3), "Home")
        assertTrue(poll(10_000) { ActiveTrip.session.value?.state != null })
        Thread.sleep(12_000)
        assertFalse(ActiveTrip.ringing.value)
        assertTrue(wakeShown() == null)
        // Switched on now, near the stop: rings at once.
        ActiveTrip.setWake(true)
        assertTrue(poll(15_000) { ActiveTrip.ringing.value })
    }

    @Test
    fun notOnAShortRide() {
        LiveTripService.start(ctx, ride(8, 2), "Home")
        ActiveTrip.setWake(true)
        assertTrue(poll(10_000) { ActiveTrip.session.value?.state != null })
        Thread.sleep(12_000)
        assertFalse(ActiveTrip.ringing.value)
    }

    @Test
    fun notYetFarFromTheStop() {
        LiveTripService.start(ctx, ride(5, 30), "Home")
        ActiveTrip.setWake(true)
        assertTrue(poll(10_000) { ActiveTrip.session.value?.state != null })
        Thread.sleep(12_000)
        assertFalse(ActiveTrip.ringing.value)
        // Ending the trip leaves nothing behind.
        LiveTripService.stop(ctx)
        assertTrue(poll(10_000) { ActiveTrip.session.value == null })
        assertFalse(ActiveTrip.ringing.value)
    }

    @Test
    fun theSwitchOnTheWay() {
        val itin = ride(5, 30)
        lateinit var nav: AppNav
        rule.activityRule.scenario.onActivity { nav = ViewModelProvider(it)[AppNav::class.java] }
        val from = Place("Jerusalem Central", 31.80, 35.10)
        val to = Place("Ramot", 31.80 + 24.0 / 111.0, 35.10)
        rule.runOnUiThread { nav.push(RouteDetailModel(nav, itin, from, to)) }
        // Not on the way yet: no switch.
        rule.waitUntil(10_000) { rule.onAllNodes(hasTestTag("start_button")).fetchSemanticsNodes().isNotEmpty() }
        assertTrue(rule.onAllNodes(hasTestTag("wake_me")).fetchSemanticsNodes().isEmpty())
        LiveTripService.start(ctx, itin, to.name)
        rule.waitUntil(10_000) { rule.onAllNodes(hasTestTag("wake_me")).fetchSemanticsNodes().isNotEmpty() }
        assertFalse(ActiveTrip.session.value!!.wake)
        rule.onNodeWithTag("route_detail").performScrollToNode(hasTestTag("wake_me"))
        rule.onNodeWithTag("wake_me").performClick()
        assertTrue(ActiveTrip.session.value!!.wake)
        rule.onNodeWithTag("wake_me_switch", useUnmergedTree = true).assertIsOn()
        Shots.take("wake_switch")
        // Another way on the same trip keeps it.
        LiveTripService.start(ctx, ride(5, 25), to.name)
        assertTrue(ActiveTrip.session.value!!.wake)
        // This screen's way isn't the one on the go any more: its switch goes.
        rule.waitUntil(5_000) { rule.onAllNodes(hasTestTag("wake_me")).fetchSemanticsNodes().isEmpty() }
    }

    @Test
    fun switchedOffWhileRingingGoesQuiet() {
        LiveTripService.start(ctx, ride(30, 3), "Home")
        ActiveTrip.setWake(true)
        assertTrue(poll(20_000) { ActiveTrip.ringing.value })
        ActiveTrip.setWake(false)
        assertTrue("still ringing", poll(15_000) { !ActiveTrip.ringing.value && wakeShown() == null })
    }

    @Test
    fun swipingTheAlarmAwayIsAwakeToo() {
        LiveTripService.start(ctx, ride(30, 3), "Home")
        ActiveTrip.setWake(true)
        assertTrue(poll(20_000) { wakeShown() != null })
        wakeShown()!!.notification.deleteIntent.send()
        assertTrue(poll(5_000) { !ActiveTrip.ringing.value && wakeShown() == null })
        Thread.sleep(12_000)
        assertFalse(ActiveTrip.ringing.value)
    }

    @Test
    fun ringsAtMostAMinuteAndAHalf() {
        LiveTripService.start(ctx, ride(30, 3), "Home")
        ActiveTrip.setWake(true)
        assertTrue(poll(20_000) { ActiveTrip.ringing.value })
        Thread.sleep(60_000)
        assertTrue(ActiveTrip.ringing.value)
        assertTrue("rang past ${WakeUp.RING}", poll(40_000) { !ActiveTrip.ringing.value && wakeShown() == null })
        // And not again on this ride.
        Thread.sleep(12_000)
        assertFalse(ActiveTrip.ringing.value)
    }

    @Test
    fun anotherTripWhileRingingIsQuiet() {
        LiveTripService.start(ctx, ride(30, 3), "Home")
        ActiveTrip.setWake(true)
        assertTrue(poll(20_000) { ActiveTrip.ringing.value })
        LiveTripService.start(ctx, ride(5, 30), "Home")
        assertTrue(poll(10_000) { !ActiveTrip.ringing.value && wakeShown() == null })
        Thread.sleep(12_000)
        assertFalse(ActiveTrip.ringing.value)
    }

    @Test
    fun inHebrewAndRussian() {
        for ((lang, texts) in listOf(
            AppLanguage.HE to Triple("להתעורר: התחנה שלך מתקרבת", "לרדת בRamot", "אני ער/ה"),
            AppLanguage.RU to Triple("Просыпайтесь: скоро ваша остановка", "Выходите: Ramot", "Я не сплю"),
        )) {
            MaslulApp.instance.store.updateSettings { it.copy(language = lang) }
            LiveTripService.start(ctx, ride(30, 3), "Home")
            ActiveTrip.setWake(true)
            assertTrue("${lang.name}: never rang", poll(20_000) { wakeShown() != null })
            val n = wakeShown()!!.notification
            assertEquals(texts.first, n.extras.getString("android.title"))
            assertEquals(texts.second, n.extras.getString("android.text"))
            assertEquals(texts.third, n.actions.single().title.toString())
            LiveTripService.stop(ctx)
            assertTrue(poll(10_000) { ActiveTrip.session.value == null && wakeShown() == null })
        }
    }
}
