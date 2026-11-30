package com.example.floodrescue.ui.user

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.navigation.NavController
import com.example.floodrescue.ui.common.AppScreen

// ชั่วคราว: worker B จะเขียนไฟล์นี้ใหม่ทั้งไฟล์
@Composable
fun CaseStatusScreen(nav: NavController) {
    AppScreen("CaseStatusScreen", onBack = { nav.popBackStack() }) { Text("กำลังพัฒนา") }
}
