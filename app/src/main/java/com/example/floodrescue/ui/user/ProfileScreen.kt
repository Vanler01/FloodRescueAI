package com.example.floodrescue.ui.user

import com.example.floodrescue.ui.common.Lang
import androidx.compose.ui.res.stringResource
import com.example.floodrescue.R
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.example.floodrescue.domain.ConsentItem
import com.example.floodrescue.domain.Profile
import com.example.floodrescue.ui.common.AppScreen
import com.example.floodrescue.ui.common.BigButton
import com.example.floodrescue.ui.common.ExpandableCard
import com.example.floodrescue.ui.common.appContainer
import com.example.floodrescue.ui.theme.ModeColors
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

@Composable
fun ProfileScreen(nav: NavController) {
    val c = appContainer()
    val scope = rememberCoroutineScope()
    val red = ModeColors.User
    var p by remember { mutableStateOf(Profile()) }
    var loaded by remember { mutableStateOf(false) }
    var saved by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val consent by c.consent.current.collectAsState(initial = null)

    LaunchedEffect(Unit) { p = c.profiles.profile.first(); loaded = true }
    fun edit(f: (Profile) -> Profile) { p = f(p); saved = false }

    @Composable
    fun ShareSwitch(item: ConsentItem, label: String) {
        val on = consent?.granted?.contains(item) == true
        // แตะได้ทั้งแถว (ข้อความ + สวิตช์) — เป้าใหญ่ กดง่ายตอนรีบ
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(on, enabled = consent != null) { v -> c.setConsentItem(item, v) }, verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.u_profile_share_row, label, if (on) stringResource(R.string.u_profile_on) else stringResource(R.string.u_profile_off)), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            Switch(on, null, enabled = consent != null)
        }
    }

    @Composable
    fun Stepper(label: String, value: Int?, onChange: (Int?) -> Unit) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("$label: ${value?.toString() ?: stringResource(R.string.u_common_unknown)}", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
            FilledTonalButton({ onChange(((value ?: 0) - 1).coerceAtLeast(0)) }, Modifier.size(48.dp), contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)) { Text("−") }
            Text("  ")
            FilledTonalButton({ onChange(((value ?: 0) + 1).coerceAtMost(50)) }, Modifier.size(48.dp), contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)) { Text("+") }
        }
    }

    AppScreen(stringResource(R.string.u_profile_title), onBack = { nav.popBackStack() }, subtitle = stringResource(R.string.u_profile_subtitle), headerColor = red) {
        Text(stringResource(R.string.u_profile_local_note), style = MaterialTheme.typography.bodyMedium)
        if (!loaded) { Text(stringResource(R.string.u_profile_loading)); return@AppScreen }

        ExpandableCard(stringResource(R.string.u_profile_contact), if (p.name.isBlank() && p.phone.isBlank()) stringResource(R.string.u_profile_not_filled) else stringResource(R.string.u_profile_filled)) {
            OutlinedTextField(p.name, { v -> edit { it.copy(name = v.take(80)) } }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.u_profile_name)) }, singleLine = true)
            OutlinedTextField(p.phone, { v -> edit { it.copy(phone = v.filter { ch -> ch.isDigit() || ch == '+' || ch == '-' }.take(20)) } }, Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.u_profile_phone)) }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone))
            ShareSwitch(ConsentItem.SHARE_NAME, stringResource(R.string.u_profile_name))
            ShareSwitch(ConsentItem.SHARE_PHONE, stringResource(R.string.u_profile_phone))
        }
        ExpandableCard(stringResource(R.string.u_profile_address_card), if (p.address.isBlank() && p.landmark.isBlank()) stringResource(R.string.u_profile_not_filled) else stringResource(R.string.u_profile_filled)) {
            OutlinedTextField(p.address, { v -> edit { it.copy(address = v.take(200)) } }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.u_profile_address)) })
            OutlinedTextField(p.landmark, { v -> edit { it.copy(landmark = v.take(120)) } }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.u_profile_landmark)) })
            ShareSwitch(ConsentItem.SHARE_ADDRESS, stringResource(R.string.u_profile_share_address))
        }
        ExpandableCard(stringResource(R.string.u_profile_household), stringResource(R.string.u_profile_household_sum, (p.householdTotal?.toString() ?: stringResource(R.string.u_common_unknown)))) {
            Stepper(stringResource(R.string.u_profile_total), p.householdTotal) { v -> edit { it.copy(householdTotal = v) } }
            Stepper(stringResource(R.string.chip_elders), p.elders) { v -> edit { it.copy(elders = v) } }
            Stepper(stringResource(R.string.chip_children), p.children) { v -> edit { it.copy(children = v) } }
            Stepper(stringResource(R.string.chip_bedridden), p.bedridden) { v -> edit { it.copy(bedridden = v) } }
            Text(stringResource(R.string.u_profile_household_note), style = MaterialTheme.typography.bodyMedium)
        }
        ExpandableCard(stringResource(R.string.u_profile_health), if (p.diseases.isBlank() && p.medications.isBlank() && p.bloodType.isBlank()) stringResource(R.string.u_profile_not_filled) else stringResource(R.string.u_profile_filled)) {
            OutlinedTextField(p.diseases, { v -> edit { it.copy(diseases = v.take(200)) } }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.chip_disease)) })
            var menu by remember { mutableStateOf(false) }
            Text(stringResource(R.string.u_profile_blood), style = MaterialTheme.typography.bodyMedium)
            OutlinedButton({ menu = true }, Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(p.bloodType.ifBlank { stringResource(R.string.u_common_unknown) }) }
            DropdownMenu(menu, { menu = false }) {
                val unkLabel = stringResource(R.string.u_common_unknown)
                listOf("A", "B", "AB", "O", unkLabel).forEach { b ->
                    DropdownMenuItem({ Text(b) }, { edit { it.copy(bloodType = if (b == unkLabel) "" else b) }; menu = false })
                }
            }
            OutlinedTextField(p.medications, { v -> edit { it.copy(medications = v.take(200)) } }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.u_profile_meds)) })
            ShareSwitch(ConsentItem.SHARE_HEALTH, stringResource(R.string.u_profile_share_health))
            Text(stringResource(R.string.u_profile_health_note), style = MaterialTheme.typography.bodyMedium)
        }

        BigButton(if (saved) stringResource(R.string.u_profile_saved) else stringResource(R.string.common_save), red) { scope.launch { c.profiles.save(p); saved = true } }
        OutlinedButton({ confirmDelete = true }, Modifier.fillMaxWidth().heightIn(min = 56.dp)) { Text(stringResource(R.string.u_profile_delete_mine), color = red) }
    }

    if (confirmDelete) AlertDialog(
        onDismissRequest = { confirmDelete = false },
        title = { Text(stringResource(R.string.u_profile_delete_title)) },
        text = { Text(stringResource(R.string.u_profile_delete_msg)) },
        confirmButton = { TextButton({ confirmDelete = false; scope.launch { c.profiles.clear(); p = Profile(); saved = false } }) { Text(stringResource(R.string.u_profile_delete), color = red) } },
        dismissButton = { TextButton({ confirmDelete = false }) { Text(stringResource(R.string.u_profile_keep)) } },
    )
}
