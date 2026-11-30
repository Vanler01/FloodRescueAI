package com.example.floodrescue.ui.user

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.example.floodrescue.ui.common.AppScreen
import com.example.floodrescue.ui.common.BigButton
import com.example.floodrescue.ui.common.ExpandableCard
import com.example.floodrescue.ui.common.SectionTitle
import com.example.floodrescue.ui.common.appContainer
import com.example.floodrescue.ui.common.dial
import com.example.floodrescue.ui.theme.ModeColors
import kotlinx.coroutines.launch

private data class Hotline(val number: String, val name: String, val note: String)

private val hotlines = listOf(
    Hotline("1669", "การแพทย์ฉุกเฉิน", "ป่วยหนัก บาดเจ็บ หมดสติ"),
    Hotline("1784", "ศูนย์ ปภ.", "แจ้งภัยพิบัติ น้ำท่วม ขอความช่วยเหลือ"),
    Hotline("191", "เหตุด่วนเหตุร้าย", "ตำรวจ"),
    Hotline("199", "ดับเพลิง/กู้ภัย", "ไฟไหม้ ติดอยู่ในที่อันตราย"),
    Hotline("1146", "กรมทางหลวงชนบท", "สภาพเส้นทาง ถนนน้ำท่วม"),
)

private val checklistItems = listOf(
    "ยาประจำตัว 7 วัน", "เอกสารสำคัญใส่ถุงกันน้ำ", "ไฟฉาย + ถ่านสำรอง", "พาวเวอร์แบงก์ชาร์จเต็ม",
    "น้ำดื่ม 3 วัน", "อาหารแห้ง", "นกหวีด", "เสื้อชูชีพ", "ย้ายของขึ้นที่สูง",
    "รู้ตำแหน่งเบรกเกอร์ (ปิดเมื่อน้ำเข้า)", "จุดนัดพบครอบครัว", "บันทึกเบอร์ฉุกเฉินไว้ในเครื่อง", "ชุดปฐมพยาบาล", "เงินสดสำรอง",
)

private val tips = listOf(
    "ตัดไฟ: ปิดเบรกเกอร์ก่อนน้ำเข้าบ้าน อย่าแตะปลั๊ก/สายไฟขณะเปียก",
    "ขึ้นที่สูง: ย้ายคนและของสำคัญขึ้นชั้นบนหรือหลังคาที่มั่นคง",
    "อย่าเดินลุยน้ำไหลแรง: น้ำสูงเพียงเข่าก็พัดล้มได้",
    "ระวังไฟดูดจากเสาไฟ/สายไฟที่จมน้ำ",
    "ระวังสัตว์มีพิษ เช่น งู ตะขาบ ที่หนีน้ำเข้าบ้าน",
    "ห้ามขับรถผ่านน้ำท่วมขัง ถ้าไม่รู้ความลึก",
    "ติดตามประกาศจากหน่วยงานทางการ ปภ. กรมอุตุฯ",
    "แจ้งครอบครัวว่าคุณอยู่ที่ไหน และเก็บโทรศัพท์ให้แบตเตอรี่เหลือมากที่สุด",
    "ถ้าอันตรายถึงชีวิต โทร 1669 หรือกด SOS ในแอป",
)

@Composable
fun EmergencyScreen(nav: NavController) {
    val c = appContainer()
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val done by c.settings.checklist.collectAsState(initial = emptySet())
    val doneCount = checklistItems.count { it in done }

    AppScreen("เบอร์ฉุกเฉิน & เตรียมรับน้ำท่วม", onBack = { nav.popBackStack() }, headerColor = ModeColors.User,
        subtitle = "กดเพื่อเปิดหน้าโทร แล้วกดโทรอีกครั้ง") {
        hotlines.forEach { h ->
            Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    androidx.compose.foundation.layout.Column(Modifier.weight(1f)) {
                        Text("${h.number}  ${h.name}", style = MaterialTheme.typography.titleMedium)
                        Text(h.note, style = MaterialTheme.typography.bodyMedium)
                    }
                    androidx.compose.material3.Button({ dial(ctx, h.number) }, Modifier.heightIn(min = 52.dp), shape = RoundedCornerShape(12.dp),
                        colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = ModeColors.User)) { Text("โทร") }
                }
            }
        }

        SectionTitle("เตรียมรับน้ำท่วม")
        ExpandableCard("รายการเตรียมของ", "เตรียมแล้ว $doneCount/${checklistItems.size}", initiallyOpen = true) {
            checklistItems.forEach { item ->
                val checked = item in done
                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable {
                    scope.launch { c.settings.toggleChecklist(item, on = !checked) }
                }, verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked, onCheckedChange = null)
                    Text(item, Modifier.padding(start = 10.dp), style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
        ExpandableCard("เมื่อน้ำมา ทำอย่างไร", "${tips.size} ข้อควรทำ") {
            tips.forEach { Text("• $it", style = MaterialTheme.typography.bodyLarge) }
        }
        BigButton("ขอความช่วยเหลือ (SOS)", ModeColors.User) { nav.navigate(com.example.floodrescue.ui.nav.Routes.SOS) }
    }
}
