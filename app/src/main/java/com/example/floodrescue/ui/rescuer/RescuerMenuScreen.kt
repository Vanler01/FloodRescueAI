package com.example.floodrescue.ui.rescuer

import com.example.floodrescue.R
import androidx.compose.ui.res.stringResource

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
    AppScreen(stringResource(R.string.r_menu_title), onBack = { nav.goClear(Routes.MODE) }, subtitle = stringResource(R.string.r_menu_subtitle), headerColor = blue) {
        UpdateBanner(nav, "rescuer")
        Row {
            Chip(stringResource(if (online) R.string.r_common_online else R.string.r_common_offline), if (online) ModeColors.Ok else ModeColors.Warn)
        }
        if (!accepted) MenuCard(stringResource(R.string.r_menu_terms_first), stringResource(R.string.r_menu_terms_first_sub), Icons.Filled.Description, ModeColors.Warn, badge = stringResource(R.string.r_menu_terms_badge)) { nav.navigate(Routes.RESCUER_TERMS) }
        val go = { r: String -> if (accepted) nav.navigate(r) else nav.navigate(Routes.RESCUER_TERMS) }
        MenuCard(stringResource(R.string.r_menu_ready), stringResource(if (online) R.string.r_menu_ready_on else R.string.r_menu_ready_off), Icons.Filled.Power, blue) { go(Routes.RESCUER_READY) }
        MenuCard(stringResource(R.string.r_cases_title), stringResource(if (accepted) R.string.r_common_sort_priority else R.string.r_menu_accept_terms_first), Icons.Filled.Inbox, blue,
            badge = cases.count { it.myStatus == CaseStatus.SENT }.takeIf { it > 0 }?.toString()) { go(Routes.RESCUER_CASES) }
        MenuCard(stringResource(R.string.r_menu_mine), stringResource(if (accepted) R.string.r_menu_mine_sub else R.string.r_menu_accept_terms_first), Icons.Filled.FormatListBulleted, blue,
            badge = cases.count { it.myStatus != CaseStatus.SENT }.takeIf { it > 0 }?.toString()) { go(Routes.RESCUER_MINE) }
        MenuCard(stringResource(R.string.r_menu_profile), stringResource(R.string.r_menu_profile_sub), Icons.Filled.Person, blue) { nav.navigate(Routes.RESCUER_PROFILE) }
        MenuCard(stringResource(R.string.r_menu_terms), stringResource(if (accepted) R.string.r_menu_terms_accepted else R.string.r_menu_terms_not_accepted), Icons.Filled.Description, blue) { nav.navigate(Routes.RESCUER_TERMS) }
        MenuCard(stringResource(R.string.r_menu_videos), stringResource(R.string.r_menu_videos_sub), Icons.Filled.PlayCircle, blue) { nav.navigate(Routes.videos("rescuer")) }
        MenuCard(stringResource(R.string.r_menu_settings), stringResource(R.string.r_menu_settings_sub), Icons.Filled.Settings, blue) { nav.navigate(Routes.settings("rescuer")) }
        TextButton({ nav.goClear(Routes.MODE) }) { Text(stringResource(R.string.r_menu_switch_user)) }
    }
}
