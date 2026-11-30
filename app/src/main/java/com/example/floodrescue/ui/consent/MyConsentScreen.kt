package com.example.floodrescue.ui.consent

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.navigation.NavController
import com.example.floodrescue.ui.common.AppScreen

// ชั่วคราว: worker A จะเขียนไฟล์นี้ใหม่ทั้งไฟล์
@Composable
fun MyConsentScreen(nav: NavController) {
    AppScreen("MyConsentScreen", onBack = { nav.popBackStack() }) { Text("กำลังพัฒนา") }
}
