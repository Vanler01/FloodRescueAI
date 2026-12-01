package com.example.floodrescue.ui.onboarding

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.navigation.NavController
import com.example.floodrescue.R
import com.example.floodrescue.ui.nav.Routes

/** v0.3.0 ปุ่มเปลี่ยนภาษา (🌐) บนหน้าที่ยังไม่มีเมนู — ไปหน้าเลือกภาษา */
@Composable
internal fun LangButton(nav: NavController) {
    val title = stringResource(R.string.lang_title)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
        IconButton(
            onClick = { nav.navigate(Routes.LANGUAGE) },
            modifier = Modifier.testTag("open-lang").semantics { contentDescription = title },
        ) { Text("🌐") }
    }
}
