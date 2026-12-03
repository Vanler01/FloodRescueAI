package com.example.floodrescue.data.store

import com.example.floodrescue.R
import androidx.compose.ui.res.stringResource

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.floodrescue.data.crypto.CryptoBox
import com.example.floodrescue.data.crypto.Identity
import com.example.floodrescue.domain.ConsentItem
import com.example.floodrescue.domain.ConsentRecord
import com.example.floodrescue.domain.Profile
import com.google.crypto.tink.Aead
import com.google.crypto.tink.KeyTemplates
import com.google.crypto.tink.aead.AeadConfig
import com.google.crypto.tink.integration.android.AndroidKeysetManager
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

private val Context.dataStore by preferencesDataStore(name = "floodrescue")
private const val MASTER_KEY = "android-keystore://floodrescue_master"

/**
 * ทุกค่าที่เป็นข้อมูลส่วนตัวถูกเข้ารหัสด้วย Tink AEAD (กุญแจห่อด้วย Android Keystore) ก่อนลง DataStore
 * ไม่มีการส่งขึ้น server · allowBackup=false
 */
class SecureStore(private val context: Context) {
    private val aead: Aead by lazy {
        AeadConfig.register()
        AndroidKeysetManager.Builder()
            .withSharedPref(context, "fr_aead_keyset", "fr_keys")
            .withKeyTemplate(KeyTemplates.get("AES256_GCM"))
            .withMasterKeyUri(MASTER_KEY)
            .build().keysetHandle.getPrimitive(Aead::class.java)
    }

    private fun enc(name: String, plain: String) = CryptoBox.b64(aead.encrypt(plain.toByteArray(), name.toByteArray()))
    private fun dec(name: String, c: String?): String? =
        c?.let { runCatching { String(aead.decrypt(CryptoBox.unb64(it), name.toByteArray())) }.getOrNull() }

    fun flow(name: String): Flow<String?> {
        val k = stringPreferencesKey(name)
        return context.dataStore.data.map { dec(name, it[k]) }
    }
    suspend fun get(name: String): String? = flow(name).first()
    suspend fun put(name: String, value: String?) {
        val k = stringPreferencesKey(name)
        context.dataStore.edit { if (value == null) it.remove(k) else it[k] = enc(name, value) }
    }
    suspend fun wipeAll() { context.dataStore.edit { it.clear() } }

    /** เก็บกุญแจเคสชั่วคราวแบบเข้ารหัส (กู้เคสเมื่อแอปถูกปิดกลางคัน) · ลบเมื่อเคสจบ */
    suspend fun putIdentity(name: String, id: Identity?) = put("id_$name", id?.let {
        CryptoBox.b64(com.google.crypto.tink.TinkProtoKeysetFormat.serializeEncryptedKeyset(it.handle, aead, name.toByteArray()))
    })
    suspend fun getIdentity(name: String): Identity? = get("id_$name")?.let { v ->
        runCatching { Identity(com.google.crypto.tink.TinkProtoKeysetFormat.parseEncryptedKeyset(CryptoBox.unb64(v), aead, name.toByteArray())) }.getOrNull()
    }

    /** กุญแจระยะยาว (ผู้ช่วยเหลือ / ครอบครัว) — Tink keyset ห่อด้วย Keystore */
    fun identity(name: String): Identity = Identity(
        AndroidKeysetManager.Builder()
            .withSharedPref(context, "fr_id2_$name", "fr_keys")   // id2 = กุญแจ HPKE ดิบ (ซองเวอร์ชัน 2)
            .withKeyTemplate(CryptoBox.template())
            .withMasterKeyUri(MASTER_KEY)
            .build().keysetHandle,
    )
}

// ---------------- ตั้งค่าทั่วไป ----------------
enum class AppThemeId(@androidx.annotation.StringRes val labelRes: Int) {
    RESCUE_BLUE(R.string.r_settings_theme_RESCUE_BLUE), EMERGENCY_RED(R.string.r_settings_theme_EMERGENCY_RED),
    FLOOD_TEAL(R.string.r_settings_theme_FLOOD_TEAL), HIGH_CONTRAST(R.string.r_settings_theme_HIGH_CONTRAST),
}
enum class AppMode { USER, RESCUER }

/** หน้ายืนยันก่อนส่ง SOS: ส่งเองหลังนับถอยหลังกี่วินาที (ผู้ใช้ปรับในตั้งค่า 3–30 · ค่าเริ่ม 10) */
const val AUTO_SEND_MIN = 3
const val AUTO_SEND_MAX = 60
const val AUTO_SEND_DEFAULT = 60   // Vanler 4 ธ.ค. 2569: ให้เวลาอ่านหน้ายืนยัน 1 นาที
fun clampAutoSend(v: Int?): Int = (v ?: AUTO_SEND_DEFAULT).coerceIn(AUTO_SEND_MIN, AUTO_SEND_MAX)

class SettingsRepo(private val s: SecureStore) {
    val theme: Flow<AppThemeId> = s.flow("theme").map { v -> AppThemeId.entries.firstOrNull { it.name == v } ?: AppThemeId.RESCUE_BLUE }
    suspend fun setTheme(t: AppThemeId) = s.put("theme", t.name)

    val autoSendSec: Flow<Int> = s.flow("autoSendSec").map { clampAutoSend(it?.toIntOrNull()) }
    suspend fun setAutoSendSec(v: Int) = s.put("autoSendSec", clampAutoSend(v).toString())

    /** BR-013: สั่นตอบสนองในแอป (ค่าเริ่ม = เปิด · ปิดได้ตาม HIG "Make haptics optional") */
    val haptics: Flow<Boolean> = s.flow("haptics").map { it != "0" }
    suspend fun setHaptics(on: Boolean) = s.put("haptics", if (on) "1" else "0")

    val useFirebase: Flow<Boolean> = s.flow("useFirebase").map { it == "1" }
    suspend fun setUseFirebase(on: Boolean) = s.put("useFirebase", if (on) "1" else "0")

    val lastMode: Flow<AppMode?> = s.flow("lastMode").map { v -> AppMode.entries.firstOrNull { it.name == v } }
    suspend fun setLastMode(m: AppMode) = s.put("lastMode", m.name)

    suspend fun installId(): String = s.get("installId") ?: UUID.randomUUID().toString().also { s.put("installId", it) }

    /** เช็กลิสต์เตรียมรับน้ำท่วม: รายการที่ติ๊กแล้ว */
    val checklist: Flow<Set<String>> = s.flow("checklist").map { it?.split('\n')?.filter(String::isNotBlank)?.toSet() ?: emptySet() }
    suspend fun setChecklist(done: Set<String>) = s.put("checklist", done.joinToString("\n"))
    private val checklistLock = kotlinx.coroutines.sync.Mutex()
    /** ติ๊ก/เอาออกทีละข้อ โดยอ่านค่าล่าสุดในล็อก — กดติดกันเร็ว ๆ ไม่หาย */
    suspend fun toggleChecklist(item: String, on: Boolean) = checklistLock.withLock {
        val cur = checklist.first()
        setChecklist(if (on) cur + item else cur - item)
    }

    val rescuerTermsAccepted: Flow<Boolean> = s.flow("rescuerTerms").map { it == "1" }
    suspend fun setRescuerTermsAccepted(on: Boolean) = s.put("rescuerTerms", if (on) "1" else "0")

    /** เวอร์ชันที่ผู้ใช้กด "ไว้ทีหลัง" ไปแล้ว (ไม่เตือนซ้ำสำหรับอัปเดตทั่วไป) */
    val dismissedUpdateCode: Flow<Int> = s.flow("dismissedUpdate").map { it?.toIntOrNull() ?: 0 }
    suspend fun setDismissedUpdateCode(code: Int) = s.put("dismissedUpdate", code.toString())
}

// ---------------- ข้อมูลของฉัน ----------------
class ProfileRepo(private val s: SecureStore) {
    val profile: Flow<Profile> = s.flow("profile").map { it?.let(::decode) ?: Profile() }
    suspend fun save(p: Profile) = s.put("profile", encode(p))
    suspend fun clear() = s.put("profile", null)

    private fun encode(p: Profile) = JSONObject().put("name", p.name).put("phone", p.phone).put("address", p.address)
        .put("landmark", p.landmark).put("householdTotal", p.householdTotal ?: JSONObject.NULL).put("elders", p.elders ?: JSONObject.NULL)
        .put("children", p.children ?: JSONObject.NULL).put("bedridden", p.bedridden ?: JSONObject.NULL)
        .put("diseases", p.diseases).put("bloodType", p.bloodType).put("medications", p.medications).toString()
    private fun decode(s: String): Profile {
        val o = JSONObject(s)
        fun i(k: String) = if (o.isNull(k)) null else o.optInt(k)
        return Profile(o.optString("name"), o.optString("phone"), o.optString("address"), o.optString("landmark"),
            i("householdTotal"), i("elders"), i("children"), i("bedridden"), o.optString("diseases"), o.optString("bloodType"), o.optString("medications"))
    }

    // ข้อมูลผู้ช่วยเหลือ (ชื่อ หน่วย เบอร์)
    val rescuerProfile: Flow<RescuerProfile> = s.flow("rescuerProfile").map { v ->
        v?.let { JSONObject(it) }?.let { RescuerProfile(it.optString("name"), it.optString("unit"), it.optString("phone")) } ?: RescuerProfile()
    }
    suspend fun saveRescuer(p: RescuerProfile) = s.put("rescuerProfile", JSONObject().put("name", p.name).put("unit", p.unit).put("phone", p.phone).toString())
}

data class RescuerProfile(val name: String = "", val unit: String = "", val phone: String = "")

// ---------------- ครอบครัว ----------------
data class FamilyContact(val label: String, val keyId: String? = null, val pub: String? = null, val smsNumber: String? = null)

class FamilyRepo(private val s: SecureStore) {
    val contacts: Flow<List<FamilyContact>> = s.flow("family").map { v ->
        v?.let { JSONArray(it) }?.let { a -> List(a.length()) { a.getJSONObject(it) }.map { o ->
            FamilyContact(o.optString("label"), o.optString("keyId").ifBlank { null }, o.optString("pub").ifBlank { null }, o.optString("sms").ifBlank { null })
        } } ?: emptyList()
    }
    suspend fun save(list: List<FamilyContact>) = s.put("family", JSONArray(list.map {
        JSONObject().put("label", it.label).put("keyId", it.keyId ?: "").put("pub", it.pub ?: "").put("sms", it.smsNumber ?: "")
    }).toString())

    /** v0.3.0 ข้อ a: เคสที่ครอบครัวกด "รับทราบ" แล้ว (ซ่อนในเครื่องนี้เท่านั้น) */
    val acked: Flow<Set<String>> = s.flow("familyAcked").map { v -> v?.split(",")?.filter { it.isNotBlank() }?.toSet() ?: emptySet() }
    suspend fun ack(id: String) = s.put("familyAcked", (acked.first() + id).toList().takeLast(200).joinToString(","))
}

// ---------------- บันทึกความยินยอม (ประวัติทั้งหมดในเครื่อง) ----------------
class ConsentRepo(private val s: SecureStore) {
    val history: Flow<List<ConsentRecord>> = s.flow("consent").map { v ->
        v?.let { JSONArray(it) }?.let { a -> List(a.length()) { decode(a.getJSONObject(it)) } } ?: emptyList()
    }
    val current: Flow<ConsentRecord?> = history.map { it.lastOrNull() }

    /** บันทึกครั้งใหม่ (ไม่ลบของเก่า เพื่อดูประวัติได้) */
    suspend fun record(r: ConsentRecord) {
        val list = history.first() + r
        s.put("consent", JSONArray(list.map(::encode)).toString())
    }
    suspend fun clear() = s.put("consent", null)

    private fun encode(r: ConsentRecord) = JSONObject().put("v", r.policyVersion).put("at", r.at).put("receiptId", r.receiptId)
        .put("installId", r.installId).put("granted", JSONArray(r.granted.map { it.name }))
    private fun decode(o: JSONObject): ConsentRecord {
        val g = o.getJSONArray("granted")
        return ConsentRecord(o.getInt("v"), List(g.length()) { g.getString(it) }.mapNotNull { n -> ConsentItem.entries.firstOrNull { it.name == n } }.toSet(),
            o.getLong("at"), o.getString("receiptId"), o.getString("installId"))
    }
}
