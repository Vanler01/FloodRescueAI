package com.example.floodrescue.ui.coordinator

import com.example.floodrescue.data.Json
import com.example.floodrescue.data.backend.Assign
import com.example.floodrescue.data.backend.Backend
import com.example.floodrescue.data.backend.PresenceInfo
import com.example.floodrescue.data.crypto.CryptoBox
import com.example.floodrescue.data.crypto.Identity
import com.example.floodrescue.data.crypto.RecipientKey
import com.example.floodrescue.domain.Geohash
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import org.json.JSONObject

/**
 * v0.3.0 ข้อ k: ผู้ประสานงาน — กุญแจของตัวเอง (แยกจากผู้ช่วยเหลือ) ลงทะเบียน /rescuers/{cell}/{keyId} พร้อม role = "coordinator"
 */
class CoordinatorService(
    private val backend: Backend,
    private val me: Identity,
    private val scope: CoroutineScope,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private var beat: Job? = null
    private var poll: Job? = null
    private val _cell = MutableStateFlow<String?>(null)
    val onlineCell: StateFlow<String?> = _cell.asStateFlow()
    private val _counts = MutableStateFlow<List<PresenceInfo>>(emptyList())
    val counts: StateFlow<List<PresenceInfo>> = _counts.asStateFlow()
    val keyId get() = me.publicKey.keyId

    suspend fun goOnline(lat: Double, lng: Double) {
        val cell = Geohash.encode(lat, lng, 5)
        _cell.value?.let { if (it != cell) backend.setPresence(it, me.publicKey, false, "coordinator") }
        backend.setPresence(cell, me.publicKey, true, "coordinator")
        _cell.value = cell
        beat?.cancel(); poll?.cancel()
        beat = scope.launch { while (true) { delay(15 * 60_000L); runCatching { _cell.value?.let { backend.setPresence(it, me.publicKey, true, "coordinator") } } } }
        poll = scope.launch { while (true) { runCatching { _counts.value = backend.rescuerCounts(cell) }; delay(30_000L) } }
    }

    suspend fun goOffline() {
        beat?.cancel(); poll?.cancel(); beat = null; poll = null
        val cell = _cell.value
        _cell.value = null
        _counts.value = emptyList()
        cell?.let { runCatching { backend.setPresence(it, me.publicKey, false, "coordinator") } }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun cases(): Flow<List<CoordCase>> = _cell.flatMapLatest { cell ->
        if (cell == null) flowOf(emptyList())
        else backend.observeIncidents(Geohash.neighbors9(cell)).map { envs ->
            sortCoordCases(envs.map { e ->
                val p = runCatching { CryptoBox.open(e.sealed, me)?.let { Json.payload(JSONObject(String(it))) } }.getOrNull()
                CoordCase(e, p)
            })
        }
    }

    fun assigns(): Flow<Map<String, Assign>> = backend.observeAssign()

    /** รายชื่อผู้ช่วยเหลือที่ออนไลน์จริงใกล้เคส */
    suspend fun pickable(c: CoordCase): List<RecipientKey> {
        val found = runCatching { backend.findRescuers(c.env.cell) }.getOrDefault(emptyList())
        val rows = runCatching { backend.rescuerCounts(_cell.value ?: c.env.cell) }.getOrDefault(_counts.value)
        return pickableRescuers(found, rows, clock())
    }

    suspend fun assign(c: CoordCase, rescuer: RecipientKey, note: String = "") {
        val body = JSONObject().put("rescuerKeyId", rescuer.keyId).put("note", note)
        val sealed = CryptoBox.seal(body.toString().toByteArray(), listOf(rescuer, c.env.casePub))
        backend.setAssign(c.env.id, Assign(by = keyId, sealed = sealed))
    }

    suspend fun markDuplicate(c: CoordCase, mainId: String) {
        backend.setAssign(c.env.id, Assign(by = keyId, dupOf = mainId))
    }
}
