package com.example.floodrescue.ui.user

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LocalPhone
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.RateReview
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Sos
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.example.floodrescue.domain.UpdateState
import com.example.floodrescue.ui.common.AppScreen
import com.example.floodrescue.ui.common.BigButton
import com.example.floodrescue.ui.common.MenuCard
import com.example.floodrescue.ui.nav.Routes
import com.example.floodrescue.ui.settings.UpdateBanner
import com.example.floodrescue.ui.theme.ModeColors
import com.example.floodrescue.ui.nav.goClear
import com.example.floodrescue.ui.common.appContainer

@Composable
fun UserMenuScreen(nav: NavController) {
    val c = appContainer()
    val active by c.incidents.active.collectAsState()
    val upd by c.updates.info.collectAsState()
    val red = ModeColors.User

    AppScreen("โหมดผู้ใช้ทั่วไป", onBack = { nav.popBackStack() }, subtitle = "ขอความช่วยเหลือ · ดูแลครอบครัว", headerColor = red) {
        UpdateBanner(nav, "user")

        // ปุ่ม SOS ใหญ่
        Row(
            Modifier.fillMaxWidth().heightIn(min = 96.dp).background(red, RoundedCornerShape(20.dp))
                .clickable { nav.navigate(Routes.SOS) }.padding(20.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
        ) {
            androidx.compose.material3.Icon(Icons.Filled.Sos, contentDescription = null, tint = Color.White)
            Text("  SOS ขอความช่วยเหลือ", style = MaterialTheme.typography.headlineSmall, color = Color.White, fontWeight = FontWeight.Bold)
        }

        if (active != null) {
            Card(
                Modifier.fillMaxWidth().clickable { nav.navigate(Routes.CASE_STATUS) }, shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = red.copy(alpha = .12f)),
            ) {
                Column(Modifier.padding(16.dp)) {
                    Text("เคสของคุณกำลังดำเนินการ", style = MaterialTheme.typography.titleMedium, color = red, fontWeight = FontWeight.Bold)
                    Text("แตะเพื่อดูสถานะล่าสุด", style = MaterialTheme.typography.bodyMedium)
                }
            }
        }

        MenuCard("ขอความช่วยเหลือ (SOS)", "บอกสถานการณ์สั้น ๆ แล้วส่งทันที", Icons.Filled.Warning, red) { nav.navigate(Routes.SOS) }
        MenuCard("สถานะเคสของฉัน", "ดูว่าใครรับเคสแล้ว", Icons.Filled.Info, red) { nav.navigate(Routes.CASE_STATUS) }
        MenuCard("ข้อมูลของฉัน", "เก็บในเครื่อง เลือกได้ว่าจะแชร์อะไร", Icons.Filled.Person, red) { nav.navigate(Routes.PROFILE) }
        MenuCard("ครอบครัว & ผู้ติดต่อฉุกเฉิน", "จับคู่ด้วย QR หรือเพิ่มเบอร์ SMS", Icons.Filled.Group, red) { nav.navigate(Routes.FAMILY) }
        MenuCard("เบอร์ฉุกเฉิน & เตรียมรับน้ำท่วม", "1669 · 1784 · รายการเตรียมของ", Icons.Filled.LocalPhone, red) { nav.navigate(Routes.EMERGENCY) }
        MenuCard("วิดีโอสาธิตการใช้งาน", "ดูวิธีใช้แบบสั้น ๆ", Icons.Filled.PlayCircle, red) { nav.navigate(Routes.videos("user")) }
        MenuCard("ความยินยอมของฉัน", "ดู/เปลี่ยน/ถอนได้ตลอด", Icons.Filled.VerifiedUser, red) { nav.navigate(Routes.MY_CONSENT) }
        MenuCard("ตั้งค่า", "ธีม อัปเดตแอป เกี่ยวกับแอป", Icons.Filled.Settings, red,
            badge = if (upd.state != UpdateState.UP_TO_DATE) "ใหม่" else null) { nav.navigate(Routes.settings("user")) }
        MenuCard("แนะนำการปรับปรุงแอป", "บอกเราว่าตรงไหนใช้ยาก", Icons.Filled.RateReview, red) { nav.navigate(Routes.feedback("user")) }

        TextButton({ nav.goClear(Routes.MODE) }, Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
            Text("สลับเป็นโหมดผู้ช่วยเหลือ", style = MaterialTheme.typography.titleMedium)
        }
    }
}
