package com.example.floodrescue.ui.settings

import com.example.floodrescue.R
import androidx.compose.ui.res.stringResource

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.navigation.NavController
import com.example.floodrescue.ui.common.ActionRow
import com.example.floodrescue.ui.common.AppScreen
import com.example.floodrescue.ui.common.ExpandableCard
import com.example.floodrescue.ui.common.appContainer
import com.example.floodrescue.ui.nav.Routes
import com.example.floodrescue.ui.theme.ModeColors

@Composable
fun AboutScreen(nav: NavController) {
    val c = appContainer()
    AppScreen(stringResource(R.string.r_about_title), onBack = { nav.popBackStack() }, subtitle = stringResource(R.string.r_about_subtitle, c.versionName), headerColor = ModeColors.Rescuer) {
        ExpandableCard(stringResource(R.string.r_about_what), stringResource(R.string.r_about_what_sub), initiallyOpen = true) {
            Text(stringResource(R.string.r_about_two_modes), style = MaterialTheme.typography.bodyLarge)
            Text(stringResource(R.string.r_about_mode_user), style = MaterialTheme.typography.bodyMedium)
            Text(stringResource(R.string.r_about_mode_rescuer), style = MaterialTheme.typography.bodyMedium)
            Text(stringResource(R.string.r_about_not_hotline), style = MaterialTheme.typography.bodyMedium)
        }
        ExpandableCard(stringResource(R.string.r_about_how), stringResource(R.string.r_about_how_sub)) {
            listOf(R.string.r_about_step1, R.string.r_about_step2, R.string.r_about_step3, R.string.r_about_step4, R.string.r_about_step5)
                .forEach { Text(stringResource(it), style = MaterialTheme.typography.bodyMedium) }
        }
        ExpandableCard(stringResource(R.string.r_about_privacy), stringResource(R.string.r_about_privacy_sub)) {
            Text(stringResource(R.string.r_about_we_do), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.r_about_do1), style = MaterialTheme.typography.bodyMedium)
            Text(stringResource(R.string.r_about_do2), style = MaterialTheme.typography.bodyMedium)
            Text(stringResource(R.string.r_about_do3), style = MaterialTheme.typography.bodyMedium)
            Text(stringResource(R.string.r_about_we_cannot), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.r_about_cannot1), style = MaterialTheme.typography.bodyMedium)
            Text(stringResource(R.string.r_about_cannot2), style = MaterialTheme.typography.bodyMedium)
            Text(stringResource(R.string.r_about_cannot3), style = MaterialTheme.typography.bodyMedium)
        }
        ExpandableCard(stringResource(R.string.r_about_who), stringResource(R.string.r_about_who_sub)) {
            Text(stringResource(R.string.r_about_who_text), style = MaterialTheme.typography.bodyMedium)
        }
        ExpandableCard(stringResource(R.string.r_about_docs), stringResource(R.string.r_about_docs_sub, c.versionName, c.versionCode)) {
            ActionRow(stringResource(R.string.r_about_privacy_full), stringResource(R.string.r_common_open)) { nav.navigate(Routes.doc("privacy")) }
            ActionRow(stringResource(R.string.r_about_terms_full), stringResource(R.string.r_common_open)) { nav.navigate(Routes.doc("terms")) }
        }
    }
}
