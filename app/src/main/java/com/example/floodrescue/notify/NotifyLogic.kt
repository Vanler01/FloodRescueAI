package com.example.floodrescue.notify

/** รายการที่ต้องแจ้ง: id เคส + เป็นเคสใหม่หรือสถานะเปลี่ยน */
data class NotifyChange(val id: String, val isNew: Boolean)

/**
 * เทียบ "ลายเซ็น" ของเคส (id → สถานะ) รอบก่อนกับรอบนี้
 * prev = null คือรอบแรก (baseline) → ไม่แจ้งของเก่าที่มีอยู่แล้ว
 */
fun diffAlerts(prev: Map<String, String>?, cur: Map<String, String>): List<NotifyChange> {
    if (prev == null) return emptyList()
    return cur.mapNotNull { (id, sig) ->
        val old = prev[id]
        when {
            old == null -> NotifyChange(id, true)
            old != sig -> NotifyChange(id, false)
            else -> null
        }
    }
}

/**
 * ข้อความแจ้งเตือนมีได้แค่ "เทมเพลต + ความเร่งด่วน/สถานะ" — ไม่รับชื่อ ข้อความ หรือพิกัดเข้ามาเลย
 * template เป็นสตริงจาก resource ที่มี %1$s หนึ่งตัว
 */
fun notifyText(template: String, label: String): String = String.format(template, label)
