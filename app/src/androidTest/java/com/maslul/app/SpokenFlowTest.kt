package com.maslul.app

import android.speech.tts.TextToSpeech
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
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant

/**
 * "Read out stops": a real live trip on a made-up bus through where the emulator is (central Tel
 * Aviv, set with `adb emu geo fix 34.7818 32.0853`), so it's mid-ride between known stops.
 */
@RunWith(AndroidJUnit4::class)
class SpokenFlowTest {
    @get:Rule(order = 0)
    val permissions: GrantPermissionRule = GrantPermissionRule.grant(
        android.Manifest.permission.ACCESS_FINE_LOCATION,
        android.Manifest.permission.ACCESS_COARSE_LOCATION,
        android.Manifest.permission.POST_NOTIFICATIONS,
    )

    @get:Rule(order = 1)
    val rule = createAndroidComposeRule<MainActivity>()

    private val ctx get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val here = GeoPoint(32.0853, 34.7818)
    private val kmLat = 1.0 / 111.195

    @Before
    fun setUp() = MaslulApp.instance.store.updateSettings { it.copy(language = AppLanguage.EN, simpleMode = false) }

    @After
    fun tearDown() {
        LiveTripService.stop(ctx)
        poll(10_000) { ActiveTrip.session.value == null }
    }

    private fun poll(ms: Long, done: () -> Boolean): Boolean {
        val until = System.currentTimeMillis() + ms
        while (!done()) {
            if (System.currentTimeMillis() > until) return false
            Thread.sleep(250)
        }
        return true
    }

    /** A bus north through here, a stop every km; the phone is [atKm] along it. The last stop is "Ramot". */
    private fun ride(atKm: Double, stops: Int = 6): Itinerary {
        // Two minutes a km, so the timetable agrees with where the phone is (before the first fix too).
        val start = Instant.now().minusSeconds((atKm * 120).toLong())
        val end = start.plusSeconds(stops * 120L)
        fun call(name: String, km: Double, i: Int) =
            StopCall("s$name", name, null, here.lat + (km - atKm) * kmLat, here.lon, start.plusSeconds(i * 120L), start.plusSeconds(i * 120L))
        val mid = (1 until stops).map { call("Stop $it", it.toDouble(), it) }
        val leg = Leg(TransitMode.BUS, call("Board", 0.0, 0), call("Ramot", stops.toDouble(), stops), start, end, null, "Ramot", "480",
            null, null, null, "Egged", "speak-test-trip", null, mid,
            listOf(GeoPoint(here.lat - atKm * kmLat, here.lon), GeoPoint(here.lat + (stops - atKm) * kmLat, here.lon)))
        return Itinerary("speak-test-${System.nanoTime()}", start, end, 0, listOf(leg))
    }

    @Test
    fun readsOutTheNextStop() {
        LiveTripService.start(ctx, ride(3.4), "Home")
        ActiveTrip.setSpeak(true)
        assertTrue("said ${ActiveTrip.spoken.value}", poll(20_000) { ActiveTrip.spoken.value.isNotEmpty() })
        assertEquals("Next stop: Stop 4", ActiveTrip.spoken.value.first())
        // Once: still between the same stops, nothing more.
        Thread.sleep(12_000)
        assertEquals(listOf("Next stop: Stop 4"), ActiveTrip.spoken.value)
    }

    @Test
    fun saysToGetOffAtTheNextStop() {
        LiveTripService.start(ctx, ride(5.4), "Home")
        ActiveTrip.setSpeak(true)
        assertTrue(poll(20_000) { ActiveTrip.spoken.value.isNotEmpty() })
        assertEquals("Get off at the next stop, Ramot", ActiveTrip.spoken.value.first())
    }

    @Test
    fun inHebrewToo() {
        MaslulApp.instance.store.updateSettings { it.copy(language = AppLanguage.HE) }
        LiveTripService.start(ctx, ride(3.4), "Home")
        ActiveTrip.setSpeak(true)
        assertTrue(poll(20_000) { ActiveTrip.spoken.value.isNotEmpty() })
        assertEquals("התחנה הבאה: Stop 4", ActiveTrip.spoken.value.first())
    }

    @Test
    fun silentWithTheSwitchOff() {
        LiveTripService.start(ctx, ride(3.4), "Home")
        assertTrue(poll(10_000) { ActiveTrip.session.value?.state != null })
        Thread.sleep(12_000)
        assertTrue(ActiveTrip.spoken.value.isEmpty())
    }

    @Test
    fun thePhoneCanSpeak() {
        // The emulator's speech engine starts (else the read-out would be text only).
        val ready = CompletableDeferred<Int>()
        lateinit var tts: TextToSpeech
        rule.runOnUiThread { tts = TextToSpeech(ctx) { ready.complete(it) } }
        assertEquals(TextToSpeech.SUCCESS, runBlocking { withTimeout(20_000) { ready.await() } })
        tts.shutdown()
    }

    @Test
    fun theSwitchOnTheWay() {
        val itin = ride(3.4)
        lateinit var nav: AppNav
        rule.activityRule.scenario.onActivity { nav = ViewModelProvider(it)[AppNav::class.java] }
        val to = Place("Ramot", here.lat + 2.6 * kmLat, here.lon)
        rule.runOnUiThread { nav.push(RouteDetailModel(nav, itin, Place("Board", here.lat - 3.4 * kmLat, here.lon), to)) }
        rule.waitUntil(10_000) { rule.onAllNodes(hasTestTag("start_button")).fetchSemanticsNodes().isNotEmpty() }
        assertTrue(rule.onAllNodes(hasTestTag("read_out")).fetchSemanticsNodes().isEmpty())
        LiveTripService.start(ctx, itin, to.name)
        rule.waitUntil(10_000) { rule.onAllNodes(hasTestTag("read_out")).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("route_detail").performScrollToNode(hasTestTag("read_out"))
        rule.onNodeWithTag("read_out").performClick()
        assertTrue(ActiveTrip.session.value!!.speak)
        rule.onNodeWithTag("read_out_switch", useUnmergedTree = true).assertIsOn()
        assertTrue(poll(20_000) { ActiveTrip.spoken.value.isNotEmpty() })
        Shots.take("read_out_switch")
        // Another way on the same trip keeps reading out, and what was said.
        LiveTripService.start(ctx, ride(3.4), to.name)
        assertTrue(ActiveTrip.session.value!!.speak)
        assertTrue(ActiveTrip.spoken.value.isNotEmpty())
    }
}
