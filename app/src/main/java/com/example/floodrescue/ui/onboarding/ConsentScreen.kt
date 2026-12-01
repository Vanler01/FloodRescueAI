package com.example.floodrescue.ui.onboarding

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.example.floodrescue.domain.ConsentItem
import com.example.floodrescue.domain.POLICY_VERSION
import com.example.floodrescue.ui.common.AppScreen
import com.example.floodrescue.ui.common.BigButton
import com.example.floodrescue.ui.common.Call1669Button
import com.example.floodrescue.ui.common.SectionTitle
import com.example.floodrescue.ui.common.appContainer
import com.example.floodrescue.ui.nav.Routes
import com.example.floodrescue.ui.nav.goClear
import com.example.floodrescue.ui.theme.ModeColors

private val POLICY_POINTS = listOf(
    "ไม่แทนสายด่วน" to "แอปนี้ช่วยส่งคำขอความช่วยเหลือเท่านั้น หากอันตรายถึงชีวิตให้โทร 1669 ทันที",
    "ส่งอะไร ถึงใคร" to "พิกัดและข้อมูลสุขภาพ (เฉพาะที่คุณอนุญาต) ถูกเข้ารหัส แล้วส่งถึงผู้ช่วยเหลือใกล้คุณและครอบครัวที่คุณตั้งไว้",
    "เก็บนานแค่ไหน" to "เมื่อเคสจบหรือครบ 24 ชั่วโมงข้อมูลถูกลบ · คุณเลือกเก็บบันทึกปิดผนึก 90 วันได้",
    "ข้อมูลของฉันอยู่ในเครื่องเท่านั้น" to "ข้อมูลส่วนตัวเก็บในเครื่องคุณ จะแชร์ตอน SOS เฉพาะส่วนที่คุณอนุญาต",
    "สิ่งที่สัญญาไม่ได้" to "SMS ไม่เข้ารหัส · เซิร์ฟเวอร์เห็น IP เวลา และพื้นที่หยาบ ๆ · ผู้ช่วยเหลือแคปหน้าจอได้",
    "AI บนคลาวด์เฉพาะเมื่อยินยอม" to "ใช้ก็ต่อเมื่อคุณติ๊กยินยอม และไม่ส่งพิกัดไปให้ AI",
    "สิทธิ์ของคุณ" to "เปลี่ยนหรือถอนความยินยอมได้ตลอด · ใบรับความยินยอมไม่มีชื่อ · ร้องเรียนได้ที่ สคส.",
)

@Composable
fun ConsentScreen(nav: NavController) {
    val c = appContainer()
    val previous by c.consent.current.collectAsState(initial = null)
    var checkedNames by rememberSaveable { mutableStateOf(listOf<String>()) }
    var preloaded by rememberSaveable { mutableStateOf(false) }
    var scrolledToEnd by rememberSaveable { mutableStateOf(false) }
    val checked: Set<ConsentItem> = checkedNames.mapNotNull { n -> ConsentItem.entries.firstOrNull { it.name == n } }.toSet()
    fun setChecked(s: Set<ConsentItem>) { checkedNames = s.map { it.name } }

    val old = previous
    val policyChanged = old != null && old.policyVersion != POLICY_VERSION
    LaunchedEffect(old) {
        if (old != null && !preloaded) {
            preloaded = true
            if (old.policyVersion != POLICY_VERSION) setChecked(old.granted.filter { !it.required }.toSet())
        }
    }

    val policyScroll = rememberScrollState()
    LaunchedEffect(policyScroll.value, policyScroll.maxValue) {
        if (policyScroll.maxValue != Int.MAX_VALUE && policyScroll.value >= policyScroll.maxValue - 8) scrolledToEnd = true
    }

    val required = ConsentItem.entries.filter { it.required }
    val optional = ConsentItem.entries.filter { !it.required }
    val allRequired = required.all { it in checked }

    AppScreen("ความยินยอมของคุณ", onBack = null, subtitle = "อ่านสรุปนโยบายให้จบ แล้วเลือกสิ่งที่ยินยอม", headerColor = ModeColors.Rescuer) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Call1669Button()
            Text("อันตรายถึงชีวิต? โทรได้เลยโดยไม่ต้องยินยอม", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold)
        }
        if (policyChanged) {
            Card(colors = CardDefaults.cardColors(containerColor = ModeColors.Warn.copy(alpha = .18f)), shape = RoundedCornerShape(14.dp)) {
                Text("นโยบายมีการเปลี่ยนแปลง (เวอร์ชัน $POLICY_VERSION) กรุณาอ่านและยืนยันอีกครั้ง",
                    style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(14.dp))
            }
        }
        SectionTitle("ขั้นที่ 1 · อ่านสรุปนโยบาย 7 ข้อ")
        Column(
            Modifier.fillMaxWidth().height(300.dp)
                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = .5f), RoundedCornerShape(14.dp))
                .verticalScroll(policyScroll).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            POLICY_POINTS.forEachIndexed { i, (t, d) ->
                Column {
                    Text("${i + 1}. $t", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(d, style = MaterialTheme.typography.bodyLarge)
                }
            }
            Text("— จบสรุปนโยบาย —", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface.copy(alpha = .6f))
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (scrolledToEnd) "อ่านจบแล้ว เลือกข้อด้านล่างได้" else "เลื่อนอ่านให้ถึงท้ายสุดเพื่อปลดล็อกช่องติ๊ก",
                style = MaterialTheme.typography.bodyMedium,
                color = if (scrolledToEnd) ModeColors.Ok else ModeColors.Warn,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = { nav.navigate(Routes.doc("privacy")) }) { Text("อ่านฉบับเต็ม") }
        }

        SectionTitle("ขั้นที่ 2 · เลือกสิ่งที่ยินยอม")
        Text("จำเป็น", style = MaterialTheme.typography.titleSmall, color = ModeColors.User, fontWeight = FontWeight.Bold)
        required.forEach { item ->
            ConsentRow(item, item in checked, enabled = scrolledToEnd) { on -> setChecked(if (on) checked + item else checked - item) }
        }
        Text("เลือกได้ (ไม่ติ๊กก็ใช้แอปได้)", style = MaterialTheme.typography.titleSmall, color = ModeColors.Rescuer, fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(top = 8.dp))
        optional.forEach { item ->
            val locked = item == ConsentItem.AI_CLOUD_FULL && ConsentItem.AI_CLOUD_SCRUBBED !in checked
            ConsentRow(item, item in checked, enabled = scrolledToEnd && !locked,
                note = if (locked) "ต้องติ๊กข้อ AI แบบลบข้อมูลส่วนตัวก่อน" else null) { on ->
                var next = if (on) checked + item else checked - item
                if (item == ConsentItem.AI_CLOUD_SCRUBBED && !on) next = next - ConsentItem.AI_CLOUD_FULL
                setChecked(next)
            }
        }

        Spacer(Modifier.size(8.dp))
        OutlinedButton(
            onClick = { setChecked(checked + required) }, enabled = scrolledToEnd,
            modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp), shape = RoundedCornerShape(14.dp),
        ) { Text("ยอมรับที่จำเป็นทั้งหมด", style = MaterialTheme.typography.titleMedium) }
        BigButton("ยืนยัน", color = ModeColors.Ok, enabled = scrolledToEnd && allRequired) {
            c.recordConsent(checked)
            nav.goClear(Routes.PERMISSIONS)
        }
        if (!allRequired) Text("ต้องติ๊กข้อ \"จำเป็น\" ให้ครบก่อนจึงจะยืนยันได้", style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = .7f))
    }
}

@Composable
private fun ConsentRow(item: ConsentItem, checked: Boolean, enabled: Boolean, note: String? = null, onChange: (Boolean) -> Unit) {
    var open by rememberSaveable(item.name) { mutableStateOf(false) }
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = checked, onCheckedChange = onChange, enabled = enabled)
                Text(item.title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f)
                    .clickable(enabled = enabled) { onChange(!checked) }.padding(vertical = 8.dp))
                TextButton(onClick = { open = !open }) { Text(if (open) "ย่อ" else "รายละเอียด") }
            }
            if (open) Text(item.detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface.copy(alpha = .75f),
                modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 8.dp))
            if (note != null) Text(note, style = MaterialTheme.typography.bodySmall, color = ModeColors.Warn, modifier = Modifier.padding(start = 12.dp, bottom = 6.dp))
        }
    }
}
