package com.maslul.app.ui.nav

import androidx.compose.ui.text.font.FontWeight
import androidx.compose.material.icons.rounded.Event
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import java.time.Instant
import com.maslul.app.live.CalendarEvents
import com.maslul.app.data.GeoMath
import com.maslul.app.data.IsraelZone
import com.maslul.app.data.TransitousApi
import com.maslul.app.data.Itinerary
import com.maslul.app.data.NextEvent
import com.maslul.app.data.CalEvent
import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.offset
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material3.BottomSheetScaffold
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetScaffoldState
import androidx.compose.material3.rememberStandardBottomSheetState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import com.maslul.app.data.UserData
import kotlin.math.roundToInt
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DirectionsBus
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Work
import androidx.compose.material.icons.rounded.SwapCalls
import androidx.compose.material.icons.rounded.NotificationAdd
import androidx.compose.material.icons.rounded.NotificationsActive
import com.maslul.app.data.UserStore
import java.time.LocalTime
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.maslul.app.data.GeoPoint
import com.maslul.app.data.LocationRepo
import com.maslul.app.data.Place
import com.maslul.app.data.PlaceKind
import com.maslul.app.data.SavedTrip
import com.maslul.app.ui.AppNav
import com.maslul.app.ui.ScreenModel
import com.maslul.app.ui.components.Fmt
import com.maslul.app.ui.components.MapController
import com.maslul.app.ui.components.MapMarker
import com.maslul.app.ui.components.MarkerKind
import com.maslul.app.ui.components.PlaceRow
import com.maslul.app.ui.components.SectionHeader
import com.maslul.app.ui.components.TransitMap
import com.maslul.app.ui.lines.StopModel
import com.maslul.app.ui.theme.LocalExtra
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.maslul.app.i18n.S
import com.maslul.app.i18n.shownName

/** Where the user is when the trip is planned, named in the current language. */
val CurrentLocation get() = Place(S.currentLocation, 0.0, 0.0, kind = PlaceKind.CURRENT_LOCATION)

class NavHomeModel(nav: AppNav) : ScreenModel(nav) {
    var stops by mutableStateOf<List<Place>>(emptyList())
    private var stopsJob: Job? = null
    private var lastStopsCenter: GeoPoint? = null

    fun onCameraIdle(center: GeoPoint) {
        val last = lastStopsCenter
        if (last != null && com.maslul.app.data.GeoMath.distance(last, center) < 250) return
        stopsJob?.cancel()
        stopsJob = scope.launch {
            delay(300)
            runCatching { repo.nearbyStops(center) }.onSuccess {
                stops = it
                lastStopsCenter = center
            }
        }
    }

    fun planTo(to: Place, from: Place = CurrentLocation) {
        store.addRecent(to)
        nav.push(RoutesModel(nav, from, to))
    }

    /** A recent destination: the options shown last time, as they were, if any were kept. */
    fun openRecent(to: Place) {
        val past = searches.forPlace(to) ?: return planTo(to)
        store.addRecent(to)
        nav.push(RoutesModel(nav, past.shownFrom, past.to, past))
    }

    fun removeRecent(p: Place) {
        store.removeRecent(p)
        searches.remove(p)
    }

    fun openSearch() {
        nav.push(
            SearchModel(nav, from = CurrentLocation, to = null, editing = SearchField.TO) { from, to ->
                nav.replace(RoutesModel(nav, from, to!!))
            },
        )
    }

    fun pickHomeOrWork(isHome: Boolean) {
        nav.push(
            SearchModel(nav, from = null, to = null, editing = SearchField.TO, single = true,
                title = if (isHome) S.setHome else S.setWork) { p, _ ->
                if (isHome) store.setHome(p) else store.setWork(p)
                nav.pop()
            },
        )
    }

    fun openStop(p: Place) = nav.push(StopModel(nav, p))

    /** Already on a bus or train: pick it, then where to, and plan from its next stop. */
    fun onBoard() {
        nav.push(OnBoardModel(nav) { p ->
            nav.replace(SearchModel(nav, from = p, to = null, editing = SearchField.TO) { f, t -> nav.replace(RoutesModel(nav, f, t!!)) })
        })
    }

    /** The next event in the calendar with a place, and the way that gets there on time (see [NextEvent]). */
    data class EventTrip(val event: CalEvent, val place: Place, val way: Itinerary?, val arriveBy: Instant)

    var eventTrip by mutableStateOf<EventTrip?>(null)
        private set
    /** The time now; tests set another. */
    @androidx.annotation.VisibleForTesting
    var clock: () -> Instant = Instant::now
    private val eventPlaces = HashMap<String, Place?>()

    /** Into [eventTrip], while the calendar setting is on: the next event's place, looked up once, and the way there. */
    suspend fun refreshEvent() {
        val s = store.data.value.settings
        if (!s.calendar || !CalendarEvents.allowed(app)) { eventTrip = null; return }
        val now = clock()
        val event = NextEvent.pick(withContext(Dispatchers.IO) { CalendarEvents.upcoming(app, now, NextEvent.AHEAD) }, now)
            ?: run { eventTrip = null; return }
        val here = runCatching { location.current() }.getOrNull() ?: location.last.value ?: run { eventTrip = null; return }
        val text = NextEvent.place(event.location)!!
        val place = if (eventPlaces.containsKey(text)) eventPlaces[text]
        else runCatching { repo.searchPlaces(text, here).firstOrNull() }.getOrNull().also { eventPlaces[text] = it }
        // A place that can't be found, or one you're at already: nothing to say.
        if (place == null || GeoMath.distance(here, place.point) < NextEvent.THERE_M) { eventTrip = null; return }
        val by = NextEvent.arriveBy(event)
        val found = runCatching {
            repo.plan(TransitousApi.PlanRequest(from = here, to = place.point, time = by, arriveBy = true,
                modes = s.modes, walkSpeedMps = s.walkSpeed.mps, maxWalkMinutes = s.maxWalkMinutes, wheelchair = s.wheelchair))
        }.getOrNull()
        val ways = found?.let { it.itineraries + listOfNotNull(it.walkOnly) }.orEmpty()
        eventTrip = EventTrip(event, place, NextEvent.way(ways, by, now), by)
    }

    /** The ways to the event's place, arriving on time. */
    fun openEvent() {
        val t = eventTrip ?: return
        nav.push(RoutesModel(nav, CurrentLocation, t.place).apply { setTime(TimeMode.ARRIVE, t.arriveBy.atZone(IsraelZone)) })
    }

    /** Place whose favourite label is being edited. */
    var favoriteDraft by mutableStateOf<FavoriteDraft?>(null)

    fun editFavorite(p: Place) { favoriteDraft = FavoriteDraft.of(store, p) }

    fun addFavorite() {
        nav.push(
            SearchModel(nav, from = null, to = null, editing = SearchField.TO, single = true, title = S.addFavorite) { p, _ ->
                nav.pop()
                editFavorite(p)
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NavHomeScreen(model: NavHomeModel) {
    val data by model.store.data.collectAsState()
    val user by model.location.last.collectAsState()
    val controller = remember { MapController() }
    var askedPermission by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        model.scope.launch { model.location.current()?.let { p -> controller.moveTo(p, 15.0) } }
    }
    LaunchedEffect(Unit) {
        if (model.location.hasPermission()) {
            model.location.current()?.let { if (user == null) controller.moveTo(it, 15.0) }
        } else if (!askedPermission) {
            askedPermission = true
            permissionLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
        }
    }

    // The places sheet can be dragged down (or hidden) to enlarge the map, as on a route or a line.
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val layoutPx = constraints.maxHeight.toFloat()
        val statusBar = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
        val navBarPx = with(density) { WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding().toPx() }
        val peek = minOf(maxHeight * 0.45f, 360.dp)
        val sheetMax = maxHeight - statusBar - 80.dp
        val scaffold = rememberBottomSheetScaffoldState(
            bottomSheetState = rememberStandardBottomSheetState(initialValue = SheetValue.PartiallyExpanded, skipHiddenState = false),
        )
        val sheet = scaffold.bottomSheetState
        val mapOnly = sheet.currentValue == SheetValue.Hidden && sheet.targetValue == SheetValue.Hidden
        val scope = rememberCoroutineScope()
        // Where the sheet's top edge is now, following a drag as it happens.
        val sheetTop = { runCatching { sheet.requireOffset() }.getOrDefault(layoutPx - with(density) { peek.toPx() }) }
        // Pulled up past the middle, the buttons riding on it would crowd the search card: they step aside.
        val buttonsShown by remember { derivedStateOf { sheetTop() > layoutPx * 0.4f } }
        BottomSheetScaffold(
            scaffoldState = scaffold,
            modifier = Modifier.testTag("home_screen"),
            sheetPeekHeight = peek,
            sheetShadowElevation = 12.dp,
            sheetContainerColor = MaterialTheme.colorScheme.surface,
            sheetContent = {
                // Never taller than the space under the search card, which stays in reach.
                Column(
                    Modifier.fillMaxWidth().heightIn(max = sheetMax)
                        .verticalScroll(rememberScrollState()).testTag("home_sheet"),
                ) {
                    HomePlaces(model, data)
                }
            },
        ) {
            Box(Modifier.fillMaxSize()) {
                TransitMap(
                    modifier = Modifier.fillMaxSize(),
                    markers = model.stops.map { MapMarker(it.point, Color(0xFF6B7280), MarkerKind.STOP_SMALL, it.stopId) },
                    user = user,
                    initialCenter = user ?: LocationRepo.DEFAULT,
                    initialZoom = 15.0,
                    controller = controller,
                    onMarkerClick = { id -> model.stops.firstOrNull { it.stopId == id }?.let(model::openStop) },
                    onLongPress = { p -> model.planTo(Place(S.droppedPin, p.lat, p.lon, kind = PlaceKind.PIN)) },
                    onCameraIdle = model::onCameraIdle,
                    compassModifier = Modifier.statusBarsPadding().padding(top = 84.dp, end = 16.dp),
                )

                // Search card
                Column(Modifier.statusBarsPadding().padding(horizontal = 16.dp, vertical = 10.dp)) {
                    Surface(
                        onClick = model::openSearch,
                        shape = RoundedCornerShape(18.dp),
                        shadowElevation = 6.dp,
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(Modifier.padding(start = 18.dp, end = 4.dp).height(56.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Search, null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(12.dp))
                            Text(
                                S.whereTo,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f),
                            )
                            IconButton(onClick = { model.nav.push(SettingsModel(model.nav)) }) {
                                Icon(Icons.Rounded.Settings, S.settings, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }

                // Buttons on the sheet's top edge (on the screen's bottom when the sheet is hidden).
                var rowHeight by remember { mutableIntStateOf(0) }
                if (buttonsShown) {
                    Row(
                        Modifier.fillMaxWidth()
                            .offset { IntOffset(0, (minOf(sheetTop(), layoutPx - navBarPx) - rowHeight).roundToInt()) }
                            .onSizeChanged { rowHeight = it.height }
                            .padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        // Advanced: plan from the bus you're on. Hidden unless switched on in Settings.
                        if (data.settings.onBoard) {
                            Surface(
                                onClick = model::onBoard,
                                shape = RoundedCornerShape(20.dp),
                                shadowElevation = 4.dp,
                                color = MaterialTheme.colorScheme.surface,
                                modifier = Modifier.testTag("on_board"),
                            ) {
                                Row(Modifier.padding(start = 12.dp, end = 14.dp).height(40.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Rounded.DirectionsBus, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(S.onABus, style = MaterialTheme.typography.labelLarge)
                                }
                            }
                        }
                        Spacer(Modifier.weight(1f))
                        SmallFloatingActionButton(
                            onClick = { scope.launch { if (mapOnly) sheet.partialExpand() else sheet.hide() } },
                            containerColor = MaterialTheme.colorScheme.surface,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.testTag("home_map_expand"),
                        ) {
                            Icon(if (mapOnly) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,
                                if (mapOnly) S.showPlaces else S.expandMap)
                        }
                        Spacer(Modifier.width(8.dp))
                        SmallFloatingActionButton(
                            onClick = {
                                model.scope.launch {
                                    (model.location.current() ?: user)?.let { controller.moveTo(it, 15.5) }
                                        ?: permissionLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION))
                                }
                            },
                            containerColor = MaterialTheme.colorScheme.surface,
                            contentColor = MaterialTheme.colorScheme.primary,
                        ) { Icon(Icons.Rounded.MyLocation, S.myLocation) }
                    }
                }
                if (mapOnly) {
                    ExtendedFloatingActionButton(
                        onClick = { scope.launch { sheet.partialExpand() } },
                        icon = { Icon(Icons.Rounded.ExpandLess, null) },
                        text = { Text(S.places) },
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 76.dp)
                            .testTag("home_show_places"),
                    )
                }
            }
        }
    }
    FavoriteDialogHost(model.store, model.favoriteDraft) { model.favoriteDraft = null }
}

@Composable
private fun HomePlaces(model: NavHomeModel, data: UserData) {
    // When to leave for the next event in the calendar, kept fresh while the screen is shown.
    LaunchedEffect(data.settings.calendar) {
        while (true) {
            model.refreshEvent()
            delay(if (model.eventTrip != null) 60_000 else 5 * 60_000)
        }
    }
    model.eventTrip?.let { EventCard(it, model.clock, onClick = model::openEvent) }
    // Home and Work share the width; labelled favourites scroll beneath them.
    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        QuickPlace(S.home, data.home?.name ?: S.setLocation, Icons.Rounded.Home,
            modifier = Modifier.weight(1f),
            onClick = { data.home?.let(model::planTo) ?: model.pickHomeOrWork(true) },
            onEdit = { model.pickHomeOrWork(true) })
        QuickPlace(S.work, data.work?.name ?: S.setLocation, Icons.Rounded.Work,
            modifier = Modifier.weight(1f),
            onClick = { data.work?.let(model::planTo) ?: model.pickHomeOrWork(false) },
            onEdit = { model.pickHomeOrWork(false) })
    }
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        data.favoritePlaces.forEach { f ->
            FavoriteChip(f.label, f.icon.vector(),
                onClick = { model.planTo(f.place) },
                onLongClick = { model.editFavorite(f.place) })
        }
        AddFavoriteChip(if (data.favoritePlaces.isEmpty()) S.addFavoritePlace else S.add, model::addFavorite)
    }
    if (data.savedTrips.isNotEmpty()) {
        SectionHeader(S.savedTrips)
        data.savedTrips.forEach { t -> SavedTripRow(t, model.store) { model.planTo(t.to, t.from) } }
    }
    SectionHeader(S.recent)
    if (data.recents.isEmpty()) {
        Text(
            S.homeHint,
            style = MaterialTheme.typography.bodyMedium,
            color = LocalExtra.current.subtle,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
        )
    }
    val past by model.searches.searches.collectAsState()
    data.recents.take(6).forEach { p ->
        val kept = past.firstOrNull { it.key == p.key }
        PlaceRow(
            title = p.name,
            // Kept options say where from and when, which is what tapping shows.
            subtitle = kept?.let { k ->
                if (k.fromHere) S.searchedAt(Fmt.dayTime(k.at)) else S.fromPlace(k.from.shownName) + " · " + Fmt.dayTime(k.at)
            } ?: p.subtitle,
            icon = Icons.Rounded.History,
            trailing = {
                IconButton(onClick = { model.removeRecent(p) }, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Rounded.Close, S.remove, tint = LocalExtra.current.subtle, modifier = Modifier.size(18.dp))
                }
            },
            onLongClick = { model.editFavorite(p) },
            onClick = { model.openRecent(p) },
        )
    }
    Spacer(Modifier.navigationBarsPadding().height(4.dp))
}

@Composable
private fun QuickPlace(
    title: String,
    subtitle: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onEdit: (() -> Unit)? = null,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = modifier,
    ) {
        Row(Modifier.padding(start = 12.dp, end = if (onEdit != null) 2.dp else 12.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = LocalExtra.current.subtle, maxLines = 1,
                    overflow = TextOverflow.Ellipsis)
            }
            if (onEdit != null) {
                IconButton(onClick = onEdit, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Rounded.Edit, S.editNamed(title), tint = LocalExtra.current.subtle, modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FavoriteChip(label: String, icon: ImageVector, onClick: () -> Unit, onLongClick: () -> Unit) {
    Row(
        Modifier.height(40.dp).widthIn(max = 180.dp).clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .combinedClickable(onLongClick = onLongClick, onLongClickLabel = S.editFavorite, onClick = onClick)
            .padding(start = 12.dp, end = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(label, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun AddFavoriteChip(text: String, onClick: () -> Unit) {
    Row(
        Modifier.height(40.dp).clip(RoundedCornerShape(20.dp))
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(20.dp))
            .clickable(onClick = onClick).padding(start = 10.dp, end = 14.dp).testTag("add_favorite"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Add, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, maxLines = 1)
    }
}

@Composable
private fun SavedTripRow(t: SavedTrip, store: UserStore, onClick: () -> Unit) {
    var alerting by remember { mutableStateOf(false) }
    PlaceRow(
        title = t.label ?: t.to.name,
        subtitle = listOfNotNull(S.fromPlace(t.from.shownName), t.alertLabel()).joinToString(" · "),
        icon = Icons.Rounded.SwapCalls,
        iconTint = MaterialTheme.colorScheme.primary,
        trailing = {
            IconButton(onClick = { alerting = true }, modifier = Modifier.testTag("trip_alert_bell")) {
                Icon(
                    if (t.alert?.enabled == true) Icons.Rounded.NotificationsActive else Icons.Rounded.NotificationAdd,
                    S.tripAlerts,
                    tint = if (t.alert?.enabled == true) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        onClick = onClick,
    )
    if (alerting) TripAlertDialog(store, t, LocalTime.of(8, 0)) { alerting = false }
}

/** "Dentist · 15:00 / Leave in 12 min · Bus 66": when to set off for the next event in the calendar. */
@Composable
private fun EventCard(t: NavHomeModel.EventTrip, clock: () -> Instant, onClick: () -> Unit) {
    var now by remember { mutableStateOf(clock()) }
    LaunchedEffect(t) { while (true) { now = clock(); delay(15_000) } }
    val way = t.way
    val leave = way?.let { NextEvent.minutesToLeave(it, now) }
    val late = way == null || leave!! < 0
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = if (late) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.primaryContainer,
        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 10.dp).testTag("event_card"),
    ) {
        val fg = if (late) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onPrimaryContainer
        Row(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Event, null, tint = fg)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(S.eventAt(t.event.title.ifBlank { S.untitledEvent }, Fmt.time(t.event.start)),
                    style = MaterialTheme.typography.titleSmall, color = fg, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val first = when {
                    way == null -> S.cantMakeIt(Fmt.time(t.arriveBy))
                    leave!! <= 0 -> S.leaveNowShort
                    leave < 60 -> S.leaveInMin(leave)
                    else -> S.leaveBy(Fmt.time(way.start))
                }
                val how = way?.let { w -> w.transitLegs.map { rideName(it) }.ifEmpty { listOf(S.onFoot) }.joinToString(" · ") }
                Text(listOfNotNull(first, how).joinToString(" · "), style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold, color = fg, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("event_leave"))
                Text(t.place.shownName, style = MaterialTheme.typography.bodySmall, color = fg.copy(alpha = 0.8f),
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
