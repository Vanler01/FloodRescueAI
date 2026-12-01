package com.example.floodrescue.ui.user

import com.example.floodrescue.ui.common.Lang
import com.example.floodrescue.R
import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.telephony.SmsManager
import androidx.core.content.ContextCompat
import com.example.floodrescue.data.store.FamilyContact
import com.example.floodrescue.domain.TriagePriority
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** ฟังเสียงในเครื่องเท่านั้น (ไม่ใช้ตัวรู้จำเสียงคลาวด์) */
fun onDeviceSpeechAvailable(ctx: Context): Boolean =
    Build.VERSION.SDK_INT >= 31 && SpeechRecognizer.isOnDeviceRecognitionAvailable(ctx)

fun hasPermission(ctx: Context, p: String) =
    ContextCompat.checkSelfPermission(ctx, p) == PackageManager.PERMISSION_GRANTED

/** ตัวห่อ SpeechRecognizer บนเครื่อง — ต้องเรียก destroy() ตอนออกจากหน้า */
class SosMic(private val ctx: Context, private val onPartial: (String) -> Unit, private val onFinal: (String) -> Unit, private val onState: (Boolean) -> Unit) {
    private var rec: SpeechRecognizer? = null

    fun start() {
        if (!onDeviceSpeechAvailable(ctx) || Build.VERSION.SDK_INT < 31) { onState(false); return }
        stop()
        val r = runCatching { SpeechRecognizer.createOnDeviceSpeechRecognizer(ctx) }.getOrNull()
        if (r == null) { onState(false); return }
        rec = r
        r.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) { onState(true) }
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onError(error: Int) { onState(false) }
            override fun onResults(results: Bundle?) {
                results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.let(onFinal)
                onState(false)
            }
            override fun onPartialResults(partialResults: Bundle?) {
                partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.let(onPartial)
            }
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "th-TH")
            .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        runCatching { r.startListening(i) }.onFailure { onState(false) }
    }

    fun stop() {
        rec?.let { runCatching { it.stopListening() }; runCatching { it.destroy() } }
        rec = null
        onState(false)
    }

    fun destroy() {
        rec?.let { runCatching { it.destroy() } }
        rec = null
    }
}

/**
 * ส่ง SMS ถึงเบอร์ในครอบครัว — เฉพาะเมื่อได้สิทธิ์ SEND_SMS อยู่แล้ว (ไม่ขอที่นี่)
 * คืน: จำนวนเบอร์ที่ส่ง, หรือ -1 ถ้าไม่มีสิทธิ์
 */
fun sendFamilySms(ctx: Context, contacts: List<FamilyContact>, senderLabel: String, priority: TriagePriority, lat: Double?, lng: Double?): Int {
    val numbers = contacts.mapNotNull { it.smsNumber?.takeIf { n -> n.isNotBlank() } }.distinct()
    if (numbers.isEmpty()) return 0
    if (!hasPermission(ctx, Manifest.permission.SEND_SMS)) return -1
    val sms = ctx.getSystemService(SmsManager::class.java) ?: return -1
    val time = SimpleDateFormat("HH:mm", Locale.US).format(Date())
    val where = if (lat != null && lng != null) "https://maps.google.com/?q=%.5f,%.5f".format(Locale.US, lat, lng) else ctx.getString(R.string.u_sms_no_gps)
    var text = ctx.getString(R.string.u_sms_body, senderLabel, Lang.prio(ctx, priority), where, time)
    var parts = sms.divideMessage(text)
    if (parts.size > 2) { // ย่อให้ไม่เกิน 2 ข้อความ
        text = ctx.getString(R.string.u_sms_body_short, senderLabel, where, time)
        parts = sms.divideMessage(text)
    }
    var sent = 0
    for (n in numbers) {
        val ok = runCatching { if (parts.size > 1) sms.sendMultipartTextMessage(n, null, parts, null, null) else sms.sendTextMessage(n, null, text, null, null) }.isSuccess
        if (ok) sent++
    }
    return sent
}
