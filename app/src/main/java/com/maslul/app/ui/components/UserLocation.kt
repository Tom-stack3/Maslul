package com.maslul.app.ui.components

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.maslul.app.data.GeoPoint
import com.maslul.app.data.LocationRepo
import com.maslul.app.i18n.S
import kotlinx.coroutines.launch

/** Where the user is, for the blue dot on a map: kept up to date while the screen is in view. */
@Composable
fun userLocation(location: LocationRepo): State<GeoPoint?> {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(location, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { location.updates().collect { } }
    }
    return location.last.collectAsState()
}

/** Moves the map to where the user is, asking for the permission if it's missing. [onMove]: to stop following a bus. */
@Composable
fun MyLocationButton(location: LocationRepo, controller: MapController, modifier: Modifier = Modifier, onMove: () -> Unit = {}) {
    val scope = rememberCoroutineScope()
    val move = {
        onMove()
        // Jump to the last fix right away, then to a fresh one.
        location.last.value?.let { controller.moveTo(it) }
        scope.launch { location.current()?.let { controller.moveTo(it) } }
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (location.hasPermission()) move()
    }
    FilledTonalIconButton(
        onClick = {
            if (location.hasPermission()) move()
            else ask.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
        },
        modifier = modifier.testTag("map_my_location"),
    ) { Icon(Icons.Rounded.MyLocation, S.myLocation, tint = MaterialTheme.colorScheme.primary) }
}
