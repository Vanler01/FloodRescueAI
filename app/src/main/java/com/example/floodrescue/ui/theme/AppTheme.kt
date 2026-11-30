package com.example.floodrescue.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.example.floodrescue.data.store.AppThemeId

/** สีความหมายตายตัวทุกธีม: โหมดผู้ใช้ = แดง · โหมดผู้ช่วยเหลือ = ฟ้า (แบบการ์ด 2 ใบของ RabbitRewards) */
object ModeColors {
    val User = Color(0xFFD32F2F)
    val UserDark = Color(0xFF9A1B1B)
    val Rescuer = Color(0xFF1565C0)
    val RescuerDark = Color(0xFF0B3C7A)
    val Ok = Color(0xFF2E7D32)
    val Warn = Color(0xFFF57C00)
}

/** ตัวอักษรใหญ่กว่ามาตรฐานเล็กน้อย: ผู้ใช้หลายคนเป็นผู้สูงอายุ/อยู่ในภาวะตกใจ */
private val Readable = Typography(
    headlineSmall = TextStyle(fontSize = 24.sp, fontWeight = FontWeight.Bold, lineHeight = 32.sp),
    titleLarge = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.Bold, lineHeight = 30.sp),
    titleMedium = TextStyle(fontSize = 18.sp, fontWeight = FontWeight.SemiBold, lineHeight = 26.sp),
    bodyLarge = TextStyle(fontSize = 17.sp, lineHeight = 26.sp),
    bodyMedium = TextStyle(fontSize = 15.sp, lineHeight = 22.sp),
    labelLarge = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold),
)

private fun schemeFor(id: AppThemeId) = when (id) {
    AppThemeId.RESCUE_BLUE -> lightColorScheme(
        primary = Color(0xFF1565C0), onPrimary = Color.White, primaryContainer = Color(0xFFD6E6FA),
        secondary = Color(0xFFF9A825), background = Color(0xFFF4F7FB), surface = Color.White,
        surfaceVariant = Color(0xFFE6EDF5), onBackground = Color(0xFF14212E), onSurface = Color(0xFF14212E),
    )
    AppThemeId.EMERGENCY_RED -> lightColorScheme(
        primary = Color(0xFFC62828), onPrimary = Color.White, primaryContainer = Color(0xFFFADADA),
        secondary = Color(0xFF37474F), background = Color(0xFFFBF5F4), surface = Color.White,
        surfaceVariant = Color(0xFFF3E4E2), onBackground = Color(0xFF231716), onSurface = Color(0xFF231716),
    )
    AppThemeId.FLOOD_TEAL -> lightColorScheme(
        primary = Color(0xFF00796B), onPrimary = Color.White, primaryContainer = Color(0xFFCDEBE6),
        secondary = Color(0xFF0277BD), background = Color(0xFFF2F8F7), surface = Color.White,
        surfaceVariant = Color(0xFFE0EEEB), onBackground = Color(0xFF102421), onSurface = Color(0xFF102421),
    )
    AppThemeId.HIGH_CONTRAST -> darkColorScheme(
        primary = Color(0xFFFFD54F), onPrimary = Color.Black, primaryContainer = Color(0xFF3A3000),
        secondary = Color(0xFF80D8FF), background = Color(0xFF000000), surface = Color(0xFF121212),
        surfaceVariant = Color(0xFF1E1E1E), onBackground = Color.White, onSurface = Color.White,
    )
}

@Composable
fun FloodTheme(themeId: AppThemeId, content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = schemeFor(themeId), typography = Readable, content = content)
}
