package com.example.floodrescue.ui.onboarding

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.example.floodrescue.ui.common.AppScreen
import com.example.floodrescue.ui.common.Lang
import com.example.floodrescue.ui.common.tr

/** หน้าเลือกภาษา: ครั้งแรก (ก่อนหน้ายินยอม) และจากปุ่มภาษาในหน้ายินยอม/ตั้งค่า · เลือกแล้วเริ่มแอปใหม่ด้วยภาษานั้น */
@Composable
fun LanguageScreen(nav: NavController) {
    val ctx = LocalContext.current
    val cur = Lang.saved(ctx)
    AppScreen(tr("lang.title"), onBack = if (nav.previousBackStackEntry != null) ({ nav.popBackStack() }) else null, subtitle = tr("lang.subtitle")) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Lang.LANGS.forEach { (code, name) ->
                val mod = Modifier.fillMaxWidth().heightIn(min = 56.dp).testTag("lang-$code")
                if (code == cur) Button({ Lang.apply(ctx, code) }, mod, shape = RoundedCornerShape(14.dp)) { Text(name, style = MaterialTheme.typography.titleMedium) }
                else OutlinedButton({ Lang.apply(ctx, code) }, mod, shape = RoundedCornerShape(14.dp), colors = ButtonDefaults.outlinedButtonColors()) { Text(name, style = MaterialTheme.typography.titleMedium) }
            }
            if (cur != null && cur != "th") Text(tr("lang.machine_note"), style = MaterialTheme.typography.bodySmall)
            // เลือกแล้ว: Activity เริ่มใหม่แต่ Android กู้หน้านี้คืน → ต้องมีปุ่มไปต่อ (เดิมติดอยู่หน้านี้ กดกลับ = ออกจากแอป)
            if (cur != null) Button({
                if (nav.previousBackStackEntry != null) nav.popBackStack()
                else nav.navigate(com.example.floodrescue.ui.nav.Routes.SPLASH) { popUpTo(0) { inclusive = true } }
            }, Modifier.fillMaxWidth().heightIn(min = 56.dp).testTag("lang-continue"), shape = RoundedCornerShape(14.dp)) {
                Text(tr("common.continue"), style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}
