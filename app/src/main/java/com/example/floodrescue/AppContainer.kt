package com.example.floodrescue

import android.annotation.SuppressLint
import android.app.Application
import android.content.Context
import android.location.Location
import android.location.LocationManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.CancellationSignal
import com.example.floodrescue.data.FamilyService
import com.example.floodrescue.data.IncidentService
import com.example.floodrescue.data.RescuerService
import com.example.floodrescue.data.backend.Backend
import com.example.floodrescue.data.backend.BackendMode
import com.example.floodrescue.data.backend.DemoBackend
import com.example.floodrescue.data.store.ConsentRepo
import com.example.floodrescue.data.store.FamilyRepo
import com.example.floodrescue.data.store.ProfileRepo
import com.example.floodrescue.data.store.SecureStore
import com.example.floodrescue.data.store.SettingsRepo
import com.example.floodrescue.domain.ConsentGate
import com.example.floodrescue.domain.ConsentItem
import com.example.floodrescue.domain.ConsentRecord
import com.example.floodrescue.domain.ExtractorChain
import com.example.floodrescue.domain.MockCloudExtractor
import com.example.floodrescue.domain.POLICY_VERSION
import com.google.firebase.FirebaseApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.util.UUID
import kotlin.coroutines.resume

class FloodApp : Application() {
    lateinit var container: AppContainer
    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}

/** ตัวรวมของที่ทุกหน้าจอใช้ — เรียกผ่าน `appContainer()` ใน Composable หรือ `(application as FloodApp).container` */
class AppContainer(val context: Context) {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val versionName: String = BuildConfig.VERSION_NAME
    val versionCode: Int = BuildConfig.VERSION_CODE

    val secure = SecureStore(context)
    val settings = SettingsRepo(secure).also { s ->
        appScope.launch { s.haptics.collect { com.example.floodrescue.ui.common.Haptics.enabled = it } }
    }
    val profiles = ProfileRepo(secure)
    val family = FamilyRepo(secure)
    val consent = ConsentRepo(secure)

    /** มี google-services.json ตอน build = Firebase พร้อมใช้ */
    val firebaseAvailable: Boolean = runCatching { FirebaseApp.getApps(context).isNotEmpty() }.getOrDefault(false)

    /** ที่อยู่เว็บของโปรเจกต์ Firebase (ใช้ทำ QR ให้ iPhone/iPad สแกนแล้วเปิดเว็บ) · ไม่มี config = null */
    val webBaseUrl: String? = runCatching { FirebaseApp.getApps(context).firstOrNull()?.options?.projectId }.getOrNull()?.let { "https://$it.web.app" }

    val demoBackend = DemoBackend(versionCode)
    /** เลือกตอนเปิดแอป: Firebase ถ้ามีไฟล์ตั้งค่าและผู้ใช้ไม่ได้ปิด · ไม่งั้นเดโม (เปลี่ยนในตั้งค่า มีผลเมื่อเปิดแอปใหม่) */
    val backend: Backend by lazy {
        val wantFirebase = kotlinx.coroutines.runBlocking { settings.useFirebase.first() }
        if (firebaseAvailable && wantFirebase) FirebaseBackendFactory.create(context) ?: demoBackend else demoBackend
    }
    val backendMode: BackendMode get() = backend.mode

    val cloudExtractor = MockCloudExtractor()
    val extractorChain = ExtractorChain(cloudExtractor)

    val updates by lazy { com.example.floodrescue.data.UpdateManager({ backend }, versionCode) }

    /** v0.3.0 ข้อ g: ดาวน์โหลด + ติดตั้ง APK อัปเดต */
    val apkUpdater by lazy { com.example.floodrescue.data.ApkUpdater(context, appScope) }
    /** v0.3.0 ข้อ k: ผู้ประสานงาน — กุญแจแยกจากผู้ช่วยเหลือ */
    val coordinator by lazy { com.example.floodrescue.ui.coordinator.CoordinatorService(backend, secure.identity("coord"), appScope) }
    val notifyPrefs by lazy { com.example.floodrescue.notify.NotifyPrefs(secure) }

    private val caseStore = object : com.example.floodrescue.data.CaseStore {
        override suspend fun save(json: String, caseKey: com.example.floodrescue.data.crypto.Identity) { secure.put("activeCase", json); secure.putIdentity("case", caseKey) }
        override suspend fun load() = secure.get("activeCase")?.let { j -> secure.getIdentity("case")?.let { j to it } }
        override suspend fun clear() { secure.put("activeCase", null); secure.putIdentity("case", null) }
    }
    val incidents by lazy { IncidentService(backend, scope = appScope, store = caseStore).also { s -> appScope.launch { s.restore() } } }
    val rescuer by lazy { RescuerService(backend, secure.identity("rescuer"), scope = appScope) }
    val familyService by lazy { FamilyService(backend, secure.identity("family")) }

    private val consentLock = kotlinx.coroutines.sync.Mutex()

    /** เปิด/ปิดความยินยอมทีละข้อ โดยอ่านค่าล่าสุดในล็อกเดียวกัน — กดหลายสวิตช์ติดกันไม่ทับกัน (H7) */
    fun setConsentItem(item: ConsentItem, on: Boolean) {
        appScope.launch {
            consentLock.withLock {
                val cur = consent.current.first()?.granted ?: emptySet()
                saveConsent(if (on) cur + item else cur - item)
            }
        }
    }

    /** บันทึกความยินยอมครั้งใหม่ + ส่งใบรับแบบไม่มีชื่อ */
    fun recordConsent(granted: Set<ConsentItem>) {
        appScope.launch { consentLock.withLock { saveConsent(granted) } }
    }

    private suspend fun saveConsent(granted: Set<ConsentItem>) {
        run {
            val clean = if (ConsentItem.AI_CLOUD_SCRUBBED !in granted) granted - ConsentItem.AI_CLOUD_FULL else granted
            val r = ConsentRecord(POLICY_VERSION, clean, System.currentTimeMillis(), UUID.randomUUID().toString(), settings.installId())
            consent.record(r)
            appScope.launch { runCatching { backend.submitConsentReceipt(r.installId, ConsentGate.receiptOf(r, versionName)) } }
        }
    }

    fun isOnline(): Boolean {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return false
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    /**
     * ขอพิกัดครั้งเดียว (ต้องได้สิทธิ์ตำแหน่งแล้ว) · ไม่บันทึกลงดิสก์
     * คืน null ถ้าไม่มี GPS/ไม่มีสิทธิ์ภายใน timeout
     */
    suspend fun currentLocation(timeoutMs: Long = 8000): Location? = currentLocationRaw(timeoutMs)?.also {
        // สถิติออนไลน์: ส่งเขตหยาบ (geohash 3 ตัว) เฉพาะเมื่อแอปมีพิกัดอยู่แล้ว — ไม่ขอสิทธิ์เพิ่ม ล้มเหลวเงียบ ๆ
        runCatching { backend.updatePresenceZone(com.example.floodrescue.domain.Geohash.encode(it.latitude, it.longitude, 3)) }
    }

    @SuppressLint("MissingPermission")
    private suspend fun currentLocationRaw(timeoutMs: Long): Location? = withTimeoutOrNull(timeoutMs) {
        val lm = context.getSystemService(LocationManager::class.java) ?: return@withTimeoutOrNull null
        val providers = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER).filter { runCatching { lm.isProviderEnabled(it) }.getOrDefault(false) }
        runCatching {
            providers.firstNotNullOfOrNull { lm.getLastKnownLocation(it)?.takeIf { l -> System.currentTimeMillis() - l.time < 2 * 60_000 } }
        }.getOrNull()?.let { return@withTimeoutOrNull it }
        val p = providers.firstOrNull() ?: return@withTimeoutOrNull null
        if (Build.VERSION.SDK_INT >= 30) suspendCancellableCoroutine { cont ->
            val cancel = CancellationSignal()
            cont.invokeOnCancellation { cancel.cancel() }
            runCatching { lm.getCurrentLocation(p, cancel, context.mainExecutor) { cont.resume(it) } }.onFailure { cont.resume(null) }
        } else runCatching { lm.getLastKnownLocation(p) }.getOrNull()
    }
}

/** สร้าง FirebaseBackend เมื่อมี google-services.json · ล้มเหลว = ใช้เดโม */
object FirebaseBackendFactory {
    fun create(context: Context): Backend? = runCatching {
        val db = com.google.firebase.database.FirebaseDatabase.getInstance()
        com.example.floodrescue.data.backend.FirebaseBackend(db, com.google.firebase.auth.FirebaseAuth.getInstance())
    }.getOrNull()
}
