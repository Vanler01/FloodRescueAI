package com.example.floodrescue.ui.settings

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.example.floodrescue.data.backend.BackendMode
import com.example.floodrescue.domain.AppConfig
import com.example.floodrescue.domain.UpdateState
import com.example.floodrescue.ui.common.AppScreen
import com.example.floodrescue.ui.common.BigButton
import com.example.floodrescue.ui.common.Call1669Button
import com.example.floodrescue.ui.common.appContainer
import com.example.floodrescue.ui.common.openUrl
import com.example.floodrescue.ui.common.safeStart
import com.example.floodrescue.ui.nav.Routes
import com.example.floodrescue.ui.nav.goClear
import com.example.floodrescue.ui.theme.ModeColors
import kotlinx.coroutines.launch

/** บังคับอัปเดต: ไม่มีปุ่มกลับ แต่ยังโทร 1669 และส่ง SMS ถึงครอบครัวได้ */
@Composable
fun ForceUpdateScreen(nav: NavController) {
    val c = appContainer()
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val info by c.updates.info.collectAsState()
    val contacts by c.family.contacts.collectAsState(initial = emptyList())
    val cfg = info.config
    BackHandler { /* กลืนปุ่มกลับ */ }

    AppScreen("ต้องอัปเดตแอปก่อนใช้งาน", onBack = null, subtitle = "เวอร์ชันนี้เก่าเกินไปและอาจส่งความช่วยเหลือไม่สำเร็จ", headerColor = ModeColors.User) {
        Text(
            "แอปเวอร์ชัน ${c.versionName} ไม่ได้รับการสนับสนุนแล้ว เพื่อความปลอดภัยของข้อมูลและให้ส่งขอความช่วยเหลือได้ถูกต้อง กรุณาอัปเดตเป็นเวอร์ชัน ${cfg?.latestVersionName ?: "ล่าสุด"}",
            style = MaterialTheme.typography.bodyLarge,
        )
        if (!cfg?.changelog.isNullOrBlank()) Text("มีอะไรใหม่: ${cfg!!.changelog}", style = MaterialTheme.typography.bodyMedium)
        val url = cfg?.downloadUrl.orEmpty()
        if (url.startsWith("https://")) BigButton("ดาวน์โหลดเวอร์ชันใหม่", ModeColors.Rescuer) { openUrl(ctx, url) }
        else Text("ยังไม่มีลิงก์ดาวน์โหลด ติดต่อผู้ดูแลแอป", style = MaterialTheme.typography.bodyMedium)

        OutlinedButton(
            onClick = { scope.launch { c.updates.check(); if (c.updates.info.value.state != UpdateState.FORCE) nav.goClear(Routes.MODE) } },
            modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
        ) { Text("ตรวจอีกครั้ง") }

        Text("ระหว่างนี้ถ้าฉุกเฉิน ยังใช้ 2 ปุ่มนี้ได้:", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
        Call1669Button()
        val numbers = contacts.mapNotNull { it.smsNumber?.trim()?.takeIf { n -> n.isNotEmpty() } }
        BigButton("ส่ง SMS ถึงครอบครัว", ModeColors.Warn, enabled = numbers.isNotEmpty()) {
            val i = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + numbers.joinToString(";")))
                .putExtra("sms_body", "ฉันต้องการความช่วยเหลือ (ส่งจากแอป FloodRescue AI) กรุณาโทรหาฉันหรือแจ้ง 1669")
            safeStart(ctx, i)
        }
        if (numbers.isEmpty()) Text("ยังไม่ได้เพิ่มเบอร์ SMS ของครอบครัว (เพิ่มได้ในเมนูครอบครัวหลังอัปเดต)", style = MaterialTheme.typography.bodyMedium)

        if (c.backendMode == BackendMode.DEMO) {
            OutlinedButton(
                onClick = {
                    c.demoBackend.appConfig = AppConfig(c.versionName, c.versionCode, 1, changelog = "รีเซ็ตค่าจำลอง")
                    scope.launch { c.updates.check(); nav.goClear(Routes.MODE) }
                },
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
            ) { Text("รีเซ็ตค่าจำลอง (เฉพาะเดโม)") }
        }
    }
}
