package com.example.floodrescue.ui.videos

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.navigation.NavController
import com.example.floodrescue.ui.common.AppScreen

// ชั่วคราว: worker D จะเขียนไฟล์นี้ใหม่ทั้งไฟล์
@Composable
fun VideosScreen(nav: NavController, mode: String) {
    AppScreen("VideosScreen", onBack = { nav.popBackStack() }) { Text("กำลังพัฒนา") }
}
