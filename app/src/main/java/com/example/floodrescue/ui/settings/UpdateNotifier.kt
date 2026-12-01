package com.example.floodrescue.ui.settings

import com.example.floodrescue.R
import androidx.compose.ui.res.stringResource

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build

/** แจ้งเตือนแพตช์สำคัญ — ไม่ใช้ไลบรารีเพิ่ม · ถ้าไม่ได้สิทธิ์ก็เงียบ ไม่ล้ม */
object UpdateNotifier {
    const val CHANNEL_ID = "updates"
    private const val NOTIF_ID = 4201

    fun hasPermission(ctx: Context): Boolean =
        Build.VERSION.SDK_INT < 33 ||
            ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private fun ensureChannel(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, ctx.getString(R.string.r_update_channel), NotificationManager.IMPORTANCE_HIGH)
                    .apply { description = ctx.getString(R.string.r_update_channel_desc) }
            )
        }
    }

    /** คืน true ถ้าส่งแจ้งเตือนได้จริง */
    fun notifyCritical(ctx: Context, message: String): Boolean = runCatching {
        ensureChannel(ctx)
        if (!hasPermission(ctx)) return false
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return false
        val launch = ctx.packageManager.getLaunchIntentForPackage(ctx.packageName)
        val pi = launch?.let { PendingIntent.getActivity(ctx, 0, it, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT) }
        val text = message.ifBlank { ctx.getString(R.string.r_update_notif_default) }
        val n = Notification.Builder(ctx, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_warning)
            .setContentTitle(ctx.getString(R.string.r_update_notif_title))
            .setContentText(text)
            .setStyle(Notification.BigTextStyle().bigText(text))
            .setAutoCancel(true)
            .apply { if (pi != null) setContentIntent(pi) }
            .build()
        nm.notify(NOTIF_ID, n)
        true
    }.getOrDefault(false)
}
