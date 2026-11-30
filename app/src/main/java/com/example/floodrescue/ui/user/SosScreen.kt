package com.example.floodrescue.ui.user

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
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
import com.example.floodrescue.domain.IncidentDraft
import com.example.floodrescue.domain.TriagePolicy
import com.example.floodrescue.domain.TriagePriority
import com.example.floodrescue.domain.TriageResult
import com.example.floodrescue.ui.common.AppScreen
import com.example.floodrescue.ui.common.BigButton
import com.example.floodrescue.ui.common.Call1669Button
import com.example.floodrescue.ui.common.ExpandableCard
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

private val SHARE_LABELS = mapOf(
    "name" to "ชื่อ", "phone" to "เบอร์โทร", "address" to "ที่อยู่", "landmark" to "จุดสังเกต",
    "diseases" to "โรคประจำตัว", "bloodType" to "กรุ๊ปเลือด", "medications" to "ยาที่ใช้",
)

private fun n(v: Int?) = v?.toString() ?: "ไม่ทราบ"

@Composable
fun SosScreen(nav: NavController) {
    val ctx = LocalContext.current
    val c = appContainer()
    val scope = rememberCoroutineScope()
    val red = ModeColors.User

    var step by rememberSaveable { mutableIntStateOf(1) }
    var text by rememberSaveable { mutableStateOf("") }
    var sElder by rememberSaveable { mutableStateOf(false) }
    var sBed by rememberSaveable { mutableStateOf(false) }
    var sChild by rememberSaveable { mutableStateOf(false) }
    var sDisease by rememberSaveable { mutableStateOf(false) }
    var prepared by remember { mutableStateOf<Prepared?>(null) }
    var busy by remember { mutableStateOf(false) }
    var sending by remember { mutableStateOf(false) }
    var noDest by remember { mutableStateOf(false) }
    var smsGuidanceNote by remember { mutableStateOf<String?>(null) }
    val contacts by c.family.contacts.collectAsState(initial = emptyList())
    val hasSmsNumbers = contacts.any { !it.smsNumber.isNullOrBlank() }
    var sendError by remember { mutableStateOf(false) }
    var countdown by remember { mutableIntStateOf(5) }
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
        if (sElder && (d.elders ?: 0) < 1) d = d.copy(elders = 1)
        if (sBed && (d.bedridden ?: 0) < 1) d = d.copy(bedridden = 1)
        if (sChild && (d.children ?: 0) < 1) d = d.copy(children = 1)
        if (sDisease && d.diseases.isEmpty()) d = d.copy(diseases = listOf("โรคประจำตัว"))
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
            val senderLabel = p.share["name"] ?: "คนในครอบครัวของคุณ"
            val sent = sendFamilySms(ctx, contacts, senderLabel, p.triage.priority, lat, lng)
            SosSession.smsNote = when {
                sent > 0 -> "ส่ง SMS ถึงครอบครัว $sent เบอร์แล้ว"
                sent < 0 -> "ยังไม่ได้ส่ง SMS — ไปที่เมนูครอบครัวเพื่ออนุญาต"
                else -> null
            }
            nav.navigate(Routes.CASE_STATUS) { popUpTo(Routes.SOS) { inclusive = true } }
        } catch (e: CancellationException) {
            throw e
        } catch (e: NoDestinationException) {
            noDest = true
        } catch (e: Exception) {
            sendError = true
        } finally {
            sending = false
        }
    }

    fun sendFromGuidance(contacts: List<com.example.floodrescue.data.store.FamilyContact>) {
        val p = prepared
        val sent = sendFamilySms(ctx, contacts, p?.share?.get("name") ?: "คนในครอบครัวของคุณ", p?.triage?.priority ?: TriagePriority.HIGH, null, null)
        val note = when {
            sent > 0 -> "ส่ง SMS ถึงครอบครัว $sent เบอร์แล้ว (ไม่มีพิกัด)"
            else -> "ยังไม่ได้ส่ง SMS — ไปที่เมนูครอบครัวเพื่ออนุญาต"
        }
        SosSession.smsNote = note
        smsGuidanceNote = note
    }

    // นับถอยหลัง 5 วินาทีในขั้นที่ 2 — เมื่อครบค่อยสั่งส่งใน scope ของหน้า (ไม่ใช่ใน effect ที่ถูกยกเลิกเมื่อ step เปลี่ยน)
    LaunchedEffect(step, prepared) {
        val p = prepared
        if (step == 2 && p != null) {
            countdown = 5
            while (countdown > 0) { delay(1000); countdown-- }
            scope.launch { doSend(p) }
        }
    }

    fun goConfirm() {
        mic.stop()
        scope.launch {
            if (busy || sending) return@launch
            busy = true
            try { prepared = prepare(); step = 2 }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) { sendError = true; step = 3 }
            finally { busy = false }
        }
    }

    fun sendNow() {
        mic.stop()
        scope.launch {
            if (busy || sending) return@launch
            busy = true
            val p = try { prepare() }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) { busy = false; sendError = true; step = 3; return@launch }
            prepared = p; busy = false
            doSend(p)
        }
    }

    AppScreen("ขอความช่วยเหลือ", onBack = {
        if (step == 2) { step = 1 } else nav.popBackStack()
    }, subtitle = "ขั้นที่ $step จาก 3", headerColor = red) {
        StepDots(step)
        when (step) {
            1 -> {
                Text("เกิดอะไรขึ้น?", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                OutlinedTextField(
                    text, { text = it.take(500) }, Modifier.fillMaxWidth().heightIn(min = 120.dp),
                    placeholder = { Text("พิมพ์หรือกดไมค์ เช่น ยายติดเตียง น้ำถึงเอว") },
                    textStyle = MaterialTheme.typography.bodyLarge,
                )
                if (micSupported) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton({
                            if (listening) mic.stop()
                            else if (hasPermission(ctx, Manifest.permission.RECORD_AUDIO)) { baseText = text; mic.start() }
                            else micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }, Modifier.size(64.dp).background(if (listening) red else MaterialTheme.colorScheme.primary, CircleShape)) {
                            Icon(if (listening) Icons.Filled.MicOff else Icons.Filled.Mic, contentDescription = if (listening) "หยุดฟัง" else "พูด", tint = Color.White)
                        }
                        Text(
                            if (listening) "กำลังฟัง... แตะอีกครั้งเพื่อหยุด" else if (micDenied) "ไม่ได้อนุญาตไมค์ ใช้การพิมพ์หรือปุ่มลัดแทน" else "แตะไมค์แล้วพูด (ถอดเสียงในเครื่อง)",
                            Modifier.padding(start = 12.dp), style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                } else {
                    Text("เครื่องนี้ถอดเสียงในเครื่องไม่ได้ ใช้ปุ่มลัดแทน", style = MaterialTheme.typography.bodyMedium)
                }
                Text("ปุ่มลัด (แตะได้หลายอัน)", style = MaterialTheme.typography.titleMedium)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(sElder, { sElder = !sElder }, { Text("ผู้สูงอายุ") }, Modifier.heightIn(min = 48.dp))
                    FilterChip(sBed, { sBed = !sBed }, { Text("ติดเตียง") }, Modifier.heightIn(min = 48.dp))
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(sChild, { sChild = !sChild }, { Text("เด็ก") }, Modifier.heightIn(min = 48.dp))
                    FilterChip(sDisease, { sDisease = !sDisease }, { Text("โรคประจำตัว") }, Modifier.heightIn(min = 48.dp))
                }
                if (!locGranted) Text("ยังไม่ได้อนุญาตตำแหน่ง GPS — ผู้ช่วยเหลือจะหาคุณไม่เจอ", style = MaterialTheme.typography.bodyMedium, color = red)
                BigButton("ส่ง SOS เลย (ไม่ต้องใส่ข้อมูล)", red, enabled = !busy && !sending) { sendNow() }
                OutlinedButton({ goConfirm() }, Modifier.fillMaxWidth().heightIn(min = 56.dp), shape = RoundedCornerShape(14.dp), enabled = !busy && !sending) {
                    Text(if (busy) "กำลังเตรียม..." else "ใส่รายละเอียดก่อน →", style = MaterialTheme.typography.titleMedium)
                }
                Call1669Outlined()
            }
            2 -> {
                val p = prepared
                if (p == null) { CircularProgressIndicator() } else {
                    val pc = Color(p.triage.priority.colorHex)
                    Text("ตรวจก่อนส่ง", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Box(Modifier.fillMaxWidth().background(pc, RoundedCornerShape(16.dp)).padding(16.dp)) {
                        Column {
                            Text(p.triage.priority.labelTh, style = MaterialTheme.typography.titleLarge, color = Color.White, fontWeight = FontWeight.Bold)
                            Text("คะแนน ${p.triage.score} · ผู้ประสบภัย ${if (p.draft.totalPeople != null) "${p.triage.totalPeople} คน" else "ไม่ทราบจำนวน"}", color = Color.White, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                    if (p.triage.incomplete) Text("ข้อมูลยังไม่ครบ ผู้ช่วยเหลือจะถามเพิ่มเมื่อติดต่อ", style = MaterialTheme.typography.bodyMedium)
                    ExpandableCard("รายละเอียดที่จะส่ง", "แตะเพื่อดูทุกช่อง") {
                        val d = p.draft
                        Text("ผู้สูงอายุ: ${n(d.elders)}  เด็ก: ${n(d.children)}  ติดเตียง: ${n(d.bedridden)}")
                        Text("ช่วยตัวเองไม่ได้: ${n(d.cannotSelfHelp)}  โรคประจำตัว: ${if (d.diseases.isEmpty()) "ไม่ทราบ" else d.diseases.joinToString(", ")}")
                        Text("ระดับน้ำ: ${if (d.waterLabel.isNotBlank()) d.waterLabel else "ไม่ทราบ"}  จุดสังเกต: ${d.landmark.ifBlank { "ไม่ทราบ" }}")
                        Text("ตำแหน่ง: ${if (p.lat != null) "ได้พิกัดแล้ว (จะส่งไปด้วยเสมอ)" else "ไม่พบพิกัด GPS"}")
                    }
                    ExpandableCard("ข้อมูลของฉันที่จะแชร์", if (p.share.isEmpty()) "ส่งพิกัดอย่างเดียว" else "ส่งพิกัด + " + p.share.keys.joinToString(" · ") { SHARE_LABELS[it] ?: it }) {
                        if (p.share.isEmpty()) Text("ส่งพิกัด + สถานการณ์เท่านั้น — คุณยังไม่ได้อนุญาตให้แชร์ข้อมูลส่วนตัว (เปลี่ยนได้ที่ ข้อมูลของฉัน)")
                        else Text(p.share.keys.joinToString(" · ") { SHARE_LABELS[it] ?: it })
                    }
                    if (p.lat == null) NoLocationCard(hasSmsNumbers, smsGuidanceNote) { sendFromGuidance(contacts) }
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Text(if (sending) "กำลังส่ง..." else "กำลังจะส่งใน $countdown วินาที — กด ยกเลิก ถ้าไม่ต้องการ",
                            fontSize = 28.sp, lineHeight = 36.sp, fontWeight = FontWeight.Bold, color = red, textAlign = TextAlign.Center)
                    }
                    BigButton("ส่งทันที", red, enabled = !busy && !sending) { scope.launch { doSend(p) } }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton({ step = 1 }, Modifier.weight(1f).heightIn(min = 56.dp)) { Text("แก้ไข") }
                        OutlinedButton({ nav.popBackStack() }, Modifier.weight(1f).heightIn(min = 56.dp)) { Text("ยกเลิก") }
                    }
                    Call1669Outlined()
                }
            }
            else -> {
                if (noDest) {
                    NoLocationCard(hasSmsNumbers, smsGuidanceNote) { sendFromGuidance(contacts) }
                    prepared?.let { p -> BigButton("ลองส่งอีกครั้ง", red, enabled = !sending) { scope.launch { doSend(p) } } }
                    OutlinedButton({ step = 1; noDest = false }, Modifier.fillMaxWidth().heightIn(min = 56.dp)) { Text("กลับไปแก้ไข") }
                } else if (sendError) {
                    Text("ส่งไม่สำเร็จ", style = MaterialTheme.typography.headlineSmall, color = red, fontWeight = FontWeight.Bold)
                    Text("ตรวจสอบอินเทอร์เน็ตแล้วลองใหม่ หรือโทรสายด่วนได้ทันที")
                    prepared?.let { p -> BigButton("ลองส่งอีกครั้ง", red, enabled = !sending) { scope.launch { doSend(p) } } }
                    OutlinedButton({ step = 1; sendError = false }, Modifier.fillMaxWidth().heightIn(min = 56.dp)) { Text("กลับไปแก้ไข") }
                    Call1669Outlined()
                } else {
                    Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                    Text("กำลังเข้ารหัสและส่ง...", style = MaterialTheme.typography.titleLarge)
                    Call1669Outlined()
                }
            }
        }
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
        Text("โทร 1669 (การแพทย์ฉุกเฉิน)", style = MaterialTheme.typography.titleMedium, color = ModeColors.User)
    }
}

@Composable
private fun NoLocationCard(hasSmsNumbers: Boolean, smsNote: String?, onSms: () -> Unit) {
    Column(Modifier.fillMaxWidth().background(ModeColors.User.copy(alpha = .12f), RoundedCornerShape(16.dp)).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("ไม่พบตำแหน่ง GPS — ผู้ช่วยเหลือจะหาคุณไม่เจอ", style = MaterialTheme.typography.titleMedium, color = ModeColors.User, fontWeight = FontWeight.Bold)
        val ctx = androidx.compose.ui.platform.LocalContext.current
        OutlinedButton({ if (com.example.floodrescue.ui.settings.isLocationServiceOn(ctx)) com.example.floodrescue.ui.settings.openAppPermissionSettings(ctx) else com.example.floodrescue.ui.settings.openLocationSettings(ctx) },
            Modifier.fillMaxWidth().heightIn(min = 56.dp), shape = RoundedCornerShape(14.dp)) {
            Text("เปิดตำแหน่ง / อนุญาตตำแหน่ง", style = MaterialTheme.typography.titleMedium)
        }
        Call1669Button()
        if (hasSmsNumbers) OutlinedButton(onSms, Modifier.fillMaxWidth().heightIn(min = 56.dp), shape = RoundedCornerShape(14.dp)) {
            Text("ส่ง SMS ถึงครอบครัว", style = MaterialTheme.typography.titleMedium)
        }
        smsNote?.let { Text(it, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold) }
    }
}

@Composable
private fun StepDots(step: Int) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        listOf("1 เล่าเหตุการณ์", "2 ตรวจก่อนส่ง", "3 ส่ง").forEachIndexed { i, label ->
            val on = i + 1 <= step
            Box(Modifier.weight(1f).background(if (on) ModeColors.User else MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(10.dp)).padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                Text(label, color = if (on) Color.White else MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}
