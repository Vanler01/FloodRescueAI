package com.example.floodrescue.ui.settings

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.navigation.NavController
import com.example.floodrescue.ui.common.ActionRow
import com.example.floodrescue.ui.common.AppScreen
import com.example.floodrescue.ui.common.ExpandableCard
import com.example.floodrescue.ui.common.appContainer
import com.example.floodrescue.ui.nav.Routes
import com.example.floodrescue.ui.theme.ModeColors

@Composable
fun AboutScreen(nav: NavController) {
    val c = appContainer()
    AppScreen("เกี่ยวกับ FloodRescue AI", onBack = { nav.popBackStack() }, subtitle = "เวอร์ชัน ${c.versionName}", headerColor = ModeColors.Rescuer) {
        ExpandableCard("แอปนี้คืออะไร", "ขอความช่วยเหลือช่วงน้ำท่วม ปลอดภัย เป็นส่วนตัว", initiallyOpen = true) {
            Text("มี 2 โหมดในแอปเดียว", style = MaterialTheme.typography.bodyLarge)
            Text("• ผู้ใช้ทั่วไป: กด SOS บอกว่าเกิดอะไรขึ้น จัดการข้อมูลตัวเอง ครอบครัว และความยินยอม", style = MaterialTheme.typography.bodyMedium)
            Text("• ผู้ช่วยเหลือ: ดูเคสใกล้ตัว นำทาง และอัปเดตสถานะ", style = MaterialTheme.typography.bodyMedium)
            Text("แอปนี้ไม่แทนสายด่วน ถ้าอันตรายถึงชีวิตให้โทร 1669 ก่อนเสมอ", style = MaterialTheme.typography.bodyMedium)
        }
        ExpandableCard("ทำงานอย่างไร (5 ขั้น)", "กด SOS ถึงลบข้อมูลเมื่อจบเคส") {
            listOf(
                "1. กด SOS แล้วพิมพ์หรือพูดสั้น ๆ",
                "2. AI ช่วยกรอกแบบฟอร์มในเครื่อง (ใช้คลาวด์เฉพาะเมื่อคุณยินยอม)",
                "3. ข้อมูลถูกเข้ารหัสก่อนออกจากเครื่อง",
                "4. ถึงผู้ช่วยเหลือใกล้คุณและครอบครัวที่ตั้งไว้เท่านั้น",
                "5. ลบเมื่อเคสจบหรือครบ 24 ชั่วโมง",
            ).forEach { Text(it, style = MaterialTheme.typography.bodyMedium) }
        }
        ExpandableCard("คำมั่นเรื่องความเป็นส่วนตัว", "และสิ่งที่เราสัญญาไม่ได้") {
            Text("สิ่งที่เราทำ", style = MaterialTheme.typography.titleMedium)
            Text("• ข้อมูลของคุณเก็บในเครื่องและเข้ารหัส ไม่ส่งขึ้นเซิร์ฟเวอร์จนกว่าคุณจะกด SOS", style = MaterialTheme.typography.bodyMedium)
            Text("• ขอตำแหน่งเฉพาะตอนกด SOS (และตอนผู้ช่วยเหลือเปิดพร้อมช่วย) ไม่ติดตามเบื้องหลัง", style = MaterialTheme.typography.bodyMedium)
            Text("• ไม่มีโฆษณา ไม่มีระบบวิเคราะห์พฤติกรรม", style = MaterialTheme.typography.bodyMedium)
            Text("สิ่งที่สัญญาไม่ได้", style = MaterialTheme.typography.titleMedium)
            Text("• SMS ถึงครอบครัวไม่เข้ารหัส", style = MaterialTheme.typography.bodyMedium)
            Text("• เซิร์ฟเวอร์เห็น IP เวลา และพื้นที่หยาบ (~5 กม.)", style = MaterialTheme.typography.bodyMedium)
            Text("• ผู้ช่วยเหลือแคปหน้าจอได้ และอาจไม่มีผู้ช่วยเหลือในพื้นที่คุณ", style = MaterialTheme.typography.bodyMedium)
        }
        ExpandableCard("ใครทำ", "โครงการการศึกษา") {
            Text("โครงการต่อยอดจากงาน 15.1a วิชา [course] (การพัฒนาซอฟต์แวร์อุปกรณ์ไร้สาย) เพื่อการเรียนรู้ ไม่ใช่บริการของหน่วยงานรัฐ", style = MaterialTheme.typography.bodyMedium)
        }
        ExpandableCard("เวอร์ชันและเอกสาร", "FloodRescue AI ${c.versionName} (build ${c.versionCode})") {
            ActionRow("นโยบายความเป็นส่วนตัวฉบับเต็ม", "เปิด") { nav.navigate(Routes.doc("privacy")) }
            ActionRow("ข้อตกลงการใช้งาน", "เปิด") { nav.navigate(Routes.doc("terms")) }
        }
    }
}
