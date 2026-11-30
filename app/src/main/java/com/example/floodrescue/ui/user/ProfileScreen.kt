package com.example.floodrescue.ui.user

import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.example.floodrescue.domain.ConsentItem
import com.example.floodrescue.domain.Profile
import com.example.floodrescue.ui.common.AppScreen
import com.example.floodrescue.ui.common.BigButton
import com.example.floodrescue.ui.common.ExpandableCard
import com.example.floodrescue.ui.common.appContainer
import com.example.floodrescue.ui.theme.ModeColors
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

@Composable
fun ProfileScreen(nav: NavController) {
    val c = appContainer()
    val scope = rememberCoroutineScope()
    val red = ModeColors.User
    var p by remember { mutableStateOf(Profile()) }
    var loaded by remember { mutableStateOf(false) }
    var saved by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val consent by c.consent.current.collectAsState(initial = null)

    LaunchedEffect(Unit) { p = c.profiles.profile.first(); loaded = true }
    fun edit(f: (Profile) -> Profile) { p = f(p); saved = false }

    @Composable
    fun ShareSwitch(item: ConsentItem, label: String) {
        val on = consent?.granted?.contains(item) == true
        // แตะได้ทั้งแถว (ข้อความ + สวิตช์) — เป้าใหญ่ กดง่ายตอนรีบ
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(on, enabled = consent != null) { v -> c.setConsentItem(item, v) }, verticalAlignment = Alignment.CenterVertically) {
            Text("แชร์$label กับผู้ช่วยเหลือตอน SOS: ${if (on) "เปิด" else "ปิด"}", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            Switch(on, null, enabled = consent != null)
        }
    }

    @Composable
    fun Stepper(label: String, value: Int?, onChange: (Int?) -> Unit) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("$label: ${value?.toString() ?: "ไม่ทราบ"}", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
            FilledTonalButton({ onChange(((value ?: 0) - 1).coerceAtLeast(0)) }, Modifier.size(48.dp), contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)) { Text("−") }
            Text("  ")
            FilledTonalButton({ onChange(((value ?: 0) + 1).coerceAtMost(50)) }, Modifier.size(48.dp), contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)) { Text("+") }
        }
    }

    AppScreen("ข้อมูลของฉัน", onBack = { nav.popBackStack() }, subtitle = "เก็บในเครื่องนี้เท่านั้น", headerColor = red) {
        Text("เก็บในเครื่องนี้เท่านั้น เข้ารหัส ไม่ส่งขึ้นเซิร์ฟเวอร์ จนกว่าคุณจะกด SOS และอนุญาตให้แชร์", style = MaterialTheme.typography.bodyMedium)
        if (!loaded) { Text("กำลังโหลด..."); return@AppScreen }

        ExpandableCard("ข้อมูลติดต่อ", if (p.name.isBlank() && p.phone.isBlank()) "ยังไม่ได้กรอก" else "กรอกแล้ว") {
            OutlinedTextField(p.name, { v -> edit { it.copy(name = v.take(80)) } }, Modifier.fillMaxWidth(), label = { Text("ชื่อ") }, singleLine = true)
            OutlinedTextField(p.phone, { v -> edit { it.copy(phone = v.filter { ch -> ch.isDigit() || ch == '+' || ch == '-' }.take(20)) } }, Modifier.fillMaxWidth(),
                label = { Text("เบอร์โทร") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone))
            ShareSwitch(ConsentItem.SHARE_NAME, "ชื่อ")
            ShareSwitch(ConsentItem.SHARE_PHONE, "เบอร์โทร")
        }
        ExpandableCard("ที่อยู่ & จุดสังเกต", if (p.address.isBlank() && p.landmark.isBlank()) "ยังไม่ได้กรอก" else "กรอกแล้ว") {
            OutlinedTextField(p.address, { v -> edit { it.copy(address = v.take(200)) } }, Modifier.fillMaxWidth(), label = { Text("ที่อยู่") })
            OutlinedTextField(p.landmark, { v -> edit { it.copy(landmark = v.take(120)) } }, Modifier.fillMaxWidth(), label = { Text("จุดสังเกต เช่น ตรงข้ามวัด") })
            ShareSwitch(ConsentItem.SHARE_ADDRESS, "ที่อยู่/จุดสังเกต")
        }
        ExpandableCard("คนในบ้าน", "ทั้งหมด ${p.householdTotal?.toString() ?: "ไม่ทราบ"} คน") {
            Stepper("จำนวนทั้งหมด", p.householdTotal) { v -> edit { it.copy(householdTotal = v) } }
            Stepper("ผู้สูงอายุ", p.elders) { v -> edit { it.copy(elders = v) } }
            Stepper("เด็ก", p.children) { v -> edit { it.copy(children = v) } }
            Stepper("ติดเตียง", p.bedridden) { v -> edit { it.copy(bedridden = v) } }
            Text("ตัวเลขนี้ใช้ช่วยประเมินความเร่งด่วนเมื่อกด SOS ถ้าคุณไม่ได้พูดถึง", style = MaterialTheme.typography.bodyMedium)
        }
        ExpandableCard("สุขภาพ", if (p.diseases.isBlank() && p.medications.isBlank() && p.bloodType.isBlank()) "ยังไม่ได้กรอก" else "กรอกแล้ว") {
            OutlinedTextField(p.diseases, { v -> edit { it.copy(diseases = v.take(200)) } }, Modifier.fillMaxWidth(), label = { Text("โรคประจำตัว") })
            var menu by remember { mutableStateOf(false) }
            Text("กรุ๊ปเลือด", style = MaterialTheme.typography.bodyMedium)
            OutlinedButton({ menu = true }, Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(p.bloodType.ifBlank { "ไม่ทราบ" }) }
            DropdownMenu(menu, { menu = false }) {
                listOf("A", "B", "AB", "O", "ไม่ทราบ").forEach { b ->
                    DropdownMenuItem({ Text(b) }, { edit { it.copy(bloodType = if (b == "ไม่ทราบ") "" else b) }; menu = false })
                }
            }
            OutlinedTextField(p.medications, { v -> edit { it.copy(medications = v.take(200)) } }, Modifier.fillMaxWidth(), label = { Text("ยาที่ใช้") })
            ShareSwitch(ConsentItem.SHARE_HEALTH, "ข้อมูลสุขภาพ")
            Text("ข้อมูลสุขภาพเป็นข้อมูลอ่อนไหว แชร์เฉพาะเมื่อคุณเปิดสวิตช์นี้", style = MaterialTheme.typography.bodyMedium)
        }

        BigButton(if (saved) "บันทึกแล้ว" else "บันทึก", red) { scope.launch { c.profiles.save(p); saved = true } }
        OutlinedButton({ confirmDelete = true }, Modifier.fillMaxWidth().heightIn(min = 56.dp)) { Text("ลบข้อมูลของฉัน", color = red) }
    }

    if (confirmDelete) AlertDialog(
        onDismissRequest = { confirmDelete = false },
        title = { Text("ลบข้อมูลของฉันทั้งหมด?") },
        text = { Text("ข้อมูลในหน้านี้จะถูกลบออกจากเครื่อง และกู้คืนไม่ได้") },
        confirmButton = { TextButton({ confirmDelete = false; scope.launch { c.profiles.clear(); p = Profile(); saved = false } }) { Text("ลบ", color = red) } },
        dismissButton = { TextButton({ confirmDelete = false }) { Text("ไม่ลบ") } },
    )
}
