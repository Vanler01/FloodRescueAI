package com.example.floodrescue.ui.rescuer

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.example.floodrescue.ui.common.AppScreen
import com.example.floodrescue.ui.common.appContainer
import com.example.floodrescue.ui.theme.ModeColors
import kotlinx.coroutines.launch

@Composable
fun RescuerReadyScreen(nav: NavController) {
    val c = appContainer()
    val scope = rememberCoroutineScope()
    val cell by c.rescuer.onlineCell.collectAsState()
    val online = cell != null
    var msg by rememberSaveable { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var needSettings by remember { mutableStateOf(false) }
    var lastReport by rememberSaveable { mutableLongStateOf(0L) }

    fun goOnline() {
        scope.launch {
            busy = true
            val loc = c.currentLocation()
            if (loc == null) { msg = "ไม่พบตำแหน่ง — เปิด GPS หรืออนุญาตตำแหน่งในตั้งค่า"; needSettings = true }
            else {
                try { c.rescuer.goOnline(loc.latitude, loc.longitude); lastReport = System.currentTimeMillis(); msg = null }
                catch (e: Exception) { msg = "ออนไลน์ไม่สำเร็จ ตรวจเน็ตแล้วลองใหม่" }
            }
            busy = false
        }
    }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
        if (r.values.any { it }) goOnline() else { msg = "ต้องอนุญาตตำแหน่งจึงจะรับเคสใกล้คุณได้"; needSettings = true }
    }
    AppScreen("พร้อมช่วยเหลือ", onBack = { nav.popBackStack() }, subtitle = "เปิดเพื่อรับเคสใกล้คุณ", headerColor = ModeColors.Rescuer) {
        Card(Modifier.fillMaxWidth()) {
            Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("พร้อมช่วยเหลือ", style = MaterialTheme.typography.headlineSmall)
                    Text(if (online) "ออนไลน์" else "ออฟไลน์", color = if (online) ModeColors.Ok else ModeColors.Warn, style = MaterialTheme.typography.titleMedium)
                }
                Switch(online, enabled = !busy, onCheckedChange = { on ->
                    if (on) permLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                    else scope.launch { c.rescuer.goOffline() }
                })
            }
        }
        msg?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyLarge) }
        if (needSettings) {
            val ctx = androidx.compose.ui.platform.LocalContext.current
            androidx.compose.material3.OutlinedButton({
                if (com.example.floodrescue.ui.settings.isLocationServiceOn(ctx)) com.example.floodrescue.ui.settings.openAppPermissionSettings(ctx)
                else com.example.floodrescue.ui.settings.openLocationSettings(ctx)
            }, Modifier.fillMaxWidth()) { Text("ไปตั้งค่าตำแหน่ง") }
        }
        if (online) {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("โซนของคุณ: $cell (ช่องประมาณ 5×5 กม.)", style = MaterialTheme.typography.bodyLarge)
                    Text("รายงานตัวล่าสุด: ${if (lastReport > 0) ago(lastReport) else "เมื่อสักครู่"} (รายงานซ้ำทุก 15 นาที)", style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        Text("ส่งแค่พื้นที่หยาบ ~5 กม. ลบทันทีเมื่อปิด ไม่ส่งตำแหน่งตอนอยู่เบื้องหลัง", style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface)
    }
}
