package com.maslul.app

import android.util.Log
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextClearance
import androidx.lifecycle.ViewModelProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.rule.GrantPermissionRule
import com.maslul.app.data.AppLanguage
import com.maslul.app.data.BoardCandidate
import com.maslul.app.data.Combine
import com.maslul.app.data.GeoMath
import com.maslul.app.data.GeoPoint
import com.maslul.app.data.IsraelZone
import com.maslul.app.data.Itinerary
import com.maslul.app.data.Place
import com.maslul.app.data.PlaceKind
import com.maslul.app.data.StopCall
import com.maslul.app.ui.AppNav
import com.maslul.app.ui.nav.RoutesModel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Assume
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant

/**
 * Already on a bus, against the live services: real rides running now around busy places, each
 * planned on to a place by its next stop, by a stop further along, and to another city. Whatever
 * the planner answers, every option rides on from the bus you're on, never boards it again, and
 * offers getting off where it's quickest.
 */
@RunWith(AndroidJUnit4::class)
class OnBoardFlowTest {
    @get:Rule(order = 0)
    val permissions: GrantPermissionRule = GrantPermissionRule.grant(
        android.Manifest.permission.ACCESS_FINE_LOCATION,
        android.Manifest.permission.ACCESS_COARSE_LOCATION,
    )

    @get:Rule(order = 1)
    val rule = createAndroidComposeRule<MainActivity>()

    @Before
    fun setUp() {
        MaslulApp.instance.store.updateSettings { it.copy(language = AppLanguage.EN, simpleMode = false, onBoard = true) }
    }

    private val around = listOf(
        GeoPoint(32.0809, 34.7806), // Tel Aviv, Rabin Square
        GeoPoint(32.0680, 34.7700), // Tel Aviv, Allenby
        GeoPoint(32.0838, 34.7980), // Tel Aviv, Savidor station
        GeoPoint(31.7890, 35.2030), // Jerusalem central station
        GeoPoint(32.8050, 34.9900), // Haifa, Hadar
        GeoPoint(31.2430, 34.7930), // Be'er Sheva center
        GeoPoint(32.0166, 34.7790), // Holon
        GeoPoint(32.3290, 34.8570), // Netanya
    )
    private val telAviv = GeoPoint(32.0853, 34.7818)
    private val haifa = GeoPoint(32.7940, 34.9896)

    private fun Instant.hm() = atZone(IsraelZone).toLocalTime().toString().take(5)
    private fun describe(i: Itinerary) = i.legs.joinToString(" > ") { l ->
        if (l.mode.isTransit) "${l.lineLabel}@${l.start.hm()}-${l.end.hm()} ${l.from.name}→${l.to.name}" else "${l.mode} ${l.durationSec / 60}m"
    } + " ->${i.end.hm()}"

    /** A spot [m] metres east of [s]: by that stop, not at it. */
    private fun by(s: StopCall, m: Double = 150.0) = GeoPoint(s.lat, s.lon + m / (111_320.0 * Math.cos(Math.toRadians(s.lat))))

    private fun plan(ride: BoardCandidate, to: GeoPoint, toName: String): RoutesModel {
        lateinit var model: RoutesModel
        val p = Place(com.maslul.app.ui.nav.OnBoardModel.boardName(ride), telAviv.lat, telAviv.lon, kind = PlaceKind.ON_BOARD, tripId = ride.tripId)
        rule.activityRule.scenario.onActivity {
            val nav = ViewModelProvider(it)[AppNav::class.java]
            model = RoutesModel(nav, p, Place(toName, to.lat, to.lon))
            nav.push(model)
        }
        val until = System.currentTimeMillis() + 240_000
        var busy = true
        while (busy && System.currentTimeMillis() < until) {
            Thread.sleep(1_000)
            rule.runOnIdle { busy = model.searching || model.loading || model.refining }
        }
        rule.waitForIdle()
        return model
    }

    /** Rides running now around the busy places, with their trips known, one per line. */
    private fun ridesNow(max: Int): List<BoardCandidate> = runBlocking {
        val repo = MaslulApp.instance.repo
        around.flatMap { p -> runCatching { repo.boardCandidates(p) }.getOrDefault(emptyList()).filter { it.tripId != null }.take(3) }
            .distinctBy { it.lineLabel }
            .take(max)
    }

    private fun rules(label: String, model: RoutesModel, out: MutableList<String>) {
        var rows: List<Itinerary> = emptyList()
        rule.runOnIdle { rows = model.itineraries }
        val board = model.boarded ?: run { out += "$label: no next stop found (${model.error})"; return }
        val trip = model.onBoardTripId
        Log.i("OnBoard", "$label: next stop ${board.next.name} (${board.nextIndex}/${board.trip.intermediateStops.size + 1}), ${rows.size} options")
        rows.forEach { Log.i("OnBoard", "  ${describe(it)}") }
        if (rows.isEmpty()) out += "$label: no options (${model.error})"
        if (Combine.fold(rows).size != rows.size) out += "$label: an option shown twice"
        out += Repeats.find(rows).map { "$label: $it" }
        val now = Instant.now()
        for (row in rows) {
            // The screen hides an option whose connection live data says is already gone.
            if (!Combine.connects(row, now) { model.rideLive[it.rideKey] }) { Log.i("OnBoard", "  hidden, no longer connects: ${describe(row)}"); continue }
            val ridden = row.transitLegs.filter { it.tripId == trip }
            if (board.nextIndex > 0 && row.firstTransit?.tripId != trip) out += "$label: doesn't ride on from the bus: ${describe(row)}"
            if (ridden.size > 1) out += "$label: boards the bus it's on again: ${describe(row)}"
            if (ridden.any { it.alternatives.isNotEmpty() }) out += "$label: other buses offered for the one you're on: ${describe(row)}"
            // Off the bus you're on, as it's expected to run (late, often), and on to what's next: in time for it.
            val expected = Combine.expected(row, trip) { model.rideLive[it.rideKey] }
            val off = expected.legs.indexOfFirst { it.tripId == trip }
            val onto = expected.legs.withIndex().firstOrNull { (i, l) -> i > off && l.mode.isTransit }?.index
            if (off >= 0 && onto != null) {
                val ready = expected.legs[off].end.plusSeconds(expected.legs.subList(off + 1, onto).sumOf { it.durationSec })
                val boards = Combine.boards(expected.legs[onto], model.rideLive[expected.legs[onto].rideKey])
                // With the app's own leeway for catching a bus.
                if (boards.isBefore(ready.minusSeconds(90))) out += "$label: the next ride leaves before you're off the bus and there: ${describe(expected)}"
            }
        }
    }

    @Test
    fun ridesRunningNowPlanOnFromTheBusYoureOn() {
        val rides = ridesNow(6)
        Log.i("OnBoard", "rides: " + rides.joinToString { "${it.lineLabel} to ${it.headsign} (${it.stopName})" })
        Assume.assumeTrue("no rides running around the busy places now", rides.size >= 2)
        val repo = MaslulApp.instance.repo
        val problems = ArrayList<String>()
        var planned = 0
        for (ride in rides) {
            val trip = runBlocking { repo.trip(ride.tripId!!) } ?: continue
            val calls = listOf(trip.from) + trip.intermediateStops + trip.to
            val start = runBlocking { repo.onBoardStart(ride.tripId!!, null) } ?: continue
            val name = "${ride.lineLabel} to ${ride.headsign}"

            // 1. Going to a place by the next stop: getting off there and walking.
            val m1 = plan(ride, by(start.next), "by ${start.next.name}")
            planned++
            rules("$name, by the next stop", m1, problems)
            // The place is by the stop found here; the app, knowing where you are, may make another stop the next.
            val next = m1.boarded?.next?.takeIf { it.stopId == start.next.stopId }
            if (next == null) Log.i("OnBoard", "$name: the app's next stop is ${m1.boarded?.next?.name}, not ${start.next.name}")
            // Still at its first stop (it hasn't set off): walking there is getting off.
            val atFirst = m1.boarded?.nextIndex == 0
            if (next != null && m1.itineraries.none { r ->
                    // There, or at a stop on after it that's nearer the place (it's off to one side of the stop).
                    if (atFirst) r.transitLegs.isEmpty() else r.transitLegs.size == 1 && (GeoMath.distance(r.transitLegs[0].to.point, next.point) < 100 ||
                        GeoMath.distance(r.transitLegs[0].to.point, by(next)) < GeoMath.distance(next.point, by(next)))
                }) {
                problems += "$name, by the next stop: no option gets off at ${next.name} and walks"
            }

            // 2. By a stop a few further on: staying on to it.
            val k = (m1.boarded?.nextIndex ?: start.nextIndex) + 3
            if (k <= calls.lastIndex) {
                val m2 = plan(ride, by(calls[k]), "by ${calls[k].name}")
                planned++
                rules("$name, by ${calls[k].name}", m2, problems)
                // There or at a stop that gets you in sooner (a route can wind past a nearer one first).
                if (m2.itineraries.none { r -> r.transitLegs.size == 1 }) {
                    problems += "$name, by ${calls[k].name}: no option stays on to it and walks"
                }
            }

            // 3. By where it ends.
            val m3 = plan(ride, by(calls.last()), "by ${calls.last().name}")
            planned++
            rules("$name, by the last stop", m3, problems)
            // To the end, or off at a stop before it if that's sooner (a line can loop through town to its terminus).
            if (m3.itineraries.none { r -> r.transitLegs.size == 1 }) {
                problems += "$name, by the last stop: no option stays on and walks"
            }

            // 4. Another city.
            val far = if (GeoMath.distance(calls.last().point, telAviv) > 40_000) telAviv else haifa
            val m4 = plan(ride, far, if (far == telAviv) "Tel Aviv" else "Haifa")
            planned++
            rules("$name, to another city", m4, problems)
        }
        Log.i("OnBoard", "planned $planned times from ${rides.size} rides, ${problems.size} problems")
        problems.forEach { Log.w("OnBoard", it) }
        assertTrue("planned only $planned", planned >= 4)
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }

    /** Through the screens: the rides around, filtered by line, one picked, where to, the options from it. */
    @Test
    fun pickingTheBusFromTheListPlansFromIt() {
        rule.waitUntil(10_000) { rule.onAllNodes(hasTestTag("on_board")).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("on_board").performClick()
        val asked = System.currentTimeMillis()
        rule.waitUntil(120_000) {
            rule.onAllNodes(hasTestTag("onboard_list")).fetchSemanticsNodes().isNotEmpty() ||
                rule.onAllNodes(hasText("No rides found around you")).fetchSemanticsNodes().isNotEmpty() ||
                rule.onAllNodes(hasText("Can't tell which ride")).fetchSemanticsNodes().isNotEmpty()
        }
        Log.i("OnBoard", "rides around listed in ${(System.currentTimeMillis() - asked) / 1000} s")
        Assume.assumeTrue("no rides around the emulator's location now", rule.onAllNodes(hasTestTag("onboard_list")).fetchSemanticsNodes().isNotEmpty())
        Shots.take("on_board_list")
        // Type a line that's surely not around, then clear: the list comes back.
        rule.onNodeWithTag("onboard_filter").performTextInput("zzz")
        rule.waitUntil(5_000) { rule.onAllNodes(hasText("Nothing", substring = true)).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("onboard_filter").performTextClearance()
        val row = hasText("Live ·", substring = true) or hasText("Due at", substring = true)
        rule.waitUntil(5_000) { rule.onAllNodes(row).fetchSemanticsNodes().isNotEmpty() }
        // The first ride.
        rule.onAllNodes(row)[0].performClick()
        rule.waitUntil(60_000) { rule.onAllNodes(hasTestTag("field_to")).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("field_to").performTextInput("azrieli")
        val azrieli = (hasText("Azrieli", substring = true, ignoreCase = true) or hasText("עזריאלי", substring = true)) and !hasSetTextAction()
        rule.waitUntil(20_000) { rule.onAllNodes(azrieli).fetchSemanticsNodes().isNotEmpty() }
        rule.onAllNodes(azrieli)[0].performClick()
        rule.waitUntil(120_000) {
            rule.onAllNodes(hasTestTag("routes_list")).fetchSemanticsNodes().isNotEmpty() ||
                rule.onAllNodes(hasText("Couldn't", substring = true)).fetchSemanticsNodes().isNotEmpty()
        }
        rule.waitUntil(10_000) { rule.onAllNodes(hasText("On bus", substring = true) or hasText("On the", substring = true)).fetchSemanticsNodes().isNotEmpty() }
        Shots.take("on_board_routes")
        // On board there's nothing to leave for, and you can't swap where you are with where you're going.
        assertTrue(rule.onAllNodes(hasText("leave in", substring = true, ignoreCase = true)).fetchSemanticsNodes().isEmpty())
    }
}
