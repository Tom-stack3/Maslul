package com.maslul.app

import com.maslul.app.data.GeoMath
import com.maslul.app.data.IsraelZone
import com.maslul.app.data.Itinerary
import com.maslul.app.data.Leg

/**
 * Options shown as if they were different, though a rider would call them the same way: worked out
 * here on its own, not with the app's code that's meant to prevent them (which can only agree with itself).
 * - The same buses all the way, twice.
 * - Straight there on one ride between the same stops, twice: a later bus belongs under the first, as
 *   another time to catch it.
 * - The same lines between the same stops, at another time: one way, its other runs as more times to catch.
 */
object Repeats {
    private const val SAME_STOP_M = 200.0

    private fun stops(a: Leg, b: Leg) =
        GeoMath.distance(a.from.point, b.from.point) < SAME_STOP_M && GeoMath.distance(a.to.point, b.to.point) < SAME_STOP_M

    private fun sameIds(a: Leg, b: Leg) = a.from.stopId != null && a.from.stopId == b.from.stopId && a.to.stopId != null && a.to.stopId == b.to.stopId

    private fun hm(l: Leg) = "${l.lineLabel}@${l.start.atZone(IsraelZone).toLocalTime().toString().take(5)}"

    fun find(rows: List<Itinerary>): List<String> {
        val out = ArrayList<String>()
        for (i in rows.indices) for (j in i + 1 until rows.size) {
            val a = rows[i].transitLegs
            val b = rows[j].transitLegs
            if (a.isEmpty() || a.size != b.size) continue
            // (Getting off the same bus at another stop is another way.)
            // A shuttle and a bus to the same train are two ways.
            val noShuttle = (rows[i].legs + rows[j].legs).none { it.fixed }
            if (a.indices.all { k -> a[k].tripId != null && a[k].tripId == b[k].tripId && stops(a[k], b[k]) }) {
                out += "the same buses twice: options ${i + 1} and ${j + 1} (${a.joinToString(" > ") { hm(it) }})"
            } else if (a.size == 1 && a[0].mode == b[0].mode && noShuttle &&
                (a[0].lineLabel == b[0].lineLabel && stops(a[0], b[0]) || sameIds(a[0], b[0])) &&
                // One leaving later yet in sooner is quicker: a way of its own.
                !(b[0].start.isAfter(a[0].start) && rows[j].end.isBefore(rows[i].end)) &&
                !(a[0].start.isAfter(b[0].start) && rows[i].end.isBefore(rows[j].end))) {
                out += "straight there from the same stop twice: options ${i + 1} (${hm(a[0])}) and ${j + 1} (${hm(b[0])})"
            } else if (a.size > 1 && a[0].mode == b[0].mode && noShuttle && a.indices.all { k -> stops(a[k], b[k]) } &&
                (1 until a.size).all { k -> a[k].mode == b[k].mode && a[k].lineLabel == b[k].lineLabel }) {
                out += "the same lines between the same stops twice: options ${i + 1} (${a.joinToString(" > ") { hm(it) }}) and ${j + 1} (${b.joinToString(" > ") { hm(it) }})"
            }
        }
        return out
    }
}
