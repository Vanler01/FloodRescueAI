package com.example.floodrescue.ui.consent

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.example.floodrescue.domain.ConsentItem
import com.example.floodrescue.domain.POLICY_VERSION
import com.example.floodrescue.ui.common.AppScreen
import com.example.floodrescue.ui.common.BigButton
import com.example.floodrescue.ui.common.ExpandableCard
import com.example.floodrescue.ui.common.SectionTitle
import com.example.floodrescue.ui.common.appContainer
import com.example.floodrescue.ui.nav.Routes
import com.example.floodrescue.ui.nav.goClear
import com.example.floodrescue.ui.theme.ModeColors
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun fmt(at: Long): String = SimpleDateFormat("d MMM yyyy HH:mm", Locale.forLanguageTag("th-TH")).format(Date(at))

@Composable
fun MyConsentScreen(nav: NavController) {
    val c = appContainer()
    val scope = rememberCoroutineScope()
    val current by c.consent.current.collectAsState(initial = null)
    val history by c.consent.history.collectAsState(initial = emptyList())
    var confirmWithdraw by remember { mutableStateOf(false) }
    val rec = current

    AppScreen("ความยินยอมของฉัน", onBack = { nav.popBackStack() }, subtitle = "เปลี่ยนหรือถอนได้ตลอดเวลา", headerColor = ModeColors.User) {
        if (rec == null) {
            Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Text("ยังไม่มีการบันทึกความยินยอม กดปุ่มด้านล่างเพื่อเริ่มต้น", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(16.dp))
            }
            BigButton("ไปหน้ายินยอม") { nav.goClear(Routes.CONSENT) }
            return@AppScreen
        }
        Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("ให้ความยินยอมแล้ว ${rec.granted.size} จาก ${ConsentItem.entries.size} ข้อ", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text("นโยบายเวอร์ชัน ${rec.policyVersion}" + if (rec.policyVersion != POLICY_VERSION) " (ล้าสมัย — ปัจจุบัน $POLICY_VERSION)" else "", style = MaterialTheme.typography.bodyLarge)
                Text("บันทึกเมื่อ ${fmt(rec.at)}", style = MaterialTheme.typography.bodyLarge)
                Text("เลขใบรับ ${rec.receiptId.take(8)}", style = MaterialTheme.typography.bodyLarge)
                Text("ใบรับไม่มีชื่อ/เบอร์ ส่งเพื่อพิสูจน์ว่าคุณยินยอมอะไร", style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = .7f))
            }
        }
        Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("ข้อมูลที่ออกจากเครื่อง:", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text("• ตอนกด SOS เสมอ: พิกัด + สถานการณ์ แบบเข้ารหัส", style = MaterialTheme.typography.bodyMedium)
                val g = rec.granted
                if (ConsentItem.SHARE_NAME in g) Text("• ชื่อ (ตอน SOS)", style = MaterialTheme.typography.bodyMedium)
                if (ConsentItem.SHARE_PHONE in g) Text("• เบอร์โทร (ตอน SOS)", style = MaterialTheme.typography.bodyMedium)
                if (ConsentItem.SHARE_ADDRESS in g) Text("• ที่อยู่/จุดสังเกต (ตอน SOS)", style = MaterialTheme.typography.bodyMedium)
                if (ConsentItem.SHARE_HEALTH in g) Text("• ข้อมูลสุขภาพ (ตอน SOS)", style = MaterialTheme.typography.bodyMedium)
                Text(
                    when {
                        ConsentItem.AI_CLOUD_FULL in g -> "• AI บนคลาวด์: ส่งข้อความเต็ม (ไม่ส่งพิกัด)"
                        ConsentItem.AI_CLOUD_SCRUBBED in g -> "• AI บนคลาวด์: ส่งข้อความที่ลบข้อมูลส่วนตัวแล้ว (ไม่ส่งพิกัด)"
                        else -> "• AI บนคลาวด์: ไม่ส่งอะไร (ประมวลผลในเครื่อง)"
                    }, style = MaterialTheme.typography.bodyMedium)
                if (ConsentItem.FEEDBACK_CONTACT in g) Text("• ช่องทางติดต่อที่กรอก (แนบกับข้อเสนอแนะ)", style = MaterialTheme.typography.bodyMedium)
            }
        }
        SectionTitle("รายการความยินยอม")
        ConsentItem.entries.forEach { item ->
            val on = item in rec.granted || item.required
            val locked = item.required
            val blocked = item == ConsentItem.AI_CLOUD_FULL && ConsentItem.AI_CLOUD_SCRUBBED !in rec.granted
            Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).padding(end = 10.dp)) {
                        Text(item.title, style = MaterialTheme.typography.bodyLarge)
                        Text(item.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface.copy(alpha = .7f))
                        if (locked) Text("ถอนข้อนี้แล้วจะใช้ SOS ไม่ได้ — ใช้ปุ่มถอนทั้งหมดด้านล่าง", style = MaterialTheme.typography.bodySmall, color = ModeColors.Warn, fontWeight = FontWeight.Bold)
                        else if (blocked) Text("ต้องเปิดข้อ AI แบบลบข้อมูลส่วนตัวก่อน", style = MaterialTheme.typography.bodySmall, color = ModeColors.Warn)
                    }
                    Switch(checked = on, enabled = !locked && !blocked, onCheckedChange = { v ->
                        c.setConsentItem(item, v)
                        if (item == ConsentItem.AI_CLOUD_SCRUBBED && !v) c.setConsentItem(ConsentItem.AI_CLOUD_FULL, false)
                    })
                }
            }
        }
        ExpandableCard("ประวัติการเปลี่ยน", "${history.size} ครั้ง") {
            history.asReversed().forEach { h ->
                Text("${fmt(h.at)} · เวอร์ชัน ${h.policyVersion} · ${h.granted.size} ข้อ", style = MaterialTheme.typography.bodyMedium)
            }
        }
        BigButton("ถอนความยินยอมทั้งหมด", color = ModeColors.User) { confirmWithdraw = true }
    }

    if (confirmWithdraw) AlertDialog(
        onDismissRequest = { confirmWithdraw = false },
        title = { Text("ถอนความยินยอมทั้งหมด?") },
        text = { Text("คุณจะใช้แอปต่อไม่ได้จนกว่าจะให้ความยินยอมที่จำเป็นอีกครั้ง") },
        confirmButton = {
            TextButton(onClick = {
                confirmWithdraw = false
                scope.launch { c.consent.clear(); nav.goClear(Routes.CONSENT) }
            }) { Text("ถอนทั้งหมด", color = ModeColors.User) }
        },
        dismissButton = { TextButton(onClick = { confirmWithdraw = false }) { Text("ยกเลิก") } },
    )
}
