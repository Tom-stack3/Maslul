package com.maslul.app

import android.content.Intent
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import com.maslul.app.data.AppLanguage
import com.maslul.app.data.Place
import com.maslul.app.data.PlaceKind
import com.maslul.app.data.SavedTrip
import com.maslul.app.data.UserData
import com.maslul.app.live.LauncherShortcuts
import com.maslul.app.ui.AppNav
import com.maslul.app.ui.Tab
import com.maslul.app.ui.nav.RoutesModel
import com.maslul.app.ui.simple.SimpleRoutesModel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Long-pressing the app's icon: Home, Work and saved trips, each opening the ways there now. */
@RunWith(AndroidJUnit4::class)
class ShortcutsFlowTest {
    @get:Rule
    val permissions: GrantPermissionRule = GrantPermissionRule.grant(
        android.Manifest.permission.ACCESS_FINE_LOCATION,
        android.Manifest.permission.ACCESS_COARSE_LOCATION,
    )

    private val app get() = MaslulApp.instance
    private val ctx get() = InstrumentationRegistry.getInstrumentation().targetContext
    private lateinit var before: UserData

    private val here = Place("Current location", 0.0, 0.0, kind = PlaceKind.CURRENT_LOCATION)
    private val home = Place("Shortcut test home", 32.0853, 34.7818)
    private val work = Place("Shortcut test work", 32.0740, 34.7920)
    private val mom = Place("Shortcut test Mom", 31.7890, 35.2030)

    @Before
    fun saveTheUsersData() {
        before = app.store.data.value
        app.store.restore(UserData(settings = before.settings.copy(language = AppLanguage.EN, simpleMode = false)))
    }

    @After
    fun putItBack() = app.store.restore(before)

    private fun dynamic() = ShortcutManagerCompat.getDynamicShortcuts(ctx).sortedBy { it.rank }

    /** Waits for the shortcuts to show [ids], published as the data changes. */
    private fun awaitShortcuts(ids: List<String>) {
        val until = System.currentTimeMillis() + 5_000
        while (dynamic().map { it.id } != ids && System.currentTimeMillis() < until) Thread.sleep(100)
        assertEquals(ids, dynamic().map { it.id })
    }

    private fun launch(id: String): ActivityScenario<MainActivity> =
        ActivityScenario.launch(Intent(ctx, MainActivity::class.java).setAction(Intent.ACTION_VIEW).putExtra(LauncherShortcuts.EXTRA_SHORTCUT, id))

    private fun ActivityScenario<MainActivity>.nav(): AppNav {
        lateinit var nav: AppNav
        onActivity { nav = ViewModelProvider(it)[AppNav::class.java] }
        return nav
    }

    @Test
    fun savedPlacesAndTripsBecomeShortcuts() {
        awaitShortcuts(emptyList())
        app.store.setHome(home)
        awaitShortcuts(listOf("home"))
        app.store.setWork(work)
        val trip = SavedTrip(here, mom, label = "Mom")
        app.store.toggleSavedTrip(trip)
        awaitShortcuts(listOf("home", "work", "trip:${trip.key}"))
        val s = dynamic()
        assertEquals(listOf("Home", "Work", "Mom"), s.map { it.shortLabel.toString() })
        // Removing a trip takes its shortcut away.
        app.store.toggleSavedTrip(trip)
        awaitShortcuts(listOf("home", "work"))
    }

    @Test
    fun shortcutsFollowTheAppsLanguage() {
        app.store.setHome(home)
        awaitShortcuts(listOf("home"))
        app.store.updateSettings { it.copy(language = AppLanguage.HE) }
        val until = System.currentTimeMillis() + 5_000
        while (dynamic().firstOrNull()?.shortLabel?.toString() != "בית" && System.currentTimeMillis() < until) Thread.sleep(100)
        assertEquals("בית", dynamic().first().shortLabel.toString())
    }

    @Test
    fun homeOpensTheWaysHomeFromWhereYouAre() {
        app.store.setHome(home)
        launch("home").use { sc ->
            val nav = sc.nav()
            val routes = nav.current as RoutesModel
            assertEquals(Tab.NAVIGATE, nav.tab)
            assertEquals(PlaceKind.CURRENT_LOCATION, routes.from.kind)
            assertEquals(home.name, routes.to.name)
        }
    }

    @Test
    fun aTripOpensFromItsOwnStart() {
        val trip = SavedTrip(work, mom)
        app.store.toggleSavedTrip(trip)
        launch("trip:${trip.key}").use { sc ->
            val routes = sc.nav().current as RoutesModel
            assertEquals(work.name, routes.from.name)
            assertEquals(mom.name, routes.to.name)
        }
    }

    @Test
    fun inSimpleMaslulItOpensTheBigWaysThere() {
        app.store.setHome(home)
        app.store.updateSettings { it.copy(simpleMode = true) }
        launch("home").use { sc ->
            val nav = sc.nav()
            assertEquals(Tab.SIMPLE, nav.tab)
            val simple = nav.current as SimpleRoutesModel
            assertEquals(home.name, simple.to.name)
            assertEquals("Home", simple.title)
        }
    }

    @Test
    fun aShortcutToSomethingRemovedJustOpensTheApp() {
        // Pinned to the home screen, it outlives the place it led to.
        launch("home").use { sc -> assertTrue(sc.nav().atRoot) }
        launch("trip:gone>gone").use { sc -> assertTrue(sc.nav().atRoot) }
    }

    @Test
    fun aShortcutWhileTheAppIsOpenOpensOnTop() {
        app.store.setHome(home)
        app.store.setWork(work)
        launch("home").use { sc ->
            // singleTop: the second shortcut comes to the running app.
            sc.onActivity { it.startActivity(Intent(ctx, MainActivity::class.java).setAction(Intent.ACTION_VIEW)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP).putExtra(LauncherShortcuts.EXTRA_SHORTCUT, "work")) }
            InstrumentationRegistry.getInstrumentation().waitForIdleSync()
            val until = System.currentTimeMillis() + 5_000
            while ((sc.nav().current as? RoutesModel)?.to?.name != work.name && System.currentTimeMillis() < until) Thread.sleep(100)
            assertEquals(work.name, (sc.nav().current as RoutesModel).to.name)
            // Once handled, turning the phone doesn't open it again.
            val depth = sc.nav().stack.size
            sc.recreate()
            assertEquals(depth, sc.nav().stack.size)
        }
    }
}
