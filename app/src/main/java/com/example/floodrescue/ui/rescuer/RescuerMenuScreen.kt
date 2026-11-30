package com.example.floodrescue.ui.rescuer

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Feedback
import androidx.compose.material.icons.filled.FormatListBulleted
import androidx.compose.material.icons.filled.Inbox
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Power
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.example.floodrescue.data.CaseStatus
import com.example.floodrescue.ui.common.AppScreen
import com.example.floodrescue.ui.common.MenuCard
import com.example.floodrescue.ui.common.appContainer
import com.example.floodrescue.ui.nav.Routes
import com.example.floodrescue.ui.nav.goClear
import com.example.floodrescue.ui.settings.UpdateBanner
import com.example.floodrescue.ui.theme.ModeColors

@Composable
fun RescuerMenuScreen(nav: NavController) {
    val c = appContainer()
    val accepted by c.settings.rescuerTermsAccepted.collectAsState(initial = false)
    val cell by c.rescuer.onlineCell.collectAsState()
    val casesFlow = remember { c.rescuer.cases() }
    val cases by casesFlow.collectAsState(initial = emptyList())
    val online = cell != null
    val blue = ModeColors.Rescuer
    AppScreen("โหมดผู้ช่วยเหลือ", onBack = { nav.goClear(Routes.MODE) }, subtitle = "รับเคส นำทาง อัปเดตสถานะ", headerColor = blue) {
        UpdateBanner(nav, "rescuer")
        Row {
            Chip(if (online) "ออนไลน์" else "ออฟไลน์", if (online) ModeColors.Ok else ModeColors.Warn)
        }
        if (!accepted) MenuCard("อ่านและยอมรับข้อตกลงผู้ช่วยเหลือ", "ต้องยอมรับก่อนรับเคส", Icons.Filled.Description, ModeColors.Warn, badge = "ก่อน") { nav.navigate(Routes.RESCUER_TERMS) }
        val go = { r: String -> if (accepted) nav.navigate(r) else nav.navigate(Routes.RESCUER_TERMS) }
        MenuCard("พร้อมช่วยเหลือ", if (online) "ออนไลน์อยู่ — แตะเพื่อดู/ปิด" else "เปิดเพื่อเริ่มรับเคสใกล้คุณ", Icons.Filled.Power, blue) { go(Routes.RESCUER_READY) }
        MenuCard("เคสใกล้ฉัน", if (accepted) "เรียงตามความเร่งด่วน" else "ยอมรับข้อตกลงก่อน", Icons.Filled.Inbox, blue,
            badge = cases.count { it.myStatus == CaseStatus.SENT }.takeIf { it > 0 }?.toString()) { go(Routes.RESCUER_CASES) }
        MenuCard("เคสที่ฉันรับ", if (accepted) "เคสที่กำลังดำเนินการ" else "ยอมรับข้อตกลงก่อน", Icons.Filled.FormatListBulleted, blue,
            badge = cases.count { it.myStatus != CaseStatus.SENT }.takeIf { it > 0 }?.toString()) { go(Routes.RESCUER_MINE) }
        MenuCard("ข้อมูลผู้ช่วยเหลือ", "ชื่อ หน่วยงาน เบอร์ และรหัสกุญแจ", Icons.Filled.Person, blue) { nav.navigate(Routes.RESCUER_PROFILE) }
        MenuCard("ข้อตกลงผู้ช่วยเหลือ", if (accepted) "ยอมรับแล้ว" else "ยังไม่ได้ยอมรับ", Icons.Filled.Description, blue) { nav.navigate(Routes.RESCUER_TERMS) }
        MenuCard("วิดีโอสาธิตการใช้งาน", "ดูวิธีรับเคสและนำทาง", Icons.Filled.PlayCircle, blue) { nav.navigate(Routes.videos("rescuer")) }
        MenuCard("ตั้งค่า", "ธีม อัปเดต เกี่ยวกับ", Icons.Filled.Settings, blue) { nav.navigate(Routes.settings("rescuer")) }
        MenuCard("แนะนำการปรับปรุงแอป", "ส่งความเห็นถึงผู้พัฒนา", Icons.Filled.Feedback, blue) { nav.navigate(Routes.feedback("rescuer")) }
        TextButton({ nav.goClear(Routes.MODE) }) { Text("สลับเป็นโหมดผู้ใช้ทั่วไป") }
    }
}
