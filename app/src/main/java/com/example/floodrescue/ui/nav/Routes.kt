package com.example.floodrescue.ui.nav

/** เส้นทางทุกหน้า — ชื่อตายตัว (สัญญากลาง) ห้ามเปลี่ยนโดยไม่แก้ CONTRACTS */
object Routes {
    const val SPLASH = "splash"
    const val LANGUAGE = "language"          // v0.3.0 เลือกภาษา (ครั้งแรก + จากหน้ายินยอม/ตั้งค่า)
    const val CONSENT = "consent"            // หน้ายินยอมแบบแอปธนาคาร (ครั้งแรก / นโยบายเปลี่ยน)
    const val MODE = "mode"                  // เลือกโหมด: การ์ดแดงผู้ใช้ / การ์ดฟ้าผู้ช่วยเหลือ
    const val PERMISSIONS = "permissions"    // ขอสิทธิ์แบบแอปธนาคาร (หลังยินยอม แสดงครั้งเดียว)
    const val FORCE_UPDATE = "force_update"

    // โหมดผู้ใช้
    const val USER_MENU = "user"
    const val SOS = "user/sos"
    const val CASE_STATUS = "user/status"
    const val PROFILE = "user/profile"
    const val FAMILY = "user/family"
    const val EMERGENCY = "user/emergency"
    const val MY_CONSENT = "user/consent"

    // โหมดผู้ช่วยเหลือ
    const val RESCUER_MENU = "rescuer"
    const val RESCUER_READY = "rescuer/ready"
    const val RESCUER_CASES = "rescuer/cases"
    const val RESCUER_CASE = "rescuer/case/{id}"
    fun rescuerCase(id: String) = "rescuer/case/$id"
    const val RESCUER_MINE = "rescuer/mine"
    const val RESCUER_PROFILE = "rescuer/profile"
    const val RESCUER_TERMS = "rescuer/terms"

    // v0.3.0 ข้อ k: โหมดผู้ประสานงาน (ใช้ข้อตกลงผู้ช่วยเหลือเดียวกัน)
    const val COORDINATOR = "coordinator"

    // ใช้ร่วมกันทั้ง 2 โหมด (mode = user | rescuer)
    const val VIDEOS = "videos/{mode}"
    fun videos(mode: String) = "videos/$mode"
    const val SETTINGS = "settings/{mode}"
    fun settings(mode: String) = "settings/$mode"
    const val ABOUT = "about"
    const val DOC = "doc/{name}"              // name = privacy | terms | rescuer_terms | archive | licenses
    fun doc(name: String) = "doc/$name"
    const val FEEDBACK = "feedback/{mode}"
    fun feedback(mode: String) = "feedback/$mode"
}
