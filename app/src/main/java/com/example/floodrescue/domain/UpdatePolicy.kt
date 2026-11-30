package com.example.floodrescue.domain

/** ค่าที่ server กำหนด (/appConfig/android) */
data class AppConfig(
    val latestVersionName: String,
    val latestVersionCode: Int,
    val minSupportedVersionCode: Int,
    val criticalVersionCode: Int = 0,
    val criticalMessage: String = "",
    val downloadUrl: String = "",
    val changelog: String = "",
)

enum class UpdateState {
    UP_TO_DATE,      // ล่าสุดแล้ว
    AVAILABLE,       // มีเวอร์ชันใหม่ทั่วไป → จุดแดงที่ตั้งค่า
    CRITICAL,        // แพตช์สำคัญ → แจ้งเตือน + แถบเตือนบนเมนู
    FORCE,           // เก่าเกินไป → บังคับอัปเดต (แต่ยังโทร 1669 / ส่ง SMS ได้)
}

object UpdatePolicy {
    fun evaluate(currentVersionCode: Int, config: AppConfig?): UpdateState = when {
        config == null -> UpdateState.UP_TO_DATE   // ไม่รู้ค่าจาก server = ไม่บล็อกผู้ใช้
        // ค่าผิดปกติ (min > latest) หรือไม่มีลิงก์ดาวน์โหลด → ไม่ขังผู้ใช้ไว้ แค่เตือนแรงสุด
        currentVersionCode < config.minSupportedVersionCode &&
            (config.minSupportedVersionCode > config.latestVersionCode || !config.downloadUrl.startsWith("https://")) -> UpdateState.CRITICAL
        currentVersionCode < config.minSupportedVersionCode -> UpdateState.FORCE
        currentVersionCode < config.criticalVersionCode -> UpdateState.CRITICAL
        currentVersionCode < config.latestVersionCode -> UpdateState.AVAILABLE
        else -> UpdateState.UP_TO_DATE
    }
}
