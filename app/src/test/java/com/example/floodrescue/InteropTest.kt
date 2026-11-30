package com.example.floodrescue

import com.example.floodrescue.data.crypto.CryptoBox
import com.example.floodrescue.data.crypto.Identity
import com.example.floodrescue.data.crypto.RecipientKey
import com.google.crypto.tink.InsecureSecretKeyAccess
import com.google.crypto.tink.KeysetHandle
import com.google.crypto.tink.hybrid.HpkePrivateKey
import com.google.crypto.tink.hybrid.HpkePublicKey
import com.google.crypto.tink.util.Bytes
import com.google.crypto.tink.util.SecretBytes
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

/** Android ↔ เว็บ: ใช้กุญแจทดสอบจาก web/test/vectors (สร้างด้วย hpke-js) */
class InteropTest {
    private val vectors = File("../web/test/vectors")

    private fun webIdentity(): Identity {
        val o = JSONObject(File(vectors, "test_identity.json").readText())
        val pk = HpkePublicKey.create(CryptoBox.PARAMS, Bytes.copyFrom(CryptoBox.unb64(o.getString("pub"))), null)
        val sk = HpkePrivateKey.create(pk, SecretBytes.copyFrom(CryptoBox.unb64(o.getString("privRaw")), InsecureSecretKeyAccess.get()))
        return Identity(KeysetHandle.newBuilder().addEntry(KeysetHandle.importKey(sk).withRandomId().makePrimary()).build())
    }

    @Test fun androidOpensWebSealed_andKeyIdMatches() {
        val id = webIdentity()
        val o = JSONObject(File(vectors, "test_identity.json").readText())
        assertEquals("keyId ต้องตรงกันทั้งสองฝั่ง", o.getString("keyId"), id.publicKey.keyId)
        val s = com.example.floodrescue.data.Json.sealed(JSONObject(File(vectors, "node_sealed.json").readText()))
        assertEquals("จากเว็บ", JSONObject(String(CryptoBox.open(s, id)!!)).getString("hello"))
    }

    @Test fun androidSealsForWeb_writesVector() {
        val o = JSONObject(File(vectors, "test_identity.json").readText())
        val key = RecipientKey(o.getString("keyId"), o.getString("pub"))
        val s = CryptoBox.seal(JSONObject().put("hello", "จาก Android").toString().toByteArray(), listOf(key))
        File("build/interop").mkdirs()
        File("build/interop/jvm_sealed.json").writeText(com.example.floodrescue.data.Json.sealed(s).toString())
        assertEquals(setOf(key.keyId), s.recipients.keys)
    }
}
