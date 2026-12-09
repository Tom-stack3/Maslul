package com.maslul.app.ui.nav

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Directions
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.maslul.app.data.GeoPoint
import com.maslul.app.data.Place
import com.maslul.app.data.PlaceKind
import com.maslul.app.data.Reach
import com.maslul.app.data.Reachable
import com.maslul.app.i18n.S
import com.maslul.app.ui.AppNav
import com.maslul.app.ui.ScreenModel
import com.maslul.app.ui.components.MapMarker
import com.maslul.app.ui.components.MarkerKind
import com.maslul.app.ui.components.TransitMap
import com.maslul.app.ui.theme.LocalExtra
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** How far you get from [from] (at [origin]) in a given time, leaving now: every stop within it, coloured by minutes. */
class ReachModel(nav: AppNav, from: Place, origin: GeoPoint) : ScreenModel(nav) {
    var from by mutableStateOf(from)
        private set
    var origin by mutableStateOf(origin)
        private set
    var minutes by mutableIntStateOf(Reach.DEFAULT)
        private set
    var stops by mutableStateOf<List<Reachable>>(emptyList())
        private set
    var loading by mutableStateOf(false)
        private set
    var failed by mutableStateOf(false)
        private set
    var selected by mutableStateOf<Reachable?>(null)
        private set
    /** Changes with each new set of stops, for the map to fit them. */
    var shown by mutableIntStateOf(0)
        private set

    /** Everything found from [origin], and for how long: a shorter time is just a filter. */
    private var found: List<Reachable> = emptyList()
    private var foundFor = 0
    private var job: Job? = null

    init { load() }

    fun pick(m: Int) {
        if (m == minutes) return
        minutes = m
        if (m <= foundFor) show(Reach.within(found, m)) else load()
    }

    private fun show(list: List<Reachable>) {
        stops = list
        if (selected?.let { s -> list.none { it.place.stopId == s.place.stopId } } == true) selected = null
        shown++
    }

    fun load() {
        job?.cancel()
        job = scope.launch {
            loading = true
            failed = false
            try {
                val m = minutes
                found = repo.reach(origin, m, store.data.value.settings)
                foundFor = m
                show(Reach.within(found, m))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                failed = true
            } finally {
                loading = false
            }
        }
    }

    /** Long-pressing the map: how far from there instead. */
    fun startAt(p: GeoPoint) {
        origin = p
        from = Place(S.pinnedLocation, p.lat, p.lon, kind = PlaceKind.PIN)
        selected = null
        foundFor = 0
        load()
        scope.launch { runCatching { repo.reverseGeocode(p) }.getOrNull()?.let { from = from.copy(name = it.name) } }
    }

    fun select(stopId: String) {
        selected = stops.firstOrNull { it.place.stopId == stopId }
    }

    fun clearSelection() { selected = null }

    fun waysThere() {
        val s = selected ?: return
        nav.push(RoutesModel(nav, from, s.place))
    }

    companion object {
        /** The colour of each 15-minute band: green near, through yellow and orange, to red far. */
        val BAND_COLORS = listOf(Color(0xFF12A150), Color(0xFF9BC53D), Color(0xFFF59E0B), Color(0xFFE5484D))

        fun colorOf(minutes: Int): Color = BAND_COLORS[Reach.band(minutes).coerceIn(0, BAND_COLORS.lastIndex)]
    }
}

@Composable
fun ReachScreen(model: ReachModel) {
    val user by model.location.last.collectAsState()
    val markers = remember(model.stops, model.selected, model.origin) {
        // Furthest first, so the nearer stops are drawn on top of them.
        model.stops.asReversed().map { MapMarker(it.place.point, ReachModel.colorOf(it.minutes), MarkerKind.DOT, it.place.stopId) } +
            // The stop tapped stands out: dark, on top.
            listOfNotNull(model.selected?.let { MapMarker(it.place.point, Color(0xFF0F1115), MarkerKind.DESTINATION, it.place.stopId) }) +
            MapMarker(model.origin, Color.Black, MarkerKind.ORIGIN)
    }
    Box(Modifier.fillMaxSize().testTag("reach_screen")) {
        TransitMap(
            Modifier.fillMaxSize(),
            markers = markers,
            user = user,
            fitPoints = model.stops.map { it.place.point } + model.origin,
            fitKey = model.shown,
            initialCenter = model.origin,
            initialZoom = 12.0,
            onMarkerClick = { id -> if (id.isNotEmpty()) model.select(id) },
            onLongPress = model::startAt,
            compassModifier = Modifier.statusBarsPadding().padding(top = 140.dp, end = 16.dp),
        )
        // Top: where from, and how long.
        Surface(
            shape = RoundedCornerShape(20.dp),
            shadowElevation = 6.dp,
            modifier = Modifier.statusBarsPadding().padding(12.dp).fillMaxWidth(),
        ) {
            Column(Modifier.padding(start = 6.dp, end = 12.dp, top = 6.dp, bottom = 10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    FilledTonalIconButton(onClick = { model.nav.pop() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, S.back) }
                    Spacer(Modifier.width(8.dp))
                    Text(if (model.from.kind == PlaceKind.CURRENT_LOCATION) S.reachFromHere else S.reachFrom(model.from.name), style = MaterialTheme.typography.titleSmall, maxLines = 2,
                        overflow = TextOverflow.Ellipsis, modifier = Modifier.testTag("reach_from"))
                }
                Row(Modifier.padding(start = 6.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Reach.CHOICES.forEach { m ->
                        FilterChip(
                            selected = model.minutes == m,
                            onClick = { model.pick(m) },
                            label = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(Modifier.size(8.dp).background(ReachModel.colorOf(m), CircleShape))
                                    Spacer(Modifier.width(4.dp))
                                    Text(S.reachMinutes(m), maxLines = 1, softWrap = false, style = MaterialTheme.typography.labelMedium)
                                }
                            },
                            modifier = Modifier.weight(1f).testTag("reach_$m"),
                        )
                    }
                }
            }
        }
        // Bottom: the stop tapped, or how many there are.
        Surface(
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
            shadowElevation = 10.dp,
            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth(),
        ) {
            Column(Modifier.navigationBarsPadding().padding(20.dp)) {
                val sel = model.selected
                when {
                    model.loading -> {
                        Text(S.reachFinding, style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(10.dp))
                        LinearProgressIndicator(Modifier.fillMaxWidth().testTag("reach_loading"))
                    }
                    model.failed -> {
                        Text(S.reachFailed, style = MaterialTheme.typography.titleMedium)
                        TextButton(onClick = model::load) { Text(S.tryAgain) }
                    }
                    sel != null -> Column(Modifier.testTag("reach_selected")) {
                        Text(sel.place.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
                            maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Spacer(Modifier.height(2.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(10.dp).background(ReachModel.colorOf(sel.minutes), CircleShape))
                            Spacer(Modifier.width(8.dp))
                            Text(S.reachStop(sel.minutes, sel.rides), style = MaterialTheme.typography.bodyMedium,
                                color = LocalExtra.current.subtle)
                        }
                        Spacer(Modifier.height(14.dp))
                        Button(onClick = model::waysThere, shape = CircleShape,
                            modifier = Modifier.fillMaxWidth().height(50.dp).testTag("reach_ways_there")) {
                            Icon(Icons.Rounded.Directions, null)
                            Spacer(Modifier.width(8.dp))
                            Text(S.waysThere)
                        }
                    }
                    else -> {
                        Text(S.reachCount(model.stops.size, model.minutes), style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.testTag("reach_count"))
                        Spacer(Modifier.height(4.dp))
                        Text(S.reachHint, style = MaterialTheme.typography.bodySmall, color = LocalExtra.current.subtle)
                    }
                }
            }
        }
    }
}
