package com.example.floodrescue.ui.onboarding

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.navigation.NavController
import com.example.floodrescue.ui.common.AppScreen

// ชั่วคราว: worker A จะเขียนไฟล์นี้ใหม่ทั้งไฟล์
@Composable
fun ModeChooserScreen(nav: NavController) {
    AppScreen("ModeChooserScreen", onBack = { nav.popBackStack() }) { Text("กำลังพัฒนา") }
}
