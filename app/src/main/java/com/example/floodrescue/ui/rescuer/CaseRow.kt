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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.testTag
import androidx.core.content.ContextCompat
import com.example.floodrescue.data.AssignInfo
import com.example.floodrescue.domain.Eta
import com.example.floodrescue.ui.common.appContainer
import kotlinx.coroutines.delay
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.floodrescue.data.CaseStatus
import com.example.floodrescue.data.IncidentPayload
import com.example.floodrescue.data.RescuerCase
import com.example.floodrescue.ui.theme.ModeColors

/** มีสิทธิ์ตำแหน่งหรือไม่ (ไม่มี = ไม่แสดงระยะ ไม่ส่งตำแหน่ง) */
internal fun hasLocationPermission(ctx: android.content.Context) =
    ContextCompat.checkSelfPermission(ctx, android.Manifest.permission.ACCESS_FINE_LOCATION) == android.content.pm.PackageManager.PERMISSION_GRANTED ||
        ContextCompat.checkSelfPermission(ctx, android.Manifest.permission.ACCESS_COARSE_LOCATION) == android.content.pm.PackageManager.PERMISSION_GRANTED

/** ตำแหน่งล่าสุดของผู้ช่วยเหลือเอง (lat to lng) · null = ไม่มีสิทธิ์/ไม่มี fix · ไม่เก็บลงดิสก์ */
@Composable
internal fun rememberOwnPos(everyMs: Long = 30_000): State<Pair<Double, Double>?> {
    val c = appContainer()
    val ctx = LocalContext.current
    val st = remember { mutableStateOf<Pair<Double, Double>?>(null) }
    LaunchedEffect(Unit) {
        while (true) {
            if (hasLocationPermission(ctx)) runCatching { c.currentLocation() }.getOrNull()?.let { st.value = it.latitude to it.longitude }
            delay(everyMs)
        }
    }
    return st
}

/** ผลการมอบหมายของผู้ประสานงานต่อเคส (ว่าง = ไม่มี) */
@Composable
internal fun rememberAssignInfo(): State<Map<String, AssignInfo>> {
    val c = appContainer()
    val flow = remember { c.rescuer.assignInfo() }
    return flow.collectAsState(initial = emptyMap())
}

/** ระยะถนนจากผู้ช่วยเหลือถึงเคส (กม.) · ต้องมี GPS ของเคสจริง ไม่ใช้กลางช่อง geohash */
internal fun distanceKm(me: Pair<Double, Double>?, p: IncidentPayload): Double? {
    val lat = p.lat; val lng = p.lng
    return if (me == null || lat == null || lng == null) null else Eta.roadKm(me.first, me.second, lat, lng)
}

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
internal fun CaseRow(c: RescuerCase, distKm: Double? = null, assigned: Boolean = false, onClick: () -> Unit) {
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
                if (distKm != null) Text(stringResource(R.string.f_case_distance, com.example.floodrescue.data.Tracking.fmtKm(distKm)), Modifier.testTag("case-distance"),
                    style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                if (assigned) Text("\uD83E\uDDED " + stringResource(R.string.f_case_assigned_badge), Modifier.testTag("case-assigned-badge"),
                    style = MaterialTheme.typography.labelLarge, color = ModeColors.Rescuer, fontWeight = FontWeight.Bold)
                Row(Modifier.padding(top = 6.dp)) {
                    if (!p.hasGps) { Chip(stringResource(R.string.r_case_no_gps), ModeColors.Warn); androidx.compose.foundation.layout.Spacer(Modifier.width(6.dp)) }
                    if (c.myStatus != CaseStatus.SENT) Chip(Lang.status(ctx, c.myStatus), ModeColors.Rescuer)
                }
            }
        }
    }
}
