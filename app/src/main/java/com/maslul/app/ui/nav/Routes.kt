package com.maslul.app.ui.nav

import androidx.compose.material.icons.rounded.Home
import com.maslul.app.data.GeoMath
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.automirrored.rounded.Accessible
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.SwapCalls
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.maslul.app.data.Combine
import com.maslul.app.data.DEFAULT_MAX_WALK_MINUTES
import com.maslul.app.data.GeoPoint
import com.maslul.app.data.IsraelZone
import com.maslul.app.data.Itinerary
import com.maslul.app.data.LastWay
import com.maslul.app.data.Freshness
import com.maslul.app.data.Grace
import com.maslul.app.data.Leg
import com.maslul.app.data.LiveCall
import com.maslul.app.data.freshness
import com.maslul.app.data.LiveStatus
import com.maslul.app.data.Place
import com.maslul.app.data.PlaceKind
import com.maslul.app.data.RailPreference
import com.maslul.app.data.NoDriveException
import com.maslul.app.data.PlanResult
import com.maslul.app.data.RideOffer
import com.maslul.app.data.RidePlanner
import com.maslul.app.data.ShuttleSchedule
import com.maslul.app.data.OnBoardStart
import com.maslul.app.data.PastSearch
import com.maslul.app.data.Ranking
import com.maslul.app.data.Settings
import com.maslul.app.data.SavedTrip
import com.maslul.app.data.TransitMode
import com.maslul.app.data.TransitRepository
import com.maslul.app.data.TransitousApi
import com.maslul.app.data.UserData
import com.maslul.app.data.WalkSpeed
import com.maslul.app.data.WiderWalk
import com.maslul.app.data.favoriteFor
import com.maslul.app.ui.AppNav
import com.maslul.app.ui.ScreenModel
import com.maslul.app.ui.components.Fmt
import com.maslul.app.ui.components.LineBadge
import com.maslul.app.ui.components.LiveSignal
import com.maslul.app.ui.components.freshnessColor
import com.maslul.app.ui.lines.TripModel
import com.maslul.app.ui.components.LoadingBox
import com.maslul.app.ui.components.MessageBox
import com.maslul.app.ui.components.Pill
import com.maslul.app.ui.components.lineColor
import com.maslul.app.ui.components.modeIcon
import com.maslul.app.ui.components.modeName
import com.maslul.app.ui.theme.LocalExtra
import com.maslul.app.ui.theme.Numeric
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime
import com.maslul.app.i18n.S
import com.maslul.app.i18n.shownName

enum class TimeMode { NOW, DEPART, ARRIVE }

/** Why a search came back empty, for screens that word [RoutesModel.error] their own way. */
enum class RouteError { LOCATION, NO_ROUTES, NETWORK }

/** With [nextRides], also looks up the rides after each option's first one: when the next bus comes (see [findNextRides]). */
class RoutesModel(nav: AppNav, from: Place, to: Place, past: PastSearch? = null, private val nextRides: Boolean = false) : ScreenModel(nav) {
    var from by mutableStateOf(from)
    var to by mutableStateOf(to)
    var timeMode by mutableStateOf(TimeMode.NOW)
    var time by mutableStateOf<ZonedDateTime?>(null)

    var loading by mutableStateOf(false)
    /** Options are showing but more are still being looked for (a lift's drop-offs, stops to get off at). */
    var refining by mutableStateOf(false)
        private set
    private var searchJob: kotlinx.coroutines.Job? = null
    /** Loading earlier or later options. */
    private var moreJob: kotlinx.coroutines.Job? = null
    var error by mutableStateOf<String?>(null)
    var errorKind by mutableStateOf<RouteError?>(null)
        private set
    var itineraries by mutableStateOf<List<Itinerary>>(emptyList())
    var walkOnly by mutableStateOf<Itinerary?>(null)
    var loadingMore by mutableStateOf(false)
    private var nextCursor: String? = null
    private var prevCursor: String? = null
    private var fromPoint: GeoPoint? = null
    private var toPoint: GeoPoint? = null
    val live = mutableStateMapOf<String, LiveCall>()
    /** Live state of every line option on each option's first ride, by [Leg.rideKey]. */
    val rideLive = mutableStateMapOf<String, LiveCall>()
    /** Rides leaving after a tightly-connected leg, by its [Leg.rideKey]: the wait if it's missed. */
    val after = mutableStateMapOf<String, List<Leg>>()
    /** Itineraries as returned (before combining), and extra rides found per stop pair. */
    private var raw: List<Itinerary> = emptyList()
    private val rides = HashMap<String, List<Leg>>()
    /** When the current results were loaded, to refresh stale "leave now" searches. */
    private var searchedAt: Instant = Instant.EPOCH
    /** Kept here, not in the screen, so coming back from a route's details keeps the scroll position. */
    val listState = LazyListState()
    /** The endpoints of the current results, to tell a refresh from a new search. */
    private var searchedFrom: String? = null
    private var searchedTo: String? = null
    /** A lift for the first part of the trip, if someone's giving one. */
    var ride by mutableStateOf<RideOffer?>(null)
        private set
    /** On board: the trip being ridden and its next stop, where planning starts. */
    private var boardStart: OnBoardStart? = null
    /** Options found only by allowing a longer walk than usual, by id (see [WiderWalk]). */
    var widerWalk by mutableStateOf<Set<String>>(emptySet())
    /** The last way there today, when it leaves soon (see [LastWay]). */
    var lastWay by mutableStateOf<Itinerary?>(null)
        private set
    /** The way back home from there, going out in the afternoon or evening (see [LastWay.findBack]). */
    var wayBack by mutableStateOf<LastWay.Back?>(null)
        private set
    /** Whether there are earlier / later results to page to. */
    var canPage by mutableStateOf(false)
        private set

    /** The trip the user is on, when planning from a bus or train they're riding. */
    val onBoardTripId: String? get() = from.takeIf { it.kind == PlaceKind.ON_BOARD }?.tripId

    /** Options kept from an earlier search, showing as they were then; null once searched again. */
    var past by mutableStateOf(past)
        private set

    init { if (past != null) showPast(past) else search() }

    private fun showPast(p: PastSearch) {
        timeMode = if (p.arriveBy) TimeMode.ARRIVE else TimeMode.DEPART
        time = (p.time ?: p.at).atZone(IsraelZone)
        raw = p.itineraries
        itineraries = p.itineraries
        walkOnly = p.walkOnly
        rideLive.putAll(p.live)
        after.putAll(p.after)
        p.itineraries.forEach { itin -> itin.firstTransit?.let { p.live[it.rideKey] }?.let { live[itin.id] = it } }
        searchedAt = p.at
        searchedFrom = from.key
        searchedTo = to.key
        fromPoint = from.point
        toPoint = to.point
    }

    /** Keeps the options showing, so the destination's recent can show them again. */
    private fun keep() {
        if (past != null || ride != null || onBoardTripId != null) return
        if (to.kind == PlaceKind.CURRENT_LOCATION || to.kind == PlaceKind.ON_BOARD) return
        if (itineraries.isEmpty() && walkOnly == null) return
        val start = fromPoint ?: return
        // "Where I am" changes: keep the spot it was.
        val rides = itineraries.flatMap { it.transitLegs }.flatMap { it.options }.map { it.rideKey }.toSet()
        val f = if (from.kind == PlaceKind.CURRENT_LOCATION) Place(S.whereYouWere, start.lat, start.lon, kind = PlaceKind.PIN) else from
        searches.save(PastSearch(f, to, Instant.now(), time?.toInstant()?.takeIf { timeMode != TimeMode.NOW },
            timeMode == TimeMode.ARRIVE, from.kind == PlaceKind.CURRENT_LOCATION, itineraries, walkOnly,
            rideLive.filterKeys { it in rides }, after.filterKeys { it in rides }))
    }

    private val walkMps get() = store.data.value.settings.walkSpeed.mps
    private val rail get() = store.data.value.settings.railPreference
    /** Folds options that differ only by line into one, then ranks and adds more lines found per ride. */
    private fun ranked(list: List<Itinerary>): List<Itinerary> {
        val arriveBy = timeMode == TimeMode.ARRIVE
        val now = Instant.now()
        // A tight first connection: an earlier bus that makes it with time to spare, if there's one to catch
        // (from now, or from the time asked to leave at).
        val leaveFrom = if (arriveBy) now else maxOf(now, time?.toInstant()?.takeIf { timeMode != TimeMode.NOW } ?: now)
        // The rides found for a bus that was swapped, now also under the earlier bus's own time.
        val moved = HashMap<String, List<Leg>>()
        val safer = list.map { itin ->
            val first = itin.firstTransit
            val found = first?.let { rides[TransitRepository.rideBucket(it)] }
            if (found == null || first.tripId != null && first.tripId == onBoardTripId) itin
            else Combine.safer(itin, found, leaveFrom, walkMps).also { out ->
                if (out !== itin) out.firstTransit?.let { moved[TransitRepository.rideBucket(it)] = found }
            }
        }
        val best = safer.sortedBy { Ranking.score(it, arriveBy, walkMps, rail) }
        return Combine.fold(Ranking.rank(Combine.merge(best), arriveBy, walkMps, rail).map { itin ->
            itin.legs.indices.fold(itin) { acc, i ->
                val bucket = TransitRepository.rideBucket(acc.legs[i])
                val found = rides[bucket] ?: moved[bucket]
                // Already on board: there's no other bus to take for this part.
                val ridden = acc.legs[i].tripId != null && acc.legs[i].tripId == onBoardTripId
                if (found == null || !acc.legs[i].mode.isTransit || ridden) acc else Combine.addAlternatives(acc, i, found, now)
            }
        })
    }

    /** For tests: the options as the planner gave them, before they're combined and ranked. */
    @get:androidx.annotation.VisibleForTesting
    internal val plannerOptions: List<Itinerary> get() = raw

    /** For tests: whether a search is still looking things up (other buses, the waits after a change, ...). */
    @get:androidx.annotation.VisibleForTesting
    internal val searching: Boolean get() = searchJob?.isActive == true || moreJob?.isActive == true

    /** For tests: on board, the trip being ridden and its next stop, as found for the search. */
    @get:androidx.annotation.VisibleForTesting
    internal val boarded: OnBoardStart? get() = boardStart

    /** For tests: other rides between the same stops, as [findAlternatives] finds them, then re-combines. */
    @androidx.annotation.VisibleForTesting
    internal fun foundRides(found: Map<String, List<Leg>>) {
        rides.putAll(found)
        itineraries = ranked(raw)
    }

    /** Looks up other lines riding the same hops as the top options, then re-combines. */
    private suspend fun findAlternatives() {
        val modes = store.data.value.settings.modes
        // Twice at most: with the other buses known, options swap buses and fold together, and one from
        // further down can move up into the top ones without its own buses looked up.
        repeat(2) {
            // Every ride of the top ones; of the rest (a long list, paged on), the first bus, for a safer one.
            val legs = (itineraries.take(8).flatMap { it.transitLegs } + itineraries.drop(8).mapNotNull { it.firstTransit })
                .filter { it.from.stopId != null && it.to.stopId != null && (it.tripId == null || it.tripId != onBoardTripId) }
                .distinctBy { TransitRepository.rideBucket(it) }
                .filter { TransitRepository.rideBucket(it) !in rides }
            if (legs.isEmpty()) return
            val found = coroutineScope {
                legs.map { l -> async { runCatching { TransitRepository.rideBucket(l) to repo.rideAlternatives(l, modes) }.getOrNull() } }
                    .awaitAll().filterNotNull()
            }
            if (found.isEmpty()) return
            found.forEach { (k, v) -> rides[k] = v }
            itineraries = ranked(raw)
        }
    }

    /** For each top option's tight transfer, looks up the rides after it: the wait if it's missed. */
    private suspend fun findRidesAfter() {
        val modes = store.data.value.settings.modes
        val (own, legs) = itineraries.take(8).mapNotNull { riskiest(it)?.next }
            .distinctBy { it.rideKey }
            .filter { it.rideKey !in after }
            .partition { it.shuttleId != null }
        // The user's shuttles: their own timetable says what comes next.
        own.forEach { l -> ShuttleSchedule.ridesAfter(store.data.value.shuttles, l)?.let { after[l.rideKey] = it } }
        coroutineScope {
            legs.map { l -> async { runCatching { l.rideKey to repo.ridesAfter(l, modes) }.getOrNull() } }
                .awaitAll().filterNotNull().forEach { (k, v) -> after[k] = v }
        }
    }

    /**
     * The next rides after each top option's first one, into [after]: what comes next if this bus is
     * missed, which the other lines found for it don't tell when a line runs every half hour.
     */
    private suspend fun findNextRides() {
        if (!nextRides) return
        val modes = store.data.value.settings.modes
        val legs = itineraries.take(6).mapNotNull { it.firstTransit }
            .filter { it.shuttleId == null && (it.tripId == null || it.tripId != onBoardTripId) }
            .distinctBy { it.rideKey }
            .filter { it.rideKey !in after }
        coroutineScope {
            legs.map { l -> async { runCatching { l.rideKey to repo.ridesAfter(l, modes) }.getOrNull() } }
                .awaitAll().filterNotNull().forEach { (k, v) -> after[k] = v }
        }
    }

    fun riskiest(itin: Itinerary) = Ranking.riskiest(itin, walkMps)

    /** Into [lastWay]: when the last way there today leaves, leaving now or at a time (not with a lift or on board). */
    private suspend fun findLastWay() {
        if (!store.data.value.settings.lastWay) return
        if (timeMode == TimeMode.ARRIVE || ride != null || onBoardTripId != null) return
        val req = request() ?: return
        val asked = req.time ?: Instant.now()
        // As long as the ways found take (none found: nothing to compare with, nor to say).
        val usual = itineraries.filter { it.firstTransit != null }.minOfOrNull { it.durationSec } ?: return
        lastWay = try {
            LastWay.find(asked, usual) { t, arriveBy -> repo.plan(req.copy(time = t, arriveBy = arriveBy)).itineraries }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
    }

    /** Into [wayBack]: when the last way back home from there leaves, or that none is left today. */
    private suspend fun findWayBack() {
        if (!store.data.value.settings.wayBack) return
        val home = store.data.value.home ?: return
        val there = toPoint ?: return
        // Going home, or somewhere just round the corner from it: no way back to speak of.
        if (GeoMath.distance(there, home.point) < HOME_NEAR_M) return
        val req = request() ?: return
        val arrive = itineraries.filter { it.firstTransit != null }.minOfOrNull { it.end } ?: return
        val back = req.copy(from = there, to = home.point, fromStopId = null, toStopId = null, pageCursor = null,
            maxPreTransitMinutes = null, preTransitModes = null, searchWindowSec = null)
        wayBack = try {
            LastWay.findBack(arrive) { t, arriveBy -> repo.plan(back.copy(time = t, arriveBy = arriveBy)).itineraries }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
    }

    /** Ways home from there, leaving when the last one does (or, with none left today, the next ones). */
    fun openWayBack() {
        val home = store.data.value.home ?: return
        val leave = (wayBack as? LastWay.Back.Last)?.way?.start
            ?: itineraries.filter { it.firstTransit != null }.minOfOrNull { it.end } ?: return
        nav.push(RoutesModel(nav, to, home).apply { setTime(TimeMode.DEPART, leave.atZone(IsraelZone)) })
    }

    /** The next ride if [t]'s connection is missed, if one is known. */
    fun nextIfMissed(t: Ranking.Transfer): Leg? = Combine.ridesAfter(t.next, after[t.next.rideKey].orEmpty(), 1).firstOrNull()

    private suspend fun resolve(p: Place): GeoPoint? =
        if (p.kind == PlaceKind.CURRENT_LOCATION) location.current() ?: location.last.value else p.point

    private fun request(cursor: String? = null): TransitousApi.PlanRequest? {
        val f = fromPoint ?: return null
        val t = toPoint ?: return null
        val s = store.data.value.settings
        val board = boardStart?.next.takeIf { onBoardTripId != null }
        val within = ride as? RideOffer.Within
        return TransitousApi.PlanRequest(
            from = f,
            to = t,
            time = when {
                // On board: from the next stop, when the timetable has the bus there.
                board != null -> (board.scheduledTime ?: Instant.now()).minusSeconds(60)
                timeMode == TimeMode.NOW -> null
                else -> time?.toInstant()
            },
            // A driver heading somewhere leaves at the time given, whichever way it was set.
            arriveBy = board == null && ride !is RideOffer.ToPlace && timeMode == TimeMode.ARRIVE,
            modes = s.modes,
            walkSpeedMps = s.walkSpeed.mps,
            maxWalkMinutes = s.maxWalkMinutes,
            wheelchair = s.wheelchair,
            pageCursor = cursor,
            fromStopId = board?.stopId,
            preTransitModes = within?.let { RideOffer.WITHIN_MODES },
            maxPreTransitMinutes = within?.minutes,
            directModes = within?.let { "WALK,CAR" },
            maxDirectMinutes = within?.minutes,
        )
    }

    /** A refreshed "leave now" search keeps options whose live first bus can still be caught, if only by hurrying. */
    private fun stillCatchable(now: Instant): List<Itinerary> {
        if (timeMode != TimeMode.NOW || ride != null || onBoardTripId != null) return emptyList()
        return itineraries.filter { itin ->
            val first = itin.firstTransit ?: return@filter false
            val i = itin.legs.indexOf(first)
            Combine.onlyByHurrying(itin, i, first, now, rideLive[first.rideKey])
        }
    }

    fun search() {
        // Same trip, leaving now: a bus you could still run for shouldn't vanish on refresh.
        val keep = if (from.key == searchedFrom && to.key == searchedTo) stillCatchable(Instant.now()) else emptyList()
        val keptLive = keep.mapNotNull { it.firstTransit?.rideKey }.associateWith { rideLive[it] }
        searchedFrom = from.key
        searchedTo = to.key
        past = null
        // A newer search replaces one still running (a lift's or on-board search can take a while).
        searchJob?.cancel()
        moreJob?.cancel()
        loadingMore = false
        refining = false
        searchJob = scope.launch {
            // New results start at the top: asked for the list's next layout, not waited for (a screen that
            // doesn't show this list, Simple Maslul, would hold up the search), nor scrolled from inside a
            // layout that's under way, which a waiting scroll can resume into.
            listState.requestScrollToItem(0)
            loading = true
            error = null
            errorKind = null
            itineraries = emptyList()
            walkOnly = null
            raw = emptyList()
            rides.clear()
            live.clear()
            rideLive.clear()
            searchedAt = Instant.now()
            canPage = false
            boardStart = null
            widerWalk = emptySet()
            lastWay = null
            wayBack = null
            val boardTrip = onBoardTripId
            fromPoint = if (boardTrip != null) boardFrom(boardTrip) else resolve(from)
            toPoint = resolve(to)
            if (fromPoint == null || toPoint == null) {
                error = if (boardTrip != null) S.errFollowRide else S.errNoLocation
                errorKind = RouteError.LOCATION
                loading = false
                return@launch
            }
            keptLive.forEach { (k, c) -> if (c != null) rideLive[k] = c }
            // The user's own shuttles, looked up alongside (for plain trips).
            val shuttles = store.data.value.shuttles
            val shuttleReq = request()
            val shuttleOptions: Deferred<List<Itinerary>>? = if (shuttles.isNotEmpty() && ride == null && boardTrip == null && shuttleReq != null) {
                async { runCatching { repo.shuttleOptions(shuttleReq, shuttles) }.getOrDefault(emptyList()) }
            } else null
            val planned = runCatching { planWithRail() }
            // Replaced by a newer search while it was asking: its answer, or its being stopped, isn't to be shown
            // (a stopped one would otherwise say it couldn't load, over the newer one's options).
            ensureActive()
            planned
                .onSuccess { r ->
                    val found = graced(r.itineraries + listOfNotNull(r.carOnly))
                    val ids = found.map { it.id }.toSet()
                    raw = found + keep.filter { it.id !in ids }
                    itineraries = ranked(raw)
                    walkOnly = r.walkOnly?.takeIf { it.durationSec < 45 * 60 && ride == null }
                    nextCursor = r.nextCursor
                    prevCursor = r.previousCursor
                    canPage = nextCursor != null || prevCursor != null
                    if (found.isEmpty() && walkOnly == null) {
                        error = S.errNoRoutes
                        errorKind = RouteError.NO_ROUTES
                    }
                }
                .onFailure { e ->
                    error = if (e is NoDriveException) S.errNoDrive else S.errLoadRoutes
                    errorKind = if (e is NoDriveException) RouteError.NO_ROUTES else RouteError.NETWORK
                }
            // Nothing at all within the usual walk: look further before saying so.
            if (errorKind == RouteError.NO_ROUTES) widenWalk()
            loading = false
            keep()
            shuttleOptions?.await()?.takeIf { it.isNotEmpty() }?.let { extra ->
                val ids = raw.map { it.id }.toSet()
                raw = raw + extra.filter { it.id !in ids }
                itineraries = ranked(raw)
            }
            launch { findLastWay() }
            launch { findWayBack() }
            // Only rides far off: what's showing stays while a longer walk is looked into.
            if (errorKind == null && widerWalk.isEmpty()) widenWalk()
            refreshLive()
            findAlternatives()
            refreshLive()
            findRidesAfter()
            findNextRides()
            keep()
        }
    }

    /** Walks further to or from a stop than the options allow (by up to [Grace.MINUTES]). */
    fun overWalk(itin: Itinerary) = Grace.overWalk(itin, store.data.value.settings.maxWalkMinutes)

    /** Drives longer than the driver offered (by up to [Grace.MINUTES]). */
    fun overLift(itin: Itinerary) = Grace.overLift(itin, (ride as? RideOffer.Within)?.minutes)

    /** Drops the options that stretch a limit without getting there clearly sooner. */
    private fun graced(options: List<Itinerary>): List<Itinerary> =
        Grace.filter(options, request()?.arriveBy == true) { overWalk(it) || overLift(it) }

    /**
     * When nothing leaves soon within the usual walk (late at night, on Shabbat), looks again
     * allowing walks of up to [WiderWalk.MINUTES], and adds the options that get there clearly
     * sooner: a bus a long walk away beats waiting for tomorrow's.
     */
    private suspend fun widenWalk() {
        if (ride != null || onBoardTripId != null || walkOnly != null) return
        val req = request() ?: return
        if (!WiderWalk.needed(raw, req.time ?: searchedAt, req.arriveBy, req.maxWalkMinutes)) return
        val wide = runCatching { repo.plan(req.copy(maxWalkMinutes = WiderWalk.MINUTES)) }
            .also { currentCoroutineContext().ensureActive() }.getOrNull() ?: return
        val extra = WiderWalk.better(wide.itineraries, raw, req.arriveBy)
        if (extra.isEmpty()) return
        val atTop = loading || listState.firstVisibleItemIndex <= 1
        widerWalk = extra.map { it.id }.toSet()
        raw = raw + extra
        itineraries = ranked(raw)
        error = null
        errorKind = null
        // Sooner options come in above the ones showing: bring them into view (after the new list is laid out).
        if (atTop) scope.launch { delay(150); listState.requestScrollToItem(0) }
    }

    /**
     * Plans the trip; when trains are preferred, also asks for rail-only options, which the
     * planner may otherwise leave out for being slower than a bus.
     */
    private suspend fun planWithRail(): PlanResult = coroutineScope {
        val req = request()!!
        (ride as? RideOffer.ToPlace)?.let { r ->
            val options = refined { show -> repo.rideAlong(req, r.dest.point, { Ranking.score(it, false, walkMps, rail) }, show) }
            return@coroutineScope PlanResult(options, null, null, null)
        }
        boardStart?.takeIf { onBoardTripId != null }?.let { start ->
            val options = refined { show -> repo.planOnBoard(req, start, { Ranking.score(it, false, walkMps, rail) }, show) }
            return@coroutineScope PlanResult(options, null, null, null)
        }
        val railModes = req.modes - TransitMode.BUS
        val railOnly = if (rail != RailPreference.NONE && TransitMode.BUS in req.modes && railModes.isNotEmpty()) {
            async { runCatching { repo.plan(req.copy(modes = railModes)) }.getOrNull() }
        } else null
        // Alongside, a few minutes over the limits (see [Grace]). Asked separately: with the limits
        // raised the planner often returns only options over them, leaving nothing to weigh them against.
        val within = ride as? RideOffer.Within
        val stretched = async {
            runCatching {
                repo.plan(req.copy(
                    maxWalkMinutes = req.maxWalkMinutes + Grace.MINUTES,
                    maxPreTransitMinutes = within?.let { it.minutes + Grace.MINUTES },
                    maxDirectMinutes = within?.let { it.minutes + Grace.MINUTES },
                ))
            }.getOrNull()
        }
        val main = repo.plan(req)
        val more = stretched.await()
        val extra = railOnly?.await()?.itineraries.orEmpty() + more?.itineraries.orEmpty()
        val known = main.itineraries.map { it.id }.toSet()
        main.copy(
            itineraries = main.itineraries + extra.filter { it.id !in known }.distinctBy { it.id },
            carOnly = main.carOnly ?: more?.carOnly,
        )
    }

    private val pagesAtOnce = 4

    fun more(later: Boolean) {
        if ((if (later) nextCursor else prevCursor) == null) return
        // One page at a time; a new search drops it (its options are for the trip asked before).
        moreJob?.cancel()
        moreJob = scope.launch {
            loadingMore = true
            // A page of the same ways at other times only adds times to the cards: go on to one with a
            // way not shown yet (a few pages at most), so asking for more always shows more.
            var pages = 0
            while (pages++ < pagesAtOnce) {
                val cursor = (if (later) nextCursor else prevCursor) ?: break
                val shown = itineraries.size
                val r = runCatching { repo.plan(request(cursor)!!) }.also { ensureActive() }.getOrNull() ?: break
                val known = raw.map { it.id }.toSet()
                val fresh = graced(raw + r.itineraries).filter { it.id !in known }
                raw = if (later) raw + fresh else fresh + raw
                itineraries = ranked(raw)
                if (later) nextCursor = r.nextCursor else prevCursor = r.previousCursor
                if (itineraries.size > shown) break
            }
            loadingMore = false
            refreshLive()
            findAlternatives()
            refreshLive()
            findRidesAfter()
            findNextRides()
            keep()
        }
    }

    suspend fun refreshLive() {
        // Kept options show as they were.
        if (past != null) return
        val now = Instant.now()
        coroutineScope {
            // Every bus of every ride (other lines, later ones, an earlier one running late),
            // so each card can show — and take — whichever comes first.
            itineraries.flatMap { it.transitLegs }
                .flatMap { it.options }
                .filter { it.start.isBefore(now.plusSeconds(90 * 60)) }
                .distinctBy { it.rideKey }
                .map { it to async { runCatching { if (repo.worthLive(it, now)) repo.legLive(it, now) else null }.getOrNull() } }
                .forEach { (l, d) -> d.await()?.let { c -> rideLive[l.rideKey] = c } }
        }
        // Leaving now: ride the bus that gets there first rather than the timetable's pick, and rank
        // by when the options are expected to get there (a late bus can turn the best into the worst).
        if (timeMode == TimeMode.NOW) {
            val liveOf = { l: Leg -> rideLive[l.rideKey] }
            val board = onBoardTripId
            // Each on the bus it picked, two can turn out the same way (one now on a later bus the other offers):
            // folded again, so it shows once.
            itineraries = Combine.fold(Combine.distinctRides(itineraries.map { itin ->
                // The bus you're on is the one you're on, whatever else comes.
                val keep = itin.legs.indices.filter { board != null && itin.legs[it].tripId == board }.toSet()
                Combine.pickBest(itin, now, liveOf, keep)
            })
                .sortedBy { Ranking.score(Combine.expected(it, board, liveOf), false, walkMps, rail) })
        }
        itineraries.forEach { itin -> itin.firstTransit?.let { rideLive[it.rideKey] }?.let { live[itin.id] = it } }
    }

    suspend fun liveLoop() {
        while (true) {
            delay(25_000)
            refreshLive()
            // What's showing now is what the recent should show again.
            if (!loading) keep()
        }
    }

    override fun dispose() {
        if (!loading) keep()
        super.dispose()
    }

    /** Plans the trip again from where the user is now: a kept search from where they were starts there again. */
    fun searchFromHere() {
        from = CurrentLocation
        refreshNow()
    }

    /** Re-runs the search from now (the screen may have sat open for a while). */
    fun refreshNow() {
        timeMode = TimeMode.NOW
        time = null
        search()
    }

    /** Runs a search that reports options as it finds them, showing each batch while the rest load. */
    private suspend fun refined(run: suspend (show: (List<Itinerary>) -> Unit) -> List<Itinerary>): List<Itinerary> {
        refining = true
        try {
            return run { partial ->
                if (partial.isNotEmpty()) {
                    // Better options come in above the ones showing: stay at the top unless the user scrolled down.
                    val atTop = loading || listState.firstVisibleItemIndex <= 1
                    raw = partial
                    itineraries = ranked(partial)
                    loading = false
                    // After the new list is laid out, which would otherwise keep the old first card in view.
                    if (atTop) scope.launch { delay(150); listState.requestScrollToItem(0) }
                }
            }
        } finally {
            refining = false
        }
    }

    /** Where the trip you're on goes next, as the starting point (and named on the From field). */
    private suspend fun boardFrom(tripId: String): GeoPoint? {
        val here = runCatching { location.current() }.getOrNull() ?: location.last.value
        val start = runCatching { repo.onBoardStart(tripId, here) }.getOrNull() ?: return null
        boardStart = start
        from = from.copy(subtitle = S.nextStop(start.next.name))
        return start.next.point
    }

    fun useRide(r: RideOffer?) {
        ride = r
        search()
    }

    /** Asks where the driver is heading, then plans the lift along their way. */
    fun pickDriverDestination() {
        nav.push(SearchModel(nav, null, null, SearchField.TO, single = true, title = S.whereDriverGoing) { p, _ ->
            nav.pop()
            useRide(RideOffer.ToPlace(p))
        })
    }

    /** Searches again only if the options sheet changed something: closing it untouched keeps the routes. */
    fun optionsClosed(before: Settings) {
        if (store.data.value.settings != before) search()
    }

    fun refreshIfStale() {
        if (timeMode == TimeMode.NOW && !loading && Instant.now().isAfter(searchedAt.plusSeconds(150))) search()
    }

    fun edit(field: SearchField) {
        nav.push(SearchModel(nav, from, to, field) { f, t ->
            nav.pop()
            from = f
            to = t!!
            search()
        })
    }

    fun swap() {
        if (onBoardTripId != null) return
        val f = from; from = to; to = f
        search()
    }

    fun setTime(mode: TimeMode, t: ZonedDateTime?) {
        timeMode = mode
        time = t
        search()
    }

    fun isSaved() = store.data.value.savedTrips.any { it.from.key == from.key && it.to.key == to.key }
    fun toggleSaved() = store.toggleSavedTrip(SavedTrip(from, to))

    fun open(it: Itinerary) = nav.push(RouteDetailModel(nav, it, from, to))

    /** Shows the first vehicle's live location: its trip, with the map following it. */
    fun openLive(it: Itinerary) {
        val leg = it.firstTransit ?: return
        val id = leg.tripId ?: return
        nav.push(TripModel(nav, id, boardStopId = leg.from.stopId, alightStopId = leg.to.stopId, focusVehicle = true))
    }

    private companion object {
        /** Closer than this to home is home: no way back to speak of. */
        const val HOME_NEAR_M = 1_000.0
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RoutesScreen(model: RoutesModel) {
    val data by model.store.data.collectAsState()
    var showTime by remember { mutableStateOf(false) }
    var showRide by remember { mutableStateOf(false) }
    /** The options as they were when the sheet opened (null while it's closed). */
    var optionsBefore by remember { mutableStateOf<Settings?>(null) }
    var clock by remember { mutableStateOf(Instant.now()) }
    LaunchedEffect(Unit) { model.liveLoop() }
    LaunchedEffect(Unit) { while (true) { delay(15_000); clock = Instant.now() } }
    // Kept options read as they did when they were found: the buses then, not the ones still to come.
    val now = model.past?.at ?: clock
    // Coming back to a "leave now" search after a while re-runs it.
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        // Adding the observer replays ON_RESUME at once (e.g. coming back from a route's details);
        // only a real resume, such as returning to the app, should refresh.
        var replayed = false
        val obs = LifecycleEventObserver { _, e ->
            if (e == Lifecycle.Event.ON_RESUME) { if (replayed) model.refreshIfStale() else replayed = true }
        }
        lifecycle.addObserver(obs)
        onDispose { lifecycle.removeObserver(obs) }
    }

    val expectedOf = { itin: Itinerary -> Combine.expected(itin, model.onBoardTripId) { model.rideLive[it.rideKey] } }
    // Leaving now: options whose connection a late bus has made impossible aren't options (unless nothing else is left).
    val leavingNow = model.timeMode == TimeMode.NOW || model.past?.let { it.time == null } == true
    val itineraries = if (!leavingNow) model.itineraries
        else model.itineraries.filter { Combine.connects(it, now) { l -> model.rideLive[l.rideKey] } }.ifEmpty { model.itineraries }
    val fastest = itineraries.minByOrNull { expectedOf(it).durationSec }?.id
    val leastWalk = itineraries.takeIf { it.size > 2 }?.minByOrNull { it.walkSec }?.id
    val today = now.atZone(IsraelZone).toLocalDate()
    // The day asked for: options on another (tomorrow's first bus, after Shabbat) say which.
    val askedDay = model.time?.takeIf { model.timeMode != TimeMode.NOW }?.toLocalDate() ?: today

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Surface(color = MaterialTheme.colorScheme.surface, shadowElevation = 2.dp) {
            Column(Modifier.statusBarsPadding().padding(bottom = 10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp, end = 4.dp)) {
                    IconButton(onClick = { model.nav.pop() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, S.back) }
                    Column(
                        Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.surfaceVariant)
                            .padding(vertical = 4.dp),
                    ) {
                        EndpointRow(model.from.shownName, hollow = true) { model.edit(SearchField.FROM) }
                        EndpointRow(model.to.shownName, hollow = false) { model.edit(SearchField.TO) }
                    }
                    Column {
                        IconButton(onClick = model::swap, enabled = model.onBoardTripId == null) { Icon(Icons.Rounded.SwapVert, S.swap) }
                        SaveMenu(model, data)
                    }
                }
                // Chips scroll (with end padding inside the scroll so the last one is never clipped);
                // Refresh is a fixed icon button so it always stays reachable.
                Row(Modifier.fillMaxWidth().padding(top = 6.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Row(
                        Modifier.weight(1f).horizontalScroll(rememberScrollState()).padding(start = 16.dp, end = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        // On board, the trip starts when the bus gets to its next stop.
                        if (model.onBoardTripId == null) {
                            FilterChip(
                                selected = model.timeMode != TimeMode.NOW,
                                onClick = { showTime = true },
                                label = { Text(timeLabel(model.timeMode, model.time)) },
                                leadingIcon = { Icon(Icons.Rounded.Schedule, null, Modifier.size(18.dp)) },
                                modifier = Modifier.testTag("time_chip"),
                            )
                        }
                        // Getting a ride (טרמפ): an advanced tool, so only offered once it's switched on.
                        if (model.ride != null || (data.settings.rides && model.onBoardTripId == null)) {
                            FilterChip(
                                selected = model.ride != null,
                                onClick = { showRide = true },
                                label = { Text(rideLabel(model.ride), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                leadingIcon = { Icon(Icons.Rounded.DirectionsCar, null, Modifier.size(18.dp)) },
                                modifier = Modifier.widthIn(max = 200.dp).testTag("ride_chip"),
                            )
                        }
                        val s = data.settings
                        val custom = s.modes.size < 6 || s.maxWalkMinutes != DEFAULT_MAX_WALK_MINUTES || s.wheelchair ||
                            s.walkSpeed != WalkSpeed.NORMAL || s.railPreference != RailPreference.NONE
                        FilterChip(
                            selected = custom,
                            onClick = { optionsBefore = data.settings },
                            label = { Text(S.options) },
                            leadingIcon = { Icon(Icons.Rounded.Tune, null, Modifier.size(18.dp)) },
                        )
                        if (s.wheelchair) {
                            FilterChip(selected = true, onClick = { optionsBefore = data.settings }, label = { Text(S.accessible) },
                                leadingIcon = { Icon(Icons.AutoMirrored.Rounded.Accessible, null, Modifier.size(18.dp)) })
                        }
                    }
                    IconButton(onClick = model::refreshNow, enabled = !model.loading, modifier = Modifier.testTag("refresh_chip")) {
                        Icon(Icons.Rounded.Refresh, S.refresh)
                    }
                }
            }
        }

        if (model.refining && !model.loading) LinearProgressIndicator(Modifier.fillMaxWidth().height(2.dp).testTag("refining"))
        when {
            model.loading -> LoadingBox(text = S.findingRoutes)
            model.error != null && model.itineraries.isEmpty() && model.walkOnly == null ->
                MessageBox(S.noRoutes, body = model.error, action = S.tryAgain, onAction = model::search)
            else -> LazyColumn(
                Modifier.fillMaxSize().testTag("routes_list"),
                state = model.listState,
                contentPadding = PaddingValues(top = 6.dp, bottom = 24.dp),
            ) {
                if (model.canPage) item {
                    TextButton(onClick = { model.more(false) }, enabled = !model.loadingMore,
                        modifier = Modifier.padding(start = 8.dp)) { Text(S.earlier) }
                }
                model.past?.let { p ->
                    item(key = "past") { PastNote(p.at, clock, onSearchNow = if (p.fromHere) model::searchFromHere else model::refreshNow,
                        onFromHere = model::searchFromHere.takeIf { !p.fromHere }) }
                }
                // Once it has left (the screen left open), there's nothing to say.
                model.lastWay?.takeIf { !it.start.isBefore(clock) }?.let { w ->
                    item(key = "last_way") { LastWayNote(w) { model.open(w) } }
                }
                model.wayBack?.takeIf { it !is LastWay.Back.Last || !it.way.start.isBefore(clock) }?.let { b ->
                    item(key = "way_back") { WayBackNote(b, model::openWayBack) }
                }
                if (model.widerWalk.isNotEmpty()) item(key = "wider") {
                    WiderWalkNote(data.settings.maxWalkMinutes)
                }
                val walk = model.walkOnly
                val arriveBy = !leavingNow && model.timeMode == TimeMode.ARRIVE
                val walkFirst = walk != null &&
                    walkGoesFirst(walk, itineraries.firstOrNull()?.let(expectedOf), now, leavingNow, arriveBy)
                if (walk != null && walkFirst) {
                    item(key = "walk") { WalkOnlyCard(walk, now, leavingNow) { model.open(walk) } }
                }
                items(itineraries, key = { it.id }) { itin ->
                    val tags = buildList {
                        // Ranked list: the first card is the recommended option.
                        if (itin === itineraries.first() && itineraries.size > 1) add(S.best)
                        if (itin.id == fastest) add(S.fastest)
                        if (itin.id == leastWalk && itin.id != fastest) add(S.leastWalking)
                        if (itin.id in model.widerWalk || model.overWalk(itin)) add(S.longerWalk)
                        if (model.overLift(itin)) add(S.longerRide)
                        // Late at night or on Shabbat the options can be tomorrow's: say so, not just the time.
                        val day = itin.start.atZone(IsraelZone).toLocalDate()
                        if (day != askedDay) add(Fmt.day(day, today))
                    }
                    // Transfer slack as the rides are expected to run, late ones included.
                    val risk = model.riskiest(expectedOf(itin))
                    ItineraryCard(itin, model.live[itin.id], now, tags, risk, risk?.let(model::nextIfMissed),
                        model.rideLive, onLiveClick = { model.openLive(itin) }, onBoardTripId = model.onBoardTripId) { model.open(itin) }
                }
                // Slower than the best way: still offered, under the ways that beat it.
                if (walk != null && !walkFirst) {
                    item(key = "walk") { WalkOnlyCard(walk, now, leavingNow) { model.open(walk) } }
                }
                if (model.canPage) item {
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        if (model.loadingMore) LoadingBox()
                        else TextButton(onClick = { model.more(true) }) { Text(S.laterRoutes) }
                    }
                }
                item {
                    Text(
                        S.dataCredits,
                        style = MaterialTheme.typography.labelSmall,
                        color = LocalExtra.current.subtle,
                        modifier = Modifier.padding(horizontal = 20.dp).navigationBarsPadding(),
                    )
                }
            }
        }
    }

    if (showTime) {
        TimeSheet(model.timeMode, model.time, onDismiss = { showTime = false }) { mode, t ->
            showTime = false
            model.setTime(mode, t)
        }
    }
    if (showRide) {
        RideSheet(
            model.ride,
            onDismiss = { showRide = false },
            onPickDestination = { showRide = false; model.pickDriverDestination() },
            onApply = { showRide = false; model.useRide(it) },
        )
    }
    optionsBefore?.let { before ->
        OptionsSheet(model, onDismiss = {
            optionsBefore = null
            model.optionsClosed(before)
        })
    }
}

/** Star menu: save the whole trip, and/or save the destination as a labelled favourite place. */
@Composable
private fun SaveMenu(model: RoutesModel, data: UserData) {
    var open by remember { mutableStateOf(false) }
    var draft by remember { mutableStateOf<FavoriteDraft?>(null) }
    var alerting by remember { mutableStateOf(false) }
    val tripSaved = data.savedTrips.any { it.from.key == model.from.key && it.to.key == model.to.key }
    // A trip from the bus you're on now isn't one to come back to.
    val canSaveTrip = model.from.kind != PlaceKind.ON_BOARD
    val canFavorite = model.to.kind != PlaceKind.CURRENT_LOCATION
    val favorite = data.favoriteFor(model.to)
    Box {
        IconButton(onClick = { open = true }, modifier = Modifier.testTag("save_menu")) {
            Icon(
                if (tripSaved || favorite != null) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                S.save,
                tint = if (tripSaved || favorite != null) FavoriteGold else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            if (canSaveTrip) {
                DropdownMenuItem(
                    text = { Text(if (tripSaved) S.removeSavedTrip else S.saveThisTrip) },
                    leadingIcon = { Icon(Icons.Rounded.SwapCalls, null) },
                    onClick = { open = false; model.toggleSaved() },
                )
                DropdownMenuItem(
                    text = { Text(data.savedTrips.firstOrNull { it.from.key == model.from.key && it.to.key == model.to.key }?.alertLabel() ?: S.tripAlerts) },
                    leadingIcon = { Icon(Icons.Rounded.NotificationsActive, null) },
                    onClick = { open = false; alerting = true },
                    modifier = Modifier.testTag("trip_alerts_item"),
                )
            }
            if (canFavorite) {
                DropdownMenuItem(
                    text = {
                        Text(
                            if (favorite != null) S.editFavoriteNamed(favorite.label) else S.saveDestinationAsFavorite,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    },
                    leadingIcon = { Icon(favorite?.icon?.vector() ?: Icons.Rounded.StarBorder, null) },
                    onClick = { open = false; draft = FavoriteDraft.of(model.store, model.to) },
                )
            }
        }
    }
    FavoriteDialogHost(model.store, draft) { draft = null }
    if (alerting) {
        // The time searched for, else the next five minutes from now: the likely usual departure.
        val suggested = (model.time?.toLocalTime() ?: java.time.LocalTime.now(IsraelZone).plusMinutes(5))
            .let { it.withMinute(it.minute / 5 * 5).withSecond(0).withNano(0) }
        TripAlertDialog(model.store, SavedTrip(model.from, model.to), suggested) { alerting = false }
    }
}

@Composable
private fun EndpointRow(text: String, hollow: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val c = if (hollow) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.primary
        Box(Modifier.size(10.dp).clip(CircleShape).background(c), contentAlignment = Alignment.Center) {
            if (hollow) Box(Modifier.size(5.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant))
        }
        Spacer(Modifier.width(12.dp))
        Text(text, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

fun timeLabel(mode: TimeMode, t: ZonedDateTime?): String {
    if (mode == TimeMode.NOW || t == null) return S.leaveNow
    val day = t.toLocalDate().let { d -> if (d == LocalDate.now(IsraelZone)) "" else " · " + Fmt.day(d) }
    val hm = Fmt.time(t.toInstant())
    return (if (mode == TimeMode.DEPART) S.departAt(hm) else S.arriveBy(hm)) + day
}

// ---- Cards ----------------------------------------------------------------------------

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ItineraryCard(
    itin: Itinerary,
    live: LiveCall?,
    now: Instant,
    tags: List<String>,
    risk: Ranking.Transfer? = null,
    /** The ride after [risk]'s, if that connection is missed. */
    missed: Leg? = null,
    rideLive: Map<String, LiveCall> = emptyMap(),
    /** Tapping the live arrival line shows the vehicle on a map. */
    onLiveClick: (() -> Unit)? = null,
    /** The trip the user is on, when planning from it: its ride reads "stay on". */
    onBoardTripId: String? = null,
    onClick: () -> Unit,
) {
    val x = LocalExtra.current
    val first = itin.firstTransit
    val liveOf: (Leg) -> LiveCall? = { o -> if (o.rideKey == first?.rideKey) live else rideLive[o.rideKey] }
    // Times follow the live vehicles: "leave in" the first one, arrival with the last one, so a late
    // bus in the plan doesn't leave the times on its timetable slot.
    val expected = Combine.expected(itin, onBoardTripId, liveOf)
    val leaveAt = expected.start
    val endAt = expected.end

    Card(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.5.dp),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 5.dp).animateContentSize(),
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f)) {
                    if (tags.isNotEmpty()) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(bottom = 6.dp)) {
                            tags.forEach { Pill(it, MaterialTheme.colorScheme.primary) }
                        }
                    }
                    Text(
                        "${Fmt.time(leaveAt)} – ${Fmt.time(endAt)}",
                        style = MaterialTheme.typography.titleLarge.merge(Numeric),
                    )
                    Text(
                        buildString {
                            append(Fmt.duration(endAt.epochSecond - leaveAt.epochSecond))
                            append(" · ")
                            append(S.transfers(itin.transfers))
                            if (itin.walkSec >= 60) append(" · " + S.walkFor(Fmt.duration(itin.walkSec)))
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = x.subtle,
                    )
                }
                // The planned bus is live and close: you'd only make it by hurrying, so say so instead of "Missed".
                val hurry = first != null && Combine.onlyByHurrying(itin, itin.legs.indexOf(first), first, now, live)
                // Already on board there's nothing to leave for; nor once a driver's set off (they leave when you're in).
                val liftLeft = itin.legs.firstOrNull()?.fixed == true && leaveAt.isBefore(now.minusSeconds(120))
                if (onBoardTripId == null && !liftLeft) LeaveIn(leaveAt, now, live.freshness(now), hurry, first?.mode ?: TransitMode.BUS)
            }
            Spacer(Modifier.height(12.dp))
            // Buses that can still be caught on each ride (other lines, the next ones, a late earlier one),
            // including a live one that's close enough to run for.
            val choices = itin.legs.withIndex().filter { it.value.mode.isTransit }
                .associate { (i, l) ->
                    // The first ride also lists when the same way goes again later (see [Itinerary.runs]).
                    val runs = if (l === itin.firstTransit) itin.runs.mapNotNull { it.firstTransit }.filter { !it.start.isBefore(now) } else emptyList()
                    l.rideKey to Combine.catchableOptions(itin, i, now, hurry = true, liveOf = liveOf).ifEmpty { listOf(l) } + runs
                }
            val lineCount = { l: Leg -> choices[l.rideKey].orEmpty().distinctBy { Combine.lineKey(it) }.size }
            FlowRow(
                verticalArrangement = Arrangement.spacedBy(6.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                val shown = itin.legs.filter { it.mode.isTransit || it.durationSec >= 60 }
                shown.forEachIndexed { i, leg ->
                    if (!leg.mode.isTransit) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(modeIcon(leg.mode), null, tint = x.subtle, modifier = Modifier.size(18.dp))
                            Text("${(leg.durationSec + 30) / 60}", style = MaterialTheme.typography.labelMedium, color = x.subtle)
                        }
                    } else if (lineCount(leg) > 1) {
                        CombinedBadges(choices[leg.rideKey].orEmpty())
                    } else {
                        LineBadge(leg)
                    }
                    if (i < shown.lastIndex) {
                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = x.subtle.copy(alpha = 0.6f), modifier = Modifier.size(16.dp))
                    }
                }
            }
            // Where a lift drops you off: the answer this option is about.
            itin.legs.firstOrNull { it.mode == TransitMode.CAR }?.let { car ->
                Spacer(Modifier.height(12.dp))
                val place = RidePlanner.dropOffName(itin)
                HintLine(Icons.Rounded.DirectionsCar,
                    if (first == null && place == null) S.rideAllTheWay(Fmt.duration(car.durationSec))
                    else S.droppedOff(place),
                    "${Fmt.time(car.end)} · " + S.byCar(Fmt.duration(car.durationSec)))
            }
            val onBoard = onBoardTripId != null
            val stayOn = first?.tripId != null && first.tripId == onBoardTripId
            if (onBoard && first != null) {
                Spacer(Modifier.height(12.dp))
                if (stayOn) {
                    val then = itin.transitLegs.getOrNull(1)
                    HintLine(modeIcon(first.mode), S.stayOnUntil(first.to.name),
                        S.getOffAt(Fmt.time(expected.legs.getOrNull(itin.legs.indexOf(first))?.end ?: first.end)) +
                            (then?.let { " · " + S.thenRide(rideName(it)) } ?: first.to.platformLabel?.let { " · $it" } ?: ""))
                } else {
                    // Where the next ride boards (it may be a stop next to the one you get off at), at its expected time.
                    val boardAt = expected.legs.getOrNull(itin.legs.indexOf(first))?.start ?: first.start
                    HintLine(Icons.Rounded.Place, S.getOffNextStop,
                        S.thenRideFrom(rideName(first), first.from.name, Fmt.time(boardAt)))
                }
            }
            // The first ride lists its next buses when there's a choice; later rides only when several lines go.
            val strips = itin.transitLegs.filter { l ->
                if (l === first) !onBoard && choices[l.rideKey].orEmpty().size > 1 else lineCount(l) > 1
            }
            if (first != null && first !in strips && !onBoard) {
                Spacer(Modifier.height(12.dp))
                LiveLine(first.lineLabel, first.mode, listOfNotNull(first.from.name, first.from.platformLabel).joinToString(" · "), live, first.start, now, onClick = onLiveClick)
            }
            strips.forEach { leg ->
                Spacer(Modifier.height(if (leg === first) 12.dp else 8.dp))
                val i = itin.legs.indexOf(leg)
                RideOptions(leg, choices[leg.rideKey].orEmpty(), now, relative = leg === first, liveOf) { o ->
                    Combine.onlyByHurrying(itin, i, o, now, liveOf(o), liveOf)
                }
            }
            if (risk != null) {
                Spacer(Modifier.height(8.dp))
                TransferWarning(risk, missed)
            }
            if (itin.legs.any { it.alerts.isNotEmpty() }) {
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.WarningAmber, null, tint = Color(0xFFF5A524), modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(S.serviceAlert, style = MaterialTheme.typography.bodySmall, color = x.subtle)
                }
            }
        }
    }
}

/** Why some options walk further than the options sheet allows: nothing leaves soon within it. */
@Composable
private fun WiderWalkNote(maxWalkMinutes: Int) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 5.dp).clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.secondaryContainer).padding(horizontal = 14.dp, vertical = 10.dp)
            .testTag("wider_walk_note"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.AutoMirrored.Rounded.DirectionsWalk, null, tint = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(10.dp))
        Text(S.widerWalkNote(maxWalkMinutes, WiderWalk.MINUTES), style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSecondaryContainer)
    }
}

/** When the last way there today leaves, and its rides; tapping opens it. */
@Composable
private fun LastWayNote(last: Itinerary, onClick: () -> Unit) {
    val time = Fmt.time(last.start)
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 5.dp).clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.tertiaryContainer).clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp).testTag("last_way"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Schedule, null, tint = MaterialTheme.colorScheme.onTertiaryContainer, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(10.dp))
        Column {
            Text(if (LastWay.beforeShabbat(last)) S.lastWayShabbat(time) else S.lastWayToday(time),
                style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onTertiaryContainer)
            Text((last.transitLegs.map { rideName(it) } + S.arrive(Fmt.time(last.end))).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onTertiaryContainer,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** One short line: when the last way back home from there leaves (or that none is left today); tapping shows the ways home then. */
@Composable
private fun WayBackNote(back: LastWay.Back, onClick: () -> Unit) {
    val last = (back as? LastWay.Back.Last)?.way
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 3.dp).clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.secondaryContainer).clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp).testTag("way_back"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Home, null, tint = MaterialTheme.colorScheme.onSecondaryContainer, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(8.dp))
        val title = when {
            last == null -> S.noWayHomeToday
            LastWay.beforeShabbat(last) -> S.lastWayHomeShabbat(Fmt.time(last.start))
            else -> S.lastWayHome(Fmt.time(last.start))
        }
        Text(title, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSecondaryContainer, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Over options kept from an earlier search: when they were found, and ways to look again (from where you are, if it started elsewhere). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PastNote(at: Instant, now: Instant, onSearchNow: () -> Unit, onFromHere: (() -> Unit)?) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 5.dp).clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.secondaryContainer).padding(start = 14.dp, end = 6.dp, top = 10.dp)
            .testTag("past_note"),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.History, null, tint = MaterialTheme.colorScheme.onSecondaryContainer, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(10.dp))
            Text(S.pastOptions(Fmt.dayTime(at, now)), style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSecondaryContainer)
        }
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            onFromHere?.let { TextButton(onClick = it, modifier = Modifier.testTag("past_from_here")) { Text(S.fromMyLocation) } }
            TextButton(onClick = onSearchNow, modifier = Modifier.testTag("past_search_now")) { Text(S.searchNow) }
        }
    }
}

/** A boxed one-liner on a route card: "Get dropped off near X · 07:42". */
@Composable
private fun HintLine(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, detail: String?) {
    val x = LocalExtra.current
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, maxLines = 1,
                overflow = TextOverflow.Ellipsis)
            detail?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = x.subtle, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
    }
}

/** "Bus 480", or just "Train" for a ride whose line is named after its mode. */
fun rideName(l: Leg): String = rideName(l.mode, l.lineLabel)

/** Whether [l] goes by its mode's name ("Train"), having no line number of its own. */
private fun unnumbered(l: Leg) = l.lineLabel.equals(modeName(l.mode), ignoreCase = true) || l.lineLabel == "—"

/** The ride to catch, mid-sentence: "143", or "the train" for one without a line number. */
fun catchName(l: Leg): String = if (unnumbered(l)) S.theVehicle(l.mode) else l.lineLabel

/** The ride after a missed one: "next 143", or "the next train". */
fun nextName(l: Leg): String = if (unnumbered(l)) S.theNextVehicle(l.mode) else S.nextLine(l.lineLabel)

fun rideName(mode: TransitMode, line: String): String = modeName(mode).let { m -> if (line.equals(m, ignoreCase = true)) m else "$m $line" }

fun rideLabel(r: RideOffer?): String = when (r) {
    null -> S.ride
    is RideOffer.ToPlace -> S.rideTo(r.dest.name)
    is RideOffer.Within -> S.rideWithin(r.minutes)
}

/**
 * Getting a lift for the first part of the trip: either the driver is heading somewhere (get out
 * wherever on their way is best), or they'll take you anywhere within a few minutes' drive.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun RideSheet(current: RideOffer?, onDismiss: () -> Unit, onPickDestination: () -> Unit, onApply: (RideOffer?) -> Unit) {
    val x = LocalExtra.current
    var minutes by remember { mutableIntStateOf((current as? RideOffer.Within)?.minutes ?: 10) }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 24.dp).navigationBarsPadding()) {
            Text(S.rideTitle, style = MaterialTheme.typography.titleLarge)
            Text(S.rideBody,
                style = MaterialTheme.typography.bodySmall, color = x.subtle)
            Spacer(Modifier.height(16.dp))
            Surface(
                onClick = onPickDestination,
                shape = RoundedCornerShape(16.dp),
                color = if (current is RideOffer.ToPlace) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth().testTag("ride_to_place"),
            ) {
                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Place, null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(S.driverGoingSomewhere, style = MaterialTheme.typography.titleSmall)
                        Text(
                            (current as? RideOffer.ToPlace)?.let { S.toPlaceTapToChange(it.dest.name) }
                                ?: S.chooseDriverDestination,
                            style = MaterialTheme.typography.bodySmall, color = x.subtle,
                        )
                    }
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = x.subtle)
                }
            }
            Spacer(Modifier.height(12.dp))
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = if (current is RideOffer.Within) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Schedule, null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(S.driverCanTakeMe, style = MaterialTheme.typography.titleSmall)
                            Text(S.droppedOffWithin, style = MaterialTheme.typography.bodySmall, color = x.subtle)
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        RideOffer.MINUTES.forEach { m ->
                            FilterChip(selected = minutes == m, onClick = { minutes = m }, label = { Text(S.min(m.toLong())) })
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Button(onClick = { onApply(RideOffer.Within(minutes)) }, shape = CircleShape,
                        modifier = Modifier.fillMaxWidth().height(46.dp).testTag("ride_within")) {
                        Text(S.findWhereToGetOut)
                    }
                }
            }
            if (current != null) {
                Spacer(Modifier.height(8.dp))
                TextButton(onClick = { onApply(null) }, modifier = Modifier.fillMaxWidth()) { Text(S.noRide) }
            }
        }
    }
}

/** Departures listed per ride before the rest fold into "N more". */
const val SHOWN_RIDES = 3

/** "16 / 92 / 5 +2": the first few lines that makes a combined ride, soonest first. */
@Composable
fun CombinedBadges(rides: List<Leg>) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        val lines = rides.distinctBy { it.lineLabel }
        lines.take(SHOWN_RIDES).forEachIndexed { i, o ->
            if (i > 0) Text(" / ", style = MaterialTheme.typography.labelMedium, color = LocalExtra.current.subtle)
            LineBadge(o, showIcon = i == 0)
        }
        if (lines.size > SHOWN_RIDES) {
            Text(" +${lines.size - SHOWN_RIDES}", style = MaterialTheme.typography.labelLarge, color = LocalExtra.current.subtle)
        }
    }
}

/**
 * Compact next departures of every line in a combined ride:
 * "From Stop · [16] 4 min  [92] 7 min  [5] 12 min", live ones marked, and those you'd only
 * catch by hurrying marked "Hurry".
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RideOptions(
    leg: Leg,
    rides: List<Leg>,
    now: Instant,
    relative: Boolean,
    liveOf: (Leg) -> LiveCall?,
    hurry: (Leg) -> Boolean = { false },
) {
    val x = LocalExtra.current
    val perLine = HashMap<String, Int>()
    val all = rides.map { it to liveOf(it) }.sortedBy { (o, c) -> Combine.boards(o, c) }
        .filter { (o, _) -> perLine.merge(Combine.lineKey(o), 1, Int::plus)!! <= 2 }
    val lines = all.distinctBy { Combine.lineKey(it.first) }.size
    var expanded by rememberSaveable(leg.rideKey) { mutableStateOf(false) }
    val options = if (expanded) all else all.take(SHOWN_RIDES)
    val more = all.size - SHOWN_RIDES
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(horizontal = 12.dp, vertical = 9.dp),
    ) {
        Text(
            // The user's own shuttle reads as one, not as a bus.
            when {
                lines > 1 -> S.linesFrom(lines, leg.from.name)
                options.all { it.first.shuttleId != null } -> S.nextShuttlesFrom(leg.from.name)
                else -> S.nextFrom(options.map { it.first.mode }.distinct().singleOrNull(), leg.from.name)
            },
            style = MaterialTheme.typography.bodySmall, color = x.subtle, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(6.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            options.forEach { (o, c) ->
                val isLive = c?.status == LiveStatus.LIVE
                val t = if (isLive) c!!.best else o.start
                Row(verticalAlignment = Alignment.CenterVertically) {
                    LineBadge(o, showIcon = false)
                    Spacer(Modifier.width(5.dp))
                    val f = c.freshness(now)
                    if (isLive) { LiveSignal(f); Spacer(Modifier.width(4.dp)) }
                    Text(
                        if (relative) Fmt.relative(t, now) else Fmt.time(t),
                        style = MaterialTheme.typography.labelLarge.merge(Numeric),
                        color = if (isLive) freshnessColor(f) else MaterialTheme.colorScheme.onSurface,
                    )
                    if (hurry(o)) {
                        Spacer(Modifier.width(4.dp))
                        Text(S.hurry, style = MaterialTheme.typography.labelMedium, color = x.late, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
            if (more > 0) {
                Text(if (expanded) S.showFewer else S.nMore(more), style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.align(Alignment.CenterVertically).clip(RoundedCornerShape(8.dp))
                        .clickable { expanded = !expanded }.padding(horizontal = 4.dp, vertical = 4.dp)
                        .testTag("more_rides"))
            }
        }
    }
}

/**
 * "⚠ Tight transfer · 2 min to 143" — the connection may be missed if a bus runs off schedule —
 * and, when known, the ride after it: "If missed, next 143 at 14:32 (+12 min)".
 */
@Composable
fun TransferWarning(t: Ranking.Transfer, missed: Leg? = null, modifier: Modifier = Modifier) {
    val min = t.slackSec.coerceAtLeast(0) / 60
    Row(modifier, verticalAlignment = Alignment.Top) {
        Icon(Icons.Rounded.WarningAmber, null, tint = Color(0xFFF5A524), modifier = Modifier.padding(top = 1.dp).size(16.dp))
        Spacer(Modifier.width(6.dp))
        Column {
            Text(
                S.tightTransfer(min, catchName(t.next), if (t.walking) Fmt.distance(t.walkM) else null),
                style = MaterialTheme.typography.bodySmall,
                color = LocalExtra.current.subtle,
            )
            if (missed != null) {
                Text(
                    S.ifMissed(nextName(missed), Fmt.time(missed.start), Fmt.duration(missed.start.epochSecond - t.next.start.epochSecond)),
                    style = MaterialTheme.typography.bodySmall,
                    color = LocalExtra.current.subtle,
                )
            }
        }
    }
}

@Composable
private fun LeaveIn(leaveAt: Instant, now: Instant, freshness: Freshness, hurry: Boolean = false, mode: TransitMode = TransitMode.BUS) {
    val min = (leaveAt.epochSecond - now.epochSecond + 30) / 60
    Column(horizontalAlignment = Alignment.End) {
        if (hurry && min <= 0) {
            Text(S.hurry, style = MaterialTheme.typography.titleMedium, color = LocalExtra.current.late)
            Text(S.vehicleClose(mode), style = MaterialTheme.typography.labelSmall, color = LocalExtra.current.subtle)
        } else if (min <= 0 && min > -2) {
            Text(S.goNow, style = MaterialTheme.typography.titleMedium, color = LocalExtra.current.live)
        } else if (min in 1..90) {
            Text(S.leaveIn, style = MaterialTheme.typography.labelSmall, color = LocalExtra.current.subtle)
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    "$min",
                    style = MaterialTheme.typography.headlineSmall.merge(Numeric),
                    color = freshnessColor(freshness),
                )
                Text(" " + S.minUnit, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(bottom = 3.dp))
            }
        } else if (min < 0) {
            Text(S.missed, style = MaterialTheme.typography.labelMedium, color = LocalExtra.current.subtle)
        }
    }
}

/** "● 116 in 4 min · 3 stops away, at X" style summary for a boarding. */
@Composable
fun LiveLine(
    label: String,
    mode: TransitMode,
    stop: String,
    live: LiveCall?,
    scheduled: Instant,
    now: Instant,
    /** Tapping a live arrival shows the vehicle on a map; ignored without a live vehicle. */
    onClick: (() -> Unit)? = null,
) {
    val x = LocalExtra.current
    val tappable = onClick != null && live?.status == LiveStatus.LIVE && live.vehicle != null
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant)
            .then(if (tappable) Modifier.clickable(onClickLabel = S.showOnMap) { onClick!!() } else Modifier)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        when (live?.status) {
            LiveStatus.LIVE -> {
                val f = live.freshness(now)
                LiveSignal(f, size = 14.dp)
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    val eta = if (live.best.epochSecond - now.epochSecond < 45) S.isArriving else S.inTime(Fmt.relative(live.best, now))
                    val fc = freshnessColor(f)
                    Text(
                        buildAnnotatedString {
                            append("${modeName(mode)} $label ")
                            withStyle(SpanStyle(color = fc, fontWeight = FontWeight.SemiBold)) { append(eta) }
                            append(live.stopsAway?.takeIf { it in 1..30 }?.let { " · " + S.stopsAway(it) } ?: "")
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(S.atStop(stop), style = MaterialTheme.typography.bodySmall, color = x.subtle, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            LiveStatus.PASSED -> {
                Icon(Icons.Rounded.WarningAmber, null, tint = x.late, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(8.dp))
                Text(S.alreadyPassed(label, stop), style = MaterialTheme.typography.bodyMedium, color = x.late,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            else -> {
                Icon(modeIcon(mode), null, tint = x.subtle, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text(S.lineFrom(label, stop), style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        S.scheduled(Fmt.time(scheduled)) + if (live?.status == LiveStatus.UNTRACKED) " · " + S.noLiveData else "",
                        style = MaterialTheme.typography.bodySmall,
                        color = x.subtle,
                    )
                }
            }
        }
    }
}

/** When walking all the way gets you there: leaving now, a walk from now; at a time asked for, when the walk planned for it does. */
internal fun walkArrival(walk: Itinerary, now: Instant, leavingNow: Boolean): Instant =
    if (leavingNow) now.plusSeconds(walk.durationSec) else walk.end

/**
 * Whether walking all the way goes above the ways by bus or train: when it's as good as [best] (the top
 * one, as expected to run), or nothing else was found. As good is getting there no later; with "Arrive
 * by", leaving no earlier.
 */
internal fun walkGoesFirst(walk: Itinerary, best: Itinerary?, now: Instant, leavingNow: Boolean, arriveBy: Boolean): Boolean {
    if (best == null) return true
    return if (arriveBy) !walk.start.isBefore(best.start) else !walkArrival(walk, now, leavingNow).isAfter(best.end)
}

@Composable
private fun WalkOnlyCard(itin: Itinerary, now: Instant, leavingNow: Boolean, onClick: () -> Unit) {
    val arrive = walkArrival(itin, now, leavingNow)
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 5.dp),
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.AutoMirrored.Rounded.DirectionsWalk, null) }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(S.walkDuration(Fmt.duration(itin.durationSec)), style = MaterialTheme.typography.titleMedium)
                Text(Fmt.distance(itin.walkMeters), style = MaterialTheme.typography.bodySmall, color = LocalExtra.current.subtle)
            }
            Text(S.arrive(Fmt.time(arrive)), style = MaterialTheme.typography.bodyMedium.merge(Numeric))
        }
    }
}

// ---- Sheets ---------------------------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimeSheet(mode: TimeMode, time: ZonedDateTime?, onDismiss: () -> Unit, onApply: (TimeMode, ZonedDateTime?) -> Unit) {
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val initial = time ?: ZonedDateTime.now(IsraelZone).plusMinutes(15)
    var sel by remember { mutableStateOf(if (mode == TimeMode.NOW) TimeMode.DEPART else mode) }
    var date by remember { mutableStateOf(initial.toLocalDate()) }
    val tp = rememberTimePickerState(initial.hour, initial.minute, is24Hour = true)
    val today = LocalDate.now(IsraelZone)

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 24.dp).navigationBarsPadding()) {
            Text(S.whenQ, style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(16.dp))
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                listOf(TimeMode.DEPART to S.departAtTab, TimeMode.ARRIVE to S.arriveByTab).forEachIndexed { i, (m, l) ->
                    SegmentedButton(
                        selected = sel == m,
                        onClick = { sel = m },
                        shape = SegmentedButtonDefaults.itemShape(i, 2),
                    ) { Text(l) }
                }
            }
            Spacer(Modifier.height(16.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                (0L..6L).map { today.plusDays(it) }.forEach { d ->
                    FilterChip(
                        selected = d == date,
                        onClick = { date = d },
                        label = { Text(Fmt.day(d, today)) },
                        colors = FilterChipDefaults.filterChipColors(),
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { TimeInput(state = tp) }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                TextButton(onClick = { onApply(TimeMode.NOW, null) }, modifier = Modifier.weight(1f).height(50.dp)) {
                    Text(S.leaveNow)
                }
                Button(
                    onClick = { onApply(sel, date.atTime(LocalTime.of(tp.hour, tp.minute)).atZone(IsraelZone)) },
                    modifier = Modifier.weight(1f).height(50.dp),
                    shape = CircleShape,
                ) { Text(S.setTime) }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun OptionsSheet(model: ScreenModel, onDismiss: () -> Unit) {
    val data by model.store.data.collectAsState()
    val s = data.settings
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp).navigationBarsPadding()) {
            Text(S.routeOptions, style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(16.dp))
            Text(S.transport, style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(8.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(TransitMode.BUS, TransitMode.TRAIN, TransitMode.LIGHT_RAIL, TransitMode.METRO, TransitMode.CABLE_CAR, TransitMode.FERRY)
                    .forEach { m ->
                        val on = m in s.modes
                        FilterChip(
                            selected = on,
                            onClick = {
                                model.store.updateSettings { st ->
                                    val next = if (on) st.modes - m else st.modes + m
                                    st.copy(modes = next.ifEmpty { st.modes })
                                }
                            },
                            label = { Text(modeName(m)) },
                            leadingIcon = { Icon(modeIcon(m), null, Modifier.size(18.dp)) },
                        )
                    }
            }
            Spacer(Modifier.height(18.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(S.maxWalk, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                Text(S.min(s.maxWalkMinutes.toLong()), style = MaterialTheme.typography.bodyMedium.merge(Numeric))
            }
            Slider(
                value = s.maxWalkMinutes.toFloat(),
                onValueChange = { v -> model.store.updateSettings { it.copy(maxWalkMinutes = (v / 5).toInt().coerceAtLeast(1) * 5) } },
                valueRange = 5f..30f,
                steps = 4,
                // Dragging from its start, by the screen's edge, mustn't count as the back gesture.
                modifier = Modifier.systemGestureExclusion(),
            )
            Text(S.maxWalkHint(WiderWalk.MINUTES), style = MaterialTheme.typography.bodySmall, color = LocalExtra.current.subtle)
            Spacer(Modifier.height(8.dp))
            Text(S.walkingSpeed, style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(8.dp))
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                WalkSpeed.entries.forEachIndexed { i, w ->
                    SegmentedButton(
                        selected = s.walkSpeed == w,
                        onClick = { model.store.updateSettings { it.copy(walkSpeed = w) } },
                        shape = SegmentedButtonDefaults.itemShape(i, WalkSpeed.entries.size),
                    ) { Text(S.walkSpeed(w)) }
                }
            }
            Spacer(Modifier.height(14.dp))
            Text(S.preferRail, style = MaterialTheme.typography.titleSmall)
            Text(S.preferRailHint, style = MaterialTheme.typography.bodySmall,
                color = LocalExtra.current.subtle)
            Spacer(Modifier.height(8.dp))
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().testTag("rail_preference")) {
                RailPreference.entries.forEachIndexed { i, r ->
                    SegmentedButton(
                        selected = s.railPreference == r,
                        onClick = { model.store.updateSettings { it.copy(railPreference = r) } },
                        shape = SegmentedButtonDefaults.itemShape(i, RailPreference.entries.size),
                    ) { Text(S.railPreference(r), maxLines = 1) }
                }
            }
            Spacer(Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(S.wheelchair, style = MaterialTheme.typography.titleSmall)
                    Text(S.wheelchairHint, style = MaterialTheme.typography.bodySmall, color = LocalExtra.current.subtle)
                }
                Switch(checked = s.wheelchair, onCheckedChange = { c -> model.store.updateSettings { it.copy(wheelchair = c) } })
            }
            Spacer(Modifier.height(18.dp))
            Button(onClick = onDismiss, modifier = Modifier.fillMaxWidth().height(50.dp), shape = CircleShape) { Text(S.showRoutes) }
        }
    }
}
