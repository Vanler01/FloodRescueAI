package com.example.floodrescue.data.crypto

import com.google.crypto.tink.HybridDecrypt
import com.google.crypto.tink.HybridEncrypt
import com.google.crypto.tink.KeyTemplates
import com.google.crypto.tink.KeysetHandle
import com.google.crypto.tink.TinkProtoKeysetFormat
import com.google.crypto.tink.hybrid.HybridConfig
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/** กุญแจสาธารณะของผู้รับ (pub = Tink public keyset แบบ base64) */
data class RecipientKey(val keyId: String, val pub: String)

/** ซองปิดผนึก: ct = AES-256-GCM ของ payload · recipients = กุญแจข้อมูล (DEK) ที่ห่อด้วย HPKE ให้ผู้รับแต่ละคน */
data class Sealed(val recipients: Map<String, String>, val iv: String, val ct: String)

/** คู่กุญแจที่ถอดได้ (เก็บใน Keystore สำหรับกุญแจระยะยาว · ในหน่วยความจำสำหรับกุญแจเคส) */
class Identity(val handle: KeysetHandle, private val keyIdOverride: String? = null) {
    /** keyIdOverride ใช้กับกุญแจคลัง ("archive-v1") ที่ประกาศชื่อตายตัวไว้ใน /config */
    val publicKey: RecipientKey by lazy {
        val bytes = TinkProtoKeysetFormat.serializeKeysetWithoutSecret(handle.publicKeysetHandle)
        RecipientKey(keyIdOverride ?: CryptoBox.keyIdOf(bytes), CryptoBox.b64(bytes))
    }
}

/**
 * HPKE (RFC 9180) ผ่าน Tink: DHKEM_X25519_HKDF_SHA256 + HKDF_SHA256 + AES_256_GCM
 * contextInfo = keyId ของผู้รับ → ย้ายกุญแจที่ห่อไว้ไปใส่ชื่อคนอื่นแล้วถอดไม่ได้
 */
object CryptoBox {
    const val SUITE = "hpke-x25519-hkdfsha256-aes256gcm"
    private const val TEMPLATE = "DHKEM_X25519_HKDF_SHA256_HKDF_SHA256_AES_256_GCM"
    private val rng = SecureRandom()

    init { HybridConfig.register() }

    fun b64(b: ByteArray): String = Base64.getEncoder().encodeToString(b)
    fun unb64(s: String): ByteArray = Base64.getDecoder().decode(s)

    fun keyIdOf(pubBytes: ByteArray): String =
        b64(MessageDigest.getInstance("SHA-256").digest(pubBytes)).filter { it.isLetterOrDigit() }.take(10)

    /** กุญแจจาก QR ใช้ได้จริงไหม: parse ได้ และ keyId ตรงกับ hash ของกุญแจ */
    fun isValidKey(key: RecipientKey): Boolean = runCatching {
        val bytes = unb64(key.pub)
        TinkProtoKeysetFormat.parseKeysetWithoutSecret(bytes).getPrimitive(HybridEncrypt::class.java)
        keyIdOf(bytes) == key.keyId
    }.getOrDefault(false)

    fun newIdentity(): Identity = Identity(KeysetHandle.generateNew(KeyTemplates.get(TEMPLATE)))

    fun template() = KeyTemplates.get(TEMPLATE)

    private fun encryptorFor(key: RecipientKey): HybridEncrypt =
        TinkProtoKeysetFormat.parseKeysetWithoutSecret(unb64(key.pub)).getPrimitive(HybridEncrypt::class.java)

    /** ห่อ DEK ให้ผู้รับเพิ่ม (ใช้ตอนมีผู้ช่วยเหลือเข้ามาใหม่หลังส่งเคสแล้ว) */
    fun wrapFor(dek: ByteArray, key: RecipientKey): String =
        b64(encryptorFor(key).encrypt(dek, key.keyId.toByteArray()))

    fun newDek(): ByteArray = ByteArray(32).also { rng.nextBytes(it) }

    fun sealWithDek(plaintext: ByteArray, dek: ByteArray, recipients: Collection<RecipientKey>): Sealed {
        val iv = ByteArray(12).also { rng.nextBytes(it) }
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, SecretKeySpec(dek, "AES"), GCMParameterSpec(128, iv))
        val ct = c.doFinal(plaintext)
        // กุญแจผู้รับที่เสีย (เช่น QR ปลอม) ถูกข้าม ไม่ให้ทำการส่งทั้งเคสล้ม
        val wrapped = recipients.mapNotNull { r -> runCatching { r.keyId to wrapFor(dek, r) }.getOrNull() }.toMap()
        return Sealed(wrapped, b64(iv), b64(ct))
    }

    fun seal(plaintext: ByteArray, recipients: Collection<RecipientKey>): Sealed {
        val dek = newDek()
        try { return sealWithDek(plaintext, dek, recipients) } finally { dek.fill(0) }
    }

    /** คืน null ถ้าไม่ใช่ผู้รับ หรือซองถูกแก้ */
    fun open(sealed: Sealed, me: Identity): ByteArray? {
        val wrapped = sealed.recipients[me.publicKey.keyId] ?: return null
        return try {
            val dek = me.handle.getPrimitive(HybridDecrypt::class.java).decrypt(unb64(wrapped), me.publicKey.keyId.toByteArray())
            val c = Cipher.getInstance("AES/GCM/NoPadding")
            c.init(Cipher.DECRYPT_MODE, SecretKeySpec(dek, "AES"), GCMParameterSpec(128, unb64(sealed.iv)))
            c.doFinal(unb64(sealed.ct)).also { dek.fill(0) }
        } catch (e: Exception) {
            null
        }
    }
}
