package com.example.floodrescue.ui.settings

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.navigation.NavController
import com.example.floodrescue.ui.common.AppScreen

// ชั่วคราว: worker E จะเขียนไฟล์นี้ใหม่ทั้งไฟล์
@Composable
fun SettingsScreen(nav: NavController, mode: String) {
    AppScreen("SettingsScreen", onBack = { nav.popBackStack() }) { Text("กำลังพัฒนา") }
}
