package com.example.floodrescue.data

import com.example.floodrescue.data.backend.Backend
import com.example.floodrescue.domain.AppConfig
import com.example.floodrescue.domain.UpdatePolicy
import com.example.floodrescue.domain.UpdateState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class UpdateInfo(val state: UpdateState, val config: AppConfig?, val checkedAt: Long, val error: Boolean = false)

/** ตรวจเวอร์ชันกับ /appConfig/android ตอนเปิดแอป และเมื่อกดปุ่มในตั้งค่า */
class UpdateManager(private val backend: () -> Backend, private val versionCode: Int) {
    private val _info = MutableStateFlow(UpdateInfo(UpdateState.UP_TO_DATE, null, 0))
    val info: StateFlow<UpdateInfo> = _info.asStateFlow()

    suspend fun check(): UpdateInfo {
        val cfg = runCatching { backend().fetchAppConfig() }
        val i = UpdateInfo(UpdatePolicy.evaluate(versionCode, cfg.getOrNull()), cfg.getOrNull(), System.currentTimeMillis(), cfg.isFailure)
        _info.value = i
        return i
    }
}

// ======================= v0.3.0 ข้อ g: ปุ่ม "อัปเดตเลย" =======================

/** สถานะการดาวน์โหลด/ติดตั้ง APK · Failed ใช้รหัสเหตุผล ให้หน้าจอเลือกข้อความเอง (i18n) */
sealed interface ApkState {
    data object Idle : ApkState
    data class Running(val pct: Int?) : ApkState
    data object Ready : ApkState
    data class Failed(val reason: Reason) : ApkState
}
enum class Reason { BAD_URL, DOWNLOAD, INSTALL, NEED_PERMISSION }

/** ชื่อไฟล์ปลายทางที่ปลอดภัย (ไม่เอาจาก URL ตรง ๆ) */
fun apkFileName(versionName: String): String = "FloodRescueAI-" + versionName.filter { it.isLetterOrDigit() || it == '.' || it == '-' }.ifEmpty { "update" } + ".apk"

/** ดาวน์โหลดด้วย DownloadManager ลงโฟลเดอร์ไฟล์ของแอป แล้วเปิดตัวติดตั้งของระบบผ่าน FileProvider */
class ApkUpdater(private val context: android.content.Context, private val scope: kotlinx.coroutines.CoroutineScope) {
    private val _state = MutableStateFlow<ApkState>(ApkState.Idle)
    val state: StateFlow<ApkState> = _state.asStateFlow()
    private var job: kotlinx.coroutines.Job? = null
    private var file: java.io.File? = null

    fun start(url: String, versionName: String) {
        if (_state.value is ApkState.Running) return
        if (!url.startsWith("https://")) { _state.value = ApkState.Failed(Reason.BAD_URL); return }
        val dir = context.getExternalFilesDir(android.os.Environment.DIRECTORY_DOWNLOADS)
        if (dir == null) { _state.value = ApkState.Failed(Reason.DOWNLOAD); return }
        dir.listFiles { x -> x.name.endsWith(".apk") }?.forEach { runCatching { it.delete() } }   // ลบไฟล์อัปเดตรุ่นเก่าที่ค้าง (รุ่นละ ~26 MB)
        val f = java.io.File(dir, apkFileName(versionName)).also { file = it }
        val dm = context.getSystemService(android.app.DownloadManager::class.java)
        if (dm == null) { _state.value = ApkState.Failed(Reason.DOWNLOAD); return }
        val id = runCatching {
            dm.enqueue(
                android.app.DownloadManager.Request(android.net.Uri.parse(url))
                    .setDestinationUri(android.net.Uri.fromFile(f))
                    .setMimeType("application/vnd.android.package-archive")
                    .setNotificationVisibility(android.app.DownloadManager.Request.VISIBILITY_VISIBLE)
                    .setTitle(f.name)
            )
        }.getOrElse { _state.value = ApkState.Failed(Reason.DOWNLOAD); return }
        _state.value = ApkState.Running(null)
        job = scope.launch {
            while (true) {
                val st = poll(dm, id)
                when (st) {
                    is ApkState.Running -> _state.value = st
                    else -> { _state.value = st; break }
                }
                kotlinx.coroutines.delay(500)
            }
        }
    }

    private fun poll(dm: android.app.DownloadManager, id: Long): ApkState {
        val c = runCatching { dm.query(android.app.DownloadManager.Query().setFilterById(id)) }.getOrNull() ?: return ApkState.Failed(Reason.DOWNLOAD)
        c.use {
            if (!it.moveToFirst()) return ApkState.Failed(Reason.DOWNLOAD)
            return when (it.getInt(it.getColumnIndexOrThrow(android.app.DownloadManager.COLUMN_STATUS))) {
                android.app.DownloadManager.STATUS_SUCCESSFUL -> if (file?.exists() == true) ApkState.Ready else ApkState.Failed(Reason.DOWNLOAD)
                android.app.DownloadManager.STATUS_FAILED -> ApkState.Failed(Reason.DOWNLOAD)
                else -> {
                    val total = it.getLong(it.getColumnIndexOrThrow(android.app.DownloadManager.COLUMN_TOTAL_SIZE_BYTES))
                    val got = it.getLong(it.getColumnIndexOrThrow(android.app.DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
                    ApkState.Running(if (total > 0) (got * 100 / total).toInt().coerceIn(0, 100) else null)
                }
            }
        }
    }

    /** เปิดตัวติดตั้ง · ถ้ายังไม่ได้อนุญาต "ติดตั้งแอปที่ไม่รู้จัก" ให้พาไปหน้าตั้งค่าแล้วบอกให้กลับมากดอีกครั้ง */
    fun install() {
        val f = file?.takeIf { it.exists() } ?: run { _state.value = ApkState.Failed(Reason.INSTALL); return }
        if (!context.packageManager.canRequestPackageInstalls()) {
            runCatching {
                context.startActivity(android.content.Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, android.net.Uri.parse("package:" + context.packageName))
                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            _state.value = ApkState.Failed(Reason.NEED_PERMISSION)
            return
        }
        val ok = runCatching {
            val uri = androidx.core.content.FileProvider.getUriForFile(context, context.packageName + ".files", f)
            context.startActivity(
                android.content.Intent(android.content.Intent.ACTION_VIEW)
                    .setDataAndType(uri, "application/vnd.android.package-archive")
                    .addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }.isSuccess
        if (!ok) _state.value = ApkState.Failed(Reason.INSTALL)
    }

    fun reset() { job?.cancel(); _state.value = ApkState.Idle }
}
