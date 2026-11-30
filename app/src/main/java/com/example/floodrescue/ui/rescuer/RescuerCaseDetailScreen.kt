package com.example.floodrescue.ui.rescuer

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
import androidx.compose.runtime.getValue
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
    val clip = LocalClipboardManager.current
    val casesFlow = remember { c.rescuer.cases() }
    val cases by casesFlow.collectAsState(initial = null)
    var running by remember { mutableStateOf(false) }
    var dialog by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val cs = cases?.firstOrNull { it.envelope.id == id }

    AppScreen("รายละเอียดเคส", onBack = { nav.popBackStack() }, headerColor = ModeColors.Rescuer) {
        if (cs == null) {
            Text(if (cases == null) "กำลังโหลด..." else "ไม่พบเคสนี้ อาจถูกปิดหรือหมดอายุแล้ว กลับไปที่รายการเคส")
            BigButton("กลับ", ModeColors.Rescuer) { nav.popBackStack() }
            return@AppScreen
        }
        val p = cs.payload
        val d = p.draft
        val col = Color(p.priority.colorHex)
        Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = col)) {
            Column(Modifier.padding(16.dp)) {
                Text(p.priority.labelTh, style = MaterialTheme.typography.titleLarge, color = Color.White)
                Text("คะแนน ${p.score} · ${peopleSummary(p)}", color = Color.White, style = MaterialTheme.typography.bodyLarge)
                Text("ระดับน้ำ: ${d.waterLabel.ifBlank { unk(d.water) }} · ${ago(p.createdAt)}", color = Color.White, style = MaterialTheme.typography.bodyLarge)
            }
        }
        if (p.incomplete) Text("ข้อมูลยังไม่ครบ ตรวจสอบหน้างานอีกครั้ง", color = ModeColors.Warn, style = MaterialTheme.typography.titleMedium)

        val coords = "%.5f, %.5f".format(p.navLat, p.navLng)
        val next = cs.myStatus.next()
        if (cs.myStatus != CaseStatus.SENT) Text("สถานะของฉัน: ${cs.myStatus.labelTh}", style = MaterialTheme.typography.titleMedium)
        if (next != null) {
            val label = when (next) { CaseStatus.ACCEPTED -> "รับเคส"; else -> next.labelTh }
            BigButton(if (running) "กำลังส่ง..." else label, ModeColors.Ok, enabled = !running) {
                scope.launch {
                    running = true; failed = false
                    try {
                        c.rescuer.updateStatus(cs, next)
                        if (next == CaseStatus.RESCUED) { Toast.makeText(ctx, "ปิดเคสแล้ว ขอบคุณที่ช่วยเหลือ", Toast.LENGTH_LONG).show(); nav.popBackStack() }
                    } catch (e: Exception) { failed = true }
                    running = false
                }
            }
            if (failed) Text("ส่งไม่สำเร็จ ตรวจเน็ตแล้วลองใหม่ (กดปุ่มด้านบนอีกครั้ง)", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyLarge)
        } else if (cs.myStatus == CaseStatus.RESCUED) Text("ช่วยเหลือสำเร็จแล้ว", color = ModeColors.Ok, style = MaterialTheme.typography.titleMedium)

        BigButton("นำทาง", ModeColors.Rescuer) { if (NavWarning.shown) navigateTo(ctx, p.navLat, p.navLng) else dialog = true }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton({ openInOtherMapApp(ctx, p.navLat, p.navLng) }, Modifier.weight(1f)) { Text("เปิดด้วยแอปอื่น", style = MaterialTheme.typography.bodyMedium) }
            OutlinedButton({
                clip.setText(AnnotatedString(coords)); Toast.makeText(ctx, "คัดลอกพิกัดแล้ว", Toast.LENGTH_SHORT).show()
            }, Modifier.weight(1f)) { Text("คัดลอกพิกัด", style = MaterialTheme.typography.bodyMedium) }
        }
        Text(if (p.hasGps) "พิกัด: $coords" else "ตำแหน่งโดยประมาณ ≈5 กม. (ผู้ขอไม่มี GPS) — $coords",
            style = MaterialTheme.typography.bodyMedium)

        // รายละเอียด
        val phone = p.profile["phone"]
        SectionTitle("ผู้ขอความช่วยเหลือ")
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("ชื่อ: ${p.profile["name"] ?: "ไม่ทราบ"}")
                Text("เบอร์: ${phone ?: "ไม่ทราบ"}")
                if (phone != null) OutlinedButton({ dial(ctx, phone) }) { Text("โทรหา") }
                Text("ข้อความ: ${p.note.ifBlank { "ไม่มี" }}")
            }
        }
        ExpandableCard("รายละเอียดสถานการณ์", "ผู้สูงอายุ ${unk(d.elders)} · เด็ก ${unk(d.children)} · ติดเตียง ${unk(d.bedridden)}") {
            Text("จำนวนคนทั้งหมด: ${unk(d.totalPeople)}${if (d.totalIsEstimate) " (ประมาณ)" else ""}")
            Text("ช่วยตัวเองไม่ได้: ${unk(d.cannotSelfHelp)}")
            Text("โรคประจำตัว: ${d.diseases.joinToString().ifBlank { "ไม่ทราบ" }}")
            Text("จุดสังเกต: ${d.landmark.ifBlank { p.profile["landmark"] ?: "ไม่ทราบ" }}")
            p.profile["address"]?.let { Text("ที่อยู่: $it") }
            p.profile["diseases"]?.let { Text("โรคประจำตัว (โปรไฟล์): $it") }
            p.profile["bloodType"]?.let { Text("กรุ๊ปเลือด: $it") }
            p.profile["medications"]?.let { Text("ยาที่ใช้: $it") }
        }
        ExpandableCard("อุปกรณ์ที่ควรเตรียม", "${p.equipment.size} รายการ") {
            if (p.equipment.isEmpty()) Text("ไม่ทราบ") else p.equipment.forEach { Text("• $it") }
        }
    }

    if (dialog) AlertDialog(
        onDismissRequest = { dialog = false },
        title = { Text("ก่อนนำทาง") },
        text = { Text("Google จะรู้พิกัดปลายทาง และ Google Maps ไม่รู้ว่าถนนไหนน้ำท่วม — ประเมินเส้นทางเองเสมอ") },
        confirmButton = { TextButton({ NavWarning.shown = true; dialog = false; cs?.let { navigateTo(ctx, it.payload.navLat, it.payload.navLng) } }) { Text("เข้าใจแล้ว นำทาง") } },
        dismissButton = { TextButton({ dialog = false }) { Text("ยกเลิก") } },
    )
}
