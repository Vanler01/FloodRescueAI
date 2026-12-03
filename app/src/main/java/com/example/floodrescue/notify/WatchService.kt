package com.example.floodrescue.notify

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.content.ContextCompat
import com.example.floodrescue.FloodApp
import com.example.floodrescue.R
import com.example.floodrescue.data.store.SecureStore
import com.example.floodrescue.ui.common.Lang
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** จำค่าสวิตช์ "โหมดเฝ้าแจ้งเตือน" (เก็บเข้ารหัสใน SecureStore เหมือนค่าตั้งค่าอื่น) */
class NotifyPrefs(private val s: SecureStore) {
    val enabled = s.flow("notifyWatch")
    suspend fun isOn() = s.get("notifyWatch") == "1"
    suspend fun set(on: Boolean) = s.put("notifyWatch", if (on) "1" else "0")
}

object WatchControl {
    const val ACTION_STOP = "com.example.floodrescue.notify.STOP"

    fun hasNotifPermission(ctx: Context): Boolean =
        Build.VERSION.SDK_INT < 33 || ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun start(ctx: Context) {
        runCatching { ContextCompat.startForegroundService(ctx, Intent(ctx, WatchService::class.java)) }
    }
    fun stop(ctx: Context) { ctx.stopService(Intent(ctx, WatchService::class.java)) }
}

/**
 * v0.3.0 ข้อ f: บริการเบื้องหน้า (specialUse — dataSync หมดเวลา 6 ชม. บน Android 15+ ไม่เหมาะกับการเฝ้าต่อเนื่อง)
 * ฟังกล่องครอบครัวของเครื่องนี้ + เคสใน 9 ช่องเมื่อออนไลน์เป็นผู้ช่วยเหลือ
 * ข้อความแจ้งเตือนมีแค่ความเร่งด่วน/สถานะ — ไม่มีชื่อ ข้อความ หรือพิกัด
 */
class WatchService : Service() {
    private var scope: CoroutineScope? = null

    override fun onBind(intent: Intent?): IBinder? = null

    /** ข้อความแจ้งเตือนใช้ภาษาที่เลือกในแอป (ไม่ใช่ภาษาเครื่อง) */
    override fun attachBaseContext(base: Context) { super.attachBaseContext(Lang.wrap(base)) }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val c = (application as FloodApp).container
        if (intent?.action == WatchControl.ACTION_STOP) {
            CoroutineScope(Dispatchers.Default).launch { runCatching { NotifyPrefs(c.secure).set(false) } }
            stopSelf()
            return START_NOT_STICKY
        }
        ensureChannels(this)
        val n = ongoing()
        if (Build.VERSION.SDK_INT >= 34) startForeground(ONGOING_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        else startForeground(ONGOING_ID, n)
        if (scope == null) {
            val s = CoroutineScope(SupervisorJob() + Dispatchers.Default)
            scope = s
            s.launch {
                // ถูกระบบรีสตาร์ทตอนสวิตช์ปิดอยู่ = หยุดทันที
                if (!NotifyPrefs(c.secure).isOn()) { stopSelf(); return@launch }
                watchFamily(c)
            }
            s.launch { watchRescuer(c) }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        scope?.cancel(); scope = null
        super.onDestroy()
    }

    private suspend fun watchFamily(c: com.example.floodrescue.AppContainer) {
        var prev: Map<String, String>? = null
        runCatching {
            c.familyService.inbox().collect { list ->
                val cur = list.associate { it.envelope.id to (it.statuses.maxByOrNull { s -> s.at }?.status?.name ?: "NEW") }
                val byId = list.associateBy { it.envelope.id }
                for (ch in diffAlerts(prev, cur)) {
                    val a = byId[ch.id] ?: continue
                    val text = if (ch.isNew) notifyText(getString(R.string.g_notify_family), Lang.prio(this, a.payload.priority))
                    else a.statuses.maxByOrNull { it.at }?.let { notifyText(getString(R.string.g_notify_family_status), Lang.status(this, it.status)) }
                    if (text != null) post(ch.id.hashCode(), text)
                }
                prev = cur
            }
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private suspend fun watchRescuer(c: com.example.floodrescue.AppContainer) {
        c.rescuer.onlineCell.collectLatest { cell ->
            if (cell == null) return@collectLatest
            var prev: Map<String, String>? = null
            runCatching {
                c.rescuer.cases().collect { list ->
                    val cur = list.associate { it.envelope.id to it.myStatus.name }
                    val byId = list.associateBy { it.envelope.id }
                    // แจ้งเฉพาะเคสใหม่ที่ยังไม่มีใครรับ
                    for (ch in diffAlerts(prev, cur)) {
                        if (!ch.isNew) continue
                        val rc = byId[ch.id] ?: continue
                        post(("case" + ch.id).hashCode(), notifyText(getString(R.string.g_notify_case), Lang.prio(this, rc.payload.priority)))
                    }
                    prev = cur
                }
            }
        }
    }

    private fun post(id: Int, text: String) {
        if (!WatchControl.hasNotifPermission(this)) return
        val nm = getSystemService(NotificationManager::class.java) ?: return
        val n = Notification.Builder(this, CH_ALERT)
            .setSmallIcon(android.R.drawable.stat_sys_warning)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(text)
            .setVisibility(Notification.VISIBILITY_PRIVATE)
            .setAutoCancel(true)
            .apply { openAppIntent(this@WatchService)?.let { setContentIntent(it) } }
            .build()
        runCatching { nm.notify(id, n) }
    }

    private fun ongoing(): Notification {
        val stop = PendingIntent.getService(this, 1, Intent(this, WatchService::class.java).setAction(WatchControl.ACTION_STOP), PendingIntent.FLAG_IMMUTABLE)
        return Notification.Builder(this, CH_WATCH)
            .setSmallIcon(android.R.drawable.stat_sys_warning)
            .setContentTitle(getString(R.string.g_notify_ongoing))
            .setContentText(getString(R.string.g_notify_ongoing_text))
            .setOngoing(true)
            .setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
            .addAction(Notification.Action.Builder(null, getString(R.string.g_notify_stop), stop).build())
            .apply { openAppIntent(this@WatchService)?.let { setContentIntent(it) } }
            .build()
    }

    companion object {
        const val CH_WATCH = "watch"
        /** BR-013: v2 เปิดสั่นแบบแจ้งเตือน (channel เดิมแก้ค่าสั่นไม่ได้หลังสร้าง จึงขึ้น id ใหม่และลบของเก่า) */
        const val CH_ALERT = "case_alerts_v2"
        private const val CH_ALERT_OLD = "case_alerts"
        const val ONGOING_ID = 4301

        private fun openAppIntent(ctx: Context): PendingIntent? =
            ctx.packageManager.getLaunchIntentForPackage(ctx.packageName)?.let { PendingIntent.getActivity(ctx, 0, it, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT) }

        fun ensureChannels(ctx: Context) {
            val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
            if (nm.getNotificationChannel(CH_WATCH) == null)
                nm.createNotificationChannel(NotificationChannel(CH_WATCH, ctx.getString(R.string.g_notify_channel_watch), NotificationManager.IMPORTANCE_LOW))
            if (nm.getNotificationChannel(CH_ALERT) == null)
                nm.createNotificationChannel(NotificationChannel(CH_ALERT, ctx.getString(R.string.g_notify_channel_alert), NotificationManager.IMPORTANCE_HIGH).apply {
                    enableVibration(true); vibrationPattern = com.example.floodrescue.ui.common.Haptics.NEW_CASE_TIMINGS
                })
            if (nm.getNotificationChannel(CH_ALERT_OLD) != null) nm.deleteNotificationChannel(CH_ALERT_OLD)
        }
    }
}
