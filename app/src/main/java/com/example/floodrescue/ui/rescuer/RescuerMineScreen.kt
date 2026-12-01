package com.example.floodrescue.ui.rescuer

import com.example.floodrescue.R
import androidx.compose.ui.res.stringResource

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
    val assign by rememberAssignInfo()
    val me by rememberOwnPos()
    val mine = cases.filter { it.myStatus != CaseStatus.SENT && assign[it.envelope.id]?.dup != true }.sortedByDescending { it.payload.score }
    AppScreen(stringResource(R.string.r_mine_title), onBack = { nav.popBackStack() }, subtitle = stringResource(R.string.r_mine_subtitle), headerColor = ModeColors.Rescuer) {
        if (mine.isEmpty()) Text(stringResource(R.string.r_mine_empty))
        else mine.forEach { cs -> CaseRow(cs, distanceKm(me, cs.payload), assign[cs.envelope.id]?.mine == true) { nav.navigate(Routes.rescuerCase(cs.envelope.id)) } }
    }
}
