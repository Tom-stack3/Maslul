package com.maslul.app.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString

@Serializable
enum class ThemeMode { SYSTEM, LIGHT, DARK }

@Serializable
enum class WalkSpeed(val mps: Double) {
    SLOW(1.0), NORMAL(1.3), FAST(1.6)
}

/**
 * How much to favour trains and light rail over buses (some riders get motion-sick on buses).
 * Each minute on a bus counts as [busMinuteCost] extra minutes when ranking, plus [busLegSec]
 * per bus boarded.
 */
@Serializable
enum class RailPreference(val busMinuteCost: Double, val busLegSec: Double) {
    NONE(0.0, 0.0), PREFER(0.35, 240.0), STRONG(0.75, 450.0)
}

/** Longest walk to or from a stop that route planning allows by default. */
const val DEFAULT_MAX_WALK_MINUTES = 20

@Serializable
data class Settings(
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val walkSpeed: WalkSpeed = WalkSpeed.NORMAL,
    val maxWalkMinutes: Int = DEFAULT_MAX_WALK_MINUTES,
    val modes: Set<TransitMode> = setOf(
        TransitMode.BUS, TransitMode.TRAIN, TransitMode.LIGHT_RAIL,
        TransitMode.METRO, TransitMode.CABLE_CAR, TransitMode.FERRY,
    ),
    val wheelchair: Boolean = false,
    val railPreference: RailPreference = RailPreference.NONE,
    val reminderMinutes: Int = 5,
    /** Offers planning around a ride (טרמפ) for the first part of a trip. */
    val rides: Boolean = true,
    /** Offers planning from the bus or train you're on. */
    val onBoard: Boolean = true,
    /** Says when the last way there today leaves, before the night or Shabbat (see [LastWay.find]). */
    val lastWay: Boolean = true,
    /** On a trip away from home, says when the last way back leaves (see [LastWay.findBack]). */
    val wayBack: Boolean = false,
    /** Simple Maslul: a few big buttons and plain directions instead of the full app. */
    val simpleMode: Boolean = false,
    /** The app's language (the full app's and Simple Maslul's); null follows the phone's. */
    @SerialName("simpleLanguage")
    val language: AppLanguage? = null,
    /** The user's own Google Maps Platform key, for driving times in live traffic; null uses the usual rush hours. */
    val googleMapsKey: String? = null,
)

/** Languages Maslul speaks. */
@Serializable
enum class AppLanguage(val code: String, val label: String, val rtl: Boolean) {
    EN("en", "English", false), HE("he", "עברית", true), RU("ru", "Русский", false);

    companion object {
        /** The language for a phone set to [tag] (Android still reports Hebrew as "iw"). */
        fun forLocale(tag: String): AppLanguage = when (tag.substringBefore('-').substringBefore('_').lowercase()) {
            "he", "iw" -> HE
            "ru" -> RU
            else -> EN
        }
    }
}

/** The language the app speaks: the one picked, else the phone's. */
fun Settings.languageOrDefault(): AppLanguage =
    language ?: AppLanguage.forLocale(java.util.Locale.getDefault().language)

/** Picture on a Simple Maslul button. */
@Serializable
enum class SimpleIcon {
    HOME, FAMILY, HEART, FRIENDS, WORK, SCHOOL, SHOPPING, CAFE, RESTAURANT, HEALTH, PARK, POOL, GYM, SPORTS, STAR,
}

/** One of Simple Maslul's place buttons. A blank [label] shows the icon's name in the current language. */
@Serializable
data class SimpleButton(val icon: SimpleIcon, val label: String = "", val place: Place? = null)

/** Home, the grandkids, work, the rest of the family and shopping, ready to be given addresses. */
val DefaultSimpleButtons = listOf(
    SimpleButton(SimpleIcon.HOME), SimpleButton(SimpleIcon.FAMILY), SimpleButton(SimpleIcon.WORK),
    SimpleButton(SimpleIcon.HEART), SimpleButton(SimpleIcon.SHOPPING),
)

@Serializable
data class SavedTrip(
    val from: Place,
    val to: Place,
    val label: String? = null,
    /** When it's usually taken, to be told in time (see [TripAlerts]); null when it isn't watched. */
    val alert: TripAlert? = null,
) {
    val key get() = "${from.key}>${to.key}"
}

/** Icon a user can pick for a favourite place. */
@Serializable
enum class FavoriteIcon { STAR, HEART, HOME, SCHOOL, GYM, SHOPPING, RESTAURANT, CAFE, HEALTH, PARK, POOL, SPORTS }

/** A saved place with a user-chosen label, e.g. "Gym" or "Mom". */
@Serializable
data class FavoritePlace(
    val place: Place,
    val label: String,
    val icon: FavoriteIcon = FavoriteIcon.STAR,
) {
    val key get() = place.key
}

@Serializable
data class UserData(
    val home: Place? = null,
    val work: Place? = null,
    /** Legacy unlabeled favourites (before labels existed); migrated into [favoritePlaces] on load. */
    val favorites: List<Place> = emptyList(),
    val favoritePlaces: List<FavoritePlace> = emptyList(),
    val recents: List<Place> = emptyList(),
    val favoriteLines: List<LineRoute> = emptyList(),
    val savedTrips: List<SavedTrip> = emptyList(),
    val favoriteStops: List<Place> = emptyList(),
    val shuttles: List<Shuttle> = emptyList(),
    val settings: Settings = Settings(),
    val simpleButtons: List<SimpleButton> = DefaultSimpleButtons,
)

/** Simple Maslul's buttons, with Home and Work falling back to the places saved in the full app. */
fun UserData.simpleSlots(): List<SimpleButton> = simpleButtons.map { b ->
    if (b.place != null) b
    else when (b.icon) {
        SimpleIcon.HOME -> b.copy(place = home)
        SimpleIcon.WORK -> b.copy(place = work)
        else -> b
    }
}

fun UserData.withSimpleButton(index: Int, b: SimpleButton): UserData {
    if (index !in simpleButtons.indices) return this
    return copy(simpleButtons = simpleButtons.toMutableList().also { it[index] = b })
}

/** Moves legacy unlabeled favourites into [UserData.favoritePlaces], labelled with the place name. */
fun UserData.migrated(): UserData {
    if (favorites.isEmpty()) return this
    val known = favoritePlaces.map { it.key }.toSet()
    val moved = favorites.filter { it.key !in known }.distinctBy { it.key }.map { FavoritePlace(it, it.name) }
    return copy(favorites = emptyList(), favoritePlaces = favoritePlaces + moved)
}

fun UserData.favoriteFor(p: Place): FavoritePlace? = favoritePlaces.firstOrNull { it.key == p.key }

/** Adds [p] as a favourite, or updates its label and icon if it is already one (keeping its position). */
fun UserData.withFavorite(p: Place, label: String, icon: FavoriteIcon): UserData {
    val clean = label.trim().ifEmpty { p.name }
    val fav = FavoritePlace(p, clean, icon)
    val i = favoritePlaces.indexOfFirst { it.key == p.key }
    return copy(
        favoritePlaces = if (i < 0) favoritePlaces + fav
        else favoritePlaces.toMutableList().also { it[i] = fav.copy(place = favoritePlaces[i].place) },
    )
}

fun UserData.withoutFavorite(key: String) = copy(favoritePlaces = favoritePlaces.filter { it.key != key })

/** Moves the favourite with [key] by [delta] positions, clamped to the list bounds. */
fun UserData.withFavoriteMoved(key: String, delta: Int): UserData {
    val i = favoritePlaces.indexOfFirst { it.key == key }
    if (i < 0) return this
    val j = (i + delta).coerceIn(0, favoritePlaces.lastIndex)
    if (i == j) return this
    val list = favoritePlaces.toMutableList()
    list.add(j, list.removeAt(i))
    return copy(favoritePlaces = list)
}

/** Small persistent store for the user's places, favourites and settings. */
class UserStore(context: Context) {
    private val prefs = context.getSharedPreferences("maslul", Context.MODE_PRIVATE)
    private val state = MutableStateFlow(load())
    val data: StateFlow<UserData> = state.asStateFlow()

    private fun load(): UserData = prefs.getString(KEY, null)?.let {
        runCatching { AppJson.decodeFromString<UserData>(it).migrated() }.getOrNull()
    } ?: UserData()

    private fun edit(f: (UserData) -> UserData) {
        state.update(f)
        prefs.edit().putString(KEY, AppJson.encodeToString(state.value)).apply()
    }

    fun setHome(p: Place?) = edit { it.copy(home = p?.copy(kind = PlaceKind.HOME)) }
    fun setWork(p: Place?) = edit { it.copy(work = p?.copy(kind = PlaceKind.WORK)) }

    fun addRecent(p: Place) {
        if (p.kind == PlaceKind.CURRENT_LOCATION || p.kind == PlaceKind.ON_BOARD) return
        edit { d -> d.copy(recents = (listOf(p) + d.recents.filter { it.key != p.key }).take(12)) }
    }

    fun removeRecent(p: Place) = edit { d -> d.copy(recents = d.recents.filter { it.key != p.key }) }

    fun saveFavorite(p: Place, label: String, icon: FavoriteIcon) = edit { it.withFavorite(p, label, icon) }
    fun removeFavorite(key: String) = edit { it.withoutFavorite(key) }
    fun moveFavorite(key: String, delta: Int) = edit { it.withFavoriteMoved(key, delta) }

    fun isFavoriteLine(r: LineRoute) = data.value.favoriteLines.any { it.operatorRef == r.operatorRef && it.mkt == r.mkt }

    fun toggleFavoriteLine(r: LineRoute) = edit { d ->
        val exists = d.favoriteLines.any { it.operatorRef == r.operatorRef && it.mkt == r.mkt }
        d.copy(
            favoriteLines = if (exists) d.favoriteLines.filterNot { it.operatorRef == r.operatorRef && it.mkt == r.mkt }
            else d.favoriteLines + r,
        )
    }

    fun toggleFavoriteStop(p: Place) = edit { d ->
        val exists = d.favoriteStops.any { it.stopId == p.stopId }
        d.copy(favoriteStops = if (exists) d.favoriteStops.filter { it.stopId != p.stopId } else d.favoriteStops + p)
    }

    fun toggleSavedTrip(t: SavedTrip) = edit { d ->
        val exists = d.savedTrips.any { it.from.key == t.from.key && it.to.key == t.to.key }
        d.copy(
            savedTrips = if (exists) d.savedTrips.filterNot { it.from.key == t.from.key && it.to.key == t.to.key }
            else d.savedTrips + t,
        )
    }

    /** Watches saved trip [trip] at [alert]'s times (null stops watching), saving the trip first if needed. */
    fun setTripAlert(trip: SavedTrip, alert: TripAlert?) = edit { d ->
        val i = d.savedTrips.indexOfFirst { it.key == trip.key }
        val updated = (if (i >= 0) d.savedTrips[i] else trip).copy(alert = alert)
        d.copy(savedTrips = if (i >= 0) d.savedTrips.toMutableList().also { it[i] = updated } else d.savedTrips + updated)
    }

    fun updateSettings(f: (Settings) -> Settings) = edit { it.copy(settings = f(it.settings)) }

    /** Puts back everything as [d] had it (tests leave the user's data as they found it). */
    @androidx.annotation.VisibleForTesting
    fun restore(d: UserData) = edit { d }

    fun setSimpleButton(index: Int, b: SimpleButton) = edit { it.withSimpleButton(index, b) }

    /** Adds [s], or replaces the shuttle with its id. */
    fun saveShuttle(s: Shuttle) = edit { d ->
        val i = d.shuttles.indexOfFirst { it.id == s.id }
        d.copy(shuttles = if (i < 0) d.shuttles + s else d.shuttles.toMutableList().also { it[i] = s })
    }

    fun removeShuttle(id: String) = edit { d -> d.copy(shuttles = d.shuttles.filter { it.id != id }) }

    private companion object {
        const val KEY = "store_v1"
    }
}
