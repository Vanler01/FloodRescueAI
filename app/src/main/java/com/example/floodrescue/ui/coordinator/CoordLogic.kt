package com.example.floodrescue.ui.coordinator

import com.example.floodrescue.data.Envelope
import com.example.floodrescue.data.IncidentPayload
import com.example.floodrescue.data.backend.PresenceInfo
import com.example.floodrescue.data.crypto.RecipientKey

/** เคสที่ผู้ประสานงานเห็น · payload = null เมื่อกุญแจของเราไม่อยู่ในรายชื่อผู้รับ (ยังไม่ได้รับกุญแจ) */
data class CoordCase(val env: Envelope, val payload: IncidentPayload?)

const val AVAILABLE_MS = 30 * 60_000L

/** เรียงตามความเร่งด่วนสูงก่อน แล้วเก่าก่อน · ถอดไม่ได้ไว้ท้าย (เหมือนเว็บ sortCoordCases) */
fun sortCoordCases(list: List<CoordCase>): List<CoordCase> =
    list.sortedWith(compareByDescending<CoordCase> { it.payload?.priority?.level ?: -1 }.thenBy { it.env.createdAt })

private fun PresenceInfo.available(now: Long) = role != "coordinator" && now - seenAt <= AVAILABLE_MS

/** จำนวนผู้ช่วยเหลือที่พร้อม (seenAt ≤ 30 นาที, ไม่ใช่ผู้ประสานงาน) ต่อ cell */
fun availableByCell(rows: List<PresenceInfo>, now: Long): Map<String, Int> =
    rows.filter { it.available(now) }.groupingBy { it.cell }.eachCount()

/** รายการให้เลือกมอบหมาย: อยู่ใน findRescuers และออนไลน์จริงตามทะเบียน */
fun pickableRescuers(found: List<RecipientKey>, rows: List<PresenceInfo>, now: Long): List<RecipientKey> {
    val ok = rows.filter { it.available(now) }.map { it.keyId }.toSet()
    return found.filter { it.keyId in ok }
}
