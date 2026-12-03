package com.example.floodrescue.ui.settings

import com.example.floodrescue.R
import androidx.compose.ui.res.stringResource
import com.example.floodrescue.ui.common.Lang

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.example.floodrescue.data.backend.BackendMode
import com.example.floodrescue.data.store.AUTO_SEND_DEFAULT
import com.example.floodrescue.data.store.AUTO_SEND_MAX
import com.example.floodrescue.data.store.AUTO_SEND_MIN
import com.example.floodrescue.data.store.AppThemeId
import com.example.floodrescue.domain.AiLevel
import com.example.floodrescue.domain.AppConfig
import com.example.floodrescue.domain.ConsentGate
import com.example.floodrescue.domain.ConsentItem
import com.example.floodrescue.domain.UpdateState
import com.example.floodrescue.ui.common.ActionRow
import com.example.floodrescue.ui.common.AppScreen
import com.example.floodrescue.ui.common.BigButton
import com.example.floodrescue.ui.common.ExpandableCard
import com.example.floodrescue.notify.NotifyWatchSection
import com.example.floodrescue.ui.common.SectionTitle
import com.example.floodrescue.ui.common.appContainer
import com.example.floodrescue.ui.common.openUrl
import com.example.floodrescue.ui.nav.Routes
import com.example.floodrescue.ui.nav.goClear
import com.example.floodrescue.ui.theme.ModeColors
import kotlinx.coroutines.launch

private fun swatch(id: AppThemeId): List<Color> = when (id) {
    AppThemeId.RESCUE_BLUE -> listOf(Color(0xFF1565C0), Color(0xFFF9A825), Color(0xFFF4F7FB))
    AppThemeId.EMERGENCY_RED -> listOf(Color(0xFFC62828), Color(0xFF37474F), Color(0xFFFBF5F4))
    AppThemeId.FLOOD_TEAL -> listOf(Color(0xFF00796B), Color(0xFF0277BD), Color(0xFFF2F8F7))
    AppThemeId.HIGH_CONTRAST -> listOf(Color(0xFFFFD54F), Color(0xFF80D8FF), Color(0xFF000000))
}

@Composable
private fun stateLabel(s: UpdateState) = stringResource(when (s) {
    UpdateState.UP_TO_DATE -> R.string.r_settings_state_up_to_date
    UpdateState.AVAILABLE -> R.string.r_settings_state_available
    UpdateState.CRITICAL -> R.string.r_settings_state_critical
    UpdateState.FORCE -> R.string.r_settings_state_force
})

@Composable
fun SettingsScreen(nav: NavController, mode: String) {
    val c = appContainer()
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val head = if (mode == "rescuer") ModeColors.Rescuer else ModeColors.User
    val theme by c.settings.theme.collectAsState(initial = AppThemeId.RESCUE_BLUE)
    val consent by c.consent.current.collectAsState(initial = null)
    val useFirebase by c.settings.useFirebase.collectAsState(initial = false)
    val info by c.updates.info.collectAsState()
    var checking by remember { mutableStateOf(false) }
    var checked by remember { mutableStateOf(false) }
    val cfg = info.config

    AppScreen(stringResource(R.string.r_settings_title), onBack = { nav.popBackStack() }, subtitle = stringResource(R.string.r_settings_subtitle), headerColor = head) {
        Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                ActionRow(stringResource(R.string.r_settings_language), Lang.LANGS[Lang.current(ctx)] ?: Lang.current(ctx)) { nav.navigate(Routes.LANGUAGE) }
            }
        }
        SectionTitle(stringResource(R.string.r_settings_perm_section))
        PermissionsSection()

        NotifyWatchSection()

        if (mode != "rescuer") {
            SectionTitle(stringResource(R.string.r_settings_auto_section))
            val saved by c.settings.autoSendSec.collectAsState(initial = AUTO_SEND_DEFAULT)
            var sec by remember { mutableStateOf(saved.toFloat()) }
            LaunchedEffect(saved) { sec = saved.toFloat() }
            Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.padding(16.dp)) {
                    Text(stringResource(R.string.r_settings_auto_text, sec.toInt()), style = MaterialTheme.typography.bodyLarge)
                    Slider(
                        sec, { sec = it }, Modifier.fillMaxWidth(),
                        valueRange = AUTO_SEND_MIN.toFloat()..AUTO_SEND_MAX.toFloat(), steps = AUTO_SEND_MAX - AUTO_SEND_MIN - 1,
                        onValueChangeFinished = { scope.launch { c.settings.setAutoSendSec(sec.toInt()) } },
                    )
                    Text(stringResource(R.string.r_settings_auto_hint, AUTO_SEND_MIN, AUTO_SEND_MAX, AUTO_SEND_DEFAULT), style = MaterialTheme.typography.bodyMedium)
                }
            }
        }

        // BR-013: ปิดการสั่นตอบสนองในแอปได้ (Apple HIG / Android: haptic ต้องเป็นตัวเลือก)
        SectionTitle(stringResource(R.string.r_settings_haptics_section))
        val hapticsOn by c.settings.haptics.collectAsState(initial = true)
        Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(Modifier.padding(16.dp)) {
                Row(Modifier.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.r_settings_haptics_label), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    Switch(checked = hapticsOn, onCheckedChange = { v -> scope.launch { c.settings.setHaptics(v) } })
                }
                Text(stringResource(R.string.r_settings_haptics_hint), style = MaterialTheme.typography.bodyMedium)
            }
        }

        SectionTitle(stringResource(R.string.r_settings_display_section))
        Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                AppThemeId.entries.forEach { id ->
                    val sel = id == theme
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable { scope.launch { c.settings.setTheme(id) } }
                            .background(if (sel) MaterialTheme.colorScheme.primaryContainer else Color.Transparent, RoundedCornerShape(12.dp))
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            swatch(id).forEach { col -> Box(Modifier.size(22.dp).background(col, CircleShape).padding(1.dp)) }
                        }
                        Text(stringResource(id.labelRes), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f).padding(start = 12.dp))
                        if (sel) Text(stringResource(R.string.r_settings_theme_in_use), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }

        SectionTitle(stringResource(R.string.r_settings_privacy_section))
        val ai = when (ConsentGate.aiLevel(consent)) {
            AiLevel.LOCAL -> stringResource(R.string.r_settings_ai_local)
            AiLevel.CLOUD_SCRUBBED -> stringResource(R.string.r_settings_ai_scrubbed)
            AiLevel.CLOUD_FULL -> stringResource(R.string.r_settings_ai_full)
        }
        val archive = stringResource(if (ConsentGate.allows(consent, ConsentItem.ARCHIVE_90D)) R.string.r_settings_archive_on else R.string.r_settings_archive_off)
        ExpandableCard(stringResource(R.string.r_settings_ai_level), ai, initiallyOpen = true) {
            Text(archive, style = MaterialTheme.typography.bodyMedium)
            BigButton(stringResource(R.string.r_settings_my_consent)) { nav.navigate(Routes.MY_CONSENT) }
        }

        SectionTitle(stringResource(R.string.r_settings_conn_section))
        ExpandableCard(stringResource(R.string.r_settings_conn_title), stringResource(if (c.backendMode == BackendMode.DEMO) R.string.r_backend_demo else R.string.r_backend_firebase)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.r_settings_use_firebase), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                Switch(checked = useFirebase && c.firebaseAvailable, enabled = c.firebaseAvailable,
                    onCheckedChange = { v -> scope.launch { c.settings.setUseFirebase(v) } })
            }
            Text(stringResource(if (c.firebaseAvailable) R.string.r_settings_firebase_restart else R.string.r_settings_firebase_missing),
                style = MaterialTheme.typography.bodyMedium)
        }

        SectionTitle(stringResource(R.string.r_settings_update_section))
        ExpandableCard(
            stringResource(R.string.r_settings_version_current, c.versionName),
            stringResource(R.string.r_settings_latest, cfg?.latestVersionName ?: stringResource(R.string.r_settings_latest_unknown)) + if (info.state != UpdateState.UP_TO_DATE) stringResource(R.string.r_settings_new_suffix) else "",
            initiallyOpen = true,
        ) {
            Text(stringResource(R.string.r_settings_status, if (info.checkedAt == 0L && !checked) stringResource(R.string.r_settings_status_unchecked) else if (info.error) stringResource(R.string.r_settings_status_error) else stateLabel(info.state)),
                style = MaterialTheme.typography.bodyLarge)
            BigButton(stringResource(if (checking) R.string.r_settings_checking else R.string.r_settings_check_update), enabled = !checking) {
                scope.launch { checking = true; runCatching { c.updates.check() }; checking = false; checked = true }
            }
            if (info.state == UpdateState.FORCE) BigButton(stringResource(R.string.r_settings_go_force), ModeColors.User) { nav.goClear(Routes.FORCE_UPDATE) }
            if (cfg != null && cfg.changelog.isNotBlank()) {
                Text(stringResource(R.string.r_settings_whats_new), style = MaterialTheme.typography.titleMedium)
                Text(cfg.changelog, style = MaterialTheme.typography.bodyMedium)
            }
            if (cfg != null && cfg.downloadUrl.startsWith("https://") && info.state != UpdateState.UP_TO_DATE)
                UpdateNowButton(cfg.downloadUrl, cfg.latestVersionName)
        }
        if (c.backendMode == BackendMode.DEMO) {
            ExpandableCard(stringResource(R.string.r_settings_sim_title), stringResource(R.string.r_settings_sim_sub)) {
                val v = c.versionCode
                val clLatest = stringResource(R.string.r_settings_sim_cl_latest)
                val clNew = stringResource(R.string.r_settings_sim_cl_new)
                val critMsg = stringResource(R.string.r_settings_sim_critical_msg)
                val clCritical = stringResource(R.string.r_settings_sim_cl_critical)
                val clForce = stringResource(R.string.r_settings_sim_cl_force)
                val nameNext = "${c.versionName}+1"
                fun preset(cfgNew: AppConfig) { scope.launch { c.demoBackend.appConfig = cfgNew; runCatching { c.updates.check() }; checked = true } }
                OutlinedButton({ preset(AppConfig(c.versionName, v, 1, changelog = clLatest)) },
                    Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(stringResource(R.string.r_settings_sim_latest)) }
                OutlinedButton({ preset(AppConfig(nameNext, v + 1, 1, changelog = clNew, downloadUrl = "https://example.com/floodrescue.apk")) },
                    Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(stringResource(R.string.r_settings_sim_new)) }
                OutlinedButton({ preset(AppConfig(nameNext, v + 1, 1, criticalVersionCode = v + 1, criticalMessage = critMsg,
                    changelog = clCritical, downloadUrl = "https://example.com/floodrescue.apk")) },
                    Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(stringResource(R.string.r_settings_sim_critical)) }
                OutlinedButton({ preset(AppConfig(nameNext, v + 1, v + 1, changelog = clForce, downloadUrl = "https://example.org/floodrescue.apk")) },
                    Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(stringResource(R.string.r_settings_sim_force)) }
                Text(stringResource(R.string.r_settings_sim_hint),
                    style = MaterialTheme.typography.bodyMedium)
            }
        }

        SectionTitle(stringResource(R.string.r_settings_other))
        Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                ActionRow(stringResource(R.string.r_settings_feedback), stringResource(R.string.r_common_open)) { nav.navigate(Routes.feedback(mode)) }
                ActionRow(stringResource(R.string.r_settings_about), stringResource(R.string.r_common_open)) { nav.navigate(Routes.ABOUT) }
                ActionRow(stringResource(R.string.r_settings_privacy_policy), stringResource(R.string.r_common_open)) { nav.navigate(Routes.doc("privacy")) }
                ActionRow(stringResource(R.string.r_settings_terms_of_use), stringResource(R.string.r_common_open)) { nav.navigate(Routes.doc("terms")) }
                ActionRow(stringResource(R.string.r_settings_licenses), stringResource(R.string.r_common_open)) { nav.navigate(Routes.doc("licenses")) }
                Text(stringResource(R.string.r_settings_version_line, c.versionName), style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = .7f), modifier = Modifier.padding(vertical = 8.dp))
            }
        }
    }
}
