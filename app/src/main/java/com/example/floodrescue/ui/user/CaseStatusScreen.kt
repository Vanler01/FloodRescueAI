package com.example.floodrescue.ui.user

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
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

@Composable
fun CaseStatusScreen(nav: NavController) {
    val ctx = LocalContext.current
    val c = appContainer()
    val scope = rememberCoroutineScope()
    val red = ModeColors.User
    val active by c.incidents.active.collectAsState()
    val statuses by remember { c.incidents.statuses() }.collectAsState(initial = emptyList<StatusUpdate>())
    var added by remember { mutableIntStateOf(0) }
    var confirmCancel by remember { mutableStateOf(false) }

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

    AppScreen("สถานะเคสของฉัน", onBack = { nav.popBackStack() }, headerColor = red) {
        val a = active
        if (a == null) {
            SosSession.cancelNote?.let { Text(it, style = MaterialTheme.typography.bodyLarge, color = ModeColors.Warn, fontWeight = FontWeight.Bold) }
            Text("ตอนนี้ไม่มีเคสที่กำลังดำเนินการ", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text("ถ้าต้องการความช่วยเหลือ กดปุ่มด้านล่างได้เลย", style = MaterialTheme.typography.bodyLarge)
            BigButton("SOS ขอความช่วยเหลือ", red) { nav.navigate(Routes.SOS) }
            Call1669Button()
            return@AppScreen
        }
        val sorted = statuses.sortedBy { it.at }
        val latest = sorted.lastOrNull()?.status ?: CaseStatus.SENT
        val pc = if (latest == CaseStatus.RESCUED) ModeColors.Ok else Color(a.payload.priority.colorHex)

        Box(Modifier.fillMaxWidth().background(pc, RoundedCornerShape(18.dp)).padding(18.dp)) {
            Column {
                Text(latest.labelTh, style = MaterialTheme.typography.headlineMedium, color = Color.White, fontWeight = FontWeight.Bold)
                Text(a.payload.priority.labelTh + " · ส่งเมื่อ " + hhmm(a.createdAt), color = Color.White, style = MaterialTheme.typography.bodyLarge)
            }
        }
        Text(
            "ส่งถึง: ผู้ช่วยเหลือ ${a.rescuerCount} คน · ครอบครัว ${a.familyCount}" + if (a.archived) " · บันทึกปิดผนึก" else "",
            style = MaterialTheme.typography.bodyLarge,
        )
        SosSession.smsNote?.let { Text(it, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold) }
        SosSession.cancelNote?.let { Text(it, style = MaterialTheme.typography.bodyLarge, color = ModeColors.Warn, fontWeight = FontWeight.Bold) }
        if (added > 0) Text("เพิ่มผู้ช่วยเหลือแล้ว $added คน", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)

        if (a.rescuerCount == 0 && sorted.isEmpty()) {
            Column(Modifier.fillMaxWidth().background(red.copy(alpha = .12f), RoundedCornerShape(16.dp)).padding(16.dp)) {
                Text("ยังไม่มีผู้ช่วยเหลือในพื้นที่", style = MaterialTheme.typography.titleMedium, color = red, fontWeight = FontWeight.Bold)
                Text("แอปจะคอยหาเพิ่มขณะเปิดหน้านี้ ถ้าอันตรายถึงชีวิตให้โทรทันที", style = MaterialTheme.typography.bodyMedium)
                Box(Modifier.padding(top = 8.dp)) { Call1669Button() }
            }
        }

        if (latest == CaseStatus.RESCUED) {
            Column(Modifier.fillMaxWidth().background(ModeColors.Ok.copy(alpha = .15f), RoundedCornerShape(16.dp)).padding(16.dp)) {
                Text("ได้รับความช่วยเหลือแล้ว", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text("ปิดเคสเพื่อลบข้อมูลคำขอออกจากเครื่อง", style = MaterialTheme.typography.bodyMedium)
            }
            BigButton("ปิดเคส", ModeColors.Ok) { c.incidents.finish() }
        } else if (latest == CaseStatus.CANCELLED) {
            BigButton("ปิดเคส", red) { c.incidents.finish() }
        }

        ExpandableCard("ความคืบหน้า", if (sorted.isEmpty()) "ยังไม่มีการอัปเดต" else "${sorted.size} รายการ", initiallyOpen = true) {
            Text("${hhmm(a.createdAt)}  ส่งคำขอแล้ว")
            sorted.forEach { s -> Text("${hhmm(s.at)}  ${s.status.labelTh}") }
        }

        SectionTitle("ตัวเลือก")
        OutlinedButton({
            val where = if (a.payload.lat != null && a.payload.lng != null) " https://maps.google.com/?q=${a.payload.lat},${a.payload.lng}" else ""
            shareText(ctx, "[FloodRescue] ขอความช่วยเหลือ ระดับ: ${a.payload.priority.labelTh}$where เวลา ${hhmm(a.createdAt)}")
        }, Modifier.fillMaxWidth().heightIn(min = 56.dp), shape = RoundedCornerShape(14.dp)) { Text("แชร์ให้คนอื่น", style = MaterialTheme.typography.titleMedium) }
        if (latest != CaseStatus.RESCUED && latest != CaseStatus.CANCELLED)
            OutlinedButton({ confirmCancel = true }, Modifier.fillMaxWidth().heightIn(min = 56.dp), shape = RoundedCornerShape(14.dp)) {
                Text("ยกเลิกเคส", style = MaterialTheme.typography.titleMedium, color = red)
            }
        Call1669Button()
    }

    if (confirmCancel) AlertDialog(
        onDismissRequest = { confirmCancel = false },
        title = { Text("ยกเลิกเคสนี้?") },
        text = { Text("ผู้ช่วยเหลือจะได้รับแจ้งว่าคุณไม่ต้องการความช่วยเหลือแล้ว") },
        confirmButton = { TextButton({ confirmCancel = false; scope.launch { val ok = try { c.incidents.cancel() } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { false }; if (!ok) SosSession.cancelNote = "ปิดเคสในเครื่องแล้ว แต่ยังแจ้งเซิร์ฟเวอร์ไม่ได้ (ไม่มีเน็ต)" } }) { Text("ยกเลิกเคส", color = red) } },
        dismissButton = { TextButton({ confirmCancel = false }) { Text("ไม่ยกเลิก") } },
    )
}
