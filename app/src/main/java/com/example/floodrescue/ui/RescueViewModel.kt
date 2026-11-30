package com.example.floodrescue.ui
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.floodrescue.data.local.Gender
import com.example.floodrescue.data.local.RescueLocationEntity
import com.example.floodrescue.data.local.RescueStatus
import com.example.floodrescue.data.local.VictimPersonEntity
import com.example.floodrescue.data.repository.EnrichedRescueCase
import com.example.floodrescue.data.repository.RescueRepository
import com.example.floodrescue.domain.TriagePriority
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
enum class AppMode(val titleTh: String) {
VICTIM_FORM("แจ้งขอความช่วยเหลือ (ผู้ประสบภัย)"),
RESCUE_DASHBOARD("ศูนย์วางแผนกู้ภัย (ทีมช่วยเหลือ)")
}
/**
* ข้อมูลผู้ประสบภัยแต่ละคนที่กำลังกรอกในฟอร์ม (ก่อนบันทึกลงฐานข้อมูล)
*/
@Immutable
data class DraftVictimItem(
val tempId: Long = System.nanoTime(),
val fullName: String,
val gender: Gender,
val age: Int,
val chronicDisease: String,
val isBedridden: Boolean,
val cannotSelfHelp: Boolean
)
/**
* State สำหรับฟอร์มฝั่งผู้ประสบภัย
*/
@Immutable
data class VictimFormUiState(
val addressOrLandmark: String = "",
val contactPhone: String = "",
val latitudeText: String = "13.7563",
val longitudeText: String = "100.5018",
// ฟิลด์สำหรับเพิ่มรายชื่อผู้ประสบภัยรายบุคคล
val draftName: String = "",
val draftGender: Gender = Gender.MALE,
val draftAgeText: String = "",
val draftDisease: String = "",
val draftIsBedridden: Boolean = false,
val draftCannotSelfHelp: Boolean = false,
// รายชื่อสมาชิกในจุดเดียวกันที่เพิ่มไว้ในรายการชั่วคราว
val addedVictims: List<DraftVictimItem> = emptyList(),
val errorMessage: String? = null,
val submissionSuccess: Boolean = false
)
/**
* State สรุปภาพรวมและรายการเคสสำหรับฝั่งทีมกู้ภัย
*/
@Immutable
data class RescueDashboardUiState(
val allCases: List<EnrichedRescueCase> = emptyList(),
val filteredCases: List<EnrichedRescueCase> = emptyList(),
val selectedPriorityFilter: TriagePriority? = null, // null = แสดงทั้งหมด
val totalLocations: Int = 0,
val totalVictimsCount: Int = 0,
val totalBedriddenCount: Int = 0,
val totalCannotSelfHelpCount: Int = 0,
val criticalCasesCount: Int = 0
)
class RescueViewModel(
private val repository: RescueRepository
) : ViewModel() {
private val _currentMode = MutableStateFlow(AppMode.VICTIM_FORM)
val currentMode: StateFlow<AppMode> = _currentMode
private val _formState = MutableStateFlow(VictimFormUiState())
val formState: StateFlow<VictimFormUiState> = _formState
private val _selectedPriorityFilter = MutableStateFlow<TriagePriority?>(null)
/**
* รวม Flow ข้อมูลจาก Repository เข้ากับตัวกรอง Triage Priority
* และคำนวณสถิติภาพรวมสำหรับวางแผนกู้ภัยอัตโนมัติ
*/
val dashboardState: StateFlow<RescueDashboardUiState> = combine(
repository.prioritizedRescueCases,
_selectedPriorityFilter
) { cases, filter ->
val filtered = if (filter == null) {
cases
} else {
cases.filter { it.triage.priority == filter }
}
RescueDashboardUiState(
allCases = cases,
filteredCases = filtered,
selectedPriorityFilter = filter,
totalLocations = cases.size,
totalVictimsCount = cases.sumOf { it.triage.totalPeople },
totalBedriddenCount = cases.sumOf { it.triage.bedriddenCount },
totalCannotSelfHelpCount = cases.sumOf { it.triage.cannotSelfHelpCount },
criticalCasesCount = cases.count { it.triage.priority == TriagePriority.CRITICAL }
)
}.stateIn(
scope = viewModelScope,
started = SharingStarted.WhileSubscribed(5000),
initialValue = RescueDashboardUiState()
)
// --- Actions สำหรับสลับโหมด ---
fun switchMode(mode: AppMode) {
_currentMode.value = mode
}
// --- Actions สำหรับฟอร์มผู้ประสบภัย ---
fun updateLocationInfo(address: String? = null, phone: String? = null, lat: String? = null, lng:
String? = null) {
_formState.update { state ->
state.copy(
addressOrLandmark = address ?: state.addressOrLandmark,
contactPhone = phone ?: state.contactPhone,
latitudeText = lat ?: state.latitudeText,
longitudeText = lng ?: state.longitudeText,
errorMessage = null,
submissionSuccess = false
)
}
}
fun updateDraftPerson(
name: String? = null,
gender: Gender? = null,
ageText: String? = null,
disease: String? = null,
isBedridden: Boolean? = null,
cannotSelfHelp: Boolean? = null
){
_formState.update { state ->
state.copy(
draftName = name ?: state.draftName,
draftGender = gender ?: state.draftGender,
draftAgeText = ageText ?: state.draftAgeText,
draftDisease = disease ?: state.draftDisease,
draftIsBedridden = isBedridden ?: state.draftIsBedridden,
draftCannotSelfHelp = cannotSelfHelp ?: state.draftCannotSelfHelp,
errorMessage = null
)
}
}
fun addPersonToDraftList() {
val current = _formState.value
val age = current.draftAgeText.toIntOrNull()
if (current.draftName.isBlank()) {
_formState.update { it.copy(errorMessage = "กรุณาระบุชื่อหรือชื่อเรียกของผู้ประสบภัย") }
return
}
if (age == null || age < 0 || age > 120) {
_formState.update { it.copy(errorMessage = "กรุณาระบุอายุเป็นตัวเลขที่ถูกต้อง (0-120 ปี)") }
return
}
val newPerson = DraftVictimItem(
fullName = current.draftName.trim(),
gender = current.draftGender,
age = age,
chronicDisease = current.draftDisease.trim(),
isBedridden = current.draftIsBedridden,
cannotSelfHelp = current.draftCannotSelfHelp
)
_formState.update { state ->
state.copy(
addedVictims = state.addedVictims + newPerson,
// ล้างค่าช่องกรอกรายบุคคลเพื่อพร้อมเพิ่มคนถัดไปทันที
draftName = "",
draftAgeText = "",
draftDisease = "",
draftIsBedridden = false,
draftCannotSelfHelp = false,
errorMessage = null
)
}
}
fun removePersonFromDraftList(tempId: Long) {
_formState.update { state ->
state.copy(addedVictims = state.addedVictims.filterNot { it.tempId == tempId })
}
}
fun submitRescueRequest() {
val current = _formState.value
if (current.addressOrLandmark.isBlank() || current.contactPhone.isBlank()) {
_formState.update { it.copy(errorMessage = "กรุณากรอกที่อยู่/จุดสังเกต และเบอร์โทรศัพท์ติดต่อ") }
return
}
if (current.addedVictims.isEmpty()) {
_formState.update { it.copy(errorMessage = "กรุณากดเพิ่มรายชื่อผู้ประสบภัยอย่างน้อย 1 คนในจุดนี้") }
return
}
viewModelScope.launch {
val locationEntity = RescueLocationEntity(
addressOrLandmark = current.addressOrLandmark.trim(),
contactPhone = current.contactPhone.trim(),
latitude = current.latitudeText.toDoubleOrNull() ?: 0.0,
longitude = current.longitudeText.toDoubleOrNull() ?: 0.0
)
val victimEntities = current.addedVictims.map { draft ->
VictimPersonEntity(
fullName = draft.fullName,
gender = draft.gender,
age = draft.age,
chronicDisease = draft.chronicDisease,
isBedridden = draft.isBedridden,
cannotSelfHelp = draft.cannotSelfHelp
)
}
repository.submitRescueRequest(locationEntity, victimEntities)
// รีเซ็ตฟอร์มและแจ้งเตือนบันทึกสำเร็จ
_formState.value = VictimFormUiState(submissionSuccess = true)
}
}
// --- Actions สำหรับฝั่งทีมกู้ภัย ---
fun setPriorityFilter(priority: TriagePriority?) {
_selectedPriorityFilter.value = priority
}
fun updateCaseStatus(locationId: Long, newStatus: RescueStatus) {
viewModelScope.launch {
repository.updateStatus(locationId, newStatus)
}
}
}
/**
* ViewModelProvider.Factory สำหรับสร้าง RescueViewModel โดยไม่ต้องพึ่งพา DI Framework
ภายนอกในห้องแล็บเริ่มต้น
*/
class RescueViewModelFactory(
private val repository: RescueRepository
) : ViewModelProvider.Factory {
@Suppress("UNCHECKED_CAST")
override fun <T : ViewModel> create(modelClass: Class<T>): T {
if (modelClass.isAssignableFrom(RescueViewModel::class.java)) {
return RescueViewModel(repository) as T
}
throw IllegalArgumentException("Unknown ViewModel class")
}
}
