package com.example.floodrescue.ui.rescuer

import com.example.floodrescue.R
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalContext
import com.example.floodrescue.ui.common.Lang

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

@Composable
internal fun unk(v: Int?): String = v?.toString() ?: stringResource(R.string.r_common_unknown)

@Composable
internal fun ago(at: Long): String {
    val m = ((System.currentTimeMillis() - at) / 60_000).coerceAtLeast(0)
    return when {
        m < 1 -> stringResource(R.string.r_time_just_now)
        m < 60 -> stringResource(R.string.r_time_min_ago, m)
        m < 1440 -> stringResource(R.string.r_time_hour_ago, m / 60)
        else -> stringResource(R.string.r_time_day_ago, m / 1440)
    }
}

@Composable
internal fun peopleSummary(p: IncidentPayload): String {
    val d = p.draft
    val parts = listOfNotNull(
        d.totalPeople?.let { stringResource(R.string.r_people_count, it) },
        d.elders?.let { stringResource(R.string.r_people_elders, it) },
        d.children?.let { stringResource(R.string.r_people_children, it) },
        d.bedridden?.let { stringResource(R.string.r_people_bedridden, it) },
    )
    return if (parts.isEmpty()) stringResource(R.string.r_people_unknown) else parts.joinToString(" · ")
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
    val ctx = LocalContext.current
    val col = Color(p.priority.colorHex)
    Card(Modifier.fillMaxWidth().clickable(onClick = onClick), shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), elevation = CardDefaults.cardElevation(2.dp)) {
        Row(Modifier.height(IntrinsicSize.Min)) {
            Box(Modifier.width(10.dp).fillMaxHeight().background(col))
            Column(Modifier.padding(14.dp)) {
                Text(Lang.prio(ctx, p.priority), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = col)
                Text(stringResource(R.string.r_case_score_people, p.score, peopleSummary(p)), style = MaterialTheme.typography.bodyMedium)
                val water = p.draft.waterLabel.ifBlank { p.draft.water?.toString() ?: "" }
                Text((if (water.isBlank()) "" else stringResource(R.string.r_case_water_prefix, water)) + ago(p.createdAt), style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = .7f))
                Row(Modifier.padding(top = 6.dp)) {
                    if (!p.hasGps) { Chip(stringResource(R.string.r_case_no_gps), ModeColors.Warn); androidx.compose.foundation.layout.Spacer(Modifier.width(6.dp)) }
                    if (c.myStatus != CaseStatus.SENT) Chip(Lang.status(ctx, c.myStatus), ModeColors.Rescuer)
                }
            }
        }
    }
}
