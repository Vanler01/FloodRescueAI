package com.example.floodrescue.ui.rescuer

import com.example.floodrescue.R
import androidx.compose.ui.res.stringResource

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
