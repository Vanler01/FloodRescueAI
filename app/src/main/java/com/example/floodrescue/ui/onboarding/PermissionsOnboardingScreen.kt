package com.example.floodrescue.ui.onboarding

import com.example.floodrescue.R
import androidx.compose.ui.res.stringResource

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.navigation.NavController
import kotlinx.coroutines.launch
import com.example.floodrescue.ui.common.AppScreen
import com.example.floodrescue.ui.common.BigButton
import com.example.floodrescue.ui.common.appContainer
import com.example.floodrescue.ui.nav.Routes
import com.example.floodrescue.ui.nav.goClear
import com.example.floodrescue.ui.settings.openAppPermissionSettings
import com.example.floodrescue.ui.theme.ModeColors

private const val SHOWN_KEY = "permsOnboarded"

/** รายการสิทธิ์ที่แสดงในหน้านี้ (POST_NOTIFICATIONS เฉพาะ Android 13+) */
internal data class OnbPerm(val key: String, val icon: ImageVector, val title: Int, val use: Int, val perms: List<String>)

internal fun onboardingPerms(sdk: Int): List<OnbPerm> = buildList {
    add(OnbPerm("location", Icons.Filled.LocationOn, R.string.r_onbperm_location, R.string.r_onbperm_location_use,
        listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)))
    add(OnbPerm("mic", Icons.Filled.Mic, R.string.r_onbperm_mic, R.string.r_onbperm_mic_use, listOf(Manifest.permission.RECORD_AUDIO)))
    add(OnbPerm("camera", Icons.Filled.CameraAlt, R.string.r_onbperm_camera, R.string.r_onbperm_camera_use, listOf(Manifest.permission.CAMERA)))
    add(OnbPerm("sms", Icons.Filled.Sms, R.string.r_onbperm_sms, R.string.r_onbperm_sms_use, listOf(Manifest.permission.SEND_SMS)))
    if (sdk >= 33) add(OnbPerm("notify", Icons.Filled.Notifications, R.string.r_onbperm_notify, R.string.r_onbperm_notify_use, listOf(Manifest.permission.POST_NOTIFICATIONS)))
}

private fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/** หน้าขอสิทธิ์แบบแอปธนาคาร: แสดงครั้งเดียวหลังยินยอม ทุกสิทธิ์ข้ามได้ */
@Composable
fun PermissionsOnboardingScreen(nav: NavController) {
    val c = appContainer()
    val ctx = LocalContext.current
    val owner = LocalLifecycleOwner.current
    var tick by remember { mutableIntStateOf(0) }
    var checked by remember { mutableStateOf(false) }
    // แสดงครั้งเดียว: ถ้าเคยผ่านแล้ว ข้ามไปหน้าเลือกโหมดทันที
    LaunchedEffect(Unit) {
        val done = runCatching { c.secure.get(SHOWN_KEY) }.getOrNull() == "1"
        if (done) nav.goClear(Routes.MODE) else checked = true
    }
    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) tick++ }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
    val askedPrefs = remember { ctx.getSharedPreferences("fr_perm_asked", Context.MODE_PRIVATE) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { tick++ }
    if (!checked) return

    AppScreen(stringResource(R.string.r_onbperm_title), onBack = null, subtitle = stringResource(R.string.r_onbperm_subtitle), headerColor = ModeColors.Rescuer) {
        LangButton(nav)
        onboardingPerms(Build.VERSION.SDK_INT).forEach { p ->
            @Suppress("UNUSED_EXPRESSION") tick
            val granted = p.perms.any { ContextCompat.checkSelfPermission(ctx, it) == PackageManager.PERMISSION_GRANTED }
            val act = ctx.findActivity()
            val blocked = !granted && askedPrefs.getBoolean(p.key, false) && act != null &&
                p.perms.none { act.shouldShowRequestPermissionRationale(it) }
            val (label, color) = when {
                granted -> stringResource(R.string.r_perm_granted) to ModeColors.Ok
                blocked -> stringResource(R.string.r_perm_denied) to ModeColors.User
                else -> stringResource(R.string.r_perm_not_granted) to Color(0xFF8A6D00)
            }
            Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(p.icon, contentDescription = null, tint = ModeColors.Rescuer)
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(p.title), style = MaterialTheme.typography.titleMedium)
                        Text(stringResource(p.use), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface.copy(alpha = .75f))
                        Text(label, color = Color.White, style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.padding(top = 4.dp).background(color, RoundedCornerShape(99.dp)).padding(horizontal = 8.dp, vertical = 1.dp))
                    }
                    when {
                        granted -> {}
                        blocked -> FilledTonalButton({ openAppPermissionSettings(ctx) }, Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.r_common_go_settings)) }
                        else -> FilledTonalButton({
                            askedPrefs.edit().putBoolean(p.key, true).apply()
                            launcher.launch(p.perms.toTypedArray())
                        }, Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.r_common_allow)) }
                    }
                }
            }
        }
        BigButton(stringResource(R.string.r_onbperm_next), color = ModeColors.Ok) {
            c.appScope.launch { runCatching { c.secure.put(SHOWN_KEY, "1") } }
            nav.goClear(Routes.MODE)
        }
        Text(stringResource(R.string.r_onbperm_later), style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = .7f))
    }
}
