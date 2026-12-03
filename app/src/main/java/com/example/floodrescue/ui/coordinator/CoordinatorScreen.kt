package com.example.floodrescue.ui.coordinator

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.example.floodrescue.R
import com.example.floodrescue.data.backend.Assign
import com.example.floodrescue.data.crypto.RecipientKey
import com.example.floodrescue.domain.Geohash
import com.example.floodrescue.ui.common.AppScreen
import com.example.floodrescue.ui.common.BigButton
import com.example.floodrescue.ui.common.Lang
import com.example.floodrescue.ui.common.appContainer
import com.example.floodrescue.ui.nav.Routes
import kotlinx.coroutines.launch

val CoordinatorColor = Color(0xFF4527A0)

private sealed interface Pick {
    data class Rescuer(val case: CoordCase, val list: List<RecipientKey>) : Pick
    data class Dup(val case: CoordCase, val list: List<CoordCase>) : Pick
}

/** v0.3.0 ข้อ k: หน้าผู้ประสานงาน (จอเล็ก — รายการแนวตั้งแยกตามช่อง) */
@Composable
fun CoordinatorScreen(nav: NavController) {
    val c = appContainer()
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val svc = c.coordinator
    val accepted by c.settings.rescuerTermsAccepted.collectAsState(initial = true)
    val cell by svc.onlineCell.collectAsState()
    val counts by svc.counts.collectAsState()
    var cases by remember { mutableStateOf<List<CoordCase>>(emptyList()) }
    var assigns by remember { mutableStateOf<Map<String, Assign>>(emptyMap()) }
    var busy by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf<String?>(null) }
    var pick by remember { mutableStateOf<Pick?>(null) }
    val online = cell != null
    val msgNoLoc = stringResource(R.string.g_coord_no_location)
    val msgFailed = stringResource(R.string.g_coord_failed)
    val msgAssigned = stringResource(R.string.g_coord_done_assign)
    val msgDup = stringResource(R.string.g_coord_done_dup)

    LaunchedEffect(cell) { if (cell != null) svc.cases().collect { cases = it } else cases = emptyList() }
    LaunchedEffect(online) { if (online) runCatching { svc.assigns().collect { assigns = it } } }

    fun goOnline() {
        scope.launch {
            busy = true; msg = null
            val loc = c.currentLocation()
            if (loc == null) msg = msgNoLoc
            else runCatching { svc.goOnline(loc.latitude, loc.longitude) }.onFailure { msg = msgFailed }
            busy = false
        }
    }
    val perm = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
        if (r.values.any { it }) goOnline() else msg = msgNoLoc
    }

    AppScreen(stringResource(R.string.g_coord_title), onBack = { nav.popBackStack() }, subtitle = stringResource(R.string.g_coord_subtitle), headerColor = CoordinatorColor) {
        if (!accepted) {
            Text(stringResource(R.string.g_coord_need_terms), style = MaterialTheme.typography.bodyLarge)
            BigButton(stringResource(R.string.g_coord_read_terms), CoordinatorColor) { nav.navigate(Routes.RESCUER_TERMS) }
            return@AppScreen
        }
        val blocked = com.example.floodrescue.ui.common.rememberHelpBlocked()
        if (blocked) com.example.floodrescue.ui.common.HelpBlockedCard(nav)
        BigButton(
            stringResource(if (online) R.string.g_coord_go_offline else R.string.g_coord_go_online), CoordinatorColor, enabled = !busy && (online || !blocked),
        ) {
            if (online) scope.launch { svc.goOffline() }
            else perm.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
        }.also { }
        Text(
            if (online) stringResource(R.string.g_coord_online_zone, cell.toString()) else stringResource(R.string.g_coord_offline),
            style = MaterialTheme.typography.titleMedium, modifier = Modifier.testTag("coord-status"),
        )
        msg?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
        if (!online) { Text(stringResource(R.string.g_coord_need_online), style = MaterialTheme.typography.bodyMedium); return@AppScreen }

        val now = System.currentTimeMillis()
        val avail = availableByCell(counts, now)
        val byCell = cases.groupBy { it.env.cell }
        Geohash.neighbors9(cell!!).forEachIndexed { ci, g ->
            val list = sortCoordCases(byCell[g].orEmpty())
            Card(Modifier.fillMaxWidth().testTag("coord-cell-$ci"), shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row {
                        Text(stringResource(R.string.g_coord_cell, g), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                        Text(stringResource(R.string.g_coord_rescuers, avail[g] ?: 0), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("coord-rescuers-$ci"))
                    }
                    if (list.isEmpty()) Text(stringResource(R.string.g_coord_no_cases), style = MaterialTheme.typography.bodyMedium)
                    list.forEach { cc ->
                        val a = assigns[cc.env.id]
                        val p = cc.payload
                        Card(Modifier.fillMaxWidth().testTag("coord-case-${cc.env.id}"), border = BorderStroke(1.dp, p?.let { Color(it.priority.colorHex) } ?: Color.Gray)) {
                            Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                if (p == null) Text(stringResource(R.string.g_coord_no_key), style = MaterialTheme.typography.bodyMedium)
                                else {
                                    Text(Lang.prio(ctx, p.priority) + " · " + stringResource(R.string.g_coord_score, p.score), style = MaterialTheme.typography.titleSmall)
                                    Text(stringResource(R.string.g_coord_age, ((now - cc.env.createdAt) / 60_000).coerceAtLeast(0)), style = MaterialTheme.typography.bodySmall)
                                }
                                when {
                                    a?.dupOf != null -> Text(stringResource(R.string.g_coord_dup_of, a.dupOf!!), style = MaterialTheme.typography.bodySmall)
                                    a != null -> Text(stringResource(R.string.g_coord_assigned_to), style = MaterialTheme.typography.bodySmall)
                                }
                                if (p != null) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton({
                                        scope.launch { pick = Pick.Rescuer(cc, svc.pickable(cc)) }
                                    }, Modifier.weight(1f).heightIn(min = 48.dp).testTag("coord-assign-${cc.env.id}")) { Text(stringResource(R.string.g_coord_assign)) }
                                    OutlinedButton({
                                        pick = Pick.Dup(cc, cases.filter { it.payload != null && it.env.id != cc.env.id })
                                    }, Modifier.weight(1f).heightIn(min = 48.dp).testTag("coord-dup-${cc.env.id}")) { Text(stringResource(R.string.g_coord_dup)) }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    pick?.let { pk ->
        AlertDialog(
            onDismissRequest = { pick = null },
            modifier = Modifier.testTag("coord-pick"),
            title = { Text(stringResource(if (pk is Pick.Rescuer) R.string.g_coord_pick_rescuer else R.string.g_coord_pick_dup)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    when (pk) {
                        is Pick.Rescuer -> if (pk.list.isEmpty()) Text(stringResource(R.string.g_coord_none_rescuers))
                        else pk.list.forEachIndexed { j, k ->
                            OutlinedButton({
                                pick = null
                                scope.launch { runCatching { svc.assign(pk.case, k) }.onSuccess { msg = msgAssigned }.onFailure { msg = msgFailed } }
                            }, Modifier.fillMaxWidth().testTag("coord-pick-$j")) { Text(stringResource(R.string.g_coord_rescuer_item, k.keyId.take(6))) }
                        }
                        is Pick.Dup -> if (pk.list.isEmpty()) Text(stringResource(R.string.g_coord_none_dup))
                        else pk.list.forEachIndexed { j, o ->
                            OutlinedButton({
                                pick = null
                                scope.launch { runCatching { svc.markDuplicate(pk.case, o.env.id) }.onSuccess { msg = msgDup }.onFailure { msg = msgFailed } }
                            }, Modifier.fillMaxWidth().testTag("coord-pick-$j")) { Text(Lang.prio(ctx, o.payload!!.priority) + " · " + o.env.id) }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton({ pick = null }, Modifier.testTag("coord-pick-cancel")) { Text(stringResource(R.string.common_cancel)) } },
        )
    }
}
