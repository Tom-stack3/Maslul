package com.maslul.app

import android.util.Log
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.ViewModelProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.rule.GrantPermissionRule
import com.maslul.app.data.AppLanguage
import com.maslul.app.data.Combine
import com.maslul.app.data.GeoMath
import com.maslul.app.data.IsraelZone
import com.maslul.app.data.Itinerary
import com.maslul.app.data.Leg
import com.maslul.app.data.Place
import com.maslul.app.data.Shuttle
import com.maslul.app.ui.AppNav
import com.maslul.app.ui.nav.RoutesModel
import com.maslul.app.ui.nav.TimeMode
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime
import java.time.temporal.TemporalAdjusters

/**
 * Company shuttles to the train around the country, against the live services: trips that should
 * take one, on days and at hours it doesn't run, leaving and arriving by a time. A shuttle ride
 * keeps to its timetable, the trip around it fits together, and it never shows when it can't run.
 */
@RunWith(AndroidJUnit4::class)
class ShuttleFlowTest {
    @get:Rule(order = 0)
    val permissions: GrantPermissionRule = GrantPermissionRule.grant(
        android.Manifest.permission.ACCESS_FINE_LOCATION,
        android.Manifest.permission.ACCESS_COARSE_LOCATION,
    )

    @get:Rule(order = 1)
    val rule = createAndroidComposeRule<MainActivity>()

    private val store get() = MaslulApp.instance.store
    private var before: List<Shuttle> = emptyList()

    /** Every 20 minutes through the working day. */
    private val workDay = (6 * 60 until 20 * 60 step 20).toList()

    private val matam = Place("Haifa Matam park", 32.7895, 34.9575)
    private val batGalim = Place("Haifa Bat Galim station", 32.8305, 34.9820)
    private val hotzvim = Place("Jerusalem Har Hotzvim", 31.8010, 35.2080)
    private val navon = Place("Jerusalem Navon station", 31.7880, 35.2030)
    private val nessZiona = Place("Ness Ziona science park", 31.9200, 34.7880)
    private val rehovot = Place("Rehovot station", 31.9090, 34.8080)
    private val caesarea = Place("Caesarea business park", 32.4900, 34.9300)
    private val binyamina = Place("Binyamina station", 32.5180, 34.9460)
    private val yokneam = Place("Yokneam tech park", 32.6560, 35.1000)
    private val yokneamStation = Place("Yokneam station", 32.6830, 35.1270)

    private val shuttles = listOf(
        Shuttle("t-matam", "Matam shuttle", matam, batGalim, workDay, rideMinutes = 15),
        Shuttle("t-matam-back", "Matam shuttle back", batGalim, matam, workDay, rideMinutes = 15),
        Shuttle("t-hotzvim", "Hotzvim shuttle", hotzvim, navon, workDay, rideMinutes = 12),
        Shuttle("t-ness", "Science park shuttle", nessZiona, rehovot, workDay, rideMinutes = 10),
        Shuttle("t-ness-back", "Science park shuttle back", rehovot, nessZiona, workDay, rideMinutes = 10),
        Shuttle("t-caesarea", "Caesarea shuttle", caesarea, binyamina, workDay, rideMinutes = 10),
        // Mornings and evenings only, every day of the week.
        Shuttle("t-yokneam", "Yokneam shuttle", yokneam, yokneamStation, listOf(7 * 60, 7 * 60 + 30, 17 * 60, 17 * 60 + 30),
            rideMinutes = 8, days = (1..7).toSet()),
    )

    private val savidor = Place("Tel Aviv Savidor station", 32.0838, 34.7980)
    private val haShalom = Place("Tel Aviv HaShalom", 32.0730, 34.7930)
    private val haifaCenter = Place("Haifa Merkaz HaShmona", 32.8220, 35.0000)
    private val lodStation = Place("Lod station", 31.9450, 34.8770)

    @Before
    fun setUp() {
        store.updateSettings { it.copy(language = AppLanguage.EN, simpleMode = false) }
        before = store.data.value.shuttles
        shuttles.forEach(store::saveShuttle)
    }

    @After
    fun tearDown() {
        shuttles.forEach { store.removeShuttle(it.id) }
        before.forEach(store::saveShuttle)
    }

    private fun Instant.hm() = atZone(IsraelZone).toLocalTime().toString().take(5)
    private fun describe(i: Itinerary) = i.legs.filter { it.mode.isTransit }.joinToString(" > ") { l ->
        "${l.lineLabel}@${l.start.hm()}-${l.end.hm()}[${l.options.joinToString(",") { o -> o.start.hm() }}]"
    } + " (${i.start.hm()}->${i.end.hm()})"

    private fun next(day: DayOfWeek, time: LocalTime): ZonedDateTime =
        LocalDate.now(IsraelZone).plusDays(1).with(TemporalAdjusters.nextOrSame(day)).atTime(time).atZone(IsraelZone)

    private fun ui(block: () -> Unit) = rule.runOnIdle(block)

    private fun search(from: Place, to: Place, mode: TimeMode, at: ZonedDateTime): RoutesModel {
        lateinit var model: RoutesModel
        rule.activityRule.scenario.onActivity {
            val nav = ViewModelProvider(it)[AppNav::class.java]
            model = RoutesModel(nav, from, to)
            model.setTime(mode, at)
            nav.push(model)
        }
        val until = System.currentTimeMillis() + 240_000
        var busy = true
        while (busy && System.currentTimeMillis() < until) {
            Thread.sleep(1_000)
            ui { busy = model.searching || model.loading || model.refining }
        }
        rule.waitForIdle()
        return model
    }

    /** A ride on one of the shuttles keeps to its timetable, from its stop to its stop. */
    private fun timetabled(label: String, leg: Leg, out: MutableList<String>) {
        val s = shuttles.firstOrNull { it.id == leg.shuttleId } ?: run { out += "$label: a shuttle that isn't saved: ${leg.lineLabel}"; return }
        val local = leg.start.atZone(IsraelZone)
        val minute = local.hour * 60 + local.minute
        if (minute !in s.times || local.second != 0) out += "$label: ${s.name} at ${leg.start.hm()}, not in its timetable"
        if (local.dayOfWeek.value !in s.days) out += "$label: ${s.name} on ${local.dayOfWeek}, a day it doesn't run"
        if (leg.end != leg.start.plusSeconds(s.rideMinutes * 60L)) out += "$label: ${s.name} rides ${leg.durationSec / 60} min, not ${s.rideMinutes}"
        if (GeoMath.distance(leg.from.point, s.from.point) > 1 || GeoMath.distance(leg.to.point, s.to.point) > 1) out += "$label: ${s.name} not between its stops"
    }

    /** What the search found (shown or not) keeps the rules; returns the shuttle options among them. */
    private fun check(label: String, model: RoutesModel, mode: TimeMode, at: Instant, out: MutableList<String>): List<Itinerary> {
        var rows: List<Itinerary> = emptyList()
        var found: List<Itinerary> = emptyList()
        ui { rows = model.itineraries; found = model.plannerOptions }
        Log.i("Shuttles", "$label: ${rows.size} shown of ${found.size}")
        rows.forEach { Log.i("Shuttles", "  ${describe(it)}") }
        if (rows.map { it.id }.distinct().size != rows.size) out += "$label: the same option twice"
        if (Combine.fold(rows).size != rows.size) out += "$label: an option shown twice on another bus"
        out += Repeats.find(rows).map { "$label: $it" }
        val withShuttle = found.filter { i -> i.legs.any { it.shuttleId != null } }
        for (itin in withShuttle) {
            val d = "$label: ${describe(itin)}"
            itin.legs.filter { it.shuttleId != null }.forEach { leg ->
                timetabled(d, leg, out)
                (leg.options + leg.alternatives).forEach { o ->
                    if (o.shuttleId != leg.shuttleId) out += "$d: another ride offered for the shuttle: ${o.lineLabel}"
                    else timetabled("$d (other times)", o, out)
                }
            }
            // One leg after the other: none sets off before the one before it gets in.
            itin.legs.zipWithNext().forEach { (a, b) ->
                if (b.start.isBefore(a.end.minusSeconds(30))) out += "$d: ${b.mode} at ${b.start.hm()} before ${a.mode} gets in at ${a.end.hm()}"
            }
            if (itin.start != itin.legs.first().start || itin.end != itin.legs.last().end) out += "$d: times don't match its legs"
            when (mode) {
                TimeMode.ARRIVE -> if (itin.end.isAfter(at.plusSeconds(60))) out += "$d: gets in after ${at.hm()}"
                else -> if (itin.start.isBefore(at.minusSeconds(60))) out += "$d: sets off before ${at.hm()}"
            }
            if (GeoMath.distance(itin.legs.first().from.point, model.from!!.point) > 1500) out += "$d: starts far from where asked"
            if (GeoMath.distance(itin.legs.last().to.point, model.to!!.point) > 1500) out += "$d: ends far from where asked"
        }
        // A shuttle trip left out though it gets there well before every one shown, leaving no earlier.
        if (mode != TimeMode.ARRIVE && rows.isNotEmpty()) {
            val firstIn = rows.minOf { it.end }
            withShuttle.filter { it !in rows && it.end.isBefore(firstIn.minusSeconds(10 * 60)) }.forEach {
                out += "$label: hidden, but in 10+ min before any shown: ${describe(it)}"
            }
        }
        return withShuttle
    }

    private class Trip(val from: Place, val to: Place, val mode: TimeMode, val day: DayOfWeek, val time: LocalTime, val shuttle: Boolean?)

    @Test
    fun shuttlesToTheTrainAroundTheCountry() {
        val tue = DayOfWeek.TUESDAY
        val wed = DayOfWeek.WEDNESDAY
        val trips = listOf(
            // To work and home, through the station the shuttle serves.
            Trip(matam, savidor, TimeMode.DEPART, wed, LocalTime.of(17, 10), true),
            Trip(savidor, matam, TimeMode.DEPART, tue, LocalTime.of(6, 50), true),
            Trip(savidor, matam, TimeMode.ARRIVE, tue, LocalTime.of(9, 0), true),
            Trip(hotzvim, haShalom, TimeMode.DEPART, wed, LocalTime.of(17, 20), true),
            Trip(nessZiona, savidor, TimeMode.ARRIVE, tue, LocalTime.of(9, 0), true),
            Trip(haShalom, nessZiona, TimeMode.DEPART, tue, LocalTime.of(7, 30), true),
            Trip(caesarea, haifaCenter, TimeMode.DEPART, wed, LocalTime.of(17, 0), true),
            Trip(yokneam, haifaCenter, TimeMode.DEPART, wed, LocalTime.of(16, 50), true),
            Trip(yokneam, lodStation, TimeMode.DEPART, DayOfWeek.SATURDAY, LocalTime.of(20, 50), false),
            // Not on a day it runs, nor after its last one.
            Trip(matam, savidor, TimeMode.DEPART, DayOfWeek.FRIDAY, LocalTime.of(10, 0), false),
            Trip(hotzvim, haShalom, TimeMode.DEPART, tue, LocalTime.of(23, 30), false),
            // Arriving by a time before its first one.
            Trip(savidor, matam, TimeMode.ARRIVE, tue, LocalTime.of(5, 30), false),
            // From the station the other shuttle serves: the shuttle back toward Jerusalem may or may not help.
            Trip(batGalim, hotzvim, TimeMode.DEPART, tue, LocalTime.of(8, 0), null),
        )
        val problems = ArrayList<String>()
        var withShuttle = 0
        var expected = 0
        var shown = 0
        for ((n, t) in trips.withIndex()) {
            val at = next(t.day, t.time)
            val label = "${t.from.name} -> ${t.to.name} ${t.mode} ${t.day.name.take(3)} ${t.time}"
            val model = search(t.from, t.to, t.mode, at)
            val found = check(label, model, t.mode, at.toInstant(), problems)
            var rows: List<Itinerary> = emptyList()
            ui { rows = model.itineraries }
            if (t.shuttle == true) {
                expected++
                if (found.isNotEmpty()) withShuttle++ else Log.w("Shuttles", "$label: no shuttle option (${model.error})")
                if (rows.any { i -> i.legs.any { it.shuttleId != null } }) shown++
            } else if (t.shuttle == false && found.isNotEmpty()) {
                // The yokneam one runs Saturdays too, but not at nine at night.
                problems += "$label: a shuttle when it doesn't run: ${found.map { describe(it) }}"
            }
            // The list says so in words: the shuttle's own name.
            rows.firstOrNull { i -> i.legs.any { it.shuttleId != null } }?.let { i ->
                val name = i.legs.first { it.shuttleId != null }.lineLabel
                rule.waitUntil(10_000) { rule.onAllNodes(hasTestTag("routes_list")).fetchSemanticsNodes().isNotEmpty() }
                if (rule.onAllNodes(hasText(name, substring = true), useUnmergedTree = true).fetchSemanticsNodes().isEmpty() && rows.indexOf(i) < 2) {
                    problems += "$label: ${name} not on screen though it's among the first options"
                }
                if (n < 3) Shots.take("shuttle_trip_$n")
            }
        }
        Log.i("Shuttles", "$withShuttle of $expected trips found a shuttle, $shown showed one, ${problems.size} problems")
        problems.forEach { Log.w("Shuttles", it) }
        assertTrue("only $withShuttle of $expected trips found a shuttle", withShuttle * 4 >= expected * 3)
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }

    @Test
    fun aShuttleRouteOpensWithItsNextTimes() {
        val at = next(DayOfWeek.WEDNESDAY, LocalTime.of(17, 10))
        val model = search(matam, savidor, TimeMode.DEPART, at)
        var row: Itinerary? = null
        ui { row = model.itineraries.firstOrNull { i -> i.legs.any { it.shuttleId != null } } }
        org.junit.Assume.assumeTrue("no shuttle option shown", row != null)
        ui { model.open(row!!) }
        rule.waitForIdle()
        // The detail names the shuttle, and when the next ones leave should this one be missed.
        rule.waitUntil(10_000) { rule.onAllNodes(hasText("Matam shuttle", substring = true), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        Shots.take("shuttle_detail")
        ui { model.nav.pop() }
        // Deleting the shuttle while its route is listed: searching again doesn't offer it.
        store.removeShuttle("t-matam")
        ui { model.search() }
        val until = System.currentTimeMillis() + 240_000
        var busy = true
        while (busy && System.currentTimeMillis() < until) {
            Thread.sleep(1_000)
            ui { busy = model.searching || model.loading || model.refining }
        }
        ui {
            val left = model.plannerOptions.filter { i -> i.legs.any { it.shuttleId == "t-matam" } }
            assertTrue("a deleted shuttle still offered: ${left.map { describe(it) }}", left.isEmpty())
        }
    }
}
