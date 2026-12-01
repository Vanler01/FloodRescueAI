package com.example.floodrescue.ui.rescuer

import com.example.floodrescue.R
import androidx.compose.ui.res.stringResource

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.navigation.NavController
import com.example.floodrescue.ui.common.AppScreen
import com.example.floodrescue.ui.common.BigButton
import com.example.floodrescue.ui.common.appContainer
import com.example.floodrescue.ui.nav.Routes
import com.example.floodrescue.ui.theme.ModeColors
import kotlinx.coroutines.launch

private val POINTS = listOf(R.string.r_terms_p1, R.string.r_terms_p2, R.string.r_terms_p3, R.string.r_terms_p4, R.string.r_terms_p5, R.string.r_terms_p6)

@Composable
fun RescuerTermsScreen(nav: NavController) {
    val c = appContainer()
    val scope = rememberCoroutineScope()
    val accepted by c.settings.rescuerTermsAccepted.collectAsState(initial = false)
    var checked by rememberSaveable { mutableStateOf(false) }
    AppScreen(stringResource(R.string.r_terms_title), onBack = { nav.popBackStack() }, subtitle = stringResource(R.string.r_terms_subtitle), headerColor = ModeColors.Rescuer) {
        POINTS.forEachIndexed { i, t ->
            Card(Modifier.fillMaxWidth()) { Text("${i + 1}. ${stringResource(t)}", Modifier.padding(14.dp), style = MaterialTheme.typography.bodyLarge) }
        }
        TextButton({ nav.navigate(Routes.doc("rescuer_terms")) }) { Text(stringResource(R.string.r_terms_read_full)) }
        if (accepted) {
            Text(stringResource(R.string.r_terms_accepted), color = ModeColors.Ok, style = MaterialTheme.typography.titleMedium)
            BigButton(stringResource(R.string.r_terms_back_menu), ModeColors.Rescuer) { nav.popBackStack() }
        } else {
            Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable { checked = !checked }, verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked, { checked = it })
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.r_terms_check), Modifier.weight(1f))
            }
            BigButton(stringResource(R.string.r_terms_accept), ModeColors.Rescuer, enabled = checked) {
                scope.launch { c.settings.setRescuerTermsAccepted(true); nav.popBackStack() }
            }
        }
    }
}
