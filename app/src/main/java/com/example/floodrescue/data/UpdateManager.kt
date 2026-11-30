package com.example.floodrescue.data

import com.example.floodrescue.data.backend.Backend
import com.example.floodrescue.domain.AppConfig
import com.example.floodrescue.domain.UpdatePolicy
import com.example.floodrescue.domain.UpdateState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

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
