package com.example.floodrescue

import android.view.HapticFeedbackConstants as C
import com.example.floodrescue.ui.common.Haptic
import com.example.floodrescue.ui.common.HapticPlan
import com.example.floodrescue.ui.common.Haptics
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** BR-013 — ตาราง plan.md §7.2: ค่าที่เล่นต้องตรงตาม API level และทุกแบบที่ทำเองต้องมีทางสำรอง */
class HapticsTest {
    private fun fb(h: Haptic, sdk: Int) = (Haptics.plan(h, sdk) as HapticPlan.Feedback).constant

    @Test fun systemConstants_switchByApiLevel() {
        assertEquals(C.VIRTUAL_KEY, fb(Haptic.SUCCESS, 29)); assertEquals(C.CONFIRM, fb(Haptic.SUCCESS, 30))
        assertEquals(C.LONG_PRESS, fb(Haptic.ERROR, 29)); assertEquals(C.REJECT, fb(Haptic.ERROR, 30))
        assertEquals(C.CLOCK_TICK, fb(Haptic.SELECTION, 33)); assertEquals(C.SEGMENT_TICK, fb(Haptic.SELECTION, 34))
        assertEquals(C.CLOCK_TICK, fb(Haptic.TOGGLE_ON, 33)); assertEquals(C.TOGGLE_ON, fb(Haptic.TOGGLE_ON, 34))
        assertEquals(C.CLOCK_TICK, fb(Haptic.TOGGLE_OFF, 26)); assertEquals(C.TOGGLE_OFF, fb(Haptic.TOGGLE_OFF, 37))
        assertEquals(C.CLOCK_TICK, fb(Haptic.COUNTDOWN_TICK, 26))
    }

    @Test fun everyPattern_playableOnMinSdk_andShort() {
        for (h in Haptic.entries) {
            var p = Haptics.plan(h, 26)
            if (p is HapticPlan.Composition) {
                // ช่วงเว้นระหว่างจังหวะ ≥ 50 ms (กฎ R2 ของ ~/Study/haptics)
                assertTrue("$h gap", p.parts.drop(1).all { it.third >= 50 })
                p = p.fallback          // API 26 ไม่มี primitive → ต้องเล่นทางสำรองได้
            }
            assertTrue("$h fallback", p !is HapticPlan.Composition)
            if (p is HapticPlan.Waveform) assertTrue("$h ≤ 1000 ms", p.timings.sum() <= 1000)
        }
    }

    @Test fun newCase_sameRhythmAsNotificationChannel() {
        assertEquals(listOf(0L, 350, 250, 350), (Haptics.plan(Haptic.NEW_CASE, 34) as HapticPlan.Waveform).timings)
    }
}
