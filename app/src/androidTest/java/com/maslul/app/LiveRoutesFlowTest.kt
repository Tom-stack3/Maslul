package com.maslul.app

import android.util.Log
import androidx.lifecycle.ViewModelProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.rule.GrantPermissionRule
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.maslul.app.data.AppLanguage
import com.maslul.app.data.Combine
import com.maslul.app.data.IsraelZone
import com.maslul.app.data.Itinerary
import com.maslul.app.data.Place
import com.maslul.app.data.Ranking
import com.maslul.app.ui.AppNav
import com.maslul.app.ui.nav.RoutesModel
import com.maslul.app.ui.nav.TimeMode
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.TemporalAdjusters

/**
 * Real trips against the live services, between busy places around the country, at weekday rush hours.
 * Whatever the planner answers, the options shown must keep to the rules:
 * - no option is another one taken on a bus it already offers (shown twice);
 * - no option's first change is tight when it offers an earlier bus on that ride that leaves time to spare;
 * - no option leaves before the time asked.
 */
@RunWith(AndroidJUnit4::class)
class LiveRoutesFlowTest {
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

    private val pairs = listOf(
        Place("Tel Aviv Savidor station", 32.0838, 34.7980) to Place("Tel Aviv University", 32.1133, 34.8044),
        Place("Dizengoff Center", 32.0753, 34.7748) to Place("Ramat Gan Diamond Exchange", 32.0835, 34.8020),
        Place("Jaffa clock tower", 32.0548, 34.7562) to Place("Holon Azrieli", 32.0166, 34.7790),
        Place("Haifa Hof HaCarmel", 32.7930, 34.9570) to Place("Haifa Technion", 32.7767, 35.0231),
        Place("Haifa Lev HaMifratz", 32.7920, 35.0380) to Place("Kiryat Bialik", 32.8370, 35.0860),
        Place("Jerusalem central station", 31.7890, 35.2030) to Place("Hebrew University Mount Scopus", 31.7940, 35.2420),
        Place("Netanya central", 32.3290, 34.8570) to Place("Herzliya Pituach", 32.1650, 34.8080),
        Place("Rishon LeZion center", 31.9640, 34.8040) to Place("Rehovot station", 31.9090, 34.8080),
        Place("Ashdod center", 31.8000, 34.6500) to Place("Ashkelon center", 31.6690, 34.5710),
        Place("Be'er Sheva center", 31.2430, 34.7930) to Place("Ben-Gurion University", 31.2620, 34.8010),
        Place("Kfar Saba center", 32.1750, 34.9070) to Place("Ra'anana Ahuza", 32.1840, 34.8710),
        Place("Nazareth", 32.7020, 35.2980) to Place("Afula", 32.6080, 35.2890),
    )

    private val walkMps get() = MaslulApp.instance.store.data.value.settings.walkSpeed.mps
    private fun Instant.hm() = atZone(IsraelZone).toLocalTime().toString().take(5)
    private fun describe(i: Itinerary) = i.transitLegs.joinToString(" > ") { l ->
        "${l.lineLabel}@${l.start.hm()}[${l.options.joinToString(",") { o -> "${o.lineLabel}@${o.start.hm()}" }}]"
    } + " ->${i.end.hm()}"

    private fun search(from: Place, to: Place, at: java.time.ZonedDateTime): RoutesModel {
        lateinit var model: RoutesModel
        rule.activityRule.scenario.onActivity {
            val nav = ViewModelProvider(it)[AppNav::class.java]
            model = RoutesModel(nav, from, to)
            model.setTime(TimeMode.DEPART, at)
            nav.push(model)
        }
        // Done once the search has finished looking things up: the other buses and lines come after the first answer.
        val until = System.currentTimeMillis() + 240_000
        var busy = true
        while (busy && System.currentTimeMillis() < until) {
            Thread.sleep(1_000)
            rule.runOnIdle { busy = model.searching || model.loading || model.refining }
        }
        rule.waitForIdle()
        return model
    }

    /** Rides that were swapped for an earlier bus, over all trips. */
    private var swaps = 0
    private var tight = 0

    private fun check(label: String, model: RoutesModel, asked: Instant): List<String> {
        var rows: List<Itinerary> = emptyList()
        var planned: List<Itinerary> = emptyList()
        rule.runOnIdle { rows = model.itineraries; planned = model.plannerOptions }
        val out = ArrayList<String>()
        Log.i("LiveRoutes", "$label: ${rows.size} options")
        rows.forEach { Log.i("LiveRoutes", "  ${describe(it)}") }
        out += Repeats.find(rows).map { "$label: $it" }
        if (Combine.fold(rows).size != rows.size) {
            out += "$label: an option shown twice: " + rows.filter { x -> rows.any { k -> k !== x && Combine.fold(listOf(k, x)).size == 1 } }.map { describe(it) }
        }
        val repo = MaslulApp.instance.repo
        val modes = MaslulApp.instance.store.data.value.settings.modes
        for (row in rows) {
            val first = row.firstTransit ?: continue
            if (first.start.isBefore(asked)) out += "$label: leaves before the time asked: ${describe(row)}"
            // As the planner had it: a swapped bus must leave earlier, get in at the same time, and change with time to spare.
            val was = planned.firstOrNull { it.id == row.id }?.firstTransit
            if (was != null && !Combine.sameTrip(was, first)) {
                swaps++
                Log.i("LiveRoutes", "  swapped ${was.lineLabel}@${was.start.hm()} for ${first.lineLabel}@${first.start.hm()}: ${describe(row)}")
                if (!first.start.isBefore(was.start)) out += "$label: swapped for a later bus: ${describe(row)}"
                if (Ranking.transfers(row, walkMps).firstOrNull()?.tight == true) out += "$label: swapped and still tight: ${describe(row)}"
                if (planned.first { it.id == row.id }.end != row.end) out += "$label: swapped and gets in at another time: ${describe(row)}"
            }
            // Still tight: no bus between the same stops, as the app looks them up, would have made it with time to spare.
            if (Ranking.transfers(row, walkMps).firstOrNull()?.tight == true) {
                tight++
                val rides = kotlinx.coroutines.runBlocking { runCatching { repo.rideAlternatives(first, modes) }.getOrDefault(emptyList()) }
                val safer = Combine.safer(row, rides, asked, walkMps)
                if (safer !== row) out += "$label: tight first change, but ${safer.firstTransit?.lineLabel}@${safer.firstTransit?.start?.hm()} leaves time: ${describe(row)}"
            }
        }
        return out
    }

    private fun next(day: DayOfWeek) = LocalDate.now(IsraelZone).plusDays(1).with(TemporalAdjusters.nextOrSame(day))

    @Test
    fun realTripsAroundTheCountryKeepTheRules() {
        val problems = ArrayList<String>()
        var searched = 0
        var options = 0
        for ((time, day) in listOf(LocalTime.of(7, 50) to DayOfWeek.TUESDAY, LocalTime.of(17, 20) to DayOfWeek.WEDNESDAY)) {
            for ((from, to) in pairs) {
                val at = next(day).atTime(time).atZone(IsraelZone)
                val label = "${from.name} -> ${to.name} ${day.name.take(3)} $time"
                val model = search(from, to, at)
                if (model.itineraries.isEmpty()) { Log.i("LiveRoutes", "$label: nothing (${model.error})"); continue }
                searched++
                options += model.itineraries.size
                problems += check(label, model, at.toInstant())
                if (searched == 1) Shots.take("live_routes_first")
            }
        }
        Log.i("LiveRoutes", "searched $searched trips, $options options, $swaps swapped for an earlier bus, $tight still tight, ${problems.size} problems")
        problems.forEach { Log.w("LiveRoutes", it) }
        assertTrue("only $searched trips found", searched >= pairs.size)
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }
}
