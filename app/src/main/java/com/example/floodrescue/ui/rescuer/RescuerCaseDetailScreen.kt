package com.example.floodrescue.ui.rescuer

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.navigation.NavController
import com.example.floodrescue.ui.common.AppScreen

// ชั่วคราว: worker C จะเขียนไฟล์นี้ใหม่ทั้งไฟล์
@Composable
fun RescuerCaseDetailScreen(nav: NavController, id: String) {
    AppScreen("RescuerCaseDetailScreen", onBack = { nav.popBackStack() }) { Text("กำลังพัฒนา") }
}
