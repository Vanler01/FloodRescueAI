package com.example.floodrescue.ui.rescuer

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Card
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.example.floodrescue.data.backend.BackendMode
import com.example.floodrescue.data.store.RescuerProfile
import com.example.floodrescue.ui.common.AppScreen
import com.example.floodrescue.ui.common.BigButton
import com.example.floodrescue.ui.common.appContainer
import com.example.floodrescue.ui.theme.ModeColors
import kotlinx.coroutines.launch

@Composable
fun RescuerProfileScreen(nav: NavController) {
    val c = appContainer()
    val scope = rememberCoroutineScope()
    val clip = LocalClipboardManager.current
    val saved by c.profiles.rescuerProfile.collectAsState(initial = RescuerProfile())
    var name by remember { mutableStateOf("") }
    var unit by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var loaded by remember { mutableStateOf(false) }
    var done by remember { mutableStateOf(false) }
    LaunchedEffect(saved) { if (!loaded) { name = saved.name; unit = saved.unit; phone = saved.phone; loaded = true } }
    AppScreen("ข้อมูลผู้ช่วยเหลือ", onBack = { nav.popBackStack() }, subtitle = "เก็บในเครื่องนี้เท่านั้น", headerColor = ModeColors.Rescuer) {
        OutlinedTextField(name, { name = it; done = false }, label = { Text("ชื่อ") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(unit, { unit = it; done = false }, label = { Text("หน่วยงาน/ทีม") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(phone, { phone = it; done = false }, label = { Text("เบอร์โทร") }, singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), modifier = Modifier.fillMaxWidth())
        BigButton(if (done) "บันทึกแล้ว" else "บันทึก", ModeColors.Rescuer) {
            scope.launch { c.profiles.saveRescuer(RescuerProfile(name.trim(), unit.trim(), phone.trim())); done = true }
        }
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                Text("รหัสกุญแจของฉัน", style = MaterialTheme.typography.titleMedium)
                Text(c.rescuer.keyId, style = MaterialTheme.typography.bodyLarge)
                Text("ส่งรหัสนี้ให้ผู้ดูแลเพื่อขอสิทธิ์รับเคส (allowlist)", style = MaterialTheme.typography.bodyMedium)
                if (c.backendMode == BackendMode.DEMO) Text("(โหมดทดลองในเครื่อง)", color = androidx.compose.ui.graphics.Color.Gray, style = MaterialTheme.typography.bodySmall)
                OutlinedButton({ clip.setText(AnnotatedString(c.rescuer.keyId)) }, Modifier.padding(top = 8.dp)) { Text("คัดลอกรหัส") }
            }
        }
    }
}
