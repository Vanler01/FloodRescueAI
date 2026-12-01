package com.example.floodrescue.notify

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.floodrescue.R
import com.example.floodrescue.ui.common.SectionTitle
import com.example.floodrescue.ui.common.appContainer
import kotlinx.coroutines.launch

/** v0.3.0 ข้อ f: สวิตช์ "โหมดเฝ้าแจ้งเตือน" (ขอสิทธิ์แจ้งเตือนก่อนบน Android 13+) */
@Composable
fun NotifyWatchSection() {
    val c = appContainer()
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val on by c.notifyPrefs.enabled.collectAsState(initial = null)
    var denied by remember { mutableStateOf(false) }
    fun enable() { scope.launch { c.notifyPrefs.set(true); WatchControl.start(ctx) } }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) { denied = false; enable() } else denied = true
    }
    SectionTitle(stringResource(R.string.g_notify_section))
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.g_notify_toggle), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                Switch(checked = on == "1", modifier = Modifier.testTag("notify-toggle"), onCheckedChange = { v ->
                    if (!v) { denied = false; scope.launch { c.notifyPrefs.set(false); WatchControl.stop(ctx) } }
                    else if (!WatchControl.hasNotifPermission(ctx)) runCatching { ask.launch(Manifest.permission.POST_NOTIFICATIONS) }.onFailure { denied = true }
                    else enable()
                })
            }
            Text(stringResource(R.string.g_notify_hint), style = MaterialTheme.typography.bodyMedium)
            if (denied) Text(stringResource(R.string.g_notify_perm_denied), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
        }
    }
}
