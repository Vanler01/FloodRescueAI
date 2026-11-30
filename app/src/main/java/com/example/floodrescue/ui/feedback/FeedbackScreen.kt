package com.example.floodrescue.ui.feedback

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.navigation.NavController
import com.example.floodrescue.ui.common.AppScreen

// ชั่วคราว: worker E จะเขียนไฟล์นี้ใหม่ทั้งไฟล์
@Composable
fun FeedbackScreen(nav: NavController, mode: String) {
    AppScreen("FeedbackScreen", onBack = { nav.popBackStack() }) { Text("กำลังพัฒนา") }
}
