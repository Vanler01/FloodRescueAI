package com.example.floodrescue.ui.videos

import android.net.Uri
import android.widget.MediaController
import android.widget.VideoView
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.navigation.NavController
import com.example.floodrescue.ui.common.AppScreen
import com.example.floodrescue.ui.theme.ModeColors

private data class DemoVideo(val res: String, val title: String, val desc: String)

private val allVideos = listOf(
    DemoVideo("demo_sos", "① วิธีขอความช่วยเหลือ (SOS)", "กด SOS พิมพ์หรือพูดเหตุการณ์ ตรวจ แล้วส่งให้ผู้ช่วยเหลือ"),
    DemoVideo("demo_profile", "② ตั้งค่าข้อมูลของฉันและความยินยอม", "กรอกข้อมูลสุขภาพ เลือกว่าจะแชร์อะไรตอน SOS"),
    DemoVideo("demo_family", "③ ครอบครัวและผู้ติดต่อฉุกเฉิน", "จับคู่ด้วย QR ต่อหน้ากัน และเพิ่มเบอร์ SMS"),
    DemoVideo("demo_rescuer", "④ ผู้ช่วยเหลือรับเคสและนำทาง", "เปิดพร้อมช่วยเหลือ รับเคสใกล้ตัว และนำทางไปหา"),
)

@Composable
fun VideosScreen(nav: NavController, mode: String) {
    val rescuer = mode == "rescuer"
    val list = if (rescuer) allVideos.sortedBy { if (it.res == "demo_rescuer") 0 else 1 } else allVideos
    var playing by remember { mutableStateOf<String?>(null) }

    AppScreen("วิดีโอสาธิตการใช้งาน", onBack = { nav.popBackStack() },
        headerColor = if (rescuer) ModeColors.Rescuer else ModeColors.User,
        subtitle = "ดูวิธีใช้ทีละขั้น") {
        list.forEach { v ->
            val ctx = LocalContext.current
            val id = remember(v.res) { ctx.resources.getIdentifier(v.res, "raw", ctx.packageName) }
            Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.padding(14.dp)) {
                    Text(v.title, style = MaterialTheme.typography.titleMedium)
                    Text(v.desc, style = MaterialTheme.typography.bodyMedium)
                    if (id == 0) {
                        Text("วิดีโอกำลังจัดทำ", Modifier.padding(top = 8.dp), style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = .6f))
                    } else if (playing == v.res) {
                        VideoPlayer(id)
                        TextButton({ playing = null }) { Text("ปิดวิดีโอ") }
                    } else {
                        TextButton({ playing = v.res }) { Text("เล่นวิดีโอ") }
                    }
                }
            }
        }
    }
}

@Composable
private fun VideoPlayer(resId: Int) {
    val ctx = LocalContext.current
    val pkg = ctx.packageName
    var view by remember { mutableStateOf<VideoView?>(null) }
    DisposableEffect(resId) {
        onDispose { view?.let { runCatching { it.stopPlayback() } }; view = null }
    }
    AndroidView(
        factory = {
            VideoView(it).apply {
                setVideoURI(Uri.parse("android.resource://$pkg/$resId"))
                setMediaController(MediaController(it).also { m -> m.setAnchorView(this) })
                setOnPreparedListener { start() }
                view = this
            }
        },
        modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f).padding(top = 8.dp),
    )
}
