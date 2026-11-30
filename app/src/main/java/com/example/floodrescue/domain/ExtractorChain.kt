package com.example.floodrescue.domain

import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeout

/** ระดับ AI ที่ผู้ใช้ยินยอม (BR-002): LOCAL = ในเครื่อง · CLOUD_SCRUBBED = C · CLOUD_FULL = A */
enum class AiLevel { LOCAL, CLOUD_SCRUBBED, CLOUD_FULL }

/** AI คลาวด์: รับแค่ข้อความ (ไม่มีพิกัด) */
interface CloudExtractor {
    val name: String
    suspend fun extract(text: String): IncidentDraft
}

/** v0.2.0 ยังไม่เลือกผู้ให้บริการจริง → mock ที่ทำงานเหมือนคลาวด์ (ใช้ตัวจับคำ + หน่วงเวลา) ทดสอบได้ไม่จำกัด */
class MockCloudExtractor(private val delayMs: Long = 600, private val down: () -> Boolean = { false }) : CloudExtractor {
    override val name = "cloud (mock)"
    val requests = mutableListOf<String>()   // ไว้ให้ test ตรวจว่าไม่มีพิกัด/ข้อมูลส่วนตัว
    override suspend fun extract(text: String): IncidentDraft {
        requests += text
        delay(delayMs)
        if (down()) error("cloud down")
        return KeywordExtractor.extract(text).copy(source = name)
    }
}

/** Gemini Nano (ML Kit GenAI) — เครื่องที่รองรับเท่านั้น · v0.2.0 ยังไม่ต่อจริง (ช่องอนาคต) */
interface OnDeviceLlm {
    fun isAvailable(): Boolean
    suspend fun extract(text: String): IncidentDraft
}

object NoOnDeviceLlm : OnDeviceLlm {
    override fun isAvailable() = false
    override suspend fun extract(text: String) = KeywordExtractor.extract(text)
}

data class ChainResult(val draft: IncidentDraft, val trace: List<String>, val cloudPayload: String?)

class ExtractorChain(
    private val cloud: CloudExtractor,
    private val onDevice: OnDeviceLlm = NoOnDeviceLlm,
    private val timeoutMs: Long = 4000,
) {
    suspend fun run(text: String, level: AiLevel, online: Boolean): ChainResult {
        val trace = mutableListOf<String>()
        val t = text.trim()
        if (t.isEmpty()) {
            trace += "ไม่มีข้อความ → ใช้ปุ่มลัด/กรอกเอง (ช่องที่ไม่รู้ = ไม่ทราบ)"
            return ChainResult(IncidentDraft(source = "manual"), trace, null)
        }
        var payload: String? = null
        if (level != AiLevel.LOCAL && online) {
            payload = if (level == AiLevel.CLOUD_SCRUBBED) PiiScrubber.scrub(t) else t
            trace += "ยินยอม AI คลาวด์ (${if (level == AiLevel.CLOUD_SCRUBBED) "ลบข้อมูลส่วนตัวก่อน" else "แบบเต็ม"}) + มีเน็ต → ${cloud.name}"
            try {
                val d = withTimeout(timeoutMs) { cloud.extract(payload) }
                trace += "คลาวด์ตอบทันเวลา"
                return ChainResult(d.validated(), trace, payload)
            } catch (e: TimeoutCancellationException) {
                trace += "คลาวด์ช้าเกิน ${timeoutMs / 1000} วิ → ใช้ในเครื่อง"
            } catch (e: Exception) {
                trace += "คลาวด์ใช้ไม่ได้ → ใช้ในเครื่อง"
            }
        } else if (level != AiLevel.LOCAL) {
            trace += "ยินยอมคลาวด์ แต่ไม่มีเน็ต → ใช้ในเครื่อง"
        } else {
            trace += "เลือกใช้แค่ในเครื่อง"
        }
        if (onDevice.isAvailable()) {
            trace += "เครื่องรองรับ Gemini Nano"
            return ChainResult(onDevice.extract(t).validated(), trace, payload)
        }
        trace += "ตัวจับคำภาษาไทยในเครื่อง"
        return ChainResult(KeywordExtractor.extract(t).validated(), trace, payload)
    }
}
