package com.example.floodrescue.ui.settings

import com.example.floodrescue.R
import androidx.compose.ui.res.stringResource

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.example.floodrescue.domain.UpdateState
import com.example.floodrescue.ui.common.appContainer
import com.example.floodrescue.ui.nav.Routes
import com.example.floodrescue.ui.theme.ModeColors
import kotlinx.coroutines.flow.first

/** แถบเตือนบนหน้าเมนู — แสดงเฉพาะเมื่อเป็นแพตช์สำคัญ (CRITICAL) */
@Composable
fun UpdateBanner(nav: NavController, mode: String) {
    val c = appContainer()
    val ctx = LocalContext.current
    val info by c.updates.info.collectAsState()
    val state = info.state
    val cfg = info.config

    // แจ้งเตือนครั้งเดียวต่อ criticalVersionCode (จำไว้ใน settings)
    LaunchedEffect(state, cfg?.criticalVersionCode) {
        if (state == UpdateState.CRITICAL && cfg != null) {
            val done = runCatching { c.settings.dismissedUpdateCode.first() }.getOrDefault(0)
            if (done != cfg.criticalVersionCode && UpdateNotifier.notifyCritical(ctx, cfg.criticalMessage)) {
                runCatching { c.settings.setDismissedUpdateCode(cfg.criticalVersionCode) }
            }
        }
    }

    val askPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        // ได้หรือไม่ได้ ก็ไปหน้าตั้งค่าต่อ (ไม่ล้ม)
        nav.navigate(Routes.settings(mode))
    }

    if (state != UpdateState.CRITICAL || cfg == null) return
    Card(
        Modifier.fillMaxWidth().clickable {
            if (Build.VERSION.SDK_INT >= 33 && !UpdateNotifier.hasPermission(ctx)) {
                runCatching { askPerm.launch(Manifest.permission.POST_NOTIFICATIONS) }.onFailure { nav.navigate(Routes.settings(mode)) }
            } else nav.navigate(Routes.settings(mode))
        },
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = ModeColors.User),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(stringResource(R.string.r_update_banner), color = Color.White, style = androidx.compose.material3.MaterialTheme.typography.titleMedium)
            if (cfg.criticalMessage.isNotBlank()) Text(cfg.criticalMessage, color = Color.White,
                style = androidx.compose.material3.MaterialTheme.typography.bodyMedium)
        }
    }
}

/** v0.3.0 ข้อ g: "อัปเดตเลย" = ดาวน์โหลดในแอป → ตัวติดตั้งของระบบ · ลิงก์ไม่ใช่ https ใช้ไม่ได้ */
@Composable
fun UpdateNowButton(downloadUrl: String, versionName: String, color: Color = ModeColors.Rescuer) {
    val c = appContainer()
    val ctx = LocalContext.current
    val st by c.apkUpdater.state.collectAsState()
    var clicked by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    LaunchedEffect(st) { if (st is com.example.floodrescue.data.ApkState.Ready && clicked) { clicked = false; c.apkUpdater.install() } }
    Column(verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
        when (val s = st) {
            is com.example.floodrescue.data.ApkState.Running -> {
                if (s.pct != null) androidx.compose.material3.LinearProgressIndicator(progress = { s.pct / 100f }, modifier = Modifier.fillMaxWidth())
                else androidx.compose.material3.LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                Text(if (s.pct != null) stringResource(R.string.g_update_downloading, s.pct) else stringResource(R.string.g_update_downloading_unknown),
                    style = androidx.compose.material3.MaterialTheme.typography.bodyMedium)
            }
            is com.example.floodrescue.data.ApkState.Ready -> {
                Text(stringResource(R.string.g_update_ready), style = androidx.compose.material3.MaterialTheme.typography.bodyMedium)
                com.example.floodrescue.ui.common.BigButton(stringResource(R.string.g_update_install), color) { c.apkUpdater.install() }
            }
            else -> {
                androidx.compose.foundation.layout.Box(Modifier.testTag("update-now")) {
                    com.example.floodrescue.ui.common.BigButton(stringResource(R.string.g_update_now), color) {
                        clicked = true; c.apkUpdater.start(downloadUrl, versionName)
                    }
                }
            }
        }
        (st as? com.example.floodrescue.data.ApkState.Failed)?.let { f ->
            Text(
                stringResource(when (f.reason) {
                    com.example.floodrescue.data.Reason.BAD_URL -> R.string.g_update_err_url
                    com.example.floodrescue.data.Reason.DOWNLOAD -> R.string.g_update_err_download
                    com.example.floodrescue.data.Reason.INSTALL -> R.string.g_update_err_install
                    com.example.floodrescue.data.Reason.NEED_PERMISSION -> R.string.g_update_need_perm
                }),
                color = androidx.compose.material3.MaterialTheme.colorScheme.error,
                style = androidx.compose.material3.MaterialTheme.typography.bodyMedium,
                modifier = Modifier.testTag("update-error"),
            )
            if (f.reason != com.example.floodrescue.data.Reason.NEED_PERMISSION && downloadUrl.startsWith("https://"))
                androidx.compose.material3.OutlinedButton({ com.example.floodrescue.ui.common.openUrl(ctx, downloadUrl) }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.g_update_open_browser)) }
        }
    }
}
