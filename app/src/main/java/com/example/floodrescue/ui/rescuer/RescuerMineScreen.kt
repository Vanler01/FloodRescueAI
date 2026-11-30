package com.example.floodrescue.ui.rescuer

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.navigation.NavController
import com.example.floodrescue.data.CaseStatus
import com.example.floodrescue.ui.common.AppScreen
import com.example.floodrescue.ui.common.appContainer
import com.example.floodrescue.ui.nav.Routes
import com.example.floodrescue.ui.theme.ModeColors

@Composable
fun RescuerMineScreen(nav: NavController) {
    val c = appContainer()
    val casesFlow = remember { c.rescuer.cases() }
    val cases by casesFlow.collectAsState(initial = emptyList())
    val mine = cases.filter { it.myStatus != CaseStatus.SENT }.sortedByDescending { it.payload.score }
    AppScreen("เคสที่ฉันรับ", onBack = { nav.popBackStack() }, subtitle = "เคสที่คุณอัปเดตสถานะแล้ว", headerColor = ModeColors.Rescuer) {
        if (mine.isEmpty()) Text("ยังไม่มีเคสที่รับ เปิดเคสใกล้ฉันแล้วกด \"รับเคส\" ในหน้ารายละเอียด")
        else mine.forEach { cs -> CaseRow(cs) { nav.navigate(Routes.rescuerCase(cs.envelope.id)) } }
    }
}
