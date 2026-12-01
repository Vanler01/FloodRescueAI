package com.example.floodrescue.ui.user

import com.example.floodrescue.ui.common.Lang
import androidx.compose.ui.res.stringResource
import com.example.floodrescue.R
import androidx.compose.foundation.layout.heightIn

import com.example.floodrescue.data.CaseStatus

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.navigation.NavController
import com.example.floodrescue.data.FamilyAlert
import com.example.floodrescue.data.crypto.CryptoBox
import com.example.floodrescue.data.crypto.RecipientKey
import com.example.floodrescue.data.store.FamilyContact
import com.example.floodrescue.ui.common.AppScreen
import com.example.floodrescue.ui.common.BigButton
import com.example.floodrescue.ui.common.ExpandableCard
import com.example.floodrescue.ui.common.appContainer
import com.example.floodrescue.ui.common.openUrl
import com.example.floodrescue.ui.theme.ModeColors
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** สร้าง QR เป็น Bitmap (ขาวดำ) — null ถ้าเนื้อหายาวเกิน */
internal fun familyQrBitmap(text: String, size: Int = 640): Bitmap? = runCatching {
    val m = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, size, size, mapOf(EncodeHintType.MARGIN to 1))
    val px = IntArray(size * size) { i -> if (m.get(i % size, i / size)) 0xFF000000.toInt() else 0xFFFFFFFF.toInt() }
    Bitmap.createBitmap(px, size, size, Bitmap.Config.ARGB_8888)
}.getOrNull()

/**
 * QR ครอบครัว 2 แบบ: ลิงก์เว็บ https://<project>.web.app/#pair=<keyId>.<pub แบบ base64url>
 * (กล้อง iPhone/iPad สแกนแล้วเปิดเว็บแอปได้เลย) หรือแบบเก่า "keyId|pub" · ผิดรูปแบบ = null
 */
internal fun parseFamilyQr(raw: String?): Pair<String, String>? {
    val t = raw?.trim() ?: return null
    if ("#pair=" in t) {
        val v = t.substringAfter("#pair=").substringBefore("&")
        val id = v.substringBefore(".", ""); val pubUrl = v.substringAfter(".", "")
        if (id.isEmpty() || pubUrl.isEmpty()) return null
        val pub = pubUrl.replace('-', '+').replace('_', '/').let { it + "=".repeat((4 - it.length % 4) % 4) }
        return id to pub
    }
    val parts = t.split("|")
    if (parts.size != 2) return null
    val id = parts[0].trim(); val pub = parts[1].trim()
    return if (id.isNotEmpty() && pub.isNotEmpty()) id to pub else null
}

/** ข้อความใน QR ของฉัน: มีเว็บ = ลิงก์ (สแกนได้ทั้ง Android และ iPhone) · ไม่มี = แบบเก่า */
internal fun pairQrText(base: String?, keyId: String, pub: String): String =
    if (base == null) "$keyId|$pub"
    else "$base/#pair=$keyId." + pub.replace('+', '-').replace('/', '_').trimEnd('=')

internal fun validSmsNumber(s: String): Boolean = s.length in 9..15 && s.all { it.isDigit() || it == '+' || it == '-' }

private fun fmtTime(at: Long) = SimpleDateFormat("d MMM HH:mm", Locale.forLanguageTag("th-TH")).format(Date(at))

@Composable
fun FamilyScreen(nav: NavController) {
    val c = appContainer()
    val ctx = LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val contacts by c.family.contacts.collectAsState(initial = emptyList())
    val allAlerts by remember { c.familyService.inbox() }.collectAsState(initial = emptyList())
    val acked by c.family.acked.collectAsState(initial = emptySet())
    val alerts = allAlerts.filter { it.envelope.id !in acked }
    val myKey = c.familyService.myKey
    val qr = remember(myKey.keyId) { familyQrBitmap(pairQrText(c.webBaseUrl, myKey.keyId, myKey.pub)) }

    var error by remember { mutableStateOf<String?>(null) }
    var pending by remember { mutableStateOf<Pair<String, String>?>(null) }   // keyId to pub รอตั้งชื่อ
    var label by remember { mutableStateOf("") }
    var smsNumber by remember { mutableStateOf("") }
    var smsLabel by remember { mutableStateOf("") }
    var smsError by remember { mutableStateOf<String?>(null) }

    fun saveList(list: List<FamilyContact>) { scope.launch { c.family.save(list) } }

    val scanLauncher = rememberLauncherForActivityResult(ScanContract()) { res ->
        val text = res.contents ?: return@rememberLauncherForActivityResult   // ผู้ใช้ยกเลิก
        val kp = parseFamilyQr(text)
        if (kp == null) error = ctx.getString(R.string.u_family_qr_bad)
        else if (!CryptoBox.isValidKey(RecipientKey(kp.first, kp.second))) error = ctx.getString(R.string.u_family_qr_bad2)
        else { error = null; pending = kp; label = "" }
    }
    fun startScan() {
        scanLauncher.launch(ScanOptions().setDesiredBarcodeFormats(ScanOptions.QR_CODE)
            .setPrompt(ctx.getString(R.string.u_family_scan_prompt)).setBeepEnabled(false).setOrientationLocked(true))
    }
    val camPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) startScan() else error = ctx.getString(R.string.u_family_cam_denied)
    }
    val smsPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        smsError = if (ok) null else ctx.getString(R.string.u_family_sms_denied)
    }

    val paired = contacts.filter { it.keyId != null && it.pub != null }
    val sms = contacts.filter { it.smsNumber != null }

    AppScreen(stringResource(R.string.u_family_title), onBack = { nav.popBackStack() }, headerColor = ModeColors.User,
        subtitle = stringResource(R.string.u_family_subtitle)) {

        ExpandableCard(stringResource(R.string.u_family_sms_card), if (sms.isEmpty()) stringResource(R.string.u_family_sms_none) else stringResource(R.string.u_family_sms_count, sms.size)) {
            Card(colors = CardDefaults.cardColors(containerColor = Color(0xFFFFF3E0)), shape = RoundedCornerShape(12.dp)) {
                Text(stringResource(R.string.u_family_sms_warn), Modifier.padding(12.dp), color = Color(0xFFB45309), style = MaterialTheme.typography.titleSmall)
            }
            OutlinedTextField(smsLabel, { smsLabel = it.take(40) }, label = { Text(stringResource(R.string.u_family_sms_name)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(smsNumber, { smsNumber = it.take(15) }, label = { Text(stringResource(R.string.u_family_phone)) }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), modifier = Modifier.fillMaxWidth())
            smsError?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
            BigButton(stringResource(R.string.u_family_sms_add), ModeColors.User) {
                val n = smsNumber.trim()
                if (smsLabel.isBlank()) smsError = ctx.getString(R.string.u_family_name_required)
                else if (!validSmsNumber(n)) smsError = ctx.getString(R.string.u_family_sms_invalid)
                else {
                    smsError = null
                    saveList(contacts + FamilyContact(smsLabel.trim(), smsNumber = n))
                    smsLabel = ""; smsNumber = ""
                    if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.SEND_SMS) != PackageManager.PERMISSION_GRANTED)
                        smsPerm.launch(Manifest.permission.SEND_SMS)
                }
            }
            sms.forEach { ct -> ContactRow(ct.label, ct.smsNumber ?: "", onDelete = { saveList(contacts - ct) }) }
        }

        ExpandableCard(stringResource(R.string.u_family_pair_card), if (paired.isEmpty()) stringResource(R.string.u_family_pair_none) else stringResource(R.string.u_family_pair_count, paired.size), initiallyOpen = true) {
            Text(stringResource(R.string.u_family_pair_help), style = MaterialTheme.typography.bodyMedium)
            if (qr != null) Image(qr.asImageBitmap(), contentDescription = stringResource(R.string.u_family_qr_desc),
                modifier = Modifier.size(240.dp).background(Color.White).padding(6.dp).align(androidx.compose.ui.Alignment.CenterHorizontally))
            else Text(stringResource(R.string.u_family_qr_fail), color = MaterialTheme.colorScheme.error)
            Text(stringResource(R.string.u_family_qr_caption), style = MaterialTheme.typography.bodySmall)
            BigButton(stringResource(R.string.u_family_scan_btn), ModeColors.User) {
                if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) startScan()
                else camPerm.launch(Manifest.permission.CAMERA)
            }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
            paired.forEach { ct ->
                ContactRow(ct.label, stringResource(R.string.u_family_encrypted), onDelete = { saveList(contacts - ct) })
            }
        }

        ExpandableCard(stringResource(R.string.u_family_alerts_card), if (alerts.isEmpty()) stringResource(R.string.u_family_alerts_none) else stringResource(R.string.u_family_alerts_count, alerts.size), initiallyOpen = alerts.isNotEmpty()) {
            if (alerts.isEmpty()) Text(stringResource(R.string.u_family_alerts_hint), style = MaterialTheme.typography.bodyMedium)
            alerts.forEach { a -> AlertCard(a, onAck = { scope.launch { c.family.ack(a.envelope.id) } }) }
        }
    }

    pending?.let { kp ->
        AlertDialog(
            onDismissRequest = { pending = null },
            title = { Text(stringResource(R.string.u_family_pair_who)) },
            text = { OutlinedTextField(label, { label = it.take(40) }, label = { Text(stringResource(R.string.u_family_pair_name)) }, singleLine = true) },
            confirmButton = {
                TextButton(enabled = label.isNotBlank(), onClick = {
                    saveList(contacts.filterNot { it.keyId == kp.first } + FamilyContact(label.trim(), kp.first, kp.second))
                    pending = null
                }) { Text(stringResource(R.string.common_save)) }
            },
            dismissButton = { TextButton({ pending = null }) { Text(stringResource(R.string.common_cancel)) } },
        )
    }
}

@Composable
private fun ContactRow(name: String, detail: String, onDelete: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.titleMedium)
            Text(detail, style = MaterialTheme.typography.bodyMedium)
        }
        IconButton(onDelete) { Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.u_family_delete_desc, name)) }
    }
}

@Composable
private fun AlertCard(a: FamilyAlert, onAck: () -> Unit) {
    val ctx = LocalContext.current
    val p = a.payload
    val col = Color(p.priority.colorHex)
    Card(shape = RoundedCornerShape(12.dp), colors = CardDefaults.cardColors(containerColor = col.copy(alpha = .10f))) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(Lang.prio(ctx, p.priority), color = col, style = MaterialTheme.typography.titleMedium)
            Text(fmtTime(p.createdAt), style = MaterialTheme.typography.bodyMedium)
            if (p.note.isNotBlank()) Text(p.note, style = MaterialTheme.typography.bodyMedium)
            if (p.hasGps) TextButton({ openUrl(ctx, "https://www.google.com/maps/search/?api=1&query=${p.lat},${p.lng}") }) { Text(stringResource(R.string.u_family_open_map)) }
            else Text(stringResource(R.string.u_family_no_gps), style = MaterialTheme.typography.bodySmall)
            val lastNow = a.statuses.maxByOrNull { it.at }?.status
            if (lastNow == CaseStatus.EN_ROUTE) {
                val fs = appContainer().familyService
                val tr by remember(a.envelope.id) { fs.track(a.envelope.id) }.collectAsState(initial = null)
                TrackCard(a.envelope.id, tr, p.lat, p.lng)
            }
            if (a.statuses.isEmpty()) Text(stringResource(R.string.u_family_status_waiting), style = MaterialTheme.typography.bodyMedium)
            a.statuses.sortedBy { it.at }.forEach { Text("${fmtTime(it.at)} · ${Lang.status(ctx, it.status)}", style = MaterialTheme.typography.bodyMedium) }
            // v0.3.0 ข้อ a: ญาติปิดเคสแล้ว → เห็นสถานะสุดท้าย + ป้าย จบแล้ว · กดรับทราบ = ซ่อนในเครื่องนี้
            val last = a.statuses.maxByOrNull { it.at }?.status
            if (last == CaseStatus.RESCUED || last == CaseStatus.CANCELLED) {
                Text(stringResource(R.string.u_family_done_badge), color = Color(0xFF2E7D32), fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                TextButton(onAck, Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.u_family_ack)) }
            }
        }
    }
}
