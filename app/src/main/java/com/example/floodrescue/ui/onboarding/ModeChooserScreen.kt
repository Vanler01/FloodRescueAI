package com.example.floodrescue.ui.onboarding

import com.example.floodrescue.R
import androidx.compose.ui.res.stringResource
import com.example.floodrescue.data.backend.BackendMode

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Emergency
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.VolunteerActivism
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.example.floodrescue.data.store.AppMode
import com.example.floodrescue.ui.common.appContainer
import com.example.floodrescue.ui.coordinator.CoordinatorColor
import com.example.floodrescue.ui.nav.Routes
import com.example.floodrescue.ui.theme.ModeColors
import kotlinx.coroutines.launch

@Composable
fun ModeChooserScreen(nav: NavController) {
    val c = appContainer()
    val scope = rememberCoroutineScope()
    fun go(mode: AppMode, route: String) {
        scope.launch { c.settings.setLastMode(mode) }
        nav.navigate(route)
    }
    val blocked = com.example.floodrescue.ui.common.rememberHelpBlocked()
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Shield, contentDescription = null, tint = ModeColors.Rescuer, modifier = Modifier.size(36.dp))
            Spacer(Modifier.size(10.dp))
            Column {
                Text("FloodRescue AI", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(stringResource(R.string.r_mode_choose), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onBackground.copy(alpha = .7f))
            }
        }
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // การ์ดแดง: ผู้ใช้ทั่วไป
            ModeCard(
                brush = Brush.linearGradient(listOf(ModeColors.User, ModeColors.UserDark)),
                icon = Icons.Rounded.Person,
                title = stringResource(R.string.r_mode_user),
                subtitle = stringResource(R.string.r_mode_user_sub),
                onClick = { go(AppMode.USER, Routes.USER_MENU) },
            ) {
                Button(
                    onClick = { go(AppMode.USER, Routes.SOS) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 80.dp),
                    shape = RoundedCornerShape(18.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = ModeColors.User),
                ) {
                    Icon(Icons.Rounded.Emergency, contentDescription = null, modifier = Modifier.size(36.dp))
                    Spacer(Modifier.size(10.dp))
                    Text(stringResource(R.string.r_mode_sos), fontSize = 24.sp, lineHeight = 30.sp, fontWeight = FontWeight.Bold)
                }
            }
            // มีเคสของตัวเองเปิดอยู่ → การ์ดผู้ช่วยเหลือ/ผู้ประสานงานจาง กดไม่ได้ + บอกเหตุผล
            if (blocked) com.example.floodrescue.ui.common.HelpBlockedCard(nav)
            // การ์ดฟ้า: ผู้ช่วยเหลือ
            ModeCard(
                brush = Brush.linearGradient(listOf(ModeColors.Rescuer, ModeColors.RescuerDark)),
                icon = Icons.Rounded.VolunteerActivism,
                title = stringResource(R.string.r_mode_rescuer),
                subtitle = stringResource(R.string.r_mode_rescuer_sub),
                onClick = { if (!blocked) go(AppMode.RESCUER, Routes.RESCUER_MENU) },
                modifier = Modifier.alpha(if (blocked) .4f else 1f).testTag("mode-rescuer"),
            ) {}
            // การ์ดม่วง: ผู้ประสานงาน (v0.3.0 ข้อ k)
            ModeCard(
                brush = Brush.linearGradient(listOf(CoordinatorColor, Color(0xFF311B92))),
                icon = Icons.Rounded.Hub,
                title = stringResource(R.string.g_mode_coordinator),
                subtitle = stringResource(R.string.g_mode_coordinator_sub),
                onClick = { if (!blocked) nav.navigate(Routes.COORDINATOR) },
                modifier = Modifier.alpha(if (blocked) .4f else 1f).testTag("mode-coordinator"),
            ) {}
        }
        Text(
            stringResource(R.string.r_mode_footer, stringResource(if (c.backendMode == BackendMode.DEMO) R.string.r_backend_demo else R.string.r_backend_firebase), c.versionName),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = .6f),
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
    }
}

@Composable
private fun ModeCard(
    brush: Brush,
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    extra: @Composable () -> Unit,
) {
    Column(
        modifier.fillMaxWidth().heightIn(min = 190.dp).clip(RoundedCornerShape(28.dp)).background(brush)
            .clickable(onClick = onClick).padding(22.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(64.dp).background(Color.White.copy(alpha = .2f), CircleShape), contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(38.dp))
            }
            Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                Text(title, style = MaterialTheme.typography.headlineSmall, color = Color.White, fontWeight = FontWeight.Bold)
                Text(subtitle, style = MaterialTheme.typography.titleMedium, color = Color.White.copy(alpha = .92f))
            }
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = Color.White, modifier = Modifier.size(32.dp))
        }
        extra()
    }
}
