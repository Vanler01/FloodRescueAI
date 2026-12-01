package com.example.floodrescue.ui.settings

import com.example.floodrescue.R
import androidx.compose.ui.res.stringResource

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
    "privacy" to R.string.r_doc_privacy,
    "terms" to R.string.r_doc_terms,
    "rescuer_terms" to R.string.r_doc_rescuer_terms,
    "archive" to R.string.r_doc_archive,
    "licenses" to R.string.r_doc_licenses,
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
    AppScreen(stringResource(DOC_TITLES[safe] ?: R.string.r_doc_default), onBack = { nav.popBackStack() }, scrollable = !exists) {
        if (!exists) {
            Text(stringResource(R.string.r_doc_missing), modifier = Modifier.padding(top = 16.dp))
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
