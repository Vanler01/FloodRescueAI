package com.example.floodrescue.ui.consent

import com.example.floodrescue.R
import androidx.compose.ui.res.stringResource
import com.example.floodrescue.ui.common.Lang
import androidx.compose.ui.platform.LocalContext
import com.example.floodrescue.ui.onboarding.consentTitle
import com.example.floodrescue.ui.onboarding.consentDetail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.example.floodrescue.domain.ConsentItem
import com.example.floodrescue.domain.POLICY_VERSION
import com.example.floodrescue.ui.common.AppScreen
import com.example.floodrescue.ui.common.BigButton
import com.example.floodrescue.ui.common.ExpandableCard
import com.example.floodrescue.ui.common.SectionTitle
import com.example.floodrescue.ui.common.appContainer
import com.example.floodrescue.ui.nav.Routes
import com.example.floodrescue.ui.nav.goClear
import com.example.floodrescue.ui.theme.ModeColors
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** วันที่ตามภาษาที่เลือก (ไทย = ปี พ.ศ. เหมือนเดิม) */
private fun fmt(ctx: android.content.Context, at: Long): String {
    val code = Lang.current(ctx)
    val loc = if (code == "th") Locale.forLanguageTag("th-TH") else Lang.locale(code)
    return SimpleDateFormat("d MMM yyyy HH:mm", loc).format(Date(at))
}

@Composable
fun MyConsentScreen(nav: NavController) {
    val c = appContainer()
    val scope = rememberCoroutineScope()
    val current by c.consent.current.collectAsState(initial = null)
    val history by c.consent.history.collectAsState(initial = emptyList())
    var confirmWithdraw by remember { mutableStateOf(false) }
    val rec = current
    val ctx = LocalContext.current

    AppScreen(stringResource(R.string.r_myconsent_title), onBack = { nav.popBackStack() }, subtitle = stringResource(R.string.r_myconsent_subtitle), headerColor = ModeColors.User) {
        if (rec == null) {
            Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Text(stringResource(R.string.r_myconsent_none), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(16.dp))
            }
            BigButton(stringResource(R.string.r_myconsent_go)) { nav.goClear(Routes.CONSENT) }
            return@AppScreen
        }
        Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(stringResource(R.string.r_myconsent_granted, rec.granted.size, ConsentItem.entries.size), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(stringResource(R.string.r_myconsent_version, rec.policyVersion) + if (rec.policyVersion != POLICY_VERSION) stringResource(R.string.r_myconsent_outdated, POLICY_VERSION) else "", style = MaterialTheme.typography.bodyLarge)
                Text(stringResource(R.string.r_myconsent_saved_at, fmt(ctx, rec.at)), style = MaterialTheme.typography.bodyLarge)
                Text(stringResource(R.string.r_myconsent_receipt, rec.receiptId.take(8)), style = MaterialTheme.typography.bodyLarge)
                Text(stringResource(R.string.r_myconsent_receipt_note), style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = .7f))
            }
        }
        Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(stringResource(R.string.r_myconsent_leaves), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(stringResource(R.string.r_myconsent_leaves_sos), style = MaterialTheme.typography.bodyMedium)
                val g = rec.granted
                if (ConsentItem.SHARE_NAME in g) Text(stringResource(R.string.r_myconsent_leaves_name), style = MaterialTheme.typography.bodyMedium)
                if (ConsentItem.SHARE_PHONE in g) Text(stringResource(R.string.r_myconsent_leaves_phone), style = MaterialTheme.typography.bodyMedium)
                if (ConsentItem.SHARE_ADDRESS in g) Text(stringResource(R.string.r_myconsent_leaves_address), style = MaterialTheme.typography.bodyMedium)
                if (ConsentItem.SHARE_HEALTH in g) Text(stringResource(R.string.r_myconsent_leaves_health), style = MaterialTheme.typography.bodyMedium)
                Text(
                    when {
                        ConsentItem.AI_CLOUD_FULL in g -> stringResource(R.string.r_myconsent_ai_full)
                        ConsentItem.AI_CLOUD_SCRUBBED in g -> stringResource(R.string.r_myconsent_ai_scrubbed)
                        else -> stringResource(R.string.r_myconsent_ai_none)
                    }, style = MaterialTheme.typography.bodyMedium)
                if (ConsentItem.FEEDBACK_CONTACT in g) Text(stringResource(R.string.r_myconsent_leaves_feedback), style = MaterialTheme.typography.bodyMedium)
            }
        }
        SectionTitle(stringResource(R.string.r_myconsent_list))
        ConsentItem.entries.forEach { item ->
            val on = item in rec.granted || item.required
            val locked = item.required
            val blocked = item == ConsentItem.AI_CLOUD_FULL && ConsentItem.AI_CLOUD_SCRUBBED !in rec.granted
            Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).padding(end = 10.dp)) {
                        Text(consentTitle(item), style = MaterialTheme.typography.bodyLarge)
                        Text(consentDetail(item), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface.copy(alpha = .7f))
                        if (locked) Text(stringResource(R.string.r_myconsent_locked), style = MaterialTheme.typography.bodySmall, color = ModeColors.Warn, fontWeight = FontWeight.Bold)
                        else if (blocked) Text(stringResource(R.string.r_myconsent_blocked), style = MaterialTheme.typography.bodySmall, color = ModeColors.Warn)
                    }
                    Switch(checked = on, enabled = !locked && !blocked, onCheckedChange = { v ->
                        c.setConsentItem(item, v)
                        if (item == ConsentItem.AI_CLOUD_SCRUBBED && !v) c.setConsentItem(ConsentItem.AI_CLOUD_FULL, false)
                    })
                }
            }
        }
        ExpandableCard(stringResource(R.string.r_myconsent_history), stringResource(R.string.r_myconsent_history_count, history.size)) {
            history.asReversed().forEach { h ->
                Text(stringResource(R.string.r_myconsent_history_row, fmt(ctx, h.at), h.policyVersion, h.granted.size), style = MaterialTheme.typography.bodyMedium)
            }
        }
        BigButton(stringResource(R.string.r_myconsent_withdraw_all), color = ModeColors.User) { confirmWithdraw = true }
    }

    if (confirmWithdraw) AlertDialog(
        onDismissRequest = { confirmWithdraw = false },
        title = { Text(stringResource(R.string.r_myconsent_withdraw_title)) },
        text = { Text(stringResource(R.string.r_myconsent_withdraw_text)) },
        confirmButton = {
            TextButton(onClick = {
                confirmWithdraw = false
                scope.launch { c.consent.clear(); nav.goClear(Routes.CONSENT) }
            }) { Text(stringResource(R.string.r_myconsent_withdraw_ok), color = ModeColors.User) }
        },
        dismissButton = { TextButton(onClick = { confirmWithdraw = false }) { Text(stringResource(R.string.r_common_cancel)) } },
    )
}
