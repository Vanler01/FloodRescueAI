package com.example.floodrescue.ui.user

import com.example.floodrescue.ui.common.Haptic
import com.example.floodrescue.ui.common.rememberHaptic

import com.example.floodrescue.ui.common.Lang
import androidx.compose.ui.res.stringResource
import com.example.floodrescue.R
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Card
import androidx.compose.runtime.produceState
import androidx.compose.animation.core.animateFloat
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.example.floodrescue.data.ShareMessage
import com.example.floodrescue.data.Tracking
import com.example.floodrescue.data.TrackPos
import com.example.floodrescue.ui.common.safeStart
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.example.floodrescue.data.CaseStatus
import com.example.floodrescue.data.StatusUpdate
import com.example.floodrescue.ui.common.AppScreen
import com.example.floodrescue.ui.common.BigButton
import com.example.floodrescue.ui.common.Call1669Button
import com.example.floodrescue.ui.common.ExpandableCard
import com.example.floodrescue.ui.common.SectionTitle
import com.example.floodrescue.ui.common.appContainer
import com.example.floodrescue.ui.common.shareText
import com.example.floodrescue.ui.nav.Routes
import com.example.floodrescue.ui.theme.ModeColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** ผลล่าสุดที่ต้องให้เห็นต่อเนื่องบนหน้าสถานะ (อยู่ในหน่วยความจำ ไม่ลงดิสก์) */
object SosSession {
    var smsNote: String? by mutableStateOf(null)
    var cancelNote: String? by mutableStateOf(null)
}

private fun hhmm(t: Long) = SimpleDateFormat("HH:mm", Locale.US).format(Date(t))

/** การ์ดติดตามผู้ช่วยเหลือ (ข้อ e) — แสดงเมื่อสถานะล่าสุด EN_ROUTE · ใช้ร่วมกับหน้าครอบครัว
 *  ไม่มีตำแหน่ง/ไม่รู้พิกัดเคส = จุดเคลื่อนไหว "กำลังเดินทาง" ไม่มีตัวเลข */
@Composable
internal fun TrackCard(caseKey: String, pos: TrackPos?, meLat: Double?, meLng: Double?) {
    var first by remember(caseKey) { mutableStateOf<Double?>(null) }
    val now by produceState(System.currentTimeMillis()) { while (true) { delay(15_000); value = System.currentTimeMillis() } }
    val v = Tracking.view(pos, meLat, meLng, first, now)
    LaunchedEffect(v.firstKm, pos == null) { if (pos == null) first = null else if (first == null) first = v.firstKm }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (v.km == null || v.eta == null || v.progress == null) {
                val t = androidx.compose.animation.core.rememberInfiniteTransition(label = "dots")
                val phase by t.animateFloat(0f, 3f, androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(1200, easing = androidx.compose.animation.core.LinearEasing)), label = "p")
                Row(Modifier.testTag("track-animating"), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Text(stringResource(R.string.f_track_moving), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    (0..2).forEach { i ->
                        Text(" \u25CF", color = MaterialTheme.colorScheme.primary.copy(alpha = if (phase.toInt() == i) 1f else .25f))
                    }
                }
            } else {
                Text(stringResource(R.string.f_track_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                val km = Tracking.fmtKm(v.km)
                Text(if (v.eta == 0) stringResource(R.string.f_track_eta_now, km) else stringResource(R.string.f_track_eta, km, v.eta),
                    Modifier.testTag("track-eta"), style = MaterialTheme.typography.bodyLarge)
                val desc = stringResource(R.string.f_track_progress_desc)
                LinearProgressIndicator(progress = { v.progress.toFloat() }, Modifier.fillMaxWidth().testTag("track-progress").semantics { contentDescription = desc })
                v.staleMin?.let { Text(stringResource(R.string.f_track_stale, it), Modifier.testTag("track-stale"), style = MaterialTheme.typography.bodySmall) }
            }
        }
    }
}

/** ส่งข้อความไปแอปที่ระบุ (LINE/Messenger) · ไม่มีแอป/เปิดไม่ได้ = เปิดแผ่นแชร์ของระบบแทน */
internal fun shareToPackage(ctx: android.content.Context, pkg: String, text: String) {
    val i = android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain").putExtra(android.content.Intent.EXTRA_TEXT, text).setPackage(pkg)
    if (!safeStart(ctx, i)) shareText(ctx, text)
}

@Composable
fun CaseStatusScreen(nav: NavController) {
    val ctx = LocalContext.current
    val c = appContainer()
    val scope = rememberCoroutineScope()
    val red = ModeColors.User
    val active by c.incidents.active.collectAsState()
    val statusesOrNull by remember { c.incidents.statuses() }.collectAsState(initial = null as List<StatusUpdate>?)
    val statuses = statusesOrNull ?: emptyList()
    val haptic = rememberHaptic()
    var seenCount by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(statusesOrNull?.size) {   // BR-013: ผู้ช่วยเหลือรับเคส/กำลังไป/ถึง/ช่วยแล้ว ขณะเปิดหน้านี้ → สั่นแบบสำเร็จ
        val list = statusesOrNull ?: return@LaunchedEffect
        val prev = seenCount
        if (prev != null && list.size > prev && list.maxByOrNull { it.at }?.status in PROGRESS) haptic(Haptic.SUCCESS)
        seenCount = list.size
    }
    var added by remember { mutableIntStateOf(0) }
    var confirmCancel by remember { mutableStateOf(false) }

    val track by remember { c.incidents.track() }.collectAsState(initial = null)
    val caseId = active?.id
    // ค้นหาผู้ช่วยเหลือเพิ่มทุก 60 วินาทีขณะเปิดหน้านี้
    LaunchedEffect(caseId) {
        if (caseId == null) return@LaunchedEffect
        while (true) {
            val n = runCatching { c.incidents.refreshRecipients() }.getOrDefault(0)
            runCatching { c.incidents.extendIfNeeded() }   // ช่วยยังไม่สำเร็จ → เคสไม่หมดอายุ
            if (n > 0) added += n
            delay(60_000)
        }
    }

    AppScreen(stringResource(R.string.u_menu_case_title), onBack = { nav.popBackStack() }, headerColor = red) {
        val a = active
        if (a == null) {
            SosSession.cancelNote?.let { Text(it, style = MaterialTheme.typography.bodyLarge, color = ModeColors.Warn, fontWeight = FontWeight.Bold) }
            Text(stringResource(R.string.u_case_none_title), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(stringResource(R.string.u_case_none_hint), style = MaterialTheme.typography.bodyLarge)
            BigButton(stringResource(R.string.u_menu_big_sos), red) { nav.navigate(Routes.SOS) }
            Call1669Button()
            return@AppScreen
        }
        val sorted = statuses.sortedBy { it.at }
        val latest = sorted.lastOrNull()?.status ?: CaseStatus.SENT
        val pc = if (latest == CaseStatus.RESCUED) ModeColors.Ok else Color(a.payload.priority.colorHex)

        Box(Modifier.fillMaxWidth().background(pc, RoundedCornerShape(18.dp)).padding(18.dp)) {
            Column {
                Text(Lang.status(ctx, latest), style = MaterialTheme.typography.headlineMedium, color = Color.White, fontWeight = FontWeight.Bold)
                Text(stringResource(R.string.u_case_sent_at, Lang.prio(ctx, a.payload.priority), hhmm(a.createdAt)), color = Color.White, style = MaterialTheme.typography.bodyLarge)
            }
        }
        Text(
            stringResource(R.string.u_case_sent_to, a.rescuerCount, a.familyCount) + if (a.archived) " · " + stringResource(R.string.u_case_sealed) else "",
            style = MaterialTheme.typography.bodyLarge,
        )
        SosSession.smsNote?.let { Text(it, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold) }
        SosSession.cancelNote?.let { Text(it, style = MaterialTheme.typography.bodyLarge, color = ModeColors.Warn, fontWeight = FontWeight.Bold) }
        SharedInfoCard(a.payload.profile)
        if (added > 0) Text(stringResource(R.string.u_case_added, added), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)

        if (latest == CaseStatus.EN_ROUTE) TrackCard(a.id, track, a.payload.lat, a.payload.lng)

        if (a.rescuerCount == 0 && sorted.isEmpty()) {
            Column(Modifier.fillMaxWidth().background(red.copy(alpha = .12f), RoundedCornerShape(16.dp)).padding(16.dp)) {
                Text(stringResource(R.string.u_case_no_rescuer), style = MaterialTheme.typography.titleMedium, color = red, fontWeight = FontWeight.Bold)
                Text(stringResource(R.string.u_case_no_rescuer_hint), style = MaterialTheme.typography.bodyMedium)
                Box(Modifier.padding(top = 8.dp)) { Call1669Button() }
            }
        }

        if (latest == CaseStatus.RESCUED) {
            Column(Modifier.fillMaxWidth().background(ModeColors.Ok.copy(alpha = .15f), RoundedCornerShape(16.dp)).padding(16.dp)) {
                Text(stringResource(R.string.u_case_rescued), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(stringResource(R.string.u_case_close_hint), style = MaterialTheme.typography.bodyMedium)
            }
            BigButton(stringResource(R.string.u_case_close), ModeColors.Ok) { c.incidents.finish() }
        } else if (latest == CaseStatus.CANCELLED) {
            BigButton(stringResource(R.string.u_case_close), red) { c.incidents.finish() }
        }

        ExpandableCard(stringResource(R.string.u_case_progress), if (sorted.isEmpty()) stringResource(R.string.u_case_no_updates) else stringResource(R.string.u_case_items, sorted.size), initiallyOpen = true) {
            Text("${hhmm(a.createdAt)}  ${Lang.status(ctx, CaseStatus.SENT)}")
            sorted.forEach { s -> Text("${hhmm(s.at)}  ${Lang.status(ctx, s.status)}") }
        }

        SectionTitle(stringResource(R.string.u_case_options))
        val msg = ShareMessage.build(
            Lang.prio(ctx, a.payload.priority).let { ctx.getString(R.string.f_share_intro, it) },
            a.payload.draft.totalPeople?.let { ctx.getString(R.string.f_share_people, it) } ?: "",
            ShareMessage.mapsUrl(a.payload.lat, a.payload.lng), ctx.getString(R.string.f_share_footer))
        OutlinedButton({ shareToPackage(ctx, "jp.naver.line.android", msg) }, Modifier.fillMaxWidth().heightIn(min = 56.dp).testTag("share-line"), shape = RoundedCornerShape(14.dp)) {
            Text(stringResource(R.string.f_share_line), style = MaterialTheme.typography.titleMedium) }
        OutlinedButton({ shareToPackage(ctx, "com.facebook.orca", msg) }, Modifier.fillMaxWidth().heightIn(min = 56.dp).testTag("share-messenger"), shape = RoundedCornerShape(14.dp)) {
            Text(stringResource(R.string.f_share_messenger), style = MaterialTheme.typography.titleMedium) }
        OutlinedButton({ shareText(ctx, msg) }, Modifier.fillMaxWidth().heightIn(min = 56.dp).testTag("share-system"), shape = RoundedCornerShape(14.dp)) {
            Text(stringResource(R.string.f_share_system), style = MaterialTheme.typography.titleMedium) }
        Text(stringResource(R.string.f_share_note), style = MaterialTheme.typography.bodySmall)
        if (latest != CaseStatus.RESCUED && latest != CaseStatus.CANCELLED)
            OutlinedButton({ confirmCancel = true }, Modifier.fillMaxWidth().heightIn(min = 56.dp), shape = RoundedCornerShape(14.dp)) {
                Text(stringResource(R.string.u_case_cancel), style = MaterialTheme.typography.titleMedium, color = red)
            }
        Call1669Button()
    }

    if (confirmCancel) AlertDialog(
        onDismissRequest = { confirmCancel = false },
        title = { Text(stringResource(R.string.u_case_cancel_title)) },
        text = { Text(stringResource(R.string.u_case_cancel_msg)) },
        confirmButton = { TextButton({ confirmCancel = false; scope.launch { val ok = try { c.incidents.cancel() } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { false }; if (!ok) SosSession.cancelNote = ctx.getString(R.string.u_case_cancel_offline) } }) { Text(stringResource(R.string.u_case_cancel), color = red) } },
        dismissButton = { TextButton({ confirmCancel = false }) { Text(stringResource(R.string.u_case_keep)) } },
    )
}

private val PROGRESS = setOf(CaseStatus.ACCEPTED, CaseStatus.EN_ROUTE, CaseStatus.ARRIVED, CaseStatus.RESCUED)

/** หลังส่ง: บอกผู้ใช้ว่าแชร์อะไรไปกับผู้ช่วยเหลือบ้าง (ตามที่ยินยอม + กรอกไว้ในข้อมูลของฉัน) — Vanler 4 ธ.ค. 2569 */
@Composable
internal fun SharedInfoCard(profile: Map<String, String>) {
    val ctx = LocalContext.current
    val labels = listOf(
        "name" to stringResource(R.string.u_profile_name), "phone" to stringResource(R.string.u_profile_phone),
        "address" to stringResource(R.string.u_profile_address), "landmark" to stringResource(R.string.u_case_shared_landmark),
        "diseases" to Lang.tr(ctx, "chip.disease"), "bloodType" to stringResource(R.string.u_profile_blood),
        "medications" to stringResource(R.string.u_profile_meds),
    )
    val rows = labels.mapNotNull { (k, label) -> profile[k]?.takeIf { it.isNotBlank() }?.let { label to it } }
    if (rows.isEmpty()) {
        Text(stringResource(R.string.u_case_shared_none), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onBackground.copy(alpha = .7f))
        return
    }
    ExpandableCard(stringResource(R.string.u_case_shared_title), rows.joinToString(" · ") { it.first }, initiallyOpen = true) {
        rows.forEach { (label, v) -> Text("$label: $v", style = MaterialTheme.typography.bodyLarge) }
    }
}
