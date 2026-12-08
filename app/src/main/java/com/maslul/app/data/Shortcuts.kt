package com.maslul.app.data

import com.maslul.app.i18n.L10n
import com.maslul.app.i18n.Strings

/**
 * The launcher's shortcuts (long-press the app's icon): Home, Work, then saved trips and favourite
 * places, each opening the ways there now. What each opens is looked up when it's tapped, by [id].
 */
object Shortcuts {
    /** As many as launchers show. */
    const val MAX = 4

    enum class Kind { HOME, WORK, TRIP, PLACE }

    data class Shortcut(val id: String, val kind: Kind, val label: String, val longLabel: String)

    /** Where a shortcut leads: from [from] (null: where you are) to [to], titled [title]. */
    data class Target(val from: Place?, val to: Place, val title: String)

    private const val HOME = "home"
    private const val WORK = "work"
    private const val TRIP = "trip:"
    private const val PLACE = "place:"

    /** The shortcuts for [d], in order, without two leading to the same place; named in [s] (the app's language). */
    fun of(d: UserData, s: Strings = L10n.of(d.settings.languageOrDefault())): List<Shortcut> {
        fun name(p: Place) = if (p.kind == PlaceKind.CURRENT_LOCATION) s.currentLocation else p.name
        val out = mutableListOf<Shortcut>()
        val seen = mutableSetOf<String>()
        fun add(s: Shortcut, dest: String) {
            if (out.size < MAX && seen.add(dest)) out += s
        }
        d.home?.let { add(Shortcut(HOME, Kind.HOME, s.home, s.home), it.key) }
        d.work?.let { add(Shortcut(WORK, Kind.WORK, s.work, s.work), it.key) }
        d.savedTrips.forEach { t ->
            val here = t.from.kind == PlaceKind.CURRENT_LOCATION
            // From where you are, a trip is its destination; from elsewhere, its own.
            val long = if (here) name(t.to) else "${name(t.from)} ${s.arrow} ${name(t.to)}"
            add(Shortcut(TRIP + t.key, Kind.TRIP, t.label ?: name(t.to), t.label?.let { "$it · $long" } ?: long),
                if (here) t.to.key else t.key)
        }
        d.favoritePlaces.forEach { f -> add(Shortcut(PLACE + f.key, Kind.PLACE, f.label, f.label), f.key) }
        return out
    }

    /** Where shortcut [id] leads in [d]; null when what it led to has since been removed. */
    fun target(id: String, d: UserData, s: Strings = L10n.of(d.settings.languageOrDefault())): Target? = when {
        id == HOME -> d.home?.let { Target(null, it, s.home) }
        id == WORK -> d.work?.let { Target(null, it, s.work) }
        id.startsWith(TRIP) -> d.savedTrips.firstOrNull { it.key == id.removePrefix(TRIP) }?.let { t ->
            Target(t.from.takeIf { it.kind != PlaceKind.CURRENT_LOCATION }, t.to, t.label ?: t.to.name)
        }
        id.startsWith(PLACE) -> d.favoritePlaces.firstOrNull { it.key == id.removePrefix(PLACE) }?.let { Target(null, it.place, it.label) }
        else -> null
    }
}
