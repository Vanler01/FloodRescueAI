package com.example.floodrescue.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.example.floodrescue.R
import com.example.floodrescue.ui.nav.Routes

/**
 * เครื่องที่ยังมีเคสขอความช่วยเหลือเปิดอยู่ = ห้ามเป็นผู้ช่วยเหลือ/ผู้ประสานงาน (ขัดกันเอง) — Vanler 4 ธ.ค. 2569
 * ปลดเมื่อปิดเคสแล้ว (IncidentService.finish → active = null)
 */
@Composable
fun rememberHelpBlocked(): Boolean {
    val active by appContainer().incidents.active.collectAsState()
    return active != null
}

@Composable
fun HelpBlockedCard(nav: NavController) {
    val red = Color(0xFFD32F2F)
    Column(
        Modifier.fillMaxWidth().background(red.copy(alpha = .12f), RoundedCornerShape(16.dp)).padding(16.dp).testTag("help-blocked"),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(stringResource(R.string.g_help_blocked_title), style = MaterialTheme.typography.titleMedium, color = red, fontWeight = FontWeight.Bold)
        Text(stringResource(R.string.g_help_blocked_text), style = MaterialTheme.typography.bodyMedium)
        BigButton(stringResource(R.string.g_help_blocked_btn), red) { nav.navigate(Routes.CASE_STATUS) }
    }
}
