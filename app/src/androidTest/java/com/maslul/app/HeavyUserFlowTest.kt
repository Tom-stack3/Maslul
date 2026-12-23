package com.maslul.app

import android.util.Log
import androidx.compose.ui.test.hasTestTag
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
import org.junit.Assert.assertEquals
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
 * Someone who doesn't wait for anything, against the live services: changing where to while the
 * search runs, swapping back and forth, flipping between leaving and arriving, paging both ways,
 * refreshing again and again, turning the phone, switching language and opening a route mid-search.
 * Whatever they do, what shows in the end is for the last thing they asked, and keeps the rules.
 */
@RunWith(AndroidJUnit4::class)
class HeavyUserFlowTest {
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

    private val savidor = Place("Tel Aviv Savidor station", 32.0838, 34.7980)
    private val university = Place("Tel Aviv University", 32.1133, 34.8044)
    private val jaffa = Place("Jaffa clock tower", 32.0548, 34.7562)
    private val ramatGan = Place("Ramat Gan Diamond Exchange", 32.0835, 34.8020)
    private val holon = Place("Holon Azrieli", 32.0166, 34.7790)
    private val herzliya = Place("Herzliya Pituach", 32.1650, 34.8080)

    private val walkMps get() = MaslulApp.instance.store.data.value.settings.walkSpeed.mps
    private fun Instant.hm() = atZone(IsraelZone).toLocalTime().toString().take(5)
    private fun describe(i: Itinerary) = i.transitLegs.joinToString(" > ") { l ->
        "${l.lineLabel}@${l.start.hm()}[${l.options.joinToString(",") { o -> "${o.lineLabel}@${o.start.hm()}" }}]"
    } + " ->${i.end.hm()}"

    private fun next(day: DayOfWeek, time: LocalTime): ZonedDateTime =
        LocalDate.now(IsraelZone).plusDays(1).with(TemporalAdjusters.nextOrSame(day)).atTime(time).atZone(IsraelZone)

    private fun open(from: Place, to: Place, at: ZonedDateTime? = null): RoutesModel {
        lateinit var model: RoutesModel
        rule.activityRule.scenario.onActivity {
            val nav = ViewModelProvider(it)[AppNav::class.java]
            model = RoutesModel(nav, from, to)
            if (at != null) model.setTime(TimeMode.DEPART, at)
            nav.push(model)
        }
        return model
    }

    private fun ui(block: () -> Unit) = rule.activityRule.scenario.onActivity { block() }

    private fun settle(model: RoutesModel) {
        val until = System.currentTimeMillis() + 240_000
        var busy = true
        while (busy && System.currentTimeMillis() < until) {
            Thread.sleep(1_000)
            rule.runOnIdle { busy = model.searching || model.loading || model.refining || model.loadingMore }
        }
        assertTrue("still searching after 4 minutes", !busy)
        rule.waitForIdle()
    }

    private fun rows(model: RoutesModel): List<Itinerary> {
        var rows: List<Itinerary> = emptyList()
        rule.runOnIdle { rows = model.itineraries }
        return rows
    }

    /**
     * What every result list must keep to: each option goes from where it's asked from to where it's
     * asked to, none shows twice, none leaves before [notBefore], and a tight first change has no
     * earlier bus that would leave time.
     */
    private fun check(label: String, model: RoutesModel, notBefore: Instant?, arriveBy: Instant? = null, asked: Instant? = notBefore): List<String> {
        val rows = rows(model)
        var from: Place? = null
        var to: Place? = null
        rule.runOnIdle { from = model.from; to = model.to }
        val out = ArrayList<String>()
        Log.i("HeavyUser", "$label: ${from!!.name} -> ${to!!.name}, ${rows.size} options")
        rows.forEach { Log.i("HeavyUser", "  ${describe(it)}") }
        if (rows.isEmpty() && model.walkOnly == null) out += "$label: no options (${model.error})"
        if (rows.map { it.id }.distinct().size != rows.size) out += "$label: the same option twice"
        if (Combine.fold(rows).size != rows.size) out += "$label: an option shown twice on another bus"
        out += Repeats.find(rows).map { "$label: $it" }
        val repo = MaslulApp.instance.repo
        val modes = MaslulApp.instance.store.data.value.settings.modes
        for (row in rows) {
            val a = row.legs.first().from.point
            val b = row.legs.last().to.point
            if (GeoMath.distance(a, from!!.point) > 1500) out += "$label: starts ${GeoMath.distance(a, from!!.point).toInt()} m from where asked: ${describe(row)}"
            if (GeoMath.distance(b, to!!.point) > 1500) out += "$label: ends ${GeoMath.distance(b, to!!.point).toInt()} m from where asked: ${describe(row)}"
            val first = row.firstTransit ?: continue
            // A bus running late leaves by its live time: one due earlier can still be caught.
            var leaves = first.start
            rule.runOnIdle { model.rideLive[first.rideKey]?.expected?.let { leaves = it } }
            if (notBefore != null && leaves.isBefore(notBefore)) out += "$label: leaves before the time asked: ${describe(row)}"
            if (arriveBy != null && row.end.isAfter(arriveBy.plusSeconds(60))) out += "$label: gets in after the time asked: ${describe(row)}"
            if (Ranking.transfers(row, walkMps).firstOrNull()?.tight == true) {
                val rides = kotlinx.coroutines.runBlocking { runCatching { repo.rideAlternatives(first, modes) }.getOrDefault(emptyList()) }
                // As the app: never a bus before the time asked, even for options on an earlier page.
                val leaveFrom = maxOf(Instant.now(), asked ?: Instant.now())
                val safer = Combine.safer(row, rides, leaveFrom, walkMps)
                if (safer !== row) out += "$label: tight first change, but ${safer.firstTransit?.lineLabel}@${safer.firstTransit?.start?.hm()} leaves time: ${describe(row)}"
            }
        }
        return out
    }

    private fun assertNone(problems: List<String>) {
        problems.forEach { Log.w("HeavyUser", it) }
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }

    @Test
    fun changingWhereToWhileItSearchesEndsOnTheLastAsked() {
        val at = next(DayOfWeek.TUESDAY, LocalTime.of(8, 10))
        val model = open(savidor, university, at)
        Thread.sleep(700)
        ui { model.to = jaffa; model.search() }
        Thread.sleep(300)
        ui { model.to = holon; model.search() }
        ui { model.swap() }
        Thread.sleep(1_500)
        ui { model.swap() }
        Thread.sleep(200)
        ui { model.to = herzliya; model.search() }
        settle(model)
        rule.runOnIdle { assertEquals(herzliya.name, model.to.name); assertEquals(savidor.name, model.from.name) }
        assertNone(check("changed four times", model, at.toInstant()))
    }

    @Test
    fun swappingBackAndForthQuickly() {
        val at = next(DayOfWeek.WEDNESDAY, LocalTime.of(17, 20))
        val model = open(jaffa, holon, at)
        repeat(7) { ui { model.swap() }; Thread.sleep(150L * it) }
        settle(model)
        // Seven swaps: the other way round.
        rule.runOnIdle { assertEquals(holon.name, model.from.name); assertEquals(jaffa.name, model.to.name) }
        assertNone(check("swapped seven times", model, at.toInstant()))
    }

    @Test
    fun leavingAndArrivingFlippedEndsOnTheLast() {
        val leave = next(DayOfWeek.TUESDAY, LocalTime.of(7, 40))
        val arrive = next(DayOfWeek.TUESDAY, LocalTime.of(9, 0))
        val model = open(savidor, herzliya, leave)
        Thread.sleep(500)
        ui { model.setTime(TimeMode.ARRIVE, arrive) }
        Thread.sleep(400)
        ui { model.setTime(TimeMode.NOW, null) }
        Thread.sleep(400)
        ui { model.setTime(TimeMode.ARRIVE, arrive) }
        settle(model)
        val problems = check("arrive by 09:00", model, null, arriveBy = arrive.toInstant()).toMutableList()
        // And straight back to leaving at a time.
        ui { model.setTime(TimeMode.DEPART, leave) }
        settle(model)
        problems += check("then leave at 07:40", model, leave.toInstant())
        assertNone(problems)
    }

    @Test
    fun pagingLaterAndEarlierKeepsEveryOptionOnce() {
        val at = next(DayOfWeek.TUESDAY, LocalTime.of(8, 0))
        val model = open(ramatGan, jaffa, at)
        settle(model)
        val problems = ArrayList<String>()
        repeat(2) { n ->
            ui { model.more(later = true) }
            settle(model)
            problems += check("later page ${n + 1}", model, at.toInstant())
        }
        ui { model.more(later = false) }
        settle(model)
        // Earlier options leave before the time asked: that's what they're for.
        problems += check("an earlier page", model, null, asked = at.toInstant())
        assertNone(problems)
    }

    @Test
    fun refreshingOverAndOverLeavesOneGoodList() {
        val model = open(savidor, jaffa)
        repeat(6) { ui { model.refreshNow() }; Thread.sleep(250) }
        settle(model)
        assertNone(check("refreshed six times", model, Instant.now().minusSeconds(10 * 60)))
    }

    @Test
    fun turningThePhoneMidSearchKeepsGoing() {
        val at = next(DayOfWeek.WEDNESDAY, LocalTime.of(8, 30))
        val model = open(holon, university, at)
        Thread.sleep(1_500)
        rule.activityRule.scenario.recreate()
        Thread.sleep(1_000)
        rule.activityRule.scenario.recreate()
        settle(model)
        rule.waitUntil(10_000) { rule.onAllNodes(hasTestTag("routes_list")).fetchSemanticsNodes().isNotEmpty() }
        assertNone(check("turned twice", model, at.toInstant()))
    }

    @Test
    fun switchingLanguageMidSearch() {
        val at = next(DayOfWeek.TUESDAY, LocalTime.of(16, 45))
        val model = open(university, ramatGan, at)
        Thread.sleep(800)
        MaslulApp.instance.store.updateSettings { it.copy(language = AppLanguage.HE) }
        Thread.sleep(1_500)
        MaslulApp.instance.store.updateSettings { it.copy(language = AppLanguage.RU) }
        Thread.sleep(500)
        MaslulApp.instance.store.updateSettings { it.copy(language = AppLanguage.EN) }
        settle(model)
        rule.waitUntil(10_000) { rule.onAllNodes(hasTestTag("routes_list")).fetchSemanticsNodes().isNotEmpty() }
        assertNone(check("three languages", model, at.toInstant()))
    }

    @Test
    fun openingARouteAndComingBackMidSearch() {
        val at = next(DayOfWeek.TUESDAY, LocalTime.of(7, 55))
        val model = open(jaffa, university, at)
        rule.waitUntil(120_000) { rows(model).isNotEmpty() }
        ui { model.open(model.itineraries.first()) }
        Thread.sleep(1_200)
        ui { model.nav.pop() }
        ui { model.open(model.itineraries.last()) }
        ui { model.nav.pop() }
        settle(model)
        rule.waitUntil(10_000) { rule.onAllNodes(hasTestTag("routes_list")).fetchSemanticsNodes().isNotEmpty() }
        assertNone(check("opened two routes", model, at.toInstant()))
    }

    @Test
    fun oddTripsDontBreakAnything() {
        val problems = ArrayList<String>()
        // A few steps apart: walking, no buses to sort out.
        val near = open(savidor, Place("Across the road", 32.0845, 34.7985))
        settle(near)
        rule.runOnIdle {
            if (near.walkOnly == null && near.itineraries.isEmpty()) problems += "a few steps: nothing at all (${near.error})"
        }
        // The same place both ends.
        val same = open(jaffa, jaffa.copy(name = "Jaffa again"))
        settle(same)
        // The length of the country, at night.
        val night = next(DayOfWeek.MONDAY, LocalTime.of(2, 30))
        val far = open(Place("Eilat", 29.5577, 34.9519), Place("Kiryat Shmona", 33.2070, 35.5700), night)
        settle(far)
        rule.runOnIdle {
            if (far.itineraries.isEmpty() && far.error == null) problems += "the length of the country: no options and no message"
            far.itineraries.forEach { if (it.firstTransit?.start?.isBefore(night.toInstant()) == true) problems += "night: leaves before asked: ${describe(it)}" }
        }
        // Arrive by a time long gone.
        val gone = open(ramatGan, holon)
        ui { gone.setTime(TimeMode.ARRIVE, ZonedDateTime.now(IsraelZone).minusHours(3)) }
        settle(gone)
        assertNone(problems)
    }

    @Test
    fun askingForLaterOnesThenGoingElsewhere() {
        val at = next(DayOfWeek.WEDNESDAY, LocalTime.of(8, 15))
        val model = open(savidor, jaffa, at)
        settle(model)
        // Later ones asked for, and before they're in, somewhere else: only the new trip's options show.
        ui { model.more(later = true) }
        ui { model.to = herzliya; model.search() }
        settle(model)
        rule.runOnIdle { assertEquals(herzliya.name, model.to.name) }
        assertNone(check("later, then elsewhere", model, at.toInstant()))
    }
}
