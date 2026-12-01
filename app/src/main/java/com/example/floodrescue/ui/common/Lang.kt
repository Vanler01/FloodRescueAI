package com.example.floodrescue.ui.common

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import com.example.floodrescue.data.CaseStatus
import com.example.floodrescue.domain.EqItem
import com.example.floodrescue.domain.TriagePriority
import java.util.Locale

/**
 * ระบบภาษา Android (v0.3.0) — ข้อความอยู่ใน i18n/<lang>/*.json แล้ว tools/i18n_build.py สร้าง res/values-*/strings_i18n.xml
 * ภาษาที่เลือกเก็บใน SharedPreferences ธรรมดา (ไม่ใช่ข้อมูลส่วนตัว) · ห่อ Context ใน MainActivity.attachBaseContext ใช้ได้ทุก API (minSdk 26)
 */
object Lang {
    /** code (ตรงกับ i18n/langs.json) → ชื่อภาษาตัวเอง */
    val LANGS = linkedMapOf(
        "th" to "ไทย", "en" to "English", "zh-Hans" to "简体中文", "ja" to "日本語", "ko" to "한국어", "lo" to "ລາວ",
        "my" to "မြန်မာ", "vi" to "Tiếng Việt", "km" to "ខ្មែរ", "id" to "Bahasa Indonesia", "fil" to "Filipino", "ms" to "Bahasa Melayu",
    )
    private const val PREFS = "fr_lang"
    private const val KEY = "lang"

    fun saved(ctx: Context): String? = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null)?.takeIf { it in LANGS }
    fun save(ctx: Context, code: String) { ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, code).apply() }
    fun current(ctx: Context): String = saved(ctx) ?: "th"

    fun locale(code: String): Locale = when (code) {
        "zh-Hans" -> Locale.forLanguageTag("zh-Hans-CN")
        else -> Locale.forLanguageTag(code)
    }

    /** ห่อ Context ให้ใช้ภาษาที่เลือก (ยังไม่เลือก = ตามเครื่อง ถ้าเครื่องไม่ใช่ 12 ภาษา → ไทยจาก values/) */
    fun wrap(base: Context): Context {
        val code = saved(base) ?: return base
        val loc = locale(code)
        Locale.setDefault(loc)
        val cfg = Configuration(base.resources.configuration)
        cfg.setLocale(loc)
        return base.createConfigurationContext(cfg)
    }

    fun findActivity(ctx: Context): Activity? {
        var c = ctx
        while (c is ContextWrapper) { if (c is Activity) return c; c = c.baseContext }
        return null
    }

    /** เปลี่ยนภาษาแล้วเริ่ม Activity ใหม่ (Splash จะพาไปหน้าถัดไปเอง) */
    fun apply(ctx: Context, code: String) { save(ctx, code); findActivity(ctx)?.recreate() }

    /** ข้อความจาก key ของแคตตาล็อก (เช่น "prio.CRITICAL") — ไม่พบ = คืน key */
    @SuppressLint("DiscouragedApi")
    fun tr(ctx: Context, key: String, args: Map<String, String> = emptyMap()): String {
        val name = key.replace(Regex("[^A-Za-z0-9_]"), "_").let { if (it[0].isLetter()) it else "s_$it" }
        val id = ctx.resources.getIdentifier(name, "string", ctx.packageName)
        if (id == 0) return key
        val raw = ctx.resources.getString(id)
        // ตัวแปรใน strings_i18n.xml เป็น %1$s เรียงตามลำดับในต้นฉบับไทย → ใช้ map ชื่อ→ค่า ตามลำดับเดียวกับที่ generator ใช้
        if (args.isEmpty()) return raw
        return runCatching { ctx.resources.getString(id, *ORDER[key].orEmpty().map { args[it] ?: "" }.toTypedArray()) }.getOrDefault(raw)
    }

    /** ลำดับตัวแปรตามต้นฉบับไทย (ต้องตรงกับ i18n/th/common.json) */
    private val ORDER = mapOf(
        "eq.lifejackets" to listOf("n"), "eq.stretcher" to listOf("n"), "eq.support" to listOf("n"), "eq.meds" to listOf("list"),
        "lang.free_text_from" to listOf("lang"),
    )

    fun prio(ctx: Context, p: TriagePriority) = tr(ctx, "prio.${p.name}")
    fun status(ctx: Context, s: CaseStatus) = tr(ctx, "status.${s.name}")
    fun action(ctx: Context, s: CaseStatus) = tr(ctx, "action.${s.name}")
    /** ปุ่มลัด (hazard.*) หรือสถานการณ์จากข้อความ (situation.*) */
    fun hazard(ctx: Context, id: String): String {
        val h = tr(ctx, "hazard.$id"); if (h != "hazard.$id") return h
        val s = tr(ctx, "situation.$id"); return if (s != "situation.$id") s else id
    }
    fun equipment(ctx: Context, items: List<EqItem>): List<String> = items.map { tr(ctx, it.key, it.args) }
}

@Composable
fun tr(key: String, vararg args: Pair<String, String>): String = Lang.tr(LocalContext.current, key, mapOf(*args))
