package com.example.floodrescue.ui.user

import com.example.floodrescue.ui.common.thaiCtx
import com.example.floodrescue.ui.common.Lang
import androidx.compose.ui.res.stringResource
import com.example.floodrescue.R
import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.example.floodrescue.data.NoDestinationException
import com.example.floodrescue.data.crypto.RecipientKey
import com.example.floodrescue.domain.ConsentGate
import com.example.floodrescue.domain.ConsentItem
import com.example.floodrescue.domain.HAZARDS
import com.example.floodrescue.domain.hazardLabel
import com.example.floodrescue.domain.IncidentDraft
import com.example.floodrescue.domain.TriagePolicy
import com.example.floodrescue.domain.TriagePriority
import com.example.floodrescue.domain.TriageResult
import com.example.floodrescue.ui.common.AppScreen
import com.example.floodrescue.ui.common.BigButton
import com.example.floodrescue.ui.common.Call1669Button
import com.example.floodrescue.ui.common.ExpandableCard
import com.example.floodrescue.ui.common.Haptic
import com.example.floodrescue.ui.common.rememberHaptic
import com.example.floodrescue.ui.common.appContainer
import com.example.floodrescue.ui.common.dial
import com.example.floodrescue.ui.nav.Routes
import com.example.floodrescue.ui.theme.ModeColors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** ผลที่เตรียมไว้ก่อนส่ง (ไม่เก็บลงดิสก์) */
private class Prepared(val draft: IncidentDraft, val triage: TriageResult, val share: Map<String, String>, val lat: Double?, val lng: Double?)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SosScreen(nav: NavController) {
    val ctx = LocalContext.current
    val c = appContainer()
    val scope = rememberCoroutineScope()
    val red = ModeColors.User
    val haptic = rememberHaptic()   // BR-013

    var step by rememberSaveable { mutableIntStateOf(1) }
    var text by rememberSaveable { mutableStateOf("") }
    var sElder by rememberSaveable { mutableStateOf(false) }
    var sBed by rememberSaveable { mutableStateOf(false) }
    var sChild by rememberSaveable { mutableStateOf(false) }
    var sDisease by rememberSaveable { mutableStateOf(false) }
    var sNone by rememberSaveable { mutableStateOf(false) }   // v3: ปุ่มลัด ไม่มีผู้สูงอายุ/เด็ก/ผู้ป่วย
    var hazards by rememberSaveable { mutableStateOf(listOf<String>()) }   // id จาก HAZARDS
    var prepared by remember { mutableStateOf<Prepared?>(null) }
    var busy by remember { mutableStateOf(false) }
    var sending by remember { mutableStateOf(false) }
    var noDest by remember { mutableStateOf(false) }
    var smsGuidanceNote by remember { mutableStateOf<String?>(null) }
    val contacts by c.family.contacts.collectAsState(initial = emptyList())
    val hasSmsNumbers = contacts.any { !it.smsNumber.isNullOrBlank() }
    // finding บอทรอบ 1 ข้อ 3: SMS ถึงครอบครัวต้องเห็นก่อนส่ง และเอาติ๊กออกได้ (ค่าเริ่ม = ส่ง · K5 ทางออฟไลน์ห้ามตัด)
    var smsOn by rememberSaveable { mutableStateOf(true) }
    val smsCount = contacts.mapNotNull { it.smsNumber?.takeIf { n -> n.isNotBlank() } }.distinct().size
    val smsReady = smsCount > 0 && hasPermission(ctx, Manifest.permission.SEND_SMS)
    var sendError by remember { mutableStateOf(false) }
    var locGranted by remember { mutableStateOf(hasPermission(ctx, Manifest.permission.ACCESS_FINE_LOCATION) || hasPermission(ctx, Manifest.permission.ACCESS_COARSE_LOCATION)) }
    var listening by remember { mutableStateOf(false) }
    var micDenied by remember { mutableStateOf(false) }

    // --- สิทธิ์ตำแหน่ง: ขอเมื่อเข้าหน้านี้ (ผู้ใช้กด SOS แล้ว) ---
    val locLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
        locGranted = r.values.any { it }
    }
    LaunchedEffect(Unit) {
        if (!locGranted) locLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
    }

    // --- ไมค์ (ในเครื่องเท่านั้น) ---
    val micSupported = remember { onDeviceSpeechAvailable(ctx) }
    var baseText by remember { mutableStateOf("") }
    val mic = remember {
        SosMic(ctx,
            onPartial = { p -> text = (baseText + " " + p).trim() },
            onFinal = { p -> text = (baseText + " " + p).trim() },
            onState = { listening = it })
    }
    DisposableEffect(Unit) { onDispose { mic.destroy() } }
    val micLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        micDenied = !ok
        if (ok) { baseText = text; mic.start() }
    }

    suspend fun fetchLoc(): Pair<Double, Double>? {
        if (!(hasPermission(ctx, Manifest.permission.ACCESS_FINE_LOCATION) || hasPermission(ctx, Manifest.permission.ACCESS_COARSE_LOCATION))) return null
        return try {
            c.currentLocation()?.let { it.latitude to it.longitude }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
    }

    suspend fun prepare(): Prepared {
        val consent = c.consent.current.first()
        val profile = c.profiles.profile.first()
        val chain = c.extractorChain.run(text, ConsentGate.aiLevel(consent), c.isOnline())
        var d = chain.draft
        if (sNone) d = d.withNoVulnerable()
        if (sElder && (d.elders ?: 0) < 1) d = d.copy(elders = 1)
        if (sBed && (d.bedridden ?: 0) < 1) d = d.copy(bedridden = 1)
        if (sChild && (d.children ?: 0) < 1) d = d.copy(children = 1)
        if (sDisease && d.diseases.isEmpty()) d = d.copy(diseases = listOf(Lang.tr(thaiCtx(ctx), "chip.disease")))   // ข้อมูลที่ผู้ช่วยเหลืออ่าน = ไทยเสมอ
        if (hazards.isNotEmpty()) d = d.copy(hazards = (d.hazards + hazards).distinct())
        // เติมจากข้อมูลของฉัน เฉพาะช่องที่ยังไม่ทราบ
        d = d.copy(
            elders = d.elders ?: profile.elders,
            children = d.children ?: profile.children,
            bedridden = d.bedridden ?: profile.bedridden,
            totalPeople = d.totalPeople ?: profile.householdTotal,
        ).validated()
        val loc = fetchLoc()
        return Prepared(d, TriagePolicy.evaluate(d), ConsentGate.shareableProfile(consent, profile), loc?.first, loc?.second)
    }

    suspend fun doSend(p: Prepared) {
        if (sending) return
        sending = true; sendError = false; noDest = false; step = 3
        try {
            val consent = c.consent.current.first()
            val contacts = c.family.contacts.first()
            var lat = p.lat
            var lng = p.lng
            if (lat == null || lng == null) fetchLoc()?.let { lat = it.first; lng = it.second }
            val fam = contacts.mapNotNull { if (it.keyId != null && it.pub != null) RecipientKey(it.keyId, it.pub) else null }
            SosSession.smsNote = null; SosSession.cancelNote = null
            c.incidents.send(p.draft, p.triage, lat, lng, null, p.share, text.trim(), ConsentGate.allows(consent, ConsentItem.ARCHIVE_90D), fam)
            // ตัวเองขอความช่วยเหลือแล้ว = เลิกรับเคส/ประสานงาน (ไม่ให้ระบบส่งเคสคนอื่นมาหาคนที่ต้องการความช่วยเหลือเอง)
            runCatching { c.rescuer.goOffline() }; runCatching { c.coordinator.goOffline() }
            val senderLabel = p.share["name"] ?: ctx.getString(R.string.u_sos_default_sender)
            val sent = if (smsOn) sendFamilySms(ctx, contacts, senderLabel, p.triage.priority, lat, lng) else 0
            SosSession.smsNote = when {
                sent > 0 -> ctx.getString(R.string.u_sos_sms_sent, sent)
                sent < 0 -> ctx.getString(R.string.u_sos_sms_not_sent)
                else -> null
            }
            haptic(Haptic.SUCCESS)
            nav.navigate(Routes.CASE_STATUS) { popUpTo(Routes.SOS) { inclusive = true } }
        } catch (e: CancellationException) {
            throw e
        } catch (e: NoDestinationException) {
            noDest = true; haptic(Haptic.WARNING)
        } catch (e: Exception) {
            sendError = true; haptic(Haptic.ERROR)
        } finally {
            sending = false
        }
    }

    fun sendFromGuidance(contacts: List<com.example.floodrescue.data.store.FamilyContact>) {
        val p = prepared
        val sent = sendFamilySms(ctx, contacts, p?.share?.get("name") ?: ctx.getString(R.string.u_sos_default_sender), p?.triage?.priority ?: TriagePriority.HIGH, null, null)
        val note = when {
            sent > 0 -> ctx.getString(R.string.u_sos_sms_sent_nogps, sent)
            else -> ctx.getString(R.string.u_sos_sms_not_sent)
        }
        SosSession.smsNote = note
        smsGuidanceNote = note
    }

    // ขั้นที่ 2 = หน้ายืนยันแบบแอปธนาคาร + ส่งเองหลังนับถอยหลัง (ตั้งค่า 3–30 วิ ค่าเริ่ม 10) · กดหยุดนับเพื่ออ่านให้ละเอียด
    var left by remember { mutableStateOf<Int?>(null) }
    var paused by remember { mutableStateOf(false) }

    fun goConfirm() {
        mic.stop()
        scope.launch {
            if (busy || sending) return@launch
            busy = true
            try { paused = false; prepared = prepare(); step = 2 }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) { sendError = true; step = 3; haptic(Haptic.ERROR) }
            finally { busy = false }
        }
    }

    // กลับมาจากหน้าข้อมูลของฉัน (หรือหน้าถูกสร้างใหม่) ที่ขั้น 2: prepared ไม่ได้ถูกเก็บข้ามหน้า → เตรียมใหม่
    // (เดิมหมุนค้างตลอด · ได้ข้อมูลผู้ส่งล่าสุดที่เพิ่งกรอกด้วย)
    LaunchedEffect(step, prepared) { if (step == 2 && prepared == null && !busy) goConfirm() }

    // นับถอยหลังส่งเอง: ออกจากขั้น 2 / ไปหน้าอื่น / กดหยุด → effect ถูกยกเลิก ไม่ส่ง
    LaunchedEffect(step, prepared, paused) {
        val p = prepared
        if (step != 2 || p == null || paused) { left = null; return@LaunchedEffect }
        var n = c.settings.autoSendSec.first()
        val start = n
        // tick แรกเว้นไว้: ไม่ตัดการสั่น SOS ที่เพิ่งกด (เจอบน emulator: cancelled_superseded)
        // สั่นเฉพาะ 10 วินาทีสุดท้าย (นับ 60 วิ สั่นทุกวิจะรำคาญ)
        while (n > 0) { left = n; if (n < start && n <= 10) haptic(Haptic.COUNTDOWN_TICK); delay(1000); n-- }
        left = null
        if (!busy && !sending) scope.launch { doSend(p) }   // ไม่เรียกใน effect ตรง ๆ: doSend เปลี่ยน step แล้ว effect จะถูกยกเลิกกลางทาง
    }

    fun sendNow() {
        mic.stop()
        scope.launch {
            if (busy || sending) return@launch
            busy = true
            val p = try { prepare() }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) { busy = false; sendError = true; step = 3; haptic(Haptic.ERROR); return@launch }
            prepared = p; busy = false
            doSend(p)
        }
    }

    AppScreen(stringResource(R.string.u_sos_title), onBack = {
        if (step == 2) { step = 1 } else nav.popBackStack()
    }, subtitle = stringResource(R.string.u_sos_step_of, step), headerColor = red) {
        StepDots(step)
        when (step) {
            1, 2 -> {   // ขั้น 2 = ป๊อปอัปตรวจข้อมูลทับหน้าขั้น 1 (ไม่ต้องเปิดหน้าใหม่ยาว ๆ · ปุ่มอยู่ล่างป๊อปอัปเสมอ)
                Text(stringResource(R.string.u_sos_what), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                OutlinedTextField(
                    text, { text = it.take(500) }, Modifier.fillMaxWidth().heightIn(min = 120.dp),
                    placeholder = { Text(stringResource(R.string.u_sos_placeholder)) },
                    textStyle = MaterialTheme.typography.bodyLarge,
                )
                if (micSupported) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton({
                            if (listening) mic.stop()
                            else if (hasPermission(ctx, Manifest.permission.RECORD_AUDIO)) { baseText = text; mic.start() }
                            else micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }, Modifier.size(64.dp).background(if (listening) red else MaterialTheme.colorScheme.primary, CircleShape)) {
                            Icon(if (listening) Icons.Filled.MicOff else Icons.Filled.Mic, contentDescription = if (listening) stringResource(R.string.u_sos_mic_stop) else stringResource(R.string.u_sos_mic_talk), tint = Color.White)
                        }
                        Text(
                            if (listening) stringResource(R.string.u_sos_mic_listening) else if (micDenied) stringResource(R.string.u_sos_mic_denied) else stringResource(R.string.u_sos_mic_tap),
                            Modifier.padding(start = 12.dp), style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                } else {
                    Text(stringResource(R.string.u_sos_no_speech), style = MaterialTheme.typography.bodyMedium)
                }
                Text(stringResource(R.string.u_sos_shortcuts), style = MaterialTheme.typography.titleMedium)
                FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(sElder, { sElder = !sElder; if (sElder) sNone = false; haptic(Haptic.SELECTION) }, { Text(stringResource(R.string.chip_elders)) }, Modifier.heightIn(min = 48.dp))
                    FilterChip(sBed, { sBed = !sBed; if (sBed) sNone = false; haptic(Haptic.SELECTION) }, { Text(stringResource(R.string.chip_bedridden)) }, Modifier.heightIn(min = 48.dp))
                    FilterChip(sChild, { sChild = !sChild; if (sChild) sNone = false; haptic(Haptic.SELECTION) }, { Text(stringResource(R.string.chip_children)) }, Modifier.heightIn(min = 48.dp))
                    FilterChip(sDisease, { sDisease = !sDisease; if (sDisease) sNone = false; haptic(Haptic.SELECTION) }, { Text(stringResource(R.string.chip_disease)) }, Modifier.heightIn(min = 48.dp))
                    HAZARDS.forEach { (id, _) ->
                        FilterChip(id in hazards, { hazards = if (id in hazards) hazards - id else hazards + id; haptic(Haptic.SELECTION) }, { Text(Lang.hazard(ctx, id)) }, Modifier.heightIn(min = 48.dp))
                    }
                    // "ไม่มีผู้สูงอายุ/เด็ก/ผู้ป่วย" ขัดกับ 4 ปุ่มแรก → เลือกอันหนึ่ง อีกฝั่งหลุด
                    FilterChip(sNone, { sNone = !sNone; if (sNone) { sElder = false; sBed = false; sChild = false; sDisease = false }; haptic(Haptic.SELECTION) }, { Text(stringResource(R.string.chip_none)) }, Modifier.heightIn(min = 48.dp))
                }
                if (!locGranted) Text(stringResource(R.string.u_sos_no_gps_perm), style = MaterialTheme.typography.bodyMedium, color = red)
                BigButton(stringResource(R.string.u_sos_send_now), red, enabled = !busy && !sending) { haptic(Haptic.SOS_PRESS); sendNow() }
                if (smsReady) SmsToggle(smsOn, smsCount) { smsOn = it; haptic(if (it) Haptic.TOGGLE_ON else Haptic.TOGGLE_OFF) }
                // ตรวจข้อมูลได้ต่อเมื่อมีข้อมูล (พิมพ์ หรือแตะปุ่มลัด) — ไม่มีข้อมูลใช้ได้แค่ปุ่มส่ง SOS เลย
                val hasInfo = text.isNotBlank() || sElder || sBed || sChild || sDisease || sNone || hazards.isNotEmpty()
                OutlinedButton({ haptic(Haptic.SOS_PRESS); goConfirm() }, Modifier.fillMaxWidth().heightIn(min = 56.dp), shape = RoundedCornerShape(14.dp), enabled = hasInfo && !busy && !sending) {
                    Text(if (busy) stringResource(R.string.u_sos_preparing) else stringResource(R.string.u_sos_review_btn), style = MaterialTheme.typography.titleMedium)
                }
                if (!hasInfo) Text(stringResource(R.string.u_sos_need_info), style = MaterialTheme.typography.bodyMedium)
                Call1669Outlined()
                if (step == 2) prepared?.let { p ->
                    ConfirmDialog(
                        p, text.trim(), listOfNotNull(Lang.tr(ctx, "chip.elders").takeIf { sElder }, Lang.tr(ctx, "chip.bedridden").takeIf { sBed }, Lang.tr(ctx, "chip.children").takeIf { sChild }, Lang.tr(ctx, "chip.disease").takeIf { sDisease }),
                        none = if (sNone) Lang.tr(ctx, "chip.none") else null,
                        left, paused, sending,
                        sms = if (smsReady) ({ SmsToggle(smsOn, smsCount) { smsOn = it; haptic(if (it) Haptic.TOGGLE_ON else Haptic.TOGGLE_OFF) } }) else null,
                        onPause = { paused = true }, onSend = { scope.launch { doSend(p) } },
                        onEdit = { step = 1 }, onCancel = { nav.popBackStack() }, onProfile = { nav.navigate(Routes.PROFILE) },
                    )
                }
            }
            else -> {
                if (noDest) {
                    NoLocationCard(hasSmsNumbers, smsGuidanceNote) { sendFromGuidance(contacts) }
                    prepared?.let { p -> BigButton(stringResource(R.string.u_sos_retry), red, enabled = !sending) { scope.launch { doSend(p) } } }
                    OutlinedButton({ step = 1; noDest = false }, Modifier.fillMaxWidth().heightIn(min = 56.dp)) { Text(stringResource(R.string.u_sos_back_edit)) }
                } else if (sendError) {
                    Text(stringResource(R.string.u_sos_fail), style = MaterialTheme.typography.headlineSmall, color = red, fontWeight = FontWeight.Bold)
                    Text(stringResource(R.string.u_sos_fail_hint))
                    prepared?.let { p -> BigButton(stringResource(R.string.u_sos_retry), red, enabled = !sending) { scope.launch { doSend(p) } } }
                    OutlinedButton({ step = 1; sendError = false }, Modifier.fillMaxWidth().heightIn(min = 56.dp)) { Text(stringResource(R.string.u_sos_back_edit)) }
                    Call1669Outlined()
                } else {
                    Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                    Text(stringResource(R.string.u_sos_encrypting), style = MaterialTheme.typography.titleLarge)
                    Call1669Outlined()
                }
            }
        }
    }
}

/** ติ๊ก "ส่ง SMS ถึงครอบครัว N เบอร์ด้วย" — แตะได้ทั้งแถว (เป้า ≥ 48dp) */
@Composable
private fun SmsToggle(on: Boolean, n: Int, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(on, role = Role.Checkbox, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically) {
        Checkbox(on, onCheckedChange = null)
        Spacer(Modifier.width(8.dp))
        Text(stringResource(R.string.u_sos_sms_also, n), style = MaterialTheme.typography.bodyLarge)
    }
}

/** ปุ่มโทร 1669 แบบเส้นขอบแดง — ต่างจากปุ่มส่ง SOS ที่เป็นสีแดงเต็ม */
@Composable
private fun Call1669Outlined() {
    val ctx = LocalContext.current
    OutlinedButton({ dial(ctx, "1669") }, Modifier.fillMaxWidth().heightIn(min = 56.dp), shape = RoundedCornerShape(14.dp),
        border = BorderStroke(2.dp, ModeColors.User)) {
        Icon(Icons.Filled.Call, contentDescription = null, tint = ModeColors.User)
        Spacer(Modifier.width(8.dp))
        Text(stringResource(R.string.common_call1669), style = MaterialTheme.typography.titleMedium, color = ModeColors.User)
    }
}

@Composable
private fun NoLocationCard(hasSmsNumbers: Boolean, smsNote: String?, onSms: () -> Unit) {
    Column(Modifier.fillMaxWidth().background(ModeColors.User.copy(alpha = .12f), RoundedCornerShape(16.dp)).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.u_sos_no_loc), style = MaterialTheme.typography.titleMedium, color = ModeColors.User, fontWeight = FontWeight.Bold)
        val ctx = androidx.compose.ui.platform.LocalContext.current
        OutlinedButton({ if (com.example.floodrescue.ui.settings.isLocationServiceOn(ctx)) com.example.floodrescue.ui.settings.openAppPermissionSettings(ctx) else com.example.floodrescue.ui.settings.openLocationSettings(ctx) },
            Modifier.fillMaxWidth().heightIn(min = 56.dp), shape = RoundedCornerShape(14.dp)) {
            Text(stringResource(R.string.u_sos_open_loc), style = MaterialTheme.typography.titleMedium)
        }
        Call1669Button()
        if (hasSmsNumbers) OutlinedButton(onSms, Modifier.fillMaxWidth().heightIn(min = 56.dp), shape = RoundedCornerShape(14.dp)) {
            Text(stringResource(R.string.u_sos_sms_family), style = MaterialTheme.typography.titleMedium)
        }
        smsNote?.let { Text(it, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold) }
    }
}

@Composable
private fun StepDots(step: Int) {
    // v0.3.0: วงกลมเลข + ป้ายสั้นใต้วง บรรทัดเดียว (เดิมป้ายยาวในแถบ ตัดบรรทัดบนจอแคบ/ตัวอักษรใหญ่)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.Top) {
        listOf(stringResource(R.string.u_sos_dot_tell), stringResource(R.string.u_sos_dot_check), stringResource(R.string.u_sos_dot_send)).forEachIndexed { i, label ->
            val on = i + 1 <= step
            Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}, horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(32.dp).background(if (on) ModeColors.User else MaterialTheme.colorScheme.surfaceVariant, CircleShape), contentAlignment = Alignment.Center) {
                    Text("${i + 1}", color = if (on) Color.White else MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.Bold)
                }
                Text(label, maxLines = 1, softWrap = false, style = MaterialTheme.typography.labelMedium,
                    color = if (on) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}


/** ป๊อปอัปตรวจข้อมูลก่อนส่ง: แสดงแค่สิ่งที่ต้องตรวจ · ปุ่มยืนยัน/แก้ไข/ยกเลิกอยู่ล่างเสมอ */
@Composable
private fun ConfirmDialog(
    p: Prepared, note: String, tags: List<String>, none: String?, left: Int?, paused: Boolean, sending: Boolean,
    sms: (@Composable () -> Unit)?,
    onPause: () -> Unit, onSend: () -> Unit, onEdit: () -> Unit, onCancel: () -> Unit, onProfile: () -> Unit,
) {
    val red = Color(0xFFD32F2F)
    val ctx = LocalContext.current
    // กว้างเกือบเต็มจอ (เดิมกว้างตามค่าเริ่มของ AlertDialog อ่านยาก)
    AlertDialog(
        onDismissRequest = onEdit,
        modifier = Modifier.fillMaxWidth(0.94f),
        properties = DialogProperties(usePlatformDefaultWidth = false),
        title = { Text(stringResource(R.string.u_sos_dialog_title), fontWeight = FontWeight.Bold) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (left != null) Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.u_sos_auto_in, left), color = red, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                    TextButton(onPause) { Text(stringResource(R.string.u_sos_pause)) }
                } else Text(if (paused) stringResource(R.string.u_sos_paused_hint) else stringResource(R.string.u_sos_ok_hint))
                Text(Lang.prio(ctx, p.triage.priority), color = Color.White, style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.background(Color(p.triage.priority.colorHex), RoundedCornerShape(50)).padding(horizontal = 10.dp, vertical = 4.dp))
                Text(note.ifBlank { stringResource(R.string.u_sos_no_text) }, style = MaterialTheme.typography.titleMedium, fontWeight = if (note.isBlank()) FontWeight.Normal else FontWeight.SemiBold)
                // ปุ่มลัดที่เลือก: สีแดงตัวหนาแบบเดียวกับอันตราย · "ไม่มีผู้สูงอายุ…" ก็ต้องแสดง (เดิมหาย)
                if (tags.isNotEmpty()) Text(tags.joinToString(" · "), color = red, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyLarge)
                if (none != null) Text(none, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyLarge)
                if (p.draft.hazards.isNotEmpty()) Text(p.draft.hazards.joinToString(" · ") { Lang.hazard(ctx, it) }, color = red, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyLarge)
                Text(if (p.lat != null) stringResource(R.string.u_sos_gps_ok) else stringResource(R.string.u_sos_gps_missing), style = MaterialTheme.typography.bodyMedium)
                if (p.share.isEmpty()) Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.u_sos_sender_none), style = MaterialTheme.typography.bodyMedium)
                    TextButton(onProfile) { Text(stringResource(R.string.u_sos_fill_share)) }
                } else Text(stringResource(R.string.u_sos_sender, p.share.values.joinToString(" · ")), style = MaterialTheme.typography.bodyMedium)
                sms?.invoke()
            }
        },
        confirmButton = {
            Button(onSend, enabled = !sending, colors = ButtonDefaults.buttonColors(containerColor = red)) {
                Text(if (sending) stringResource(R.string.u_sos_sending) else if (left != null) stringResource(R.string.u_sos_confirm_now, left) else stringResource(R.string.u_sos_confirm))
            }
        },
        dismissButton = {
            Row { TextButton(onCancel) { Text(stringResource(R.string.common_cancel)) }; TextButton(onEdit) { Text(stringResource(R.string.u_sos_edit)) } }
        },
    )
}
