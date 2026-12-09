package com.maslul.app

import android.app.NotificationManager
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.lifecycle.ViewModelProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import com.maslul.app.data.AppLanguage
import com.maslul.app.data.BusWatch
import com.maslul.app.data.GeoPoint
import com.maslul.app.data.Place
import com.maslul.app.data.TransitMode
import com.maslul.app.live.BusWatchService
import com.maslul.app.live.BusWatches
import com.maslul.app.ui.AppNav
import com.maslul.app.ui.lines.StopModel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant

/** "Tell me when it's close", against the live stop boards. */
@RunWith(AndroidJUnit4::class)
class BusWatchFlowTest {
    @get:Rule(order = 0)
    val permissions: GrantPermissionRule = GrantPermissionRule.grant(android.Manifest.permission.POST_NOTIFICATIONS)

    @get:Rule(order = 1)
    val rule = createAndroidComposeRule<MainActivity>()

    private val ctx get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val nm get() = ctx.getSystemService(NotificationManager::class.java)

    /** Tel Aviv Central Station (Levinsky): a board with something on it at any hour. */
    private val stopId = "il-Israel-MOT_13357"

    @Before
    fun setUp() {
        MaslulApp.instance.store.updateSettings { it.copy(language = AppLanguage.EN, simpleMode = false) }
        nm.cancelAll()
    }

    @After
    fun tearDown() {
        BusWatches.all.value.forEach { BusWatches.stop(ctx, it.key) }
        nm.cancelAll()
    }

    private fun shown(id: Int) = nm.activeNotifications.firstOrNull { it.id == id }

    private fun watch(scheduledInMin: Long, lead: Int) = BusWatch(
        tripId = "test-trip-${System.nanoTime()}", stopId = stopId, stopName = "Central Station", line = "18",
        mode = TransitMode.BUS, headsign = "Bat Yam", leadMin = lead,
        scheduled = Instant.now().plusSeconds(scheduledInMin * 60).epochSecond,
    )

    @Test
    fun aBusWithinItsLeadIsSaidAtOnceAndTheWatchEnds() {
        // Not on the board (a made-up trip), so by its timetable time: 3 minutes away, told 5 before.
        val w = watch(3, 5)
        BusWatches.start(ctx, w)
        rule.waitUntil(30_000) { shown(BusWatchService.alertId(w)) != null }
        val n = shown(BusWatchService.alertId(w))!!.notification
        assertTrue(n.extras.getString("android.title")!!, n.extras.getString("android.title")!!.startsWith("Bus 18 is "))
        assertEquals("To Bat Yam, at Central Station · scheduled", n.extras.getString("android.text"))
        // Done with it: the service and its ongoing notification go.
        rule.waitUntil(10_000) { BusWatches.all.value.isEmpty() && shown(BusWatchService.ONGOING_ID) == null }
        // Shown in the shade, for the PR.
        if (Shots.on) {
            BusWatches.start(ctx, watch(40, 5))
            rule.waitUntil(30_000) { shown(BusWatchService.ONGOING_ID)?.notification?.extras?.getString("android.text")?.contains("min away") == true }
            InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand("cmd statusbar expand-notifications").close()
            Thread.sleep(1500)
            Shots.take("bus_watch_shade")
            InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand("cmd statusbar collapse").close()
        }
    }

    @Test
    fun aFarBusIsWatchedQuietlyUntilStopped() {
        val w = watch(40, 5)
        BusWatches.start(ctx, w)
        rule.waitUntil(30_000) { shown(BusWatchService.ONGOING_ID)?.notification?.extras?.getString("android.text")?.contains("min away") == true }
        val n = shown(BusWatchService.ONGOING_ID)!!.notification
        assertEquals("Watching Bus 18 at Central Station", n.extras.getString("android.title"))
        assertTrue(n.extras.getString("android.text")!!.matches(Regex("Bus 18 · (39|40|41) min away")))
        assertTrue(shown(BusWatchService.alertId(w)) == null)
        // A second bus: both in one notification.
        val w2 = watch(50, 10)
        BusWatches.start(ctx, w2)
        rule.waitUntil(30_000) { shown(BusWatchService.ONGOING_ID)?.notification?.extras?.getString("android.title") == "Watching 2 buses" }
        BusWatches.stop(ctx, w.key)
        BusWatches.stop(ctx, w2.key)
        rule.waitUntil(10_000) { shown(BusWatchService.ONGOING_ID) == null }
        assertTrue(shown(BusWatchService.alertId(w)) == null)
    }

    @Test
    fun aBusLongGoneEndsTheWatchSilently() {
        val w = watch(-10, 5)
        BusWatches.start(ctx, w)
        rule.waitUntil(30_000) { BusWatches.all.value.isEmpty() }
        rule.waitUntil(10_000) { shown(BusWatchService.ONGOING_ID) == null }
        assertTrue(shown(BusWatchService.alertId(w)) == null)
    }

    @Test
    fun longPressALineOnTheBoardToBeTold() {
        // A stop near the centre with something leaving soon (it's quiet at night).
        val stop = runBlocking {
            val repo = MaslulApp.instance.repo
            (listOf(Place("Central Station", 32.05693, 34.779057, stopId = stopId)) + repo.nearbyStops(GeoPoint(32.0853, 34.7818)))
                .firstOrNull { p -> p.stopId?.let { id -> runCatching { repo.stopBoard(id) }.getOrNull()?.any {
                    it.departure.scheduled.isAfter(Instant.now().plusSeconds(4 * 60)) } } == true }
        }
        assumeTrue("nothing leaves soon nearby", stop != null)
        lateinit var nav: AppNav
        rule.activityRule.scenario.onActivity { nav = ViewModelProvider(it)[AppNav::class.java] }
        rule.runOnUiThread { nav.push(StopModel(nav, stop!!)) }
        val model = nav.current as StopModel
        // A line whose next bus is more than 4 minutes away, so it isn't told at once.
        rule.waitUntil(60_000) { model.entries.isNotEmpty() }
        rule.waitForIdle()
        val trip = model.entries.groupBy { "${it.departure.routeId}|${it.departure.headsign}" }.values.map { it.first() }
            .first { (it.live?.best ?: it.departure.scheduled).isAfter(Instant.now().plusSeconds(4 * 60)) }.departure.tripId
        val row = hasTestTag("board_row:$trip")
        rule.onNode(hasTestTag("stop_board")).performScrollToNode(row)
        rule.onNode(row).performTouchInput { longClick() }
        rule.waitUntil(5_000) { rule.onAllNodes(hasTestTag("watch_dialog")).fetchSemanticsNodes().isNotEmpty() }
        Shots.take("bus_watch_dialog")
        rule.onNodeWithTag("lead_2").performClick()
        rule.onNodeWithTag("watch_confirm").performClick()
        rule.waitUntil(5_000) { BusWatches.all.value.size == 1 }
        val w = BusWatches.all.value.single()
        assertEquals(2, w.leadMin)
        assertEquals(stop!!.stopId, w.stopId)
        assertEquals(stop.name, w.stopName)
        // The row shows it's watched.
        rule.waitUntil(5_000) { rule.onAllNodes(hasTestTag("watched_bell"), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        rule.waitUntil(30_000) { shown(BusWatchService.ONGOING_ID) != null }
        Shots.take("bus_watch_board")
        // Long-press again: stop watching.
        rule.onNode(row).performTouchInput { longClick() }
        rule.waitUntil(5_000) { rule.onAllNodes(hasTestTag("watch_stop")).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("watch_stop").performClick()
        rule.waitUntil(10_000) { BusWatches.all.value.isEmpty() && shown(BusWatchService.ONGOING_ID) == null }
        assertTrue(rule.onAllNodes(hasTestTag("watched_bell"), useUnmergedTree = true).fetchSemanticsNodes().isEmpty())
    }
}
