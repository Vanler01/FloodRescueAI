package com.example.floodrescue.ui.settings

import com.example.floodrescue.R
import androidx.compose.ui.res.stringResource

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.example.floodrescue.ui.common.safeStart
import com.example.floodrescue.ui.theme.ModeColors

/** เปิดหน้า "สิทธิ์ของแอปนี้" ในตั้งค่าเครื่อง (ใช้เมื่อผู้ใช้เคยกดปฏิเสธแบบไม่ถามอีก) */
fun openAppPermissionSettings(ctx: Context) =
    safeStart(ctx, Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", ctx.packageName, null)))

/** เปิดหน้าเปิด/ปิดตำแหน่ง (GPS) ของเครื่อง */
fun openLocationSettings(ctx: Context) = safeStart(ctx, Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))

fun isLocationServiceOn(ctx: Context): Boolean = runCatching {
    val lm = ctx.getSystemService(LocationManager::class.java)
    lm.isProviderEnabled(LocationManager.GPS_PROVIDER) || lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
}.getOrDefault(false)

private fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private data class Perm(val key: String, val title: Int, val use: Int, val perms: Array<String>)

private fun permList(): List<Perm> = buildList {
    add(Perm("location", R.string.r_perm_location, R.string.r_perm_location_use,
        arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)))
    add(Perm("mic", R.string.r_perm_mic, R.string.r_perm_mic_use, arrayOf(Manifest.permission.RECORD_AUDIO)))
    add(Perm("camera", R.string.r_perm_camera, R.string.r_perm_camera_use, arrayOf(Manifest.permission.CAMERA)))
    add(Perm("sms", R.string.r_perm_sms, R.string.r_perm_sms_use, arrayOf(Manifest.permission.SEND_SMS)))
    if (Build.VERSION.SDK_INT >= 33) add(Perm("notify", R.string.r_perm_notify, R.string.r_perm_notify_use, arrayOf(Manifest.permission.POST_NOTIFICATIONS)))
}

/**
 * หมวด "สิทธิ์ของแอป" ในหน้าตั้งค่า: สถานะ + ขอสิทธิ์ + พาไปหน้าตั้งค่าของเรื่องนั้น
 * กลับมาจากหน้าตั้งค่าเครื่องแล้วสถานะอัปเดตเอง (ON_RESUME)
 */
@Composable
fun PermissionsSection() {
    val ctx = LocalContext.current
    val owner = LocalLifecycleOwner.current
    var tick by remember { mutableIntStateOf(0) }
    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) tick++ }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
    val askedPrefs = remember { ctx.getSharedPreferences("fr_perm_asked", Context.MODE_PRIVATE) }
    var pending by remember { mutableIntStateOf(-1) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { tick++ }

    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            val list = permList()
            list.forEachIndexed { i, p ->
                @Suppress("UNUSED_EXPRESSION") tick
                val granted = p.perms.any { ContextCompat.checkSelfPermission(ctx, it) == PackageManager.PERMISSION_GRANTED }
                val asked = askedPrefs.getBoolean(p.key, false)
                val act = ctx.findActivity()
                // เคยขอแล้ว + ระบบไม่ให้ถามซ้ำ = ต้องไปเปิดเองในตั้งค่าเครื่อง
                val blocked = !granted && asked && act != null && p.perms.none { act.shouldShowRequestPermissionRationale(it) }
                val gpsOff = p.key == "location" && granted && !isLocationServiceOn(ctx)
                val (label, color) = when {
                    gpsOff -> stringResource(R.string.r_perm_gps_off) to ModeColors.Warn
                    granted -> stringResource(R.string.r_perm_granted) to ModeColors.Ok
                    blocked -> stringResource(R.string.r_perm_denied) to ModeColors.User
                    else -> stringResource(R.string.r_perm_not_granted) to Color(0xFF8A6D00)
                }
                Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(p.title), style = MaterialTheme.typography.titleMedium)
                        Text(label, color = Color.White, style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.background(color, RoundedCornerShape(99.dp)).padding(horizontal = 8.dp, vertical = 1.dp))
                        Text(stringResource(p.use), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface.copy(alpha = .75f))
                    }
                    when {
                        gpsOff -> FilledTonalButton({ openLocationSettings(ctx) }) { Text(stringResource(R.string.r_perm_turn_on_gps)) }
                        granted -> FilledTonalButton({ openAppPermissionSettings(ctx) }) { Text(stringResource(R.string.r_perm_settings)) }
                        blocked -> FilledTonalButton({ openAppPermissionSettings(ctx) }) { Text(stringResource(R.string.r_common_go_settings)) }
                        else -> FilledTonalButton({
                            askedPrefs.edit().putBoolean(p.key, true).apply(); pending = i
                            launcher.launch(p.perms)
                        }) { Text(stringResource(R.string.r_common_allow)) }
                    }
                }
                if (i < list.lastIndex) HorizontalDivider()
            }
            Text(stringResource(R.string.r_perm_revoke_hint),
                style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(vertical = 8.dp))
        }
    }
}
