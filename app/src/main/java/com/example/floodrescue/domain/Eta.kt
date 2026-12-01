package com.example.floodrescue.domain

import kotlin.math.asin
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.roundToLong
import kotlin.math.sin
import kotlin.math.sqrt

/** v0.3.0 ข้อ e: ระยะทาง/เวลาถึงของผู้ช่วยเหลือ — ตรงกับ roadKm/etaMin/progress ใน web/src/frcore.js (เทสต์ร่วม web/test/vectors/eta.json) */
object Eta {
    /** ระยะทางถนนโดยประมาณ = เส้นตรง × 1.3 (กม. ปัด 3 ตำแหน่ง) */
    fun roadKm(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
        val r = 6371.0088
        fun rad(x: Double) = x * Math.PI / 180
        val dp = rad(lat2 - lat1); val dl = rad(lng2 - lng1)
        val h = sin(dp / 2) * sin(dp / 2) + cos(rad(lat1)) * cos(rad(lat2)) * sin(dl / 2) * sin(dl / 2)
        return (2 * r * asin(sqrt(h)) * 1.3 * 1000).roundToLong() / 1000.0
    }
    /** นาทีที่จะถึง (~20 กม./ชม.) · ≤ 50 ม. = 0 */
    fun etaMin(km: Double): Int = if (km <= 0.05) 0 else maxOf(1, ceil(km / 20 * 60).toInt())
    fun progress(firstKm: Double, nowKm: Double): Double = if (firstKm <= 0) 1.0 else (1 - nowKm / firstKm).coerceIn(0.0, 1.0)
}
