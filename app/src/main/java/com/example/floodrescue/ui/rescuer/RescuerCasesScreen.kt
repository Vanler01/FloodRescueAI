package com.example.floodrescue.ui.rescuer

import com.example.floodrescue.ui.common.Haptic
import com.example.floodrescue.ui.common.rememberHaptic

import com.example.floodrescue.R
import androidx.compose.ui.res.stringResource

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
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
    val loaded by casesFlow.collectAsState(initial = null)   // null = ยังไม่ได้ข้อมูลรอบแรก (ไม่นับเป็น "เคสใหม่")
    val cases = loaded ?: emptyList()
    val haptic = rememberHaptic()
    var known by remember { mutableStateOf<Set<String>?>(null) }
    val ids = loaded?.map { it.envelope.id }?.toSet()
    LaunchedEffect(ids) {   // BR-013: เคสใหม่เข้ามาขณะเปิดหน้านี้ → สั่นแบบแจ้งเตือน
        if (ids == null) return@LaunchedEffect
        val k = known
        if (k != null && (ids - k).isNotEmpty()) haptic(Haptic.NEW_CASE)
        known = ids
    }
    val assign by rememberAssignInfo()
    val me by rememberOwnPos()
    val list = cases.filter { assign[it.envelope.id]?.dup != true }.sortedByDescending { it.payload.score }
    AppScreen(stringResource(R.string.r_cases_title), onBack = { nav.popBackStack() }, subtitle = stringResource(R.string.r_common_sort_priority), headerColor = ModeColors.Rescuer) {
        if (cell == null) {
            Text(stringResource(R.string.r_cases_offline))
            BigButton(stringResource(R.string.r_cases_go_ready), ModeColors.Rescuer) { nav.navigate(Routes.RESCUER_READY) }
        } else if (list.isEmpty()) {
            Text(stringResource(R.string.r_cases_empty))
        } else list.forEach { cs -> CaseRow(cs, distanceKm(me, cs.payload), assign[cs.envelope.id]?.mine == true) { nav.navigate(Routes.rescuerCase(cs.envelope.id)) } }
    }
}
