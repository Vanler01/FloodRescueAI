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
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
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
