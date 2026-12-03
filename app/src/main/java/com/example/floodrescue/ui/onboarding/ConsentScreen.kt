package com.example.floodrescue.ui.onboarding

import com.example.floodrescue.R
import androidx.compose.ui.res.stringResource

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.example.floodrescue.domain.ConsentItem
import com.example.floodrescue.domain.POLICY_VERSION
import com.example.floodrescue.ui.common.AppScreen
import com.example.floodrescue.ui.common.BigButton
import com.example.floodrescue.ui.common.Call1669Button
import com.example.floodrescue.ui.common.SectionTitle
import com.example.floodrescue.ui.common.appContainer
import com.example.floodrescue.ui.nav.Routes
import com.example.floodrescue.ui.nav.goClear
import com.example.floodrescue.ui.theme.ModeColors

private val POLICY_POINTS = listOf(
    R.string.r_consent_p1_t to R.string.r_consent_p1_d,
    R.string.r_consent_p2_t to R.string.r_consent_p2_d,
    R.string.r_consent_p3_t to R.string.r_consent_p3_d,
    R.string.r_consent_p4_t to R.string.r_consent_p4_d,
    R.string.r_consent_p5_t to R.string.r_consent_p5_d,
    R.string.r_consent_p6_t to R.string.r_consent_p6_d,
    R.string.r_consent_p7_t to R.string.r_consent_p7_d,
)

/** ชื่อ/รายละเอียดของข้อยินยอม (enum อยู่ใน domain เป็นภาษาไทย → แปลตามชื่อ enum ที่นี่) */
@Composable
internal fun consentTitle(item: ConsentItem): String = stringResource(when (item) {
    ConsentItem.POLICY -> R.string.r_consent_item_policy_t
    ConsentItem.TERMS -> R.string.r_consent_item_terms_t
    ConsentItem.LOCATION_SOS -> R.string.r_consent_item_location_sos_t
    ConsentItem.AI_CLOUD_SCRUBBED -> R.string.r_consent_item_ai_cloud_scrubbed_t
    ConsentItem.AI_CLOUD_FULL -> R.string.r_consent_item_ai_cloud_full_t
    ConsentItem.ARCHIVE_90D -> R.string.r_consent_item_archive_90d_t
    ConsentItem.SHARE_NAME -> R.string.r_consent_item_share_name_t
    ConsentItem.SHARE_PHONE -> R.string.r_consent_item_share_phone_t
    ConsentItem.SHARE_ADDRESS -> R.string.r_consent_item_share_address_t
    ConsentItem.SHARE_HEALTH -> R.string.r_consent_item_share_health_t
    ConsentItem.FEEDBACK_CONTACT -> R.string.r_consent_item_feedback_contact_t
})

@Composable
internal fun consentDetail(item: ConsentItem): String = stringResource(when (item) {
    ConsentItem.POLICY -> R.string.r_consent_item_policy_d
    ConsentItem.TERMS -> R.string.r_consent_item_terms_d
    ConsentItem.LOCATION_SOS -> R.string.r_consent_item_location_sos_d
    ConsentItem.AI_CLOUD_SCRUBBED -> R.string.r_consent_item_ai_cloud_scrubbed_d
    ConsentItem.AI_CLOUD_FULL -> R.string.r_consent_item_ai_cloud_full_d
    ConsentItem.ARCHIVE_90D -> R.string.r_consent_item_archive_90d_d
    ConsentItem.SHARE_NAME -> R.string.r_consent_item_share_name_d
    ConsentItem.SHARE_PHONE -> R.string.r_consent_item_share_phone_d
    ConsentItem.SHARE_ADDRESS -> R.string.r_consent_item_share_address_d
    ConsentItem.SHARE_HEALTH -> R.string.r_consent_item_share_health_d
    ConsentItem.FEEDBACK_CONTACT -> R.string.r_consent_item_feedback_contact_d
})

@Composable
fun ConsentScreen(nav: NavController) {
    val c = appContainer()
    val previous by c.consent.current.collectAsState(initial = null)
    var checkedNames by rememberSaveable { mutableStateOf(listOf<String>()) }
    var preloaded by rememberSaveable { mutableStateOf(false) }
    var scrolledToEnd by rememberSaveable { mutableStateOf(false) }
    val checked: Set<ConsentItem> = checkedNames.mapNotNull { n -> ConsentItem.entries.firstOrNull { it.name == n } }.toSet()
    fun setChecked(s: Set<ConsentItem>) { checkedNames = s.map { it.name } }

    val old = previous
    val policyChanged = old != null && old.policyVersion != POLICY_VERSION
    LaunchedEffect(old) {
        if (old != null && !preloaded) {
            preloaded = true
            if (old.policyVersion != POLICY_VERSION) setChecked(old.granted.filter { !it.required }.toSet())
        }
    }

    val policyScroll = rememberScrollState()
    LaunchedEffect(policyScroll.value, policyScroll.maxValue) {
        if (policyScroll.maxValue != Int.MAX_VALUE && policyScroll.value >= policyScroll.maxValue - 8) scrolledToEnd = true
    }

    val required = ConsentItem.entries.filter { it.required }
    val optional = ConsentItem.entries.filter { !it.required }
    val allRequired = required.all { it in checked }

    AppScreen(stringResource(R.string.r_consent_title), onBack = null, subtitle = stringResource(R.string.r_consent_subtitle), headerColor = ModeColors.Rescuer) {
        LangButton(nav)
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Call1669Button()
            Text(stringResource(R.string.r_consent_call_hint), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold)
        }
        if (policyChanged) {
            Card(colors = CardDefaults.cardColors(containerColor = ModeColors.Warn.copy(alpha = .18f)), shape = RoundedCornerShape(14.dp)) {
                Text(stringResource(R.string.r_consent_policy_changed, POLICY_VERSION),
                    style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(14.dp))
            }
        }
        SectionTitle(stringResource(R.string.r_consent_step1))
        Column(
            Modifier.fillMaxWidth().height(300.dp)
                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = .5f), RoundedCornerShape(14.dp))
                .verticalScroll(policyScroll).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            POLICY_POINTS.forEachIndexed { i, (t, d) ->
                Column {
                    Text("${i + 1}. ${stringResource(t)}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(stringResource(d), style = MaterialTheme.typography.bodyLarge)
                }
            }
            Text(stringResource(R.string.r_consent_end_of_summary), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface.copy(alpha = .6f))
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(if (scrolledToEnd) R.string.r_consent_read_done else R.string.r_consent_read_more),
                style = MaterialTheme.typography.bodyMedium,
                color = if (scrolledToEnd) ModeColors.Ok else ModeColors.Warn,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = { nav.navigate(Routes.doc("privacy")) }) { Text(stringResource(R.string.r_consent_read_full)) }
        }

        SectionTitle(stringResource(R.string.r_consent_step2))
        // ปุ่มลัดอยู่บนสุดของขั้นที่ 2 (Vanler 4 ธ.ค. 2569) · ติ๊กให้เท่านั้น ยังต้องกดยืนยันเอง
        OutlinedButton(
            onClick = { setChecked(checked + required) }, enabled = scrolledToEnd,
            modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp), shape = RoundedCornerShape(14.dp),
        ) { Text(stringResource(R.string.r_consent_accept_required), style = MaterialTheme.typography.titleMedium) }
        OutlinedButton(
            onClick = { setChecked(checked + required + optional) }, enabled = scrolledToEnd,
            modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp), shape = RoundedCornerShape(14.dp),
        ) { Text(stringResource(R.string.r_consent_accept_all), style = MaterialTheme.typography.titleMedium) }
        Text(stringResource(R.string.r_consent_required), style = MaterialTheme.typography.titleSmall, color = ModeColors.User, fontWeight = FontWeight.Bold)
        required.forEach { item ->
            ConsentRow(item, item in checked, enabled = scrolledToEnd) { on -> setChecked(if (on) checked + item else checked - item) }
        }
        // ข้อไม่บังคับ: พับไว้เป็นค่าเริ่ม
        var moreOpen by rememberSaveable { mutableStateOf(false) }
        Row(Modifier.fillMaxWidth().clickable { moreOpen = !moreOpen }.padding(top = 8.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.r_consent_more_items, optional.size), style = MaterialTheme.typography.titleSmall, color = ModeColors.Rescuer, fontWeight = FontWeight.Bold)
                Text(stringResource(R.string.r_consent_more_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onBackground.copy(alpha = .7f))
            }
            Icon(if (moreOpen) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown, contentDescription = null, tint = ModeColors.Rescuer, modifier = Modifier.size(32.dp))
        }
        if (moreOpen) {
            Text(stringResource(R.string.r_consent_optional), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onBackground.copy(alpha = .7f))
            optional.forEach { item ->
                val locked = item == ConsentItem.AI_CLOUD_FULL && ConsentItem.AI_CLOUD_SCRUBBED !in checked
                ConsentRow(item, item in checked, enabled = scrolledToEnd && !locked,
                    note = if (locked) stringResource(R.string.r_consent_locked_note) else null) { on ->
                    var next = if (on) checked + item else checked - item
                    if (item == ConsentItem.AI_CLOUD_SCRUBBED && !on) next = next - ConsentItem.AI_CLOUD_FULL
                    setChecked(next)
                }
            }
        }

        Spacer(Modifier.size(8.dp))
        BigButton(stringResource(R.string.r_consent_confirm), color = ModeColors.Ok, enabled = scrolledToEnd && allRequired) {
            c.recordConsent(checked)
            nav.goClear(Routes.PERMISSIONS)
        }
        if (!allRequired) Text(stringResource(R.string.r_consent_need_required), style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = .7f))
    }
}

@Composable
private fun ConsentRow(item: ConsentItem, checked: Boolean, enabled: Boolean, note: String? = null, onChange: (Boolean) -> Unit) {
    var open by rememberSaveable(item.name) { mutableStateOf(false) }
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = checked, onCheckedChange = onChange, enabled = enabled)
                Text(consentTitle(item), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f)
                    .clickable(enabled = enabled) { onChange(!checked) }.padding(vertical = 8.dp))
                TextButton(onClick = { open = !open }) { Text(stringResource(if (open) R.string.r_consent_collapse else R.string.r_consent_details)) }
            }
            if (open) Text(consentDetail(item), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface.copy(alpha = .75f),
                modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 8.dp))
            if (note != null) Text(note, style = MaterialTheme.typography.bodySmall, color = ModeColors.Warn, modifier = Modifier.padding(start = 12.dp, bottom = 6.dp))
        }
    }
}
