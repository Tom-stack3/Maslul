package com.maslul.app

import com.maslul.app.data.Combine
import com.maslul.app.data.Itinerary
import com.maslul.app.data.Leg
import com.maslul.app.data.LiveCall
import com.maslul.app.data.LiveStatus
import com.maslul.app.data.Ranking
import com.maslul.app.data.StopCall
import com.maslul.app.data.TransitMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class CombineTest {
    private val t0 = Instant.parse("2026-09-28T07:00:00Z")
    private fun at(min: Int) = t0.plusSeconds(min * 60L)
    private fun stop(name: String, km: Double, id: String? = "s$name") = StopCall(id, name, null, 32.0 + km / 111.195, 34.8, null, null)

    private fun bus(line: String, from: String, fromKm: Double, to: String, toKm: Double, start: Int, end: Int, fromId: String? = "s$from") = Leg(
        TransitMode.BUS, stop(from, fromKm, fromId), stop(to, toKm), at(start), at(end), null, null, line, null, null, null,
        null, "trip-$line-$start", null, emptyList(), emptyList(),
    )

    private fun walk(fromKm: Double, toKm: Double, start: Int, end: Int) = Leg(
        TransitMode.WALK, stop("w", fromKm, null), stop("w2", toKm, null), at(start), at(end), 200.0, null, null, null, null, null,
        null, null, null, emptyList(), emptyList(),
    )

    private fun itin(id: String, vararg legs: Leg) =
        Itinerary(id, legs.first().start, legs.last().end, legs.count { it.mode.isTransit } - 1, legs.toList())

    private fun direct(line: String, start: Int, end: Int) =
        itin(line + "@" + start, walk(0.0, 0.2, start - 3, start), bus(line, "A", 0.2, "B", 5.0, start, end), walk(5.0, 5.2, end, end + 3))

    @Test
    fun combinesDifferentLinesBetweenSameStops() {
        val out = Combine.merge(listOf(direct("16", 10, 30), direct("92", 12, 33), direct("5", 15, 34)))
        assertEquals(1, out.size)
        val leg = out.single().transitLegs.single()
        assertEquals("16", leg.lineLabel)
        assertEquals(listOf("16", "92", "5"), leg.options.map { it.lineLabel })
        assertTrue(leg.combined)
        // Each line keeps its own times.
        assertEquals(at(12), leg.alternatives.first { it.lineLabel == "92" }.start)
        assertEquals(at(33), leg.alternatives.first { it.lineLabel == "92" }.end)
    }

    @Test
    fun keepsBestAsMainAndListsOptionsBySoonest() {
        // The best-ranked option comes first even if another line leaves earlier.
        val out = Combine.merge(listOf(direct("92", 12, 25), direct("16", 10, 30)))
        val leg = out.single().transitLegs.single()
        assertEquals("92", leg.lineLabel)
        assertEquals("92@12", out.single().id)
        assertEquals(listOf("16", "92"), leg.options.map { it.lineLabel })
    }

    @Test
    fun laterRunOfSameLineStaysSeparate() {
        val out = Combine.merge(listOf(direct("16", 10, 30), direct("16", 25, 45), direct("92", 12, 33)))
        assertEquals(listOf("16@10", "16@25"), out.map { it.id })
        assertEquals(listOf("16", "92"), out[0].transitLegs.single().options.map { it.lineLabel })
        assertFalse(out[1].transitLegs.single().combined)
    }

    @Test
    fun differentStopsOrFarApartTimesDoNotCombine() {
        val elsewhere = itin("x", bus("7", "C", 1.5, "B", 5.0, 11, 31))
        val muchLater = direct("92", 60, 80)
        assertEquals(3, Combine.merge(listOf(direct("16", 10, 30), elsewhere, muchLater)).size)
    }

    @Test
    fun sameStopAreaCombines() {
        // Different stop ids (opposite platforms) but same name, 80 m apart.
        val a = itin("a", bus("16", "A", 0.2, "B", 5.0, 10, 30))
        val b = itin("b", bus("92", "A", 0.28, "B", 5.0, 12, 32, fromId = "sA-2"))
        assertTrue(Combine.sameStop(a.legs[0].from, b.legs[0].from))
        assertEquals(1, Combine.merge(listOf(a, b)).size)
    }

    @Test
    fun combinesOnlyTheLegThatDiffers() {
        val train = bus("Train", "B", 5.0, "F", 50.0, 40, 70)
        val a = itin("a", bus("16", "A", 0.0, "B", 5.0, 10, 30), walk(5.0, 5.0, 30, 35), train)
        val b = itin("b", bus("92", "A", 0.0, "B", 5.0, 14, 33), walk(5.0, 5.0, 33, 38), train)
        assertEquals(0, Combine.differingLeg(a, b))
        val out = Combine.merge(listOf(a, b)).single()
        assertEquals(listOf("16", "92"), out.legs[0].options.map { it.lineLabel })
        assertFalse(out.legs[2].combined)

        // Different on both rides: two separate journeys.
        val c = itin("c", bus("92", "A", 0.0, "B", 5.0, 14, 33), bus("Train", "B", 5.0, "F", 50.0, 55, 85))
        assertNull(Combine.differingLeg(a, c))
        assertEquals(2, Combine.merge(listOf(a, c)).size)
    }

    @Test
    fun addsFoundRidesThatStillMakeTheConnection() {
        val a = itin("a", bus("16", "A", 0.0, "B", 5.0, 10, 30), walk(5.0, 5.1, 30, 33), bus("Train", "C", 5.1, "F", 50.0, 40, 70))
        val rides = listOf(
            bus("16", "A", 0.0, "B", 5.0, 10, 30), // itself
            bus("92", "A", 0.0, "B", 5.0, 12, 34), // fits: 34 + 3 min walk ≤ 40
            bus("5", "A", 0.0, "B", 5.0, 14, 38), // misses the train
            bus("92", "A", 0.0, "B", 5.0, 13, 35), // second run of 92: kept, the next few of a line are offered
            bus("40", "A", 0.0, "B", 5.0, 2, 22), // scheduled earlier: kept in case it's running late
            bus("41", "A", 0.0, "B", 5.0, -100, -80), // far too early to be merely late
            bus("7", "Z", 3.0, "B", 5.0, 12, 30), // other stop
        )
        val leg = Combine.addAlternatives(a, 0, rides).legs[0]
        assertEquals(listOf("40", "16", "92", "92"), leg.options.map { it.lineLabel })
        assertEquals(listOf(12, 13).map { at(it) }, leg.alternatives.filter { it.lineLabel == "92" }.map { it.start })

        // A later ride's alternatives must leave after the previous one arrives (unless live says they're late).
        val withTrains = Combine.addAlternatives(
            a, 2,
            listOf(bus("Train2", "C", 5.1, "F", 50.0, 31, 60), bus("Train3", "C", 5.1, "F", 50.0, 36, 66)),
        )
        assertEquals(listOf("Train3", "Train"), Combine.catchableOptions(withTrains, 2, at(0)) { null }.map { it.lineLabel })
    }

    @Test
    fun firstRideAlternativesNotInThePast() {
        val a = direct("16", 10, 30)
        val rides = listOf(bus("92", "A", 0.2, "B", 5.0, 8, 29))
        assertEquals(listOf("92", "16"), Combine.catchableOptions(Combine.addAlternatives(a, 1, rides), 1, at(0)) { null }.map { it.lineLabel })
        // Now is 07:07 and the walk to the stop takes 3 min: the 07:08 can't be caught (without live data saying it's late).
        val now = Combine.addAlternatives(a, 1, rides, now = at(7))
        assertEquals(listOf("16"), Combine.catchableOptions(now, 1, at(7)) { null }.map { it.lineLabel })
    }

    @Test
    fun choosingAnotherLineMovesTheTrip() {
        val merged = Combine.merge(listOf(direct("16", 10, 30), direct("92", 12, 33))).single()
        val alt = merged.legs[1].alternatives.single()
        val chosen = Combine.choose(merged, 1, alt)
        assertEquals("92", chosen.legs[1].lineLabel)
        assertEquals(listOf("16", "92"), chosen.legs[1].options.map { it.lineLabel })
        // Walks before and after move with the ride.
        assertEquals(at(9), chosen.start)
        assertEquals(at(36), chosen.end)
        assertEquals(merged.id, chosen.id)
        assertSame(merged, Combine.choose(merged, 1, merged.legs[1]))
    }

    // ---- Catching an earlier bus that's running late ----

    private fun liveAt(l: Leg, board: Int) =
        LiveCall(LiveStatus.LIVE, l.start, at(board), delaySec = (board * 60L) - (l.start.epochSecond - t0.epochSecond))

    /** Planned 16 at 10:12 (min 12); the 10:02 one (min 2) is running late and reaches the stop at min 8. */
    private fun lateCase(): Triple<Itinerary, Leg, Leg> {
        val planned = direct("16", 12, 30)
        val late = bus("16", "A", 0.2, "B", 5.0, 2, 20)
        return Triple(Combine.addAlternatives(planned, 1, listOf(late), now = at(4)), planned.legs[1], late)
    }

    @Test
    fun keepsEarlierScheduledRideOfSameLineAsCandidate() {
        val (itin, _, late) = lateCase()
        assertEquals(listOf("trip-16-2", "trip-16-12"), itin.legs[1].options.map { it.tripId })
        assertEquals(late.start, itin.legs[1].options.first().start)
    }

    @Test
    fun switchesToLateEarlierBusThatComesFirst() {
        val (itin, planned, late) = lateCase()
        val live = mapOf(late.rideKey to liveAt(late, 8), planned.rideKey to liveAt(planned, 12))
        // At min 4 with a 3-minute walk you're at the stop by 7 — the late bus comes at 8.
        val picked = Combine.pickBest(itin, at(4), { live[it.rideKey] })
        assertEquals("trip-16-2", picked.legs[1].tripId)
        assertEquals(listOf("trip-16-12"), picked.legs[1].alternatives.map { it.tripId })
    }

    @Test
    fun ignoresLateBusYouCannotReach() {
        val (itin, planned, late) = lateCase()
        val live = mapOf(late.rideKey to liveAt(late, 8), planned.rideKey to liveAt(planned, 12))
        // At min 7 you'd reach the stop at 10: the late bus is gone by then.
        assertSame(itin, Combine.pickBest(itin, at(7), { live[it.rideKey] }))
        assertEquals(listOf("trip-16-12"), Combine.catchableOptions(itin, 1, at(7)) { live[it.rideKey] }.map { it.tripId })
    }

    @Test
    fun earlierScheduledBusWithoutLiveDataIsNotOffered() {
        val (itin, _, _) = lateCase()
        // No live data: the 10:02 has presumably left, so only the planned bus is catchable.
        assertEquals(listOf("trip-16-12"), Combine.catchableOptions(itin, 1, at(4)) { null }.map { it.tripId })
        assertSame(itin, Combine.pickBest(itin, at(4), { null }))
    }

    @Test
    fun passedBusIsNotOffered() {
        val (itin, planned, late) = lateCase()
        val live = mapOf(late.rideKey to LiveCall(LiveStatus.PASSED, late.start, null), planned.rideKey to liveAt(planned, 12))
        assertEquals(listOf("trip-16-12"), Combine.catchableOptions(itin, 1, at(4)) { live[it.rideKey] }.map { it.tripId })
    }

    /**
     * A line every few minutes; you're at the stop by min 12 for the planned one at 15. Earlier
     * runs are kept as late candidates: the 05 has passed, the 07 came at 8 (gone, even hurrying),
     * the 10 is due now (you'd have to run), and the 12 is late and comes at 14.
     */
    @Test
    fun mapShowsOnlyRidesYouCanStillCatch() {
        val planned = direct("1", 15, 30)
        val earlier = listOf(5, 7, 10, 12).map { bus("1", "A", 0.2, "B", 5.0, it, it + 15) }
        val itin = Combine.addAlternatives(planned, 1, earlier, now = at(9))
        val (r5, r7, r10, r12) = earlier
        val live = mapOf(
            r5.rideKey to LiveCall(LiveStatus.PASSED, r5.start, null),
            r7.rideKey to liveAt(r7, 8),
            r10.rideKey to liveAt(r10, 10),
            r12.rideKey to liveAt(r12, 14),
            planned.legs[1].rideKey to liveAt(planned.legs[1], 15),
        )
        // All of them are candidates on the leg...
        assertEquals(listOf(5, 7, 10, 12, 15).map { "trip-1-$it" }, itin.legs[1].options.map { it.tripId })
        // ...but only the ones still to come are drawn, the chosen one last (on top).
        assertEquals(listOf("trip-1-10", "trip-1-12", "trip-1-15"), Combine.shownOnMap(itin, 1, at(9)) { live[it.rideKey] }.map { it.tripId })
        // Walks have no ride on the map.
        assertTrue(Combine.shownOnMap(itin, 0, at(9)) { live[it.rideKey] }.isEmpty())
    }

    @Test
    fun keepsUpToThreeBusesPerLine() {
        val planned = direct("16", 12, 30)
        val more = listOf(14, 18, 22, 26).map { bus("16", "A", 0.2, "B", 5.0, it, it + 18) }
        val leg = Combine.addAlternatives(planned, 1, more, now = at(4)).legs[1]
        assertEquals(listOf(12, 14, 18).map { at(it) }, leg.options.map { it.start })
    }

    /**
     * The 18 runs every 12 min and the planner's first is at min 102. The one due at min 66 is
     * running 28 min late and comes at min 94, just as you reach the stop. Older 18s, 25s and 40s
     * from the last hour and a half must not crowd it out of the candidates.
     */
    @Test
    fun keepsTheMostRecentLateCandidatesNotTheOldest() {
        val planned = direct("18", 102, 107)
        val found = listOf(30, 42, 54, 66, 78, 90, 102, 114).map { bus("18", "A", 0.2, "B", 5.0, it, it + 5) } +
            listOf(34, 49, 64, 79, 94).map { bus("25", "A", 0.2, "B", 5.0, it, it + 5) } +
            listOf(27, 47, 67, 87).map { bus("40", "A", 0.2, "B", 5.0, it, it + 5) }
        val itin = Combine.addAlternatives(planned, 1, found, now = at(92))
        assertTrue("trip-18-66" in itin.legs[1].options.map { it.tripId })
        // Live: the min-66 bus reaches the stop at 94; the planned one is 8 min late.
        val late = itin.legs[1].options.first { it.tripId == "trip-18-66" }
        val live = mapOf(late.rideKey to liveAt(late, 94), planned.legs[1].rideKey to liveAt(planned.legs[1], 110))
        assertEquals("trip-18-66", Combine.pickBest(itin, at(92), { live[it.rideKey] }).legs[1].tripId)
        // The upcoming ones are still the next few, soonest first.
        assertTrue("trip-18-114" in itin.legs[1].options.map { it.tripId })
    }

    /**
     * The walk the planner works out from the rider's position makes it pick the min-54 tram, but
     * the min-45 one is still catchable on the timetable alone. Trams every 9 min over the last hour
     * and a half must not crowd it out.
     */
    @Test
    fun offersTheEarlierTramStillCatchableOnTheTimetable() {
        val tram = { start: Int -> bus("T", "A", 0.0, "B", 9.0, start, start + 17) }
        val planned = itin("t@54", walk(0.0, 0.0, 47, 54), tram(54), walk(9.0, 9.4, 71, 78))
        val found = (-45..63 step 9).map(tram)
        val itin = Combine.addAlternatives(planned, 1, found, now = at(39))
        assertEquals(listOf(at(45), at(54)), Combine.catchableOptions(itin, 1, at(39)) { null }.take(2).map { it.start })
        assertEquals("trip-T-45", Combine.pickBest(itin, at(39), { null }).legs[1].tripId)
    }

    @Test
    fun lateCandidatesArePerLineAndMostRecentFirst() {
        val planned = direct("16", 100, 105)
        val found = (10..90 step 10).map { bus("16", "A", 0.2, "B", 5.0, it, it + 5) }
        val late = Combine.addAlternatives(planned, 1, found, now = at(90)).legs[1].alternatives.map { it.start }
        assertEquals((40..90 step 10).map { at(it) }, late)
        assertEquals(Combine.LATE_PER_LINE, late.size)
    }

    @Test
    fun ridesAfterListsLaterRidesOfAnyLineOnTheSameHop() {
        val leg = direct("16", 12, 30).legs[1].copy(alternatives = listOf(bus("16", "A", 0.2, "B", 5.0, 8, 26)))
        val found = listOf(
            bus("92", "A", 0.2, "B", 5.0, 20, 38),
            bus("16", "A", 0.2, "B", 5.0, 27, 45),
            leg, // the ride itself
            bus("5", "A", 0.2, "C", 9.0, 15, 40), // goes elsewhere
        )
        val after = Combine.ridesAfter(leg, found)
        assertEquals(listOf("92" to at(20), "16" to at(27)), after.map { it.lineLabel to it.start })
    }

    @Test
    fun plannedTripFarAheadGetsNoEarlierBusesAsLateCandidates() {
        val planned = direct("16", 12, 30)
        val earlier = bus("16", "A", 0.2, "B", 5.0, 2, 20)
        // Planning for 10:12 tomorrow: the 10:02 can't be running late yet, so it isn't offered.
        val tomorrow = Combine.addAlternatives(planned, 1, listOf(earlier), now = at(12 - 24 * 60))
        assertEquals(listOf("trip-16-12"), tomorrow.legs[1].options.map { it.tripId })
        // Planning for half an hour from now, it may still be running late.
        val soon = Combine.addAlternatives(planned, 1, listOf(earlier), now = at(-20))
        assertEquals(listOf("trip-16-2", "trip-16-12"), soon.legs[1].options.map { it.tripId })
    }

    @Test
    fun liveBusYouCouldHurryForIsShownButNotPlannedOn() {
        // 3-minute walk to the stop; it's min 9, so you'd stroll there by min 12.
        val itin = direct("16", 12, 30)
        val bus = itin.legs[1]
        val close = mapOf(bus.rideKey to liveAt(bus, 10)) // live: at the stop at min 10
        assertTrue(Combine.onlyByHurrying(itin, 1, bus, at(9), close[bus.rideKey]))
        assertEquals(emptyList<Leg>(), Combine.catchableOptions(itin, 1, at(9)) { close[it.rideKey] })
        assertEquals(listOf(bus.rideKey), Combine.catchableOptions(itin, 1, at(9), hurry = true) { close[it.rideKey] }.map { it.rideKey })
        // Too close to make even hurrying, or only on the timetable: not offered.
        assertFalse(Combine.onlyByHurrying(itin, 1, bus, at(9), liveAt(bus, 8)))
        assertFalse(Combine.onlyByHurrying(itin, 1, bus, at(11), null))
    }

    @Test
    fun hurryAllowsTwoMinutesOfSlack() {
        // A 4-minute walk (2 min hurrying); it's min 8, and the live bus is at the stop 44 s from now.
        val itin = itin("h", walk(0.0, 0.3, 8, 12), bus("16", "A", 0.3, "B", 5.0, 12, 30), walk(5.0, 5.2, 30, 33))
        val bus = itin.legs[1]
        val close = LiveCall(LiveStatus.LIVE, bus.start, at(8).plusSeconds(44))
        assertTrue(Combine.onlyByHurrying(itin, 1, bus, at(8), close))
        // More than 2 minutes before you could hurry there: gone.
        assertFalse(Combine.onlyByHurrying(itin, 1, bus, at(8), LiveCall(LiveStatus.LIVE, bus.start, at(8).minusSeconds(5))))
    }

    // ---- Times as the rides are expected to run ----

    /** Walk 2 → ride A (min 10–20) → walk 3 → ride B (min 30–45) → walk 3. */
    private fun twoRides(bAlternatives: List<Leg> = emptyList()) = itin(
        "two", walk(0.0, 0.2, 8, 10), bus("A", "A", 0.2, "B", 5.0, 10, 20), walk(5.0, 5.2, 20, 23),
        bus("B", "C", 5.2, "D", 12.0, 30, 45).copy(alternatives = bAlternatives), walk(12.0, 12.2, 45, 48),
    )

    @Test
    fun lateSecondRideDoesNotEndTheTripBeforeItStarts() {
        // A ride B due at min -5 is running 31 min late: at the stop at 26, in at 41 — sooner than the planned one.
        val lateB = bus("B", "C", 5.2, "D", 12.0, -5, 10)
        val itin = twoRides(listOf(lateB))
        val live = mapOf(lateB.rideKey to LiveCall(LiveStatus.LIVE, lateB.start, at(26), alightExpected = at(41)))
        val picked = Combine.pickBest(itin, at(5), { live[it.rideKey] })
        assertEquals("trip-B--5", picked.legs[3].tripId)
        // On the timetable that trip ends at min 13, before you'd even leave.
        assertTrue(picked.end.isBefore(picked.start.plusSeconds(10 * 60)))
        val expected = Combine.expected(picked) { live[it.rideKey] }
        assertEquals(at(8), expected.start)
        assertEquals(at(44), expected.end)
        assertEquals(at(41), expected.legs[3].end)
    }

    @Test
    fun expectedTimesFollowLiveRidesAndTheWalksMoveWithThem() {
        val itin = twoRides()
        assertSame(itin, Combine.expected(itin) { null })
        val a = itin.legs[1]
        val b = itin.legs[3]
        val live = mapOf(
            a.rideKey to LiveCall(LiveStatus.LIVE, a.start, at(14), alightExpected = at(24)),
            b.rideKey to LiveCall(LiveStatus.LIVE, b.start, at(32), alightExpected = at(47)),
        )
        val e = Combine.expected(itin) { live[it.rideKey] }
        // Start, then where each leg ends: walk 14, A 24, walk 27, B 47, walk 50.
        assertEquals(listOf(12, 14, 24, 27, 47, 50).map { at(it) }, listOf(e.start) + e.legs.map { it.end })
        assertEquals(at(32), e.legs[3].start)
        // An untracked ride keeps its timetable.
        assertEquals(b.start, Combine.expected(itin) { if (it === a) live[a.rideKey] else null }.legs[3].start)
    }

    @Test
    fun connectionUsesTheLiveArrivalOfTheRideBefore() {
        val laterB = bus("B", "C", 5.2, "D", 12.0, 50, 65)
        val itin = twoRides(listOf(laterB))
        val a = itin.legs[1]
        // On time: the planned B at 30 is caught.
        assertEquals(listOf("trip-B-30", "trip-B-50"), Combine.catchableOptions(itin, 3, at(5)) { null }.map { it.tripId })
        // A runs 20 min late and gets in at 40: the B at 30 is gone by the time you walk over.
        val late = mapOf(a.rideKey to LiveCall(LiveStatus.LIVE, a.start, at(30), alightExpected = at(40)))
        assertEquals(listOf("trip-B-50"), Combine.catchableOptions(itin, 3, at(5)) { late[it.rideKey] }.map { it.tripId })
        assertEquals("trip-B-50", Combine.pickBest(itin, at(5), { late[it.rideKey] }).legs[3].tripId)
    }

    @Test
    fun plansThatEndUpOnTheSameBusShowOnce() {
        // Two plans (the 16 at min 12 and at min 24) both switch to a late 16 that comes first.
        val late = bus("16", "A", 0.2, "B", 5.0, 2, 20)
        val a = Combine.addAlternatives(direct("16", 12, 30), 1, listOf(late), now = at(4))
        val b = Combine.addAlternatives(direct("16", 24, 42), 1, listOf(late), now = at(4))
        val live = mapOf(late.rideKey to liveAt(late, 8))
        val picked = listOf(a, b).map { Combine.pickBest(it, at(4), { l -> live[l.rideKey] }) }
        assertEquals(listOf("trip-16-2", "trip-16-2"), picked.map { it.legs[1].tripId })
        assertEquals(listOf(a.id), Combine.distinctRides(picked).map { it.id })
    }

    @Test
    fun aLateFirstRideThatMissesTheOnlyConnectionDoesNotConnect() {
        val itin = twoRides()
        val a = itin.legs[1]
        assertTrue(Combine.connects(itin, at(5)) { null })
        // A gets in at 40: the walk ends at 43, long after the only B (min 30) leaves.
        val late = mapOf(a.rideKey to LiveCall(LiveStatus.LIVE, a.start, at(30), alightExpected = at(40)))
        assertSame(itin, Combine.pickBest(itin, at(5), { late[it.rideKey] }))
        assertFalse(Combine.connects(itin, at(5)) { late[it.rideKey] })
        // With a later B to switch to, it still connects.
        val withLater = Combine.pickBest(twoRides(listOf(bus("B", "C", 5.2, "D", 12.0, 50, 65))), at(5), { late[it.rideKey] })
        assertTrue(Combine.connects(withLater, at(5)) { late[it.rideKey] })
    }

    @Test
    fun walkBetweenRidesMovesWithASwitchedRide() {
        // Planned B at 30 (walk 27–30 before it); an earlier B at 25 is switched to, no live data at all.
        val earlierB = bus("B", "C", 5.2, "D", 12.0, 25, 40)
        val planned = itin(
            "w", walk(0.0, 0.2, 8, 10), bus("A", "A", 0.2, "B", 5.0, 10, 20), walk(5.0, 5.2, 27, 30),
            bus("B", "C", 5.2, "D", 12.0, 30, 45).copy(alternatives = listOf(earlierB)), walk(12.0, 12.2, 45, 48),
        )
        val picked = Combine.pickBest(planned, at(5), { null })
        assertEquals("trip-B-25", picked.legs[3].tripId)
        val e = Combine.expected(picked) { null }
        assertEquals(at(20), e.legs[2].start)
        assertEquals(at(23), e.legs[2].end)
        assertFalse(e.legs[3].start.isBefore(e.legs[2].end))
        assertEquals(at(43), e.end)
    }

    @Test
    fun theRideYoureOnArrivesWhenItsExpectedTo() {
        // On board a tram running 5 min early: it passed where you're planning from, and gets in at 25, not 30.
        val ride = bus("1", "A", 0.0, "B", 5.0, 10, 30)
        val itin = itin("board", ride)
        val passed = LiveCall(LiveStatus.PASSED, ride.start, null, delaySec = -300, alightExpected = at(25))
        val e = Combine.expected(itin, riding = ride.tripId) { passed }
        assertEquals(at(5), e.start)
        assertEquals(at(25), e.end)
        assertEquals(e.end, e.legs.single().end)
        // Without a predicted arrival, it's as early or late as it's running.
        val noArrival = passed.copy(alightExpected = null)
        assertEquals(at(25), Combine.expected(itin, riding = ride.tripId) { noArrival }.end)
        // A bus that passed which you're not on says nothing about the trip.
        assertSame(itin, Combine.expected(itin) { passed })
        assertSame(itin, Combine.expected(itin, riding = "another") { passed })
    }

    // A 4-minute walk to A; line 1 from A to B, leaving at 4 or at 13; 400 m on to C; line 2 from C at 35.
    private fun firstBus(start: Int) = bus("1", "A", 0.2, "B", 5.0, start, start + 16)
    private fun viaB(first: Int, second: Int = 35) = itin(
        "1@$first+2", walk(0.0, 0.2, first - 4, first), firstBus(first), walk(5.0, 5.4, first + 16, first + 21),
        bus("2", "C", 5.4, "D", 9.0, second, second + 18), walk(9.0, 9.2, second + 18, second + 22),
    )

    @Test
    fun aTightFirstConnectionTakesTheEarlierBus() {
        val planned = viaB(13)
        assertTrue(Ranking.riskiest(planned) != null)
        val out = Combine.safer(planned, listOf(firstBus(4), firstBus(13)), notBefore = at(0))
        assertEquals(at(4), out.firstTransit!!.start)
        // The walk to it leaves now; the rest, and getting in, as planned.
        assertEquals(at(0), out.start)
        assertEquals(at(0), out.legs[0].start)
        assertEquals(at(4), out.legs[0].end)
        assertEquals(planned.end, out.end)
        assertEquals(planned.legs.drop(2), out.legs.drop(2))
        assertNull(Ranking.riskiest(out))
        assertEquals(planned.id, out.id)
    }

    @Test
    fun theLatestEarlierBusThatGivesTimeToSpare() {
        // Each leaves time to change (a 200 m walk, then 15, 11 or 4½ minutes to spare): the latest, so the least waiting.
        assertEquals(at(12), Combine.safer(viaB(13), listOf(firstBus(4), firstBus(8), firstBus(12)), at(0)).firstTransit!!.start)
        // Half a minute sooner isn't time to spare: nothing better than as planned.
        val half = firstBus(13).copy(start = at(13).minusSeconds(30), end = at(29).minusSeconds(30), tripId = "half")
        assertEquals(at(13), Combine.safer(viaB(13), listOf(half), at(0)).firstTransit!!.start)
    }

    @Test
    fun onlyABusThereIsTimeToCatch() {
        // Two minutes from now, the 4-minute bus is a 4-minute walk away: gone.
        val planned = viaB(13)
        assertSame(planned, Combine.safer(planned, listOf(firstBus(4), firstBus(13)), at(2)))
        // Nor one that leaves far sooner (rather a tight change than a 20-minute wait).
        assertSame(planned, Combine.safer(planned, listOf(firstBus(-5)), at(-30)))
    }

    @Test
    fun aComfortableConnectionStaysAsPlanned() {
        val planned = viaB(13, second = 40)
        assertNull(Ranking.riskiest(planned))
        assertSame(planned, Combine.safer(planned, listOf(firstBus(4)), at(0)))
        // Another line or stop isn't the same ride.
        val other = bus("1", "Z", 0.9, "B", 5.0, 4, 20)
        assertEquals(at(13), Combine.safer(viaB(13), listOf(other), at(0)).firstTransit!!.start)
    }

    @Test
    fun theSameWayOnTheNextBusIsOneOption() {
        val now = direct("1", 4, 40)
        val next = direct("1", 13, 50)
        // Before the next buses are known: still one, with the 13-minute bus as another time to catch.
        val one = Combine.fold(listOf(now, next)).single()
        assertEquals(listOf(at(4), at(13)), one.transitLegs.single().options.map { it.start })
        // Once the first offers the 13-minute bus as well: one.
        val offered = Combine.addAlternatives(now, 1, listOf(next.transitLegs.single()), at(0))
        assertEquals(listOf(offered), Combine.fold(listOf(offered, next)))
        // A different way stays.
        assertEquals(2, Combine.fold(listOf(offered, viaB(13))).size)
    }

    @Test
    fun anyLineBetweenTheSameStopsCanBeTheEarlierBus() {
        // Line 3 between A and B in 9 minutes; line 1's earlier run, in 2, can't be caught after a 4-minute walk.
        val three = bus("3", "A", 0.2, "B", 5.0, 9, 26)
        val out = Combine.safer(viaB(13), listOf(firstBus(2), three, firstBus(13)), at(0))
        assertEquals("3", out.firstTransit!!.lineLabel)
        assertEquals(at(9), out.firstTransit!!.start)
        assertNull(Ranking.riskiest(out))
    }

    @Test
    fun ofManyRunsTheLatestThatLeavesTimeToSpare() {
        // Lines 1 and 3 every few minutes. Line 3 at 12 leaves later than at 11 but is slower, getting to B too close
        // to the change: line 3 at 11 is the latest that leaves time.
        val runs = listOf(3, 6, 10, 13).map { firstBus(it) } +
            listOf(5, 8, 11).map { bus("3", "A", 0.2, "B", 5.0, it, it + 16) } + bus("3", "A", 0.2, "B", 5.0, 12, 29)
        val out = Combine.safer(viaB(13), runs, at(0))
        assertEquals("3", out.firstTransit!!.lineLabel)
        assertEquals(at(11), out.firstTransit!!.start)
        assertNull(Ranking.riskiest(out))
    }

    @Test
    fun twoChangesKeepEverythingAfterTheFirstBus() {
        val planned = itin(
            "three", walk(0.0, 0.2, 9, 13), firstBus(13), walk(5.0, 5.4, 29, 34),
            bus("2", "C", 5.4, "D", 9.0, 35, 53), walk(9.0, 9.05, 53, 54), bus("4", "E", 9.05, "F", 14.0, 60, 72), walk(14.0, 14.2, 72, 75),
        )
        val out = Combine.safer(planned, listOf(firstBus(4), firstBus(13)), at(0))
        assertEquals(at(4), out.firstTransit!!.start)
        assertEquals(planned.legs.drop(2), out.legs.drop(2))
        assertEquals(planned.end, out.end)
    }

    @Test
    fun aTightSecondChangeIsNotTheFirstBusesToFix() {
        // The first change has time; the second (D to E) hasn't. An earlier first bus wouldn't help, so none is taken.
        val planned = itin(
            "late", walk(0.0, 0.2, 2, 6), firstBus(6), walk(5.0, 5.4, 22, 27),
            bus("2", "C", 5.4, "D", 9.0, 32, 50), walk(9.0, 9.05, 50, 51), bus("4", "E", 9.05, "F", 14.0, 51, 63),
        )
        assertSame(planned, Combine.safer(planned, listOf(firstBus(2), firstBus(6)), at(0)))
    }

    @Test
    fun leavingLaterNoBusBeforeTheTimeAsked() {
        // Asked to leave at 30: line 1 at 32 is gone by the time you've walked there, at 37 is right.
        val planned = itin(
            "later", walk(0.0, 0.2, 40, 44), firstBus(44), walk(5.0, 5.4, 60, 65),
            bus("2", "C", 5.4, "D", 9.0, 66, 84), walk(9.0, 9.2, 84, 88),
        )
        val out = Combine.safer(planned, listOf(firstBus(32), firstBus(37), firstBus(44)), at(30))
        assertEquals(at(37), out.firstTransit!!.start)
        assertEquals(at(33), out.start)
    }

    @Test
    fun aRepeatWithTheNextSecondBusFolds() {
        // Line 1 at 4 then line 2 at 35, and the same line 1 then line 2's next run at 50: once the first offers both, one row.
        val first = itin("a", walk(0.0, 0.2, 0, 4), firstBus(4), walk(5.0, 5.4, 20, 25), bus("2", "C", 5.4, "D", 9.0, 35, 53))
        val repeat = itin("b", walk(0.0, 0.2, 0, 4), firstBus(4), walk(5.0, 5.4, 20, 25), bus("2", "C", 5.4, "D", 9.0, 50, 68))
        assertEquals(2, Combine.fold(listOf(first, repeat)).size)
        val offered = Combine.addAlternatives(first, 3, listOf(bus("2", "C", 5.4, "D", 9.0, 35, 53), bus("2", "C", 5.4, "D", 9.0, 50, 68)), at(0))
        assertEquals(listOf(offered), Combine.fold(listOf(offered, repeat)))
    }

    @Test
    fun aLiftOrYourOwnShuttleLeavesWhenItDoes() {
        val planned = viaB(13)
        val lift = planned.copy(legs = planned.legs.toMutableList().also { it[1] = it[1].copy(fixed = true) })
        assertSame(lift, Combine.safer(lift, listOf(firstBus(4)), at(0)))
        val shuttle = planned.copy(legs = planned.legs.toMutableList().also { it[1] = it[1].copy(shuttleId = "own") })
        assertSame(shuttle, Combine.safer(shuttle, listOf(firstBus(4)), at(0)))
        // A driver dropping you at the first stop: the bus after can't be taken any sooner either.
        val dropped = planned.copy(legs = planned.legs.toMutableList().also { it[0] = it[0].copy(mode = TransitMode.CAR, fixed = true) })
        assertSame(dropped, Combine.safer(dropped, listOf(firstBus(4)), at(0)))
    }

    @Test
    fun oneBusOrJustWalkingHasNoChangeToMake() {
        val one = direct("1", 13, 29)
        assertSame(one, Combine.safer(one, listOf(firstBus(4), bus("1", "A", 0.2, "B", 5.0, 8, 24)), at(0)))
        val walking = itin("walk", walk(0.0, 0.2, 0, 3))
        assertSame(walking, Combine.safer(walking, listOf(firstBus(4)), at(0)))
        assertSame(walking, Combine.addAlternatives(walking, 0, listOf(firstBus(4)), at(0)))
    }

    @Test
    fun noEarlierBusesFoundLeavesItAsPlanned() {
        val planned = viaB(13)
        assertSame(planned, Combine.safer(planned, emptyList(), at(0)))
        // Only the planned bus itself, and later ones.
        assertSame(planned, Combine.safer(planned, listOf(firstBus(13), firstBus(22)), at(0)))
    }

    @Test
    fun aDifferentNumberOfRidesNeverFolds() {
        val two = Combine.addAlternatives(viaB(13), 1, listOf(firstBus(4), firstBus(13)), at(0))
        val one = itin("one", walk(0.0, 0.2, 9, 13), firstBus(13), walk(5.0, 9.2, 29, 70))
        assertEquals(2, Combine.fold(listOf(two, one)).size)
        assertEquals(2, Combine.fold(listOf(one, two)).size)
    }

    @Test
    fun walkingOptionsArentFolded() {
        val a = itin("a", walk(0.0, 0.2, 0, 3))
        val b = itin("b", walk(0.0, 0.2, 5, 8))
        assertEquals(listOf(a, b), Combine.fold(listOf(a, b)))
        assertEquals(emptyList<Itinerary>(), Combine.fold(emptyList()))
    }

    @Test
    fun saferThenFoldThenSaferAgainChangesNothing() {
        // Running the whole thing twice (as the screen does when more buses come in) is the same as once.
        val rides = listOf(firstBus(4), firstBus(8), firstBus(13))
        val once = Combine.fold(listOf(viaB(13), viaB(8)).map { Combine.safer(it, rides, at(0)) })
        val twice = Combine.fold(once.map { Combine.safer(it, rides, at(0)) })
        assertEquals(once, twice)
    }

    @Test
    fun onABusRunningLateTheNextRideIsOneYoullMake() {
        // On line 1 (left at 13, due in at 29), 10 minutes late: in at 39, at C by 44. Line 2 at 35 is gone by then; at 50 isn't.
        val planned = Combine.addAlternatives(viaB(13), 3, listOf(bus("2", "C", 5.4, "D", 9.0, 50, 68)), at(20))
        val late = LiveCall(LiveStatus.PASSED, at(13), null, delaySec = 600)
        val live = { l: Leg -> late.takeIf { l.rideKey == planned.legs[1].rideKey } }
        assertEquals(at(44), Combine.reachBy(planned, 3, at(20), liveOf = live))
        val picked = Combine.pickBest(planned, at(20), live, keep = setOf(1))
        assertEquals(at(50), picked.legs[3].start)
        // On time, the 35 stays.
        assertSame(planned, Combine.pickBest(planned, at(20), { null }, keep = setOf(1)))
    }

    @Test
    fun aLaterBusStraightThereIsAnotherTimeOnTheSameOption() {
        // Line 30 at 10, line 50 at 15 offered with it, and line 30 again at 30, 40 minutes later at 50.
        val first = Combine.addAlternatives(direct("30", 10, 49), 1, listOf(bus("50", "A", 0.2, "B", 5.0, 15, 54)))
        val again = direct("30", 30, 69)
        val evenLater = direct("30", 50, 89)
        val folded = Combine.fold(listOf(first, again, evenLater))
        assertEquals(1, folded.size)
        assertEquals(listOf(at(10), at(15), at(30), at(50)), folded.single().transitLegs.single().options.map { it.start })
        // The same again changes nothing.
        assertEquals(folded, Combine.fold(folded))
        // From another stop, or with a change on the way, it's an option of its own.
        val elsewhere = itin("x", walk(0.0, 0.5, 26, 30), bus("30", "E", 0.5, "B", 5.0, 30, 69), walk(5.0, 5.2, 69, 72))
        assertEquals(2, Combine.fold(listOf(first, elsewhere)).size)
        assertEquals(2, Combine.fold(listOf(first, viaB(30))).size)
        // One that gets in sooner isn't folded under a slower one.
        val slow = direct("30", 10, 60)
        val quick = direct("30", 12, 50)
        assertEquals(2, Combine.fold(listOf(slow, quick)).size)
        // Arriving by a time, the later bus is first: the earlier one is another time on it.
        val byTime = Combine.fold(listOf(again, first)).single()
        assertEquals(listOf(at(10), at(15), at(30)), byTime.transitLegs.single().options.map { it.start })
        // A train and a bus between the same stops are two ways.
        val train = direct("30", 20, 40).let { it.copy(legs = it.legs.map { l -> if (l.mode.isTransit) l.copy(mode = TransitMode.TRAIN) else l }) }
        assertEquals(2, Combine.fold(listOf(train, first)).size)
    }

    @Test
    fun anEarlierFirstBusToTheSameConnectionIsAnotherTimeOnIt() {
        // Line 1 at 13 or at 4, then the same line 2 at 35: one option, the 4 as another time for line 1.
        val folded = Combine.fold(listOf(viaB(13), viaB(4))).single()
        assertEquals(listOf(at(4), at(13)), folded.transitLegs.first().options.map { it.start })
        assertEquals(at(35), folded.transitLegs.last().start)
        // The same lines an hour later: still the same way, one card, the later first bus as another time.
        val hourLater = Combine.fold(listOf(viaB(13), viaB(73, second = 95))).single()
        // Kept whole as another run: the 73 doesn't make the 35, so it isn't a bus to switch to on this one.
        assertEquals(listOf(at(13)), hourLater.transitLegs.first().options.map { it.start })
        assertEquals(listOf(at(73)), hourLater.runs.map { it.firstTransit!!.start })
        // Another line after the change is another way.
        val otherLine = itin("other", walk(0.0, 0.2, 9, 13), firstBus(13), walk(5.0, 5.4, 29, 34),
            bus("3", "C", 5.4, "D", 9.0, 40, 58), walk(9.0, 9.2, 58, 62))
        assertEquals(2, Combine.fold(listOf(viaB(13), otherLine)).size)
    }

    @Test
    fun theSameLinesFromTheStopNextDoorAreTheSameWay() {
        // Another first line from the stop across the road, off at the next stop down, the same line 2 later
        // on, off at the platform beside D: the same way at another time, not a card of its own.
        fun nextDoor(boardKm: Double, firstMode: TransitMode = TransitMode.BUS) = itin(
            "4@25+2", walk(0.0, boardKm, 21, 25), bus("4", "A2", boardKm, "B2", 5.09, 25, 41, fromId = "sA2").copy(mode = firstMode),
            walk(5.09, 5.4, 41, 46), bus("2", "C", 5.4, "D2", 9.12, 55, 73), walk(9.12, 9.2, 73, 76),
        )
        val folded = Combine.fold(listOf(viaB(13), nextDoor(0.25))).single()
        assertEquals(listOf(at(13)), folded.transitLegs.first().options.map { it.start })
        assertEquals(listOf(at(25)), folded.runs.map { it.firstTransit!!.start })
        assertEquals(listOf(folded), Combine.fold(listOf(folded)))
        // From a stop a few minutes' walk away, it's a way of its own; so is a train first.
        assertEquals(2, Combine.fold(listOf(viaB(13), nextDoor(0.6))).size)
        assertEquals(2, Combine.fold(listOf(viaB(13), nextDoor(0.25, TransitMode.TRAIN))).size)
    }
}
