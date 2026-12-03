package com.example.floodrescue.ui.rescuer

import com.example.floodrescue.ui.common.Haptic
import com.example.floodrescue.ui.common.rememberHaptic

import com.example.floodrescue.R
import androidx.compose.ui.res.stringResource

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.example.floodrescue.ui.common.AppScreen
import com.example.floodrescue.ui.common.appContainer
import com.example.floodrescue.ui.theme.ModeColors
import kotlinx.coroutines.launch

@Composable
fun RescuerReadyScreen(nav: NavController) {
    val c = appContainer()
    val scope = rememberCoroutineScope()
    val cell by c.rescuer.onlineCell.collectAsState()
    val haptic = rememberHaptic()   // BR-013
    val online = cell != null
    var msg by rememberSaveable { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var needSettings by remember { mutableStateOf(false) }
    var lastReport by rememberSaveable { mutableLongStateOf(0L) }
    val msgNoLocation = stringResource(R.string.r_ready_no_location)
    val msgOnlineFailed = stringResource(R.string.r_ready_online_failed)
    val msgNeedPermission = stringResource(R.string.r_ready_need_permission)

    fun goOnline() {
        scope.launch {
            busy = true
            val loc = c.currentLocation()
            if (loc == null) { msg = msgNoLocation; needSettings = true }
            else {
                try { c.rescuer.goOnline(loc.latitude, loc.longitude); lastReport = System.currentTimeMillis(); msg = null }
                catch (e: Exception) { msg = msgOnlineFailed; haptic(Haptic.ERROR) }
            }
            busy = false
        }
    }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
        if (r.values.any { it }) goOnline() else { msg = msgNeedPermission; needSettings = true }
    }
    val blocked = com.example.floodrescue.ui.common.rememberHelpBlocked()
    AppScreen(stringResource(R.string.r_ready_title), onBack = { nav.popBackStack() }, subtitle = stringResource(R.string.r_ready_subtitle), headerColor = ModeColors.Rescuer) {
        if (blocked) com.example.floodrescue.ui.common.HelpBlockedCard(nav)
        Card(Modifier.fillMaxWidth()) {
            Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.r_ready_title), style = MaterialTheme.typography.headlineSmall)
                    Text(stringResource(if (online) R.string.r_common_online else R.string.r_common_offline), color = if (online) ModeColors.Ok else ModeColors.Warn, style = MaterialTheme.typography.titleMedium)
                }
                Switch(online, enabled = !busy && (online || !blocked), onCheckedChange = { on ->
                    haptic(if (on) Haptic.TOGGLE_ON else Haptic.TOGGLE_OFF)
                    if (on) permLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                    else scope.launch { c.rescuer.goOffline() }
                })
            }
        }
        msg?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyLarge) }
        if (needSettings) {
            val ctx = androidx.compose.ui.platform.LocalContext.current
            androidx.compose.material3.OutlinedButton({
                if (com.example.floodrescue.ui.settings.isLocationServiceOn(ctx)) com.example.floodrescue.ui.settings.openAppPermissionSettings(ctx)
                else com.example.floodrescue.ui.settings.openLocationSettings(ctx)
            }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.r_ready_go_location_settings)) }
        }
        if (online) {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(stringResource(R.string.r_ready_zone, cell.toString()), style = MaterialTheme.typography.bodyLarge)
                    Text(stringResource(R.string.r_ready_last_report, if (lastReport > 0) ago(lastReport) else stringResource(R.string.r_time_just_now)), style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        Text(stringResource(R.string.r_ready_privacy), style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface)
    }
}
