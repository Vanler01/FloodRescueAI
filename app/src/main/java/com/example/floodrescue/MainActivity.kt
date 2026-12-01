package com.example.floodrescue

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.example.floodrescue.data.store.AppThemeId
import com.example.floodrescue.ui.nav.AppNavigation
import com.example.floodrescue.ui.theme.FloodTheme

class MainActivity : ComponentActivity() {
    /** v0.3.0: ภาษาที่ผู้ใช้เลือก (12 ภาษา) */
    override fun attachBaseContext(newBase: android.content.Context) { super.attachBaseContext(com.example.floodrescue.ui.common.Lang.wrap(newBase)) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as FloodApp).container
        setContent {
            val theme by container.settings.theme.collectAsState(initial = AppThemeId.RESCUE_BLUE)
            FloodTheme(theme) { AppNavigation() }
        }
    }
}
