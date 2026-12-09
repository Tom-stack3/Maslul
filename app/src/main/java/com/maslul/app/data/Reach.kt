package com.maslul.app.data

/** A stop reached from somewhere: in [minutes] from setting off, on [rides] buses or trains (0: on foot). */
data class Reachable(val place: Place, val minutes: Int, val rides: Int)

/** How far you get in a given time: every stop within it, in 15-minute bands for the map's colours. */
object Reach {
    /** The times to pick from, in minutes. */
    val CHOICES = listOf(15, 30, 45, 60)
    const val DEFAULT = 30
    const val BAND = 15

    /** Which 15-minute band [minutes] falls in: 0 for up to 15, 1 for up to 30, and so on. */
    fun band(minutes: Int): Int = ((minutes - 1).coerceAtLeast(0)) / BAND

    /**
     * The stops of [all] within [limit] minutes, fastest first. A stop reached two ways keeps the
     * quicker; one with no name (a street corner) isn't a place to go.
     */
    fun within(all: List<Reachable>, limit: Int): List<Reachable> =
        all.filter { it.minutes <= limit && it.place.name.isNotBlank() }
            .groupBy { it.place.stopId ?: it.place.key }
            .map { (_, same) -> same.minWith(compareBy<Reachable> { it.minutes }.thenBy { it.rides }) }
            .sortedWith(compareBy<Reachable> { it.minutes }.thenBy { it.place.name })

}
