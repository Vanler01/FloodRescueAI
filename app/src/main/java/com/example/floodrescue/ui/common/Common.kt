package com.example.floodrescue.ui.common

import java.util.Locale
import android.content.res.Configuration
import androidx.compose.ui.res.stringResource
import com.example.floodrescue.R
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.floodrescue.AppContainer
import com.example.floodrescue.FloodApp
import com.example.floodrescue.ui.theme.ModeColors

@Composable
fun appContainer(): AppContainer = (LocalContext.current.applicationContext as FloodApp).container

/**
 * โครงทุกหน้าย่อย (แพตเทิร์นเดียวกับ AppScreen ของงาน 16.1a):
 * แถบหัวสีตามโหมด (ปุ่มกลับ + ชื่อหน้า + คำอธิบายสั้น) แล้วตามด้วยเนื้อหาที่เลื่อนได้
 */
@Composable
fun AppScreen(
    title: String,
    onBack: (() -> Unit)?,
    subtitle: String? = null,
    headerColor: Color = MaterialTheme.colorScheme.primary,
    scrollable: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    if (onBack != null) BackHandler { onBack() }
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Row(
            Modifier.fillMaxWidth()
                .background(headerColor, RoundedCornerShape(bottomStart = 24.dp, bottomEnd = 24.dp))
                .statusBarsPadding().padding(start = 4.dp, end = 20.dp, top = 6.dp, bottom = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (onBack != null) IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.common_back), tint = Color.White)
            } else Spacer(Modifier.width(16.dp))
            Column {
                Text(title, style = MaterialTheme.typography.titleLarge, color = Color.White)
                if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = .85f))
            }
        }
        val mod = Modifier.fillMaxSize().imePadding().navigationBarsPadding().padding(horizontal = 16.dp)
        Column(if (scrollable) mod.verticalScroll(rememberScrollState()) else mod, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Spacer(Modifier.size(4.dp))
            content()
            Spacer(Modifier.size(24.dp))
        }
    }
}

/** การ์ดเมนู 1 รายการ (หน้าเมนูหลักของแต่ละโหมด) */
@Composable
fun MenuCard(title: String, subtitle: String, icon: ImageVector, accent: Color, badge: String? = null, onClick: () -> Unit) {
    Card(
        Modifier.fillMaxWidth().clickable(onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(2.dp),
    ) {
        Row(Modifier.padding(16.dp).heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(48.dp).background(accent.copy(alpha = .14f), CircleShape), contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = null, tint = accent)
            }
            Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface.copy(alpha = .7f))
            }
            if (badge != null) Text(badge, color = Color.White, fontWeight = FontWeight.Bold,
                modifier = Modifier.background(ModeColors.User, RoundedCornerShape(99.dp)).padding(horizontal = 8.dp, vertical = 2.dp))
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
        }
    }
}

/** การ์ดแบบ สรุปก่อน รายละเอียดกดขยาย — ไม่ให้ทุกอย่างขึ้นมาพร้อมกัน */
@Composable
fun ExpandableCard(title: String, summary: String, initiallyOpen: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    var open by rememberSaveable { mutableStateOf(initiallyOpen) }
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        // กดได้เฉพาะหัวการ์ด — เดิมทั้งการ์ดกดได้ แตะข้อความ/สวิตช์ด้านในแล้วการ์ดหุบ (เจอตอนลอง 0.2.2)
        Column(Modifier.padding(16.dp)) {
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable { open = !open }, verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleMedium)
                    Text(summary, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface.copy(alpha = .7f))
                }
                Icon(if (open) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore, contentDescription = if (open) stringResource(R.string.u_common_collapse) else stringResource(R.string.u_common_expand))
            }
            AnimatedVisibility(open) { Column(Modifier.padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content) }
        }
    }
}

/** แถวแบบหมวด Other ของ LocalSend: ชื่อทางซ้าย ปุ่มทางขวา */
@Composable
fun ActionRow(label: String, button: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        FilledTonalButton(onClick = onClick, shape = RoundedCornerShape(10.dp), modifier = Modifier.width(120.dp)) { Text(button) }
    }
}

@Composable
fun SectionTitle(text: String) = Text(text, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))

@Composable
fun BigButton(text: String, color: Color = MaterialTheme.colorScheme.primary, enabled: Boolean = true, onClick: () -> Unit) {
    Button(onClick, enabled = enabled, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp), shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(containerColor = color, contentColor = Color.White)) {
        Text(text, style = MaterialTheme.typography.titleMedium)
    }
}

/** ปุ่มโทร 1669 — ต้องกดได้เสมอ แม้แอปถูกบังคับอัปเดต */
@Composable
fun Call1669Button(modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    Button({ dial(ctx, "1669") }, modifier.fillMaxWidth().heightIn(min = 56.dp), shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(containerColor = ModeColors.User, contentColor = Color.White)) {
        Icon(Icons.Filled.Call, contentDescription = null)
        Spacer(Modifier.width(8.dp))
        Text(stringResource(R.string.common_call1669), style = MaterialTheme.typography.titleMedium)
    }
}

// ---------------- intent ช่วยเหลือ ----------------
/** เปิดหน้าโทรให้ผู้ใช้กดเอง (ไม่ต้องขอสิทธิ์ CALL_PHONE) */
fun dial(ctx: Context, number: String) = safeStart(ctx, Intent(Intent.ACTION_DIAL, Uri.parse("tel:$number")))

/** นำทางด้วย Google Maps · ไม่มีแอป = เปิดลิงก์เว็บ */
fun navigateTo(ctx: Context, lat: Double, lng: Double) {
    val nav = Intent(Intent.ACTION_VIEW, Uri.parse("google.navigation:q=$lat,$lng")).setPackage("com.google.android.apps.maps")
    if (!safeStart(ctx, nav)) safeStart(ctx, Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/maps/dir/?api=1&destination=$lat,$lng")))
}

/** ให้ผู้ใช้เลือกแอปแผนที่เอง (เช่นแอปแผนที่ออฟไลน์) */
fun openInOtherMapApp(ctx: Context, lat: Double, lng: Double) =
    safeStart(ctx, Intent.createChooser(Intent(Intent.ACTION_VIEW, Uri.parse("geo:$lat,$lng?q=$lat,$lng")), ctx.getString(R.string.u_common_open_map_app)))

fun openUrl(ctx: Context, url: String) = safeStart(ctx, Intent(Intent.ACTION_VIEW, Uri.parse(url)))

fun shareText(ctx: Context, text: String) =
    safeStart(ctx, Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), ctx.getString(R.string.u_common_share)))

/** Context ที่ใช้ภาษาไทยเสมอ (values/ = ไทย) — สำหรับค่าที่เก็บ/ส่งเป็นไทย ไม่ขึ้นกับภาษาหน้าจอ */
fun thaiCtx(ctx: Context): Context {
    val cfg = Configuration(ctx.resources.configuration)
    cfg.setLocale(Locale.forLanguageTag("th"))
    return ctx.createConfigurationContext(cfg)
}

fun safeStart(ctx: Context, i: Intent): Boolean = try {
    ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true
} catch (e: ActivityNotFoundException) { false }
