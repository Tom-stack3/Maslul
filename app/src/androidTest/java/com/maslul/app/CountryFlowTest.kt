package com.maslul.app

import android.util.Log
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.ViewModelProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.rule.GrantPermissionRule
import com.maslul.app.data.AppLanguage
import com.maslul.app.data.Combine
import com.maslul.app.data.GeoMath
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
import java.time.ZonedDateTime
import java.time.temporal.TemporalAdjusters

/**
 * Trips away from the big three, against the live services: the Galilee, the Negev, Eilat, the
 * towns around Jerusalem and Tel Aviv, and the length of the country; on a Sunday morning, a
 * Thursday afternoon, arriving by a time, a Friday before Shabbat, Saturday night and late at night.
 */
@RunWith(AndroidJUnit4::class)
class CountryFlowTest {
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

    private val eilat = Place("Eilat center", 29.5577, 34.9519)
    private val ramon = Place("Ramon airport", 29.7270, 35.0110)
    private val tiberias = Place("Tiberias center", 32.7940, 35.5310)
    private val safed = Place("Safed", 32.9650, 35.4960)
    private val nahariya = Place("Nahariya station", 33.0050, 35.0980)
    private val acre = Place("Acre old city", 32.9230, 35.0690)
    private val karmiel = Place("Karmiel", 32.9190, 35.2950)
    private val levMifratz = Place("Haifa Lev HaMifratz", 32.7920, 35.0380)
    private val kiryatShmona = Place("Kiryat Shmona", 33.2070, 35.5700)
    private val roshPina = Place("Rosh Pina", 32.9700, 35.5430)
    private val modiin = Place("Modiin center", 31.8990, 35.0100)
    private val jerusalem = Place("Jerusalem central station", 31.7890, 35.2030)
    private val betShemesh = Place("Beit Shemesh", 31.7470, 34.9880)
    private val malha = Place("Jerusalem Malha", 31.7510, 35.1870)
    private val petahTikva = Place("Petah Tikva center", 32.0880, 34.8860)
    private val bneiBrak = Place("Bnei Brak", 32.0840, 34.8340)
    private val lod = Place("Lod", 31.9510, 34.8950)
    private val ramla = Place("Ramla", 31.9290, 34.8730)
    private val hadera = Place("Hadera station", 32.4380, 34.9180)
    private val netanya = Place("Netanya central", 32.3290, 34.8570)
    private val roshHaAyin = Place("Rosh HaAyin", 32.0950, 34.9560)
    private val kfarSaba = Place("Kfar Saba center", 32.1750, 34.9070)
    private val sderot = Place("Sderot", 31.5250, 34.5960)
    private val beerSheva = Place("Be'er Sheva center", 31.2430, 34.7930)
    private val arad = Place("Arad", 31.2600, 35.2140)
    private val dimona = Place("Dimona", 31.0700, 35.0330)
    private val ummAlFahm = Place("Umm al-Fahm", 32.5190, 35.1530)
    private val afula = Place("Afula", 32.6080, 35.2890)
    private val rahat = Place("Rahat", 31.3930, 34.7540)
    private val telAviv = Place("Tel Aviv Savidor station", 32.0838, 34.7980)

    private val local = listOf(
        eilat to ramon, tiberias to safed, nahariya to acre, karmiel to levMifratz, kiryatShmona to roshPina,
        modiin to jerusalem, betShemesh to malha, petahTikva to bneiBrak, lod to ramla, hadera to netanya,
        roshHaAyin to kfarSaba, sderot to beerSheva, arad to dimona, ummAlFahm to afula, rahat to beerSheva,
    )
    private val long = listOf(eilat to telAviv, kiryatShmona to jerusalem, nahariya to beerSheva, dimona to karmiel)

    private class When(val name: String, val day: DayOfWeek, val time: LocalTime, val mode: TimeMode = TimeMode.DEPART)

    private val sunday = When("Sunday morning", DayOfWeek.SUNDAY, LocalTime.of(8, 0))
    private val thursday = When("Thursday afternoon", DayOfWeek.THURSDAY, LocalTime.of(16, 30))
    private val byNine = When("Monday, in by nine", DayOfWeek.MONDAY, LocalTime.of(9, 0), TimeMode.ARRIVE)
    private val friday = When("Friday before Shabbat", DayOfWeek.FRIDAY, LocalTime.of(13, 0))
    private val saturday = When("Saturday night", DayOfWeek.SATURDAY, LocalTime.of(20, 30))
    private val late = When("late on Tuesday", DayOfWeek.TUESDAY, LocalTime.of(23, 30))

    private val walkMps get() = MaslulApp.instance.store.data.value.settings.walkSpeed.mps
    private fun Instant.hm() = atZone(IsraelZone).let { "${it.dayOfWeek.name.take(2)} ${it.toLocalTime().toString().take(5)}" }
    private fun describe(i: Itinerary) = i.transitLegs.joinToString(" > ") { l -> "${l.lineLabel}@${l.start.hm()}" } + " ->${i.end.hm()}"

    private fun at(w: When): ZonedDateTime =
        LocalDate.now(IsraelZone).plusDays(1).with(TemporalAdjusters.nextOrSame(w.day)).atTime(w.time).atZone(IsraelZone)

    private fun search(from: Place, to: Place, w: When): RoutesModel {
        lateinit var model: RoutesModel
        rule.activityRule.scenario.onActivity {
            val nav = ViewModelProvider(it)[AppNav::class.java]
            model = RoutesModel(nav, from, to)
            model.setTime(w.mode, at(w))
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

    private fun check(label: String, from: Place, to: Place, w: When, model: RoutesModel): List<String> {
        var rows: List<Itinerary> = emptyList()
        rule.runOnIdle { rows = model.itineraries }
        val asked = at(w).toInstant()
        val out = ArrayList<String>()
        Log.i("Country", "$label: ${rows.size} options${model.error?.let { " ($it)" } ?: ""}")
        rows.forEach { Log.i("Country", "  ${describe(it)}") }
        if (rows.map { it.id }.distinct().size != rows.size) out += "$label: the same option twice"
        if (Combine.fold(rows).size != rows.size) out += "$label: an option shown twice on another bus"
        out += Repeats.find(rows).map { "$label: $it" }
        val repo = MaslulApp.instance.repo
        val modes = MaslulApp.instance.store.data.value.settings.modes
        for (row in rows) {
            val d = "$label: ${describe(row)}"
            if (GeoMath.distance(row.legs.first().from.point, from.point) > 1500) out += "$d: starts far from where asked"
            if (GeoMath.distance(row.legs.last().to.point, to.point) > 1500) out += "$d: ends far from where asked"
            row.legs.zipWithNext().forEach { (a, b) ->
                if (b.start.isBefore(a.end.minusSeconds(60))) out += "$d: ${b.lineLabel ?: b.mode} sets off before ${a.lineLabel ?: a.mode} gets in"
            }
            row.legs.forEach { l -> if (l.end.isBefore(l.start)) out += "$d: a leg ends before it starts" }
            val first = row.firstTransit ?: continue
            if (w.mode == TimeMode.ARRIVE) {
                if (row.end.isAfter(asked.plusSeconds(60))) out += "$d: gets in after the time asked"
            } else if (first.start.isBefore(asked)) out += "$d: leaves before the time asked"
            if (Ranking.transfers(row, walkMps).firstOrNull()?.tight == true) {
                val rides = kotlinx.coroutines.runBlocking { runCatching { repo.rideAlternatives(first, modes) }.getOrDefault(emptyList()) }
                val safer = Combine.safer(row, rides, maxOf(Instant.now(), if (w.mode == TimeMode.ARRIVE) Instant.now() else asked), walkMps)
                if (safer !== row) out += "$d: tight first change, but ${safer.firstTransit?.lineLabel}@${safer.firstTransit?.start?.hm()} leaves time"
            }
        }
        return out
    }

    private fun run(trips: List<Triple<Place, Place, When>>, minFound: Double) {
        val problems = ArrayList<String>()
        var found = 0
        for ((n, t) in trips.withIndex()) {
            val (from, to, w) = t
            val label = "${from.name} -> ${to.name}, ${w.name}"
            val model = search(from, to, w)
            var any = false
            rule.runOnIdle { any = model.itineraries.isNotEmpty() || model.walkOnly != null }
            if (any) found++ else Log.w("Country", "$label: nothing (${model.error})")
            if (!any && model.error == null) problems += "$label: no options and no word why"
            problems += check(label, from, to, w, model)
            if (n == 0) Shots.take("country_first")
        }
        Log.i("Country", "$found of ${trips.size} trips found, ${problems.size} problems")
        problems.forEach { Log.w("Country", it) }
        assertTrue("only $found of ${trips.size} trips found", found >= trips.size * minFound)
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }

    @Test
    fun aroundTheCountryOnAWeekday() {
        val times = listOf(sunday, thursday, byNine)
        // Each pair both ways, at one of the times.
        run(local.flatMapIndexed { i, (a, b) -> listOf(Triple(a, b, times[i % 3]), Triple(b, a, times[(i + 1) % 3])) }, 0.9)
    }

    @Test
    fun theLengthOfTheCountry() {
        run(long.flatMap { (a, b) -> listOf(Triple(a, b, sunday), Triple(b, a, byNine)) }, 0.75)
    }

    @Test
    fun aroundShabbatAndLateAtNight() {
        // Fewer buses, if any: whatever there is still keeps to the rules, and nothing found says why.
        val pairs = listOf(eilat to ramon, karmiel to levMifratz, modiin to jerusalem, sderot to beerSheva, nahariya to beerSheva, petahTikva to bneiBrak)
        run(pairs.flatMap { (a, b) -> listOf(Triple(a, b, friday), Triple(b, a, saturday), Triple(a, b, late)) }, 0.0)
    }
}
