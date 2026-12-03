package com.example.floodrescue.ui.common

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalView

/**
 * BR-013 haptic feedback — ตาราง plan.md §7.2 · ที่มาของค่า: ~/Study/haptics/patterns.json
 * หลัก: ใช้ค่าคงที่ของระบบก่อน (ระบบปรับตามมอเตอร์ของเครื่องเอง) · ทำเองเฉพาะ warning / sos / new_case
 * haptic เป็นของเสริม: ไม่ throw ไม่รอผล ปิดได้ในตั้งค่า
 */
enum class Haptic { SELECTION, TOGGLE_ON, TOGGLE_OFF, COUNTDOWN_TICK, SOS_PRESS, SUCCESS, WARNING, ERROR, NEW_CASE }

/** สิ่งที่จะเล่น — แยกจาก Android API เพื่อทดสอบด้วย unit test ได้ */
sealed interface HapticPlan {
    data class Feedback(val constant: Int) : HapticPlan
    /** primitive (id, scale, เว้นก่อนหน้า ms) · fallback = ใช้เมื่อเครื่องไม่รองรับ primitive */
    data class Composition(val parts: List<Triple<Int, Float, Int>>, val fallback: HapticPlan) : HapticPlan
    /** [ปิด, สั่น, ปิด, สั่น, …] ms */
    data class Waveform(val timings: List<Long>) : HapticPlan
}

object Haptics {
    /** อ่านจาก SettingsRepo.haptics (AppContainer อัปเดตให้) */
    @Volatile var enabled = true

    /** เคสใหม่ = config_defaultNotificationVibePattern ของ AOSP · ใช้ทั้งในแอปและ channel แจ้งเตือน */
    val NEW_CASE_TIMINGS = longArrayOf(0, 350, 250, 350)

    // ค่าคงที่ของ primitive (VibrationEffect.Composition) — เขียนเป็นตัวเลขเพื่อใช้ได้ทุก API level ใน plan()
    private const val P_CLICK = 1
    private const val P_SLOW_RISE = 5

    fun plan(h: Haptic, sdk: Int = Build.VERSION.SDK_INT): HapticPlan = when (h) {
        Haptic.SELECTION -> HapticPlan.Feedback(if (sdk >= 34) HapticFeedbackConstants.SEGMENT_TICK else HapticFeedbackConstants.CLOCK_TICK)
        Haptic.TOGGLE_ON -> HapticPlan.Feedback(if (sdk >= 34) HapticFeedbackConstants.TOGGLE_ON else HapticFeedbackConstants.CLOCK_TICK)
        Haptic.TOGGLE_OFF -> HapticPlan.Feedback(if (sdk >= 34) HapticFeedbackConstants.TOGGLE_OFF else HapticFeedbackConstants.CLOCK_TICK)
        Haptic.COUNTDOWN_TICK -> HapticPlan.Feedback(HapticFeedbackConstants.CLOCK_TICK)
        Haptic.SUCCESS -> HapticPlan.Feedback(if (sdk >= 30) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.VIRTUAL_KEY)
        Haptic.ERROR -> HapticPlan.Feedback(if (sdk >= 30) HapticFeedbackConstants.REJECT else HapticFeedbackConstants.LONG_PRESS)
        Haptic.SOS_PRESS -> HapticPlan.Composition(listOf(Triple(P_SLOW_RISE, 1f, 0), Triple(P_CLICK, 1f, 50)),
            fallback = HapticPlan.Feedback(HapticFeedbackConstants.LONG_PRESS))
        Haptic.WARNING -> HapticPlan.Composition(listOf(Triple(P_CLICK, 0.7f, 0), Triple(P_CLICK, 0.7f, 150)),
            fallback = HapticPlan.Waveform(listOf(0, 20, 150, 20)))
        Haptic.NEW_CASE -> HapticPlan.Waveform(NEW_CASE_TIMINGS.toList())
    }

    fun play(view: View, h: Haptic) {
        if (!enabled) return
        runCatching { run(view, plan(h)) }
    }

    private fun run(view: View, p: HapticPlan) {
        when (p) {
            is HapticPlan.Feedback -> view.performHapticFeedback(p.constant)
            is HapticPlan.Waveform -> vibrator(view.context)?.vibrate(VibrationEffect.createWaveform(p.timings.toLongArray(), -1))
            is HapticPlan.Composition -> {
                val v = vibrator(view.context)
                val ids = p.parts.map { it.first }.distinct().toIntArray()
                if (v != null && Build.VERSION.SDK_INT >= 30 && v.areAllPrimitivesSupported(*ids)) {
                    val c = VibrationEffect.startComposition()
                    p.parts.forEach { (id, scale, delay) -> c.addPrimitive(id, scale, delay) }
                    v.vibrate(c.compose())
                } else run(view, p.fallback)
            }
        }
    }

    private fun vibrator(ctx: Context): Vibrator? = ctx.getSystemService(Vibrator::class.java)?.takeIf { it.hasVibrator() }
}

/** ใช้ใน Compose: `val haptic = rememberHaptic(); haptic(Haptic.SUCCESS)` */
@Composable
fun rememberHaptic(): (Haptic) -> Unit {
    val view = LocalView.current
    return remember(view) { { h -> Haptics.play(view, h) } }
}
