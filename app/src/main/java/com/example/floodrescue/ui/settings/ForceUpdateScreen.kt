package com.example.floodrescue.ui.settings

import com.example.floodrescue.R
import androidx.compose.ui.res.stringResource

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.example.floodrescue.data.backend.BackendMode
import com.example.floodrescue.domain.AppConfig
import com.example.floodrescue.domain.UpdateState
import com.example.floodrescue.ui.common.AppScreen
import com.example.floodrescue.ui.common.BigButton
import com.example.floodrescue.ui.common.Call1669Button
import com.example.floodrescue.ui.common.appContainer
import com.example.floodrescue.ui.common.openUrl
import com.example.floodrescue.ui.common.safeStart
import com.example.floodrescue.ui.nav.Routes
import com.example.floodrescue.ui.nav.goClear
import com.example.floodrescue.ui.theme.ModeColors
import kotlinx.coroutines.launch

/** บังคับอัปเดต: ไม่มีปุ่มกลับ แต่ยังโทร 1669 และส่ง SMS ถึงครอบครัวได้ */
@Composable
fun ForceUpdateScreen(nav: NavController) {
    val c = appContainer()
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val info by c.updates.info.collectAsState()
    val contacts by c.family.contacts.collectAsState(initial = emptyList())
    val cfg = info.config
    BackHandler { /* กลืนปุ่มกลับ */ }
    val smsBody = stringResource(R.string.r_force_sms_body)
    val resetChangelog = stringResource(R.string.r_force_reset_changelog)

    AppScreen(stringResource(R.string.r_force_title), onBack = null, subtitle = stringResource(R.string.r_force_subtitle), headerColor = ModeColors.User) {
        Text(
            stringResource(R.string.r_force_body, c.versionName, cfg?.latestVersionName ?: stringResource(R.string.r_force_latest_fallback)),
            style = MaterialTheme.typography.bodyLarge,
        )
        if (!cfg?.changelog.isNullOrBlank()) Text(stringResource(R.string.r_force_whats_new, cfg!!.changelog), style = MaterialTheme.typography.bodyMedium)
        val url = cfg?.downloadUrl.orEmpty()
        if (url.startsWith("https://")) BigButton(stringResource(R.string.r_force_download), ModeColors.Rescuer) { openUrl(ctx, url) }
        else Text(stringResource(R.string.r_force_no_link), style = MaterialTheme.typography.bodyMedium)

        OutlinedButton(
            onClick = { scope.launch { c.updates.check(); if (c.updates.info.value.state != UpdateState.FORCE) nav.goClear(Routes.MODE) } },
            modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
        ) { Text(stringResource(R.string.r_force_recheck)) }

        Text(stringResource(R.string.r_force_emergency), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
        Call1669Button()
        val numbers = contacts.mapNotNull { it.smsNumber?.trim()?.takeIf { n -> n.isNotEmpty() } }
        BigButton(stringResource(R.string.r_force_sms), ModeColors.Warn, enabled = numbers.isNotEmpty()) {
            val i = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + numbers.joinToString(";")))
                .putExtra("sms_body", smsBody)
            safeStart(ctx, i)
        }
        if (numbers.isEmpty()) Text(stringResource(R.string.r_force_no_sms), style = MaterialTheme.typography.bodyMedium)

        if (c.backendMode == BackendMode.DEMO) {
            OutlinedButton(
                onClick = {
                    c.demoBackend.appConfig = AppConfig(c.versionName, c.versionCode, 1, changelog = resetChangelog)
                    scope.launch { c.updates.check(); nav.goClear(Routes.MODE) }
                },
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
            ) { Text(stringResource(R.string.r_force_reset)) }
        }
    }
}
