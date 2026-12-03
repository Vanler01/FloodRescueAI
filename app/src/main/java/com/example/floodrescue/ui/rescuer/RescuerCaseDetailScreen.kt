package com.example.floodrescue.ui.rescuer

import com.example.floodrescue.ui.common.Haptic
import com.example.floodrescue.ui.common.rememberHaptic

import com.example.floodrescue.R
import androidx.compose.ui.res.stringResource
import com.example.floodrescue.ui.common.Lang
import com.example.floodrescue.domain.TriagePolicy

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.testTag
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import android.widget.Toast
import com.example.floodrescue.data.CaseStatus
import com.example.floodrescue.ui.common.AppScreen
import com.example.floodrescue.ui.common.BigButton
import com.example.floodrescue.ui.common.ExpandableCard
import com.example.floodrescue.ui.common.SectionTitle
import com.example.floodrescue.ui.common.appContainer
import com.example.floodrescue.ui.common.dial
import com.example.floodrescue.ui.common.navigateTo
import com.example.floodrescue.ui.common.openInOtherMapApp
import com.example.floodrescue.ui.theme.ModeColors
import kotlinx.coroutines.launch

/** แสดงคำเตือนนำทางครั้งเดียวต่อการเปิดแอป */
private object NavWarning { var shown = false }

@Composable
fun RescuerCaseDetailScreen(nav: NavController, id: String) {
    val c = appContainer()
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptic = rememberHaptic()   // BR-013
    val clip = LocalClipboardManager.current
    val casesFlow = remember { c.rescuer.cases() }
    val cases by casesFlow.collectAsState(initial = null)
    var running by remember { mutableStateOf(false) }
    var dialog by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val cs = cases?.firstOrNull { it.envelope.id == id }
    val closedMsg = stringResource(R.string.r_detail_closed_toast)
    val copiedMsg = stringResource(R.string.r_detail_coords_copied)
    val me by rememberOwnPos()
    // v0.3.0 ข้อ e: ระหว่าง EN_ROUTE และหน้านี้เปิดอยู่ → ส่งตำแหน่งตัวเอง (เข้ารหัส) ทุก 20 วินาที · ไม่มีสิทธิ์ตำแหน่ง = ไม่ส่งอะไร
    val enRoute = cs?.myStatus == CaseStatus.EN_ROUTE
    LaunchedEffect(id, enRoute) {
        if (!enRoute) return@LaunchedEffect
        while (true) {
            if (hasLocationPermission(ctx)) {
                val fix = runCatching { c.currentLocation() }.getOrNull()
                val now = cases?.firstOrNull { it.envelope.id == id }
                if (fix != null && now != null) runCatching { c.rescuer.postTrack(now, fix.latitude, fix.longitude) }
            }
            kotlinx.coroutines.delay(com.example.floodrescue.data.TRACK_EVERY_MS)
        }
    }
    // ARRIVED/RESCUED หรือออกจากหน้านี้ = ลบตำแหน่ง (ใช้ scope ของแอป ไม่ถูกยกเลิกตอนออกจากหน้า)
    DisposableEffect(id, enRoute) { onDispose { if (enRoute) c.appScope.launch { c.rescuer.clearTrack(id) } } }

    AppScreen(stringResource(R.string.r_detail_title), onBack = { nav.popBackStack() }, headerColor = ModeColors.Rescuer) {
        if (cs == null) {
            Text(stringResource(if (cases == null) R.string.r_detail_loading else R.string.r_detail_not_found))
            BigButton(stringResource(R.string.r_common_back), ModeColors.Rescuer) { nav.popBackStack() }
            return@AppScreen
        }
        val p = cs.payload
        val d = p.draft
        val col = Color(p.priority.colorHex)
        Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = col)) {
            Column(Modifier.padding(16.dp)) {
                Text(Lang.prio(ctx, p.priority), style = MaterialTheme.typography.titleLarge, color = Color.White)
                Text(stringResource(R.string.r_case_score_people, p.score, peopleSummary(p)), color = Color.White, style = MaterialTheme.typography.bodyLarge)
                Text(stringResource(R.string.r_detail_water_ago, d.waterLabel.ifBlank { unk(d.water) }, ago(p.createdAt)), color = Color.White, style = MaterialTheme.typography.bodyLarge)
            }
        }
        if (p.incomplete) Text(stringResource(R.string.r_detail_incomplete), color = ModeColors.Warn, style = MaterialTheme.typography.titleMedium)

        distanceKm(me, p)?.let { km ->
            Text(stringResource(R.string.f_case_distance, com.example.floodrescue.data.Tracking.fmtKm(km)), Modifier.testTag("case-distance"),
                style = MaterialTheme.typography.titleMedium, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
        }
        val coords = "%.5f, %.5f".format(p.navLat, p.navLng)
        val next = cs.myStatus.next()
        if (cs.myStatus != CaseStatus.SENT) Text(stringResource(R.string.r_detail_my_status, Lang.status(ctx, cs.myStatus)), style = MaterialTheme.typography.titleMedium)
        if (next != null) {
            val label = if (next == CaseStatus.ACCEPTED) stringResource(R.string.r_detail_accept) else Lang.action(ctx, next)
            BigButton(if (running) stringResource(R.string.r_detail_sending) else label, ModeColors.Ok, enabled = !running) {
                scope.launch {
                    running = true; failed = false
                    try {
                        c.rescuer.updateStatus(cs, next)
                        haptic(Haptic.SUCCESS)
                        if (next == CaseStatus.RESCUED) { Toast.makeText(ctx, closedMsg, Toast.LENGTH_LONG).show(); nav.popBackStack() }
                    } catch (e: Exception) { failed = true; haptic(Haptic.ERROR) }
                    running = false
                }
            }
            if (failed) Text(stringResource(R.string.r_detail_send_failed), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyLarge)
        } else if (cs.myStatus == CaseStatus.RESCUED) Text(stringResource(R.string.r_detail_rescued), color = ModeColors.Ok, style = MaterialTheme.typography.titleMedium)

        BigButton(stringResource(R.string.r_detail_navigate), ModeColors.Rescuer) { if (NavWarning.shown) navigateTo(ctx, p.navLat, p.navLng) else dialog = true }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton({ openInOtherMapApp(ctx, p.navLat, p.navLng) }, Modifier.weight(1f)) { Text(stringResource(R.string.r_detail_open_other), style = MaterialTheme.typography.bodyMedium) }
            OutlinedButton({
                clip.setText(AnnotatedString(coords)); Toast.makeText(ctx, copiedMsg, Toast.LENGTH_SHORT).show()
            }, Modifier.weight(1f)) { Text(stringResource(R.string.r_detail_copy_coords), style = MaterialTheme.typography.bodyMedium) }
        }
        Text(if (p.hasGps) stringResource(R.string.r_detail_coords, coords) else stringResource(R.string.r_detail_coords_approx, coords),
            style = MaterialTheme.typography.bodyMedium)

        // รายละเอียด
        val phone = p.profile["phone"]
        SectionTitle(stringResource(R.string.r_detail_requester))
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(stringResource(R.string.r_detail_name, p.profile["name"] ?: stringResource(R.string.r_common_unknown)))
                Text(stringResource(R.string.r_detail_phone, phone ?: stringResource(R.string.r_common_unknown)))
                if (phone != null) OutlinedButton({ dial(ctx, phone) }) { Text(stringResource(R.string.r_detail_call)) }
                Text(stringResource(R.string.r_detail_message, p.note.ifBlank { stringResource(R.string.r_common_none) }))
            }
        }
        ExpandableCard(stringResource(R.string.r_detail_situation), stringResource(R.string.r_detail_situation_sub, unk(d.elders), unk(d.children), unk(d.bedridden))) {
            Text(stringResource(R.string.r_detail_total, unk(d.totalPeople) + if (d.totalIsEstimate) stringResource(R.string.r_detail_estimate) else ""))
            Text(stringResource(R.string.r_detail_cannot_self, unk(d.cannotSelfHelp)))
            Text(stringResource(R.string.r_detail_diseases, d.diseases.joinToString().ifBlank { stringResource(R.string.r_common_unknown) }))
            Text(stringResource(R.string.r_detail_landmark, d.landmark.ifBlank { p.profile["landmark"] ?: stringResource(R.string.r_common_unknown) }))
            p.profile["address"]?.let { Text(stringResource(R.string.r_detail_address, it)) }
            p.profile["diseases"]?.let { Text(stringResource(R.string.r_detail_diseases_profile, it)) }
            p.profile["bloodType"]?.let { Text(stringResource(R.string.r_detail_blood, it)) }
            p.profile["medications"]?.let { Text(stringResource(R.string.r_detail_meds, it)) }
        }
        val equipment = Lang.equipment(ctx, TriagePolicy.evaluate(d).equipmentKeys)
        ExpandableCard(stringResource(R.string.r_detail_equipment), stringResource(R.string.r_detail_equipment_count, equipment.size)) {
            if (equipment.isEmpty()) Text(stringResource(R.string.r_common_unknown)) else equipment.forEach { Text("• $it") }
        }
    }

    if (dialog) AlertDialog(
        onDismissRequest = { dialog = false },
        title = { Text(stringResource(R.string.r_detail_nav_title)) },
        text = { Text(stringResource(R.string.r_detail_nav_text)) },
        confirmButton = { TextButton({ NavWarning.shown = true; dialog = false; cs?.let { navigateTo(ctx, it.payload.navLat, it.payload.navLng) } }) { Text(stringResource(R.string.r_detail_nav_ok)) } },
        dismissButton = { TextButton({ dialog = false }) { Text(stringResource(R.string.r_common_cancel)) } },
    )
}
