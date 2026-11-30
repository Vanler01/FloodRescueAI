package com.example.floodrescue.data.repository
import com.example.floodrescue.data.local.LocationWithVictims
import com.example.floodrescue.data.local.RescueDao
import com.example.floodrescue.data.local.RescueLocationEntity
import com.example.floodrescue.data.local.RescueStatus
import com.example.floodrescue.data.local.VictimPersonEntity
import com.example.floodrescue.domain.TriageAssessment
import com.example.floodrescue.domain.TriageCalculator
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
// โมเดลที่รวมข้อมูลฐานข้อมูลและผลการวิเคราะห์ Triage เข้าด้วยกันสำหรับแสดงผลบน UI
data class EnrichedRescueCase(
val locationWithVictims: LocationWithVictims,
val triage: TriageAssessment
)
class RescueRepository(private val rescueDao: RescueDao) {
/**
* ดึงข้อมูลทั้งหมด คำนวณ Triage Priority และเรียงลำดับเคสที่วิกฤตที่สุด (คะแนนสูงสุด) ไว้บนสุดเสมอ
*/
val prioritizedRescueCases: Flow<List<EnrichedRescueCase>> =
rescueDao.observeAllLocationsWithVictims().map { list ->
list.map { item ->
EnrichedRescueCase(
locationWithVictims = item,
triage = TriageCalculator.evaluateLocation(item.victims)
)
}.sortedWith(
compareByDescending<EnrichedRescueCase> { it.triage.priority.level }
.thenByDescending { it.triage.score }
)
}
suspend fun submitRescueRequest(
location: RescueLocationEntity,
victims: List<VictimPersonEntity>
): Long {
return rescueDao.insertLocationWithVictims(location, victims)
}
suspend fun updateStatus(locationId: Long, status: RescueStatus) {
rescueDao.updateRescueStatus(locationId, status)
}
suspend fun deleteCase(locationId: Long) {
rescueDao.deleteLocation(locationId)
}
}
