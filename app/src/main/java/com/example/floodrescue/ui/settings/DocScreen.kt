package com.example.floodrescue.ui.settings

import android.annotation.SuppressLint
import android.webkit.WebView
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.navigation.NavController
import com.example.floodrescue.ui.common.AppScreen

private val DOC_TITLES = mapOf(
    "privacy" to "นโยบายความเป็นส่วนตัว",
    "terms" to "ข้อตกลงการใช้งาน",
    "rescuer_terms" to "ข้อตกลงผู้ช่วยเหลือ",
    "archive" to "การเก็บบันทึกปิดผนึก 90 วัน",
    "licenses" to "ไลบรารีโอเพนซอร์ส",
)

/** เปิดเอกสารออฟไลน์จาก assets/docs/<name>.html (ปิด JavaScript และเครือข่าย) */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun DocScreen(nav: NavController, name: String) {
    val ctx = LocalContext.current
    val safe = name.filter { it.isLetterOrDigit() || it == '_' }
    val exists = remember(safe) {
        runCatching { ctx.assets.list("docs")?.contains("$safe.html") == true }.getOrDefault(false)
    }
    AppScreen(DOC_TITLES[safe] ?: "เอกสาร", onBack = { nav.popBackStack() }, scrollable = !exists) {
        if (!exists) {
            Text("ไม่พบเอกสาร", modifier = Modifier.padding(top = 16.dp))
        } else {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { WebView(it).apply {
                    settings.javaScriptEnabled = false
                    settings.blockNetworkLoads = true
                    loadUrl("file:///android_asset/docs/$safe.html")
                } },
            )
        }
    }
}
