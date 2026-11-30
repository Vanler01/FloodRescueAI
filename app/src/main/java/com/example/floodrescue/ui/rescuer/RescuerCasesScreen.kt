package com.example.floodrescue.ui.rescuer

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.navigation.NavController
import com.example.floodrescue.ui.common.AppScreen
import com.example.floodrescue.ui.common.BigButton
import com.example.floodrescue.ui.common.appContainer
import com.example.floodrescue.ui.nav.Routes
import com.example.floodrescue.ui.theme.ModeColors

@Composable
fun RescuerCasesScreen(nav: NavController) {
    val c = appContainer()
    val cell by c.rescuer.onlineCell.collectAsState()
    val casesFlow = remember { c.rescuer.cases() }
    val cases by casesFlow.collectAsState(initial = emptyList())
    val list = cases.sortedByDescending { it.payload.score }
    AppScreen("เคสใกล้ฉัน", onBack = { nav.popBackStack() }, subtitle = "เรียงตามความเร่งด่วน", headerColor = ModeColors.Rescuer) {
        if (cell == null) {
            Text("ตอนนี้คุณออฟไลน์ จึงไม่เห็นเคส เปิด \"พร้อมช่วยเหลือ\" เพื่อเริ่มรับเคสใกล้คุณ")
            BigButton("ไปหน้าพร้อมช่วยเหลือ", ModeColors.Rescuer) { nav.navigate(Routes.RESCUER_READY) }
        } else if (list.isEmpty()) {
            Text("ยังไม่มีเคสในพื้นที่ใกล้คุณ หน้านี้จะอัปเดตเองเมื่อมีเคสใหม่")
        } else list.forEach { cs -> CaseRow(cs) { nav.navigate(Routes.rescuerCase(cs.envelope.id)) } }
    }
}
