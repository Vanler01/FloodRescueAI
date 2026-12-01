package com.example.floodrescue.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.example.floodrescue.data.backend.BackendMode
import com.example.floodrescue.data.store.AUTO_SEND_DEFAULT
import com.example.floodrescue.data.store.AUTO_SEND_MAX
import com.example.floodrescue.data.store.AUTO_SEND_MIN
import com.example.floodrescue.data.store.AppThemeId
import com.example.floodrescue.domain.AiLevel
import com.example.floodrescue.domain.AppConfig
import com.example.floodrescue.domain.ConsentGate
import com.example.floodrescue.domain.ConsentItem
import com.example.floodrescue.domain.UpdateState
import com.example.floodrescue.ui.common.ActionRow
import com.example.floodrescue.ui.common.AppScreen
import com.example.floodrescue.ui.common.BigButton
import com.example.floodrescue.ui.common.ExpandableCard
import com.example.floodrescue.ui.common.SectionTitle
import com.example.floodrescue.ui.common.appContainer
import com.example.floodrescue.ui.common.openUrl
import com.example.floodrescue.ui.nav.Routes
import com.example.floodrescue.ui.nav.goClear
import com.example.floodrescue.ui.theme.ModeColors
import kotlinx.coroutines.launch

private fun swatch(id: AppThemeId): List<Color> = when (id) {
    AppThemeId.RESCUE_BLUE -> listOf(Color(0xFF1565C0), Color(0xFFF9A825), Color(0xFFF4F7FB))
    AppThemeId.EMERGENCY_RED -> listOf(Color(0xFFC62828), Color(0xFF37474F), Color(0xFFFBF5F4))
    AppThemeId.FLOOD_TEAL -> listOf(Color(0xFF00796B), Color(0xFF0277BD), Color(0xFFF2F8F7))
    AppThemeId.HIGH_CONTRAST -> listOf(Color(0xFFFFD54F), Color(0xFF80D8FF), Color(0xFF000000))
}

private fun stateLabel(s: UpdateState) = when (s) {
    UpdateState.UP_TO_DATE -> "ล่าสุดแล้ว"
    UpdateState.AVAILABLE -> "มีเวอร์ชันใหม่"
    UpdateState.CRITICAL -> "แพตช์สำคัญ ควรอัปเดต"
    UpdateState.FORCE -> "ต้องอัปเดต"
}

@Composable
fun SettingsScreen(nav: NavController, mode: String) {
    val c = appContainer()
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val head = if (mode == "rescuer") ModeColors.Rescuer else ModeColors.User
    val theme by c.settings.theme.collectAsState(initial = AppThemeId.RESCUE_BLUE)
    val consent by c.consent.current.collectAsState(initial = null)
    val useFirebase by c.settings.useFirebase.collectAsState(initial = false)
    val info by c.updates.info.collectAsState()
    var checking by remember { mutableStateOf(false) }
    var checked by remember { mutableStateOf(false) }
    val cfg = info.config

    AppScreen("ตั้งค่า", onBack = { nav.popBackStack() }, subtitle = "สิทธิ์ ความเป็นส่วนตัว ธีม อัปเดต", headerColor = head) {
        SectionTitle("สิทธิ์ของแอป")
        PermissionsSection()

        if (mode != "rescuer") {
            SectionTitle("ส่ง SOS อัตโนมัติ")
            val saved by c.settings.autoSendSec.collectAsState(initial = AUTO_SEND_DEFAULT)
            var sec by remember { mutableStateOf(saved.toFloat()) }
            LaunchedEffect(saved) { sec = saved.toFloat() }
            Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.padding(16.dp)) {
                    Text("หน้ายืนยันจะส่งเองหลัง ${sec.toInt()} วินาที", style = MaterialTheme.typography.bodyLarge)
                    Slider(
                        sec, { sec = it }, Modifier.fillMaxWidth(),
                        valueRange = AUTO_SEND_MIN.toFloat()..AUTO_SEND_MAX.toFloat(), steps = AUTO_SEND_MAX - AUTO_SEND_MIN - 1,
                        onValueChangeFinished = { scope.launch { c.settings.setAutoSendSec(sec.toInt()) } },
                    )
                    Text("$AUTO_SEND_MIN–$AUTO_SEND_MAX วินาที · ค่าเริ่ม $AUTO_SEND_DEFAULT · กด \"หยุดนับ\" ในหน้ายืนยันได้ทุกครั้ง", style = MaterialTheme.typography.bodyMedium)
                }
            }
        }

        SectionTitle("การแสดงผล")
        Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                AppThemeId.entries.forEach { id ->
                    val sel = id == theme
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable { scope.launch { c.settings.setTheme(id) } }
                            .background(if (sel) MaterialTheme.colorScheme.primaryContainer else Color.Transparent, RoundedCornerShape(12.dp))
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            swatch(id).forEach { col -> Box(Modifier.size(22.dp).background(col, CircleShape).padding(1.dp)) }
                        }
                        Text(id.labelTh, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f).padding(start = 12.dp))
                        if (sel) Text("ใช้อยู่", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }

        SectionTitle("ความเป็นส่วนตัวและ AI")
        val ai = when (ConsentGate.aiLevel(consent)) {
            AiLevel.LOCAL -> "AI ในเครื่องเท่านั้น (ไม่ส่งข้อความออกนอกเครื่อง)"
            AiLevel.CLOUD_SCRUBBED -> "AI คลาวด์ หลังลบข้อมูลส่วนตัว"
            AiLevel.CLOUD_FULL -> "AI คลาวด์ ข้อความเต็ม"
        }
        val archive = if (ConsentGate.allows(consent, ConsentItem.ARCHIVE_90D)) "เก็บบันทึกปิดผนึก 90 วัน: เปิด" else "เก็บบันทึกปิดผนึก 90 วัน: ปิด (ลบเมื่อเคสจบ · เคสที่ยังรอความช่วยเหลือจะอยู่ต่อจนจบ)"
        ExpandableCard("ระดับ AI ปัจจุบัน", ai, initiallyOpen = true) {
            Text(archive, style = MaterialTheme.typography.bodyMedium)
            BigButton("ดู/แก้ความยินยอมของฉัน") { nav.navigate(Routes.MY_CONSENT) }
        }

        SectionTitle("การเชื่อมต่อ")
        ExpandableCard("การเชื่อมต่อข้อมูล", c.backendMode.labelTh) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("ใช้ Firebase", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                Switch(checked = useFirebase && c.firebaseAvailable, enabled = c.firebaseAvailable,
                    onCheckedChange = { v -> scope.launch { c.settings.setUseFirebase(v) } })
            }
            Text(if (c.firebaseAvailable) "การเปลี่ยนนี้มีผลเมื่อเปิดแอปใหม่" else "ยังไม่ได้ตั้งค่า Firebase (ใช้โหมดเดโมในเครื่อง)",
                style = MaterialTheme.typography.bodyMedium)
        }

        SectionTitle("อัปเดตแอป")
        ExpandableCard(
            "เวอร์ชันปัจจุบัน ${c.versionName}",
            "ล่าสุด: ${cfg?.latestVersionName ?: "ยังไม่ทราบ"}" + if (info.state != UpdateState.UP_TO_DATE) "  ·  ใหม่" else "",
            initiallyOpen = true,
        ) {
            Text("สถานะ: " + if (info.checkedAt == 0L && !checked) "ยังไม่ได้ตรวจในรอบนี้" else if (info.error) "ตรวจไม่ได้ (ไม่มีเน็ตหรือเซิร์ฟเวอร์ไม่ตอบ)" else stateLabel(info.state),
                style = MaterialTheme.typography.bodyLarge)
            BigButton(if (checking) "กำลังตรวจ..." else "ตรวจหาอัปเดต", enabled = !checking) {
                scope.launch { checking = true; runCatching { c.updates.check() }; checking = false; checked = true }
            }
            if (info.state == UpdateState.FORCE) BigButton("ไปหน้าบังคับอัปเดต", ModeColors.User) { nav.goClear(Routes.FORCE_UPDATE) }
            if (cfg != null && cfg.changelog.isNotBlank()) {
                Text("มีอะไรใหม่", style = MaterialTheme.typography.titleMedium)
                Text(cfg.changelog, style = MaterialTheme.typography.bodyMedium)
            }
            if (cfg != null && cfg.downloadUrl.startsWith("https://") && info.state != UpdateState.UP_TO_DATE)
                BigButton("ดาวน์โหลด", ModeColors.Rescuer) { openUrl(ctx, cfg.downloadUrl) }
        }
        if (c.backendMode == BackendMode.DEMO) {
            ExpandableCard("จำลองค่าจาก server (เดโม)", "ทดสอบการอัปเดตโดยไม่ต้องมีเซิร์ฟเวอร์จริง") {
                val v = c.versionCode
                val nameNext = "${c.versionName}+1"
                fun preset(cfgNew: AppConfig) { scope.launch { c.demoBackend.appConfig = cfgNew; runCatching { c.updates.check() }; checked = true } }
                OutlinedButton({ preset(AppConfig(c.versionName, v, 1, changelog = "เป็นเวอร์ชันล่าสุดแล้ว")) },
                    Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("ล่าสุด") }
                OutlinedButton({ preset(AppConfig(nameNext, v + 1, 1, changelog = "ปรับปรุงความเร็วและแก้บั๊กเล็กน้อย", downloadUrl = "https://example.com/floodrescue.apk")) },
                    Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("มีใหม่") }
                OutlinedButton({ preset(AppConfig(nameNext, v + 1, 1, criticalVersionCode = v + 1, criticalMessage = "แก้ไขช่องโหว่ความปลอดภัย ควรอัปเดตทันที",
                    changelog = "แพตช์ความปลอดภัยสำคัญ", downloadUrl = "https://example.com/floodrescue.apk")) },
                    Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("แพตช์สำคัญ") }
                OutlinedButton({ preset(AppConfig(nameNext, v + 1, v + 1, changelog = "เวอร์ชันเก่าหยุดสนับสนุนแล้ว", downloadUrl = "https://example.org/floodrescue.apk")) },
                    Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("บังคับอัปเดต") }
                Text("บังคับอัปเดตจะมีผลเต็มรูปแบบเมื่อเปิดแอปใหม่ หรือกดปุ่มไปหน้าบังคับอัปเดตด้านบน · ปุ่ม \"ล่าสุด\" ใช้คืนค่า",
                    style = MaterialTheme.typography.bodyMedium)
            }
        }

        SectionTitle("Other")
        Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                ActionRow("แนะนำการปรับปรุงแอป", "เปิด") { nav.navigate(Routes.feedback(mode)) }
                ActionRow("About FloodRescueAI", "เปิด") { nav.navigate(Routes.ABOUT) }
                ActionRow("Privacy Policy", "เปิด") { nav.navigate(Routes.doc("privacy")) }
                ActionRow("Terms of Use", "เปิด") { nav.navigate(Routes.doc("terms")) }
                ActionRow("Open-source licenses", "เปิด") { nav.navigate(Routes.doc("licenses")) }
                Text("FloodRescue AI ${c.versionName}", style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = .7f), modifier = Modifier.padding(vertical = 8.dp))
            }
        }
    }
}
