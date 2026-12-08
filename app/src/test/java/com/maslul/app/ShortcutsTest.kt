package com.maslul.app

import com.maslul.app.data.AppLanguage
import com.maslul.app.data.FavoritePlace
import com.maslul.app.data.Place
import com.maslul.app.data.PlaceKind
import com.maslul.app.data.SavedTrip
import com.maslul.app.data.Settings
import com.maslul.app.data.Shortcuts
import com.maslul.app.data.UserData
import com.maslul.app.i18n.L10n
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ShortcutsTest {
    private val here = Place("Current location", 0.0, 0.0, kind = PlaceKind.CURRENT_LOCATION)
    private val home = Place("Herzl 12", 32.08, 34.78)
    private val work = Place("Azrieli", 32.07, 34.79)
    private val gym = Place("Gym", 32.10, 34.80)
    private val mom = Place("Mom's", 31.78, 35.21)
    private val uni = Place("Tel Aviv University", 32.11, 34.80)
    private val en = Settings(language = AppLanguage.EN)

    private fun ids(d: UserData) = Shortcuts.of(d).map { it.id }

    @Test
    fun nothingSavedNoShortcuts() {
        assertEquals(emptyList<String>(), ids(UserData(settings = en)))
    }

    @Test
    fun homeAndWorkFirstThenTripsThenPlacesUpToFour() {
        val d = UserData(
            home = home, work = work, settings = en,
            savedTrips = listOf(SavedTrip(here, mom), SavedTrip(home, uni)),
            favoritePlaces = listOf(FavoritePlace(gym, "Gym")),
        )
        assertEquals(listOf("home", "work", "trip:${SavedTrip(here, mom).key}", "trip:${SavedTrip(home, uni).key}"), ids(d))
        assertEquals(Shortcuts.MAX, ids(d).size)
        // Fewer trips: the favourite places fill in.
        assertEquals(listOf("home", "trip:${SavedTrip(here, mom).key}", "place:${gym.key}"),
            ids(UserData(home = home, settings = en, savedTrips = listOf(SavedTrip(here, mom)), favoritePlaces = listOf(FavoritePlace(gym, "Gym")))))
    }

    @Test
    fun noTwoShortcutsToTheSamePlace() {
        // A saved trip home from where you are, and home as a favourite too: Home is enough.
        val d = UserData(home = home, settings = en, savedTrips = listOf(SavedTrip(here, home)), favoritePlaces = listOf(FavoritePlace(home, "Home!")))
        assertEquals(listOf("home"), ids(d))
        // From somewhere else, a trip home is a trip of its own.
        assertEquals(listOf("home", "trip:${SavedTrip(work, home).key}"), ids(d.copy(savedTrips = listOf(SavedTrip(work, home)))))
    }

    @Test
    fun labelsSayWhereTo() {
        val d = UserData(home = home, settings = en, savedTrips = listOf(SavedTrip(here, mom), SavedTrip(work, uni, label = "Class")))
        val s = Shortcuts.of(d)
        assertEquals("Home", s[0].label)
        assertEquals("Mom's", s[1].label)
        assertEquals("Mom's", s[1].longLabel)
        assertEquals("Class", s[2].label)
        assertEquals("Class · Azrieli → Tel Aviv University", s[2].longLabel)
    }

    @Test
    fun namedInTheAppsLanguage() {
        val d = UserData(home = home, work = work, settings = Settings(language = AppLanguage.HE), savedTrips = listOf(SavedTrip(work, uni)))
        val s = Shortcuts.of(d)
        assertEquals("בית", s[0].label)
        assertEquals("עבודה", s[1].label)
        // Right to left, the arrow points left.
        assertEquals("Azrieli ← Tel Aviv University", s[2].longLabel)
        assertEquals(L10n.of(AppLanguage.RU).home, Shortcuts.of(d.copy(settings = Settings(language = AppLanguage.RU)))[0].label)
    }

    @Test
    fun aShortcutLeadsWhereItsDataSays() {
        val trip = SavedTrip(work, uni, label = "Class")
        val d = UserData(home = home, work = work, settings = en, savedTrips = listOf(trip, SavedTrip(here, mom)),
            favoritePlaces = listOf(FavoritePlace(gym, "Gym")))
        assertEquals(Shortcuts.Target(null, home, "Home"), Shortcuts.target("home", d))
        assertEquals(Shortcuts.Target(null, work, "Work"), Shortcuts.target("work", d))
        assertEquals(Shortcuts.Target(work, uni, "Class"), Shortcuts.target("trip:${trip.key}", d))
        // From where you are: from wherever you are when it's tapped.
        assertEquals(Shortcuts.Target(null, mom, "Mom's"), Shortcuts.target("trip:${SavedTrip(here, mom).key}", d))
        assertEquals(Shortcuts.Target(null, gym, "Gym"), Shortcuts.target("place:${gym.key}", d))
    }

    @Test
    fun aRemovedOnesShortcutLeadsNowhere() {
        // Pinned to the home screen, a shortcut outlives what it led to.
        val d = UserData(settings = en)
        assertNull(Shortcuts.target("home", d))
        assertNull(Shortcuts.target("trip:gone>gone", d))
        assertNull(Shortcuts.target("place:gone", d))
        assertNull(Shortcuts.target("nonsense", d))
    }

    @Test
    fun idsAreStableAcrossLanguages() {
        val d = UserData(home = home, savedTrips = listOf(SavedTrip(here, mom)))
        val idsEn = ids(d.copy(settings = en))
        val idsHe = ids(d.copy(settings = Settings(language = AppLanguage.HE)))
        assertEquals(idsEn, idsHe)
        assertTrue(idsEn.all { it.length < 200 })
    }
}
