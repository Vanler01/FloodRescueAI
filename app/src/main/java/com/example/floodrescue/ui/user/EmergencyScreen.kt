package com.example.floodrescue.ui.user

import com.example.floodrescue.ui.common.thaiCtx
import androidx.annotation.StringRes
import androidx.compose.ui.res.stringResource
import com.example.floodrescue.R
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.example.floodrescue.ui.common.AppScreen
import com.example.floodrescue.ui.common.BigButton
import com.example.floodrescue.ui.common.ExpandableCard
import com.example.floodrescue.ui.common.SectionTitle
import com.example.floodrescue.ui.common.appContainer
import com.example.floodrescue.ui.common.dial
import com.example.floodrescue.ui.theme.ModeColors
import kotlinx.coroutines.launch

private data class Hotline(val number: String, @StringRes val name: Int, @StringRes val note: Int)

private val hotlines = listOf(
    Hotline("1669", R.string.u_emergency_h1669_name, R.string.u_emergency_h1669_note),
    Hotline("1784", R.string.u_emergency_h1784_name, R.string.u_emergency_h1784_note),
    Hotline("191", R.string.u_emergency_h191_name, R.string.u_emergency_h191_note),
    Hotline("199", R.string.u_emergency_h199_name, R.string.u_emergency_h199_note),
    Hotline("1146", R.string.u_emergency_h1146_name, R.string.u_emergency_h1146_note),
)

/** รายการเตรียมของ (resource id) — ค่าที่เก็บใน DataStore ยังเป็นข้อความไทยเดิม (thaiCtx) เพื่อให้เปลี่ยนภาษาแล้วติ๊กไม่หาย */
private val checklistItems = listOf(
    R.string.u_emergency_chk_1,
    R.string.u_emergency_chk_2,
    R.string.u_emergency_chk_3,
    R.string.u_emergency_chk_4,
    R.string.u_emergency_chk_5,
    R.string.u_emergency_chk_6,
    R.string.u_emergency_chk_7,
    R.string.u_emergency_chk_8,
    R.string.u_emergency_chk_9,
    R.string.u_emergency_chk_10,
    R.string.u_emergency_chk_11,
    R.string.u_emergency_chk_12,
    R.string.u_emergency_chk_13,
    R.string.u_emergency_chk_14,
)

private val tips = listOf(
    R.string.u_emergency_tip_1,
    R.string.u_emergency_tip_2,
    R.string.u_emergency_tip_3,
    R.string.u_emergency_tip_4,
    R.string.u_emergency_tip_5,
    R.string.u_emergency_tip_6,
    R.string.u_emergency_tip_7,
    R.string.u_emergency_tip_8,
    R.string.u_emergency_tip_9,
)

@Composable
fun EmergencyScreen(nav: NavController) {
    val c = appContainer()
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val done by c.settings.checklist.collectAsState(initial = emptySet())
    val doneCount = checklistItems.count { thaiCtx(ctx).getString(it) in done }

    AppScreen(stringResource(R.string.u_emergency_title), onBack = { nav.popBackStack() }, headerColor = ModeColors.User,
        subtitle = stringResource(R.string.u_emergency_subtitle)) {
        hotlines.forEach { h ->
            Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    androidx.compose.foundation.layout.Column(Modifier.weight(1f)) {
                        Text("${h.number}  ${stringResource(h.name)}", style = MaterialTheme.typography.titleMedium)
                        Text(stringResource(h.note), style = MaterialTheme.typography.bodyMedium)
                    }
                    androidx.compose.material3.Button({ dial(ctx, h.number) }, Modifier.heightIn(min = 52.dp), shape = RoundedCornerShape(12.dp),
                        colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = ModeColors.User)) { Text(stringResource(R.string.u_emergency_call)) }
                }
            }
        }

        SectionTitle(stringResource(R.string.u_emergency_prepare))
        ExpandableCard(stringResource(R.string.u_emergency_checklist), stringResource(R.string.u_emergency_prepared_count, doneCount, checklistItems.size), initiallyOpen = true) {
            checklistItems.forEach { item ->
                val itemTh = thaiCtx(ctx).getString(item)
                val checked = itemTh in done
                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable {
                    scope.launch { c.settings.toggleChecklist(itemTh, on = !checked) }
                }, verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked, onCheckedChange = null)
                    Text(stringResource(item), Modifier.padding(start = 10.dp), style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
        ExpandableCard(stringResource(R.string.u_emergency_when_flood), stringResource(R.string.u_emergency_tips_count, tips.size)) {
            tips.forEach { Text("• " + stringResource(it), style = MaterialTheme.typography.bodyLarge) }
        }
        BigButton(stringResource(R.string.u_menu_sos_title), ModeColors.User) { nav.navigate(com.example.floodrescue.ui.nav.Routes.SOS) }
    }
}
