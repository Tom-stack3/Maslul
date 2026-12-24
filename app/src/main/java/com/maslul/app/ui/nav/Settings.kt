package com.maslul.app.ui.nav

import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.foundation.Canvas
import com.maslul.app.R
import kotlinx.coroutines.launch
import com.maslul.app.data.GoogleStatus
import com.maslul.app.BuildConfig
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.clickable
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.CheckCircle
import com.maslul.app.data.Updates
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DirectionsBus
import androidx.compose.material3.Switch
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Work
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.testTag
import com.maslul.app.data.ThemeMode
import com.maslul.app.ui.AppNav
import com.maslul.app.ui.ScreenModel
import com.maslul.app.ui.Tab
import com.maslul.app.ui.components.PlaceRow
import com.maslul.app.ui.components.SectionHeader
import com.maslul.app.ui.theme.LocalExtra
import com.maslul.app.i18n.S
import com.maslul.app.data.AppLanguage
import com.maslul.app.data.Place
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.text.input.PasswordVisualTransformation

private const val SOURCE_URL = "https://github.com/Tom-stack3/Maslul"
private const val GOOGLE_KEY_HELP_URL = "https://developers.google.com/maps/documentation/routes/get-api-key"

class SettingsModel(nav: AppNav) : ScreenModel(nav) {
    /** "How far?": from where you are, else from home, else the middle of Tel Aviv. */
    fun howFar() {
        scope.launch {
            val here = location.current()
            val data = store.data.value
            val (from, at) = when {
                here != null -> CurrentLocation to here
                data.home != null -> data.home to data.home.point
                else -> Place(S.howFarDefault, 32.0853, 34.7818).let { it to it.point }
            }
            nav.push(ReachModel(nav, from, at))
        }
    }

    var favoriteDraft by mutableStateOf<FavoriteDraft?>(null)

    /** Where "Update to the latest version" is at: shown under the button. */
    enum class Update { IDLE, CHECKING, LATEST, DOWNLOADING, FAILED }
    var update by mutableStateOf(Update.IDLE)
    var updateVersion by mutableStateOf<String?>(null)

    fun updateApp(open: (String) -> Unit) {
        if (update == Update.CHECKING || update == Update.DOWNLOADING) return
        update = Update.CHECKING
        scope.launch {
            val release = runCatching { Updates.latest() }.getOrNull()
            update = when {
                release == null -> Update.FAILED
                !Updates.isNewer(release.version, BuildConfig.VERSION_NAME) -> Update.LATEST
                else -> runCatching { open(release.apkUrl) }
                    .fold({ updateVersion = release.version; Update.DOWNLOADING }, { Update.FAILED })
            }
        }
    }

    fun addFavorite() {
        nav.push(
            SearchModel(nav, null, null, SearchField.TO, single = true, title = S.addFavorite) { p, _ ->
                nav.pop()
                favoriteDraft = FavoriteDraft.of(store, p)
            },
        )
    }

    fun pick(isHome: Boolean) {
        nav.push(
            SearchModel(nav, null, null, SearchField.TO, single = true, title = if (isHome) S.setHome else S.setWork) { p, _ ->
                if (isHome) store.setHome(p) else store.setWork(p)
                nav.pop()
            },
        )
    }
}

@Composable
fun SettingsScreen(model: SettingsModel) {
    val data by model.store.data.collectAsState()
    val s = data.settings
    var taps by remember { mutableIntStateOf(0) }
    var drives by remember { mutableIntStateOf(0) }
    var confirmSimple by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Row(Modifier.statusBarsPadding().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { model.nav.pop() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, S.back) }
            Text(S.settings, style = MaterialTheme.typography.titleLarge)
        }
        Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding()) {
            SectionHeader(S.places)
            PlaceRow(S.home, data.home?.name ?: S.notSet, icon = Icons.Rounded.Home,
                trailing = { if (data.home != null) IconButton(onClick = { model.store.setHome(null) }) { Icon(Icons.Rounded.Close, S.clear) } },
                onClick = { model.pick(true) })
            PlaceRow(S.work, data.work?.name ?: S.notSet, icon = Icons.Rounded.Work,
                trailing = { if (data.work != null) IconButton(onClick = { model.store.setWork(null) }) { Icon(Icons.Rounded.Close, S.clear) } },
                onClick = { model.pick(false) })

            SectionHeader(S.favoritePlaces)
            data.favoritePlaces.forEachIndexed { i, f ->
                PlaceRow(f.label, f.place.name, icon = f.icon.vector(), iconTint = MaterialTheme.colorScheme.primary,
                    trailing = {
                        Row {
                            IconButton(onClick = { model.store.moveFavorite(f.key, -1) }, enabled = i > 0) {
                                Icon(Icons.Rounded.KeyboardArrowUp, S.moveUp)
                            }
                            IconButton(onClick = { model.store.moveFavorite(f.key, 1) }, enabled = i < data.favoritePlaces.lastIndex) {
                                Icon(Icons.Rounded.KeyboardArrowDown, S.moveDown)
                            }
                        }
                    },
                    onClick = { model.favoriteDraft = FavoriteDraft(f.place, f) })
            }
            PlaceRow(S.addFavoritePlace, S.favoritesHint,
                icon = Icons.Rounded.Add, iconTint = MaterialTheme.colorScheme.primary, onClick = model::addFavorite)

            SectionHeader(S.language)
            val chosen = s.language
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 20.dp).testTag("language")) {
                val choices = listOf<AppLanguage?>(null) + AppLanguage.entries
                choices.forEachIndexed { i, l ->
                    SegmentedButton(
                        selected = chosen == l,
                        onClick = { model.store.updateSettings { it.copy(language = l) } },
                        shape = SegmentedButtonDefaults.itemShape(i, choices.size),
                        modifier = Modifier.testTag("lang_${l?.code ?: "phone"}"),
                    ) { Text(l?.label ?: S.phoneLanguage, maxLines = 1) }
                }
            }

            SectionHeader(S.appearance)
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
                ThemeMode.entries.forEachIndexed { i, t ->
                    SegmentedButton(
                        selected = s.theme == t,
                        onClick = { model.store.updateSettings { it.copy(theme = t) } },
                        shape = SegmentedButtonDefaults.itemShape(i, ThemeMode.entries.size),
                    ) { Text(S.theme(t)) }
                }
            }

            SectionHeader(S.departureReminders)
            Text(S.remindersHint,
                style = MaterialTheme.typography.bodyMedium, color = LocalExtra.current.subtle,
                modifier = Modifier.padding(horizontal = 20.dp))
            Row(Modifier.padding(horizontal = 20.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(2, 5, 10, 15).forEach { m ->
                    FilterChip(selected = s.reminderMinutes == m, onClick = { model.store.updateSettings { it.copy(reminderMinutes = m) } },
                        label = { Text(S.min(m.toLong())) })
                }
            }

            SectionHeader(S.simpleMaslul)
            SettingSwitch(
                S.simpleMaslul,
                S.simpleMaslulHint,
                s.simpleMode, Modifier.testTag("simple_switch"),
            ) { c -> if (c) confirmSimple = true }

            SectionHeader(S.advanced)
            SettingSwitch(
                S.ridesSetting,
                S.ridesSettingHint,
                s.rides, Modifier.testTag("rides_switch"),
            ) { c -> model.store.updateSettings { it.copy(rides = c) } }
            SettingSwitch(
                S.onBoardSetting,
                S.onBoardSettingHint,
                s.onBoard, Modifier.testTag("on_board_switch"),
            ) { c -> model.store.updateSettings { it.copy(onBoard = c) } }
            SettingSwitch(
                S.lastWaySetting,
                S.lastWaySettingHint,
                s.lastWay, Modifier.testTag("last_way_switch"),
            ) { c -> model.store.updateSettings { it.copy(lastWay = c) } }
            SettingSwitch(
                S.wayBackSetting,
                S.wayBackSettingHint,
                s.wayBack, Modifier.testTag("way_back_switch"),
            ) { c -> model.store.updateSettings { it.copy(wayBack = c) } }
            PlaceRow(
                S.myShuttles,
                when (val n = data.shuttles.size) {
                    0 -> S.myShuttlesHint
                    1 -> data.shuttles.first().name
                    else -> S.nShuttles(n)
                },
                icon = Icons.Rounded.DirectionsBus,
                iconTint = MaterialTheme.colorScheme.primary,
                onClick = { model.nav.push(ShuttlesModel(model.nav)) },
            )
            PlaceRow(
                S.howFar,
                S.howFarHint,
                icon = Icons.Rounded.Explore,
                iconTint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.testTag("how_far"),
                onClick = { model.howFar() },
            )
            val google by model.repo.googleStatus.collectAsState()
            GoogleTrafficSetting(s.googleMapsKey, google, onCheck = { model.scope.launch { model.repo.checkGoogle() } }) { key ->
                model.store.updateSettings { it.copy(googleMapsKey = key) }
            }

            SectionHeader(S.about)
            Row(
                Modifier.fillMaxWidth()
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                        taps++
                        if (taps % 7 == 0) drives++
                    }
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)).background(Color(0xFF1F6FEB)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(painterResource(R.drawable.ic_launcher_foreground), null, tint = Color.Unspecified, modifier = Modifier.size(56.dp))
                }
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(S.appName, style = MaterialTheme.typography.titleMedium)
                    Text(S.version(BuildConfig.VERSION_NAME), style = MaterialTheme.typography.bodySmall, color = LocalExtra.current.subtle)
                }
            }
            Text(
                S.aboutText,
                style = MaterialTheme.typography.bodyMedium,
                color = LocalExtra.current.subtle,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
            )
            val uri = LocalUriHandler.current
            TextButton(onClick = { uri.openUri(SOURCE_URL) }, modifier = Modifier.padding(horizontal = 8.dp)) {
                Icon(Icons.Rounded.Code, null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(S.sourceCode)
            }
            // Once it's known there's nothing newer, that takes the button's place.
            if (model.update == SettingsModel.Update.LATEST) Row(
                Modifier.padding(horizontal = 20.dp, vertical = 12.dp).testTag("update_latest"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.CheckCircle, null, Modifier.size(18.dp), tint = LocalExtra.current.subtle)
                Spacer(Modifier.width(8.dp))
                Text(S.updateLatest, style = MaterialTheme.typography.labelLarge, color = LocalExtra.current.subtle)
            } else TextButton(
                onClick = { model.updateApp(uri::openUri) },
                enabled = model.update != SettingsModel.Update.CHECKING,
                modifier = Modifier.padding(horizontal = 8.dp).testTag("update_app"),
            ) {
                Icon(Icons.Rounded.SystemUpdate, null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(S.updateApp)
            }
            val updateNote = when (model.update) {
                SettingsModel.Update.IDLE, SettingsModel.Update.LATEST -> null
                SettingsModel.Update.CHECKING -> S.updateChecking
                SettingsModel.Update.DOWNLOADING -> S.updateDownloading(model.updateVersion.orEmpty())
                SettingsModel.Update.FAILED -> S.updateFailed
            }
            if (updateNote != null) Text(
                updateNote,
                style = MaterialTheme.typography.bodySmall,
                color = if (model.update == SettingsModel.Update.FAILED) MaterialTheme.colorScheme.error else LocalExtra.current.subtle,
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 8.dp).testTag("update_note"),
            )
            Text(
                S.madeBy,
                style = MaterialTheme.typography.bodySmall,
                color = LocalExtra.current.subtle,
                modifier = Modifier
                    .clickable { uri.openUri("$SOURCE_URL/graphs/contributors") }
                    .padding(horizontal = 20.dp, vertical = 8.dp),
            )
            Spacer(Modifier.height(24.dp))
        }
    }
    if (drives > 0) DrivingBus(drives, Modifier.align(Alignment.BottomStart).navigationBarsPadding().padding(bottom = 12.dp))
    }
    FavoriteDialogHost(model.store, model.favoriteDraft) { model.favoriteDraft = null }
    if (confirmSimple) {
        AlertDialog(
            onDismissRequest = { confirmSimple = false },
            title = { Text(S.switchToSimpleQ) },
            text = { Text(S.switchToSimpleBody) },
            confirmButton = {
                TextButton(onClick = {
                    confirmSimple = false
                    model.store.updateSettings { it.copy(simpleMode = true) }
                    model.nav.selectTab(Tab.SIMPLE)
                }, modifier = Modifier.testTag("simple_confirm")) { Text(S.switchAction) }
            },
            dismissButton = { TextButton(onClick = { confirmSimple = false }) { Text(S.cancel) } },
        )
    }
}

/** A setting row that toggles when tapped anywhere. */
@Composable
private fun SettingSwitch(title: String, subtitle: String, checked: Boolean, modifier: Modifier = Modifier, onChange: (Boolean) -> Unit) {
    Row(
        modifier.fillMaxWidth().clickable { onChange(!checked) }.padding(horizontal = 20.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = LocalExtra.current.subtle)
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

/**
 * Live traffic with the user's own Google key: folded away until opened, since few will want it.
 * Says when Google refuses the key ([status]), and why, since rides then quietly use the rush hours.
 */
@Composable
private fun GoogleTrafficSetting(key: String?, status: GoogleStatus, onCheck: () -> Unit, onSave: (String?) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    var draft by rememberSaveable(key) { mutableStateOf(key.orEmpty()) }
    val uri = LocalUriHandler.current
    Row(
        Modifier.fillMaxWidth().clickable { open = !open }.padding(horizontal = 20.dp, vertical = 8.dp).testTag("live_traffic"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(S.liveTraffic, style = MaterialTheme.typography.bodyLarge)
            Text(
                when {
                    key.isNullOrBlank() -> S.liveTrafficOff
                    status is GoogleStatus.Refused -> S.liveTrafficRefused
                    status == GoogleStatus.Checking -> S.liveTrafficChecking
                    else -> S.liveTrafficOn
                },
                style = MaterialTheme.typography.bodySmall,
                color = if (status is GoogleStatus.Refused) MaterialTheme.colorScheme.error else LocalExtra.current.subtle,
                modifier = Modifier.testTag("live_traffic_status"),
            )
        }
        Icon(if (open) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown, null)
    }
    AnimatedVisibility(open) {
        Column(Modifier.padding(horizontal = 20.dp)) {
            Text(S.liveTrafficHint, style = MaterialTheme.typography.bodyMedium, color = LocalExtra.current.subtle)
            OutlinedTextField(
                draft, { draft = it },
                label = { Text(S.googleKey) },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp).testTag("google_key"),
            )
            if (status is GoogleStatus.Refused) Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(S.googleProblem(status.problem), style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error, modifier = Modifier.weight(1f).testTag("google_problem"))
                TextButton(onClick = onCheck) { Text(S.tryAgain) }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { uri.openUri(GOOGLE_KEY_HELP_URL) }) { Text(S.howToGetKey) }
                Spacer(Modifier.weight(1f))
                if (key != null) TextButton(onClick = { draft = ""; onSave(null) }) { Text(S.remove) }
                TextButton(onClick = { onSave(draft.trim().ifEmpty { null }) }, enabled = draft.trim() != key.orEmpty()) { Text(S.save) }
            }
        }
    }
}

@Composable
private fun DrivingBus(run: Int, modifier: Modifier) {
    BoxWithConstraints(Modifier.fillMaxWidth().then(modifier)) {
        val w = 104.dp
        val h = 52.dp
        val span = maxWidth + w * 2
        val progress = remember(run) { Animatable(0f) }
        LaunchedEffect(run) { progress.animateTo(1f, tween(2800, easing = LinearEasing)) }
        if (progress.value < 1f) {
            val t = rememberInfiniteTransition(label = "ride")
            val bob by t.animateFloat(0f, -2f, infiniteRepeatable(tween(160), RepeatMode.Reverse), label = "bob")
            val spin by t.animateFloat(0f, 360f, infiniteRepeatable(tween(500, easing = LinearEasing)), label = "spin")
            val body = Color(0xFF1F6FEB)
            val glass = Color(0xFFD6E6FF)
            val tyre = Color(0xFF263238)
            Canvas(Modifier.size(w, h).offset(x = span * progress.value - w, y = bob.dp)) {
                val u = size.width / 26f
                // Body, with a slanted windscreen at the front (right).
                drawRoundRect(body, Offset(0f, 0f), Size(24 * u, 10 * u), CornerRadius(2.5f * u))
                drawPath(Path().apply {
                    moveTo(22 * u, 0f); lineTo(24 * u, 0f); lineTo(26 * u, 6 * u); lineTo(26 * u, 10 * u); lineTo(22 * u, 10 * u); close()
                }, body)
                // Side windows and windscreen.
                for (i in 0 until 5) drawRoundRect(glass, Offset((1.5f + i * 4f) * u, 1.5f * u), Size(3f * u, 3.5f * u), CornerRadius(0.6f * u))
                drawPath(Path().apply {
                    moveTo(22.3f * u, 1.5f * u); lineTo(23.6f * u, 1.5f * u); lineTo(25.2f * u, 5f * u); lineTo(22.3f * u, 5f * u); close()
                }, glass)
                drawRect(Color.White.copy(alpha = 0.5f), Offset(0f, 6.5f * u), Size(26f * u, 0.6f * u))
                // Wheels with a spoke so they visibly turn.
                for (cx in listOf(6f * u, 20f * u)) {
                    val c = Offset(cx, 10.3f * u)
                    drawCircle(tyre, 2.6f * u, c)
                    drawCircle(Color(0xFFB0BEC5), 1.1f * u, c)
                    rotate(spin, c) { drawLine(tyre, c, Offset(c.x, c.y - 1.1f * u), strokeWidth = 0.5f * u) }
                }
            }
        }
    }
}
