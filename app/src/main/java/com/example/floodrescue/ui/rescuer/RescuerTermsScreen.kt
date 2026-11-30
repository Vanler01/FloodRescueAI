package com.example.floodrescue.ui.rescuer

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.navigation.NavController
import com.example.floodrescue.ui.common.AppScreen
import com.example.floodrescue.ui.common.BigButton
import com.example.floodrescue.ui.common.appContainer
import com.example.floodrescue.ui.nav.Routes
import com.example.floodrescue.ui.theme.ModeColors
import kotlinx.coroutines.launch

private val POINTS = listOf(
    "ใช้ข้อมูลเพื่อช่วยเหลือเท่านั้น ห้ามแคปหน้าจอหรือส่งต่อ",
    "ส่งตำแหน่งแบบหยาบ (~5 กม.) เฉพาะตอนออนไลน์ และลบเมื่อออฟไลน์",
    "นำทางด้วย Google Maps = Google จะรู้พิกัดปลายทาง",
    "Google Maps ไม่รู้ว่าถนนไหนน้ำท่วม — ประเมินทางเองเสมอ",
    "ปิดเคสให้เร็ว ข้อมูลเคสในเครื่องจะถูกลบ",
    "ใช้ผิดวัตถุประสงค์ จะถูกถอดสิทธิ์รับเคส",
)

@Composable
fun RescuerTermsScreen(nav: NavController) {
    val c = appContainer()
    val scope = rememberCoroutineScope()
    val accepted by c.settings.rescuerTermsAccepted.collectAsState(initial = false)
    var checked by rememberSaveable { mutableStateOf(false) }
    AppScreen("ข้อตกลงผู้ช่วยเหลือ", onBack = { nav.popBackStack() }, subtitle = "อ่านสั้น ๆ 6 ข้อ", headerColor = ModeColors.Rescuer) {
        POINTS.forEachIndexed { i, t ->
            Card(Modifier.fillMaxWidth()) { Text("${i + 1}. $t", Modifier.padding(14.dp), style = MaterialTheme.typography.bodyLarge) }
        }
        TextButton({ nav.navigate(Routes.doc("rescuer_terms")) }) { Text("อ่านฉบับเต็ม") }
        if (accepted) {
            Text("คุณยอมรับข้อตกลงแล้ว", color = ModeColors.Ok, style = MaterialTheme.typography.titleMedium)
            BigButton("กลับเมนู", ModeColors.Rescuer) { nav.popBackStack() }
        } else {
            Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable { checked = !checked }, verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked, { checked = it })
                Spacer(Modifier.width(8.dp))
                Text("ฉันอ่านและยอมรับข้อตกลงผู้ช่วยเหลือ", Modifier.weight(1f))
            }
            BigButton("ยอมรับ", ModeColors.Rescuer, enabled = checked) {
                scope.launch { c.settings.setRescuerTermsAccepted(true); nav.popBackStack() }
            }
        }
    }
}
