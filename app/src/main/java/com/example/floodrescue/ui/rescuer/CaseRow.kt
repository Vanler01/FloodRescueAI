package com.example.floodrescue.ui.rescuer

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.floodrescue.data.CaseStatus
import com.example.floodrescue.data.IncidentPayload
import com.example.floodrescue.data.RescuerCase
import com.example.floodrescue.ui.theme.ModeColors

internal fun unk(v: Int?): String = v?.toString() ?: "ไม่ทราบ"

internal fun ago(at: Long): String {
    val m = ((System.currentTimeMillis() - at) / 60_000).coerceAtLeast(0)
    return when {
        m < 1 -> "เมื่อสักครู่"
        m < 60 -> "$m นาทีที่แล้ว"
        m < 1440 -> "${m / 60} ชม.ที่แล้ว"
        else -> "${m / 1440} วันที่แล้ว"
    }
}

internal fun peopleSummary(p: IncidentPayload): String {
    val d = p.draft
    val parts = listOfNotNull(
        d.totalPeople?.let { "$it คน" },
        d.elders?.let { "ผู้สูงอายุ $it" },
        d.children?.let { "เด็ก $it" },
        d.bedridden?.let { "ติดเตียง $it" },
    )
    return if (parts.isEmpty()) "ยังไม่ทราบจำนวนคน" else parts.joinToString(" · ")
}

@Composable
internal fun Chip(text: String, color: Color) {
    Text(text, color = Color.White, style = MaterialTheme.typography.labelLarge,
        modifier = Modifier.background(color, RoundedCornerShape(99.dp)).padding(horizontal = 10.dp, vertical = 3.dp))
}

/** แถวเคส: แถบสีความเร่งด่วน + สรุปสำคัญก่อน */
@Composable
internal fun CaseRow(c: RescuerCase, onClick: () -> Unit) {
    val p = c.payload
    val col = Color(p.priority.colorHex)
    Card(Modifier.fillMaxWidth().clickable(onClick = onClick), shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), elevation = CardDefaults.cardElevation(2.dp)) {
        Row(Modifier.height(IntrinsicSize.Min)) {
            Box(Modifier.width(10.dp).fillMaxHeight().background(col))
            Column(Modifier.padding(14.dp)) {
                Text(p.priority.labelTh, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = col)
                Text("คะแนน ${p.score} · ${peopleSummary(p)}", style = MaterialTheme.typography.bodyMedium)
                val water = p.draft.waterLabel.ifBlank { p.draft.water?.toString() ?: "" }
                Text((if (water.isBlank()) "" else "น้ำ: $water · ") + ago(p.createdAt), style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = .7f))
                Row(Modifier.padding(top = 6.dp)) {
                    if (!p.hasGps) { Chip("ไม่มี GPS", ModeColors.Warn); androidx.compose.foundation.layout.Spacer(Modifier.width(6.dp)) }
                    if (c.myStatus != CaseStatus.SENT) Chip(c.myStatus.labelTh, ModeColors.Rescuer)
                }
            }
        }
    }
}
