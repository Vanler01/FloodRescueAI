package com.example.floodrescue.ui
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.floodrescue.data.local.Gender
import com.example.floodrescue.data.local.RescueStatus
import com.example.floodrescue.data.repository.EnrichedRescueCase
import com.example.floodrescue.domain.TriagePriority
/**
* รวมค่าคงที่ Test Tags ทั้งหมดสำหรับส่งต่อให้ QA Agent ใช้เขียน createComposeRule()
*/
object RescueTestTags {
const val TAB_VICTIM_MODE = "tab_victim_mode"
const val TAB_RESCUE_MODE = "tab_rescue_mode"
// Victim Form Tags
const val INPUT_ADDRESS = "input_address"
const val INPUT_PHONE = "input_phone"
const val INPUT_PERSON_NAME = "input_person_name"
const val INPUT_PERSON_AGE = "input_person_age"
const val INPUT_PERSON_DISEASE = "input_person_disease"
const val CHECKBOX_BEDRIDDEN = "checkbox_bedridden"
const val CHECKBOX_CANNOT_SELF_HELP = "checkbox_cannot_self_help"
const val BTN_ADD_PERSON = "btn_add_person"
const val BTN_SUBMIT_REQUEST = "btn_submit_request"
const val TEXT_FORM_ERROR = "text_form_error"
const val TEXT_SUBMIT_SUCCESS = "text_submit_success"
// Rescue Dashboard Tags
const val SUMMARY_TOTAL_VICTIMS = "summary_total_victims"
const val SUMMARY_TOTAL_BEDRIDDEN = "summary_total_bedridden"
const val FILTER_CHIP_CRITICAL = "filter_chip_critical"
const val CASE_LIST = "case_list"
fun caseCardTag(locationId: Long) = "case_card_$locationId"
fun priorityBadgeTag(locationId: Long) = "priority_badge_$locationId"
}
/**
* Stateful Composable เชื่อมต่อกับ RescueViewModel
*/
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FloodRescueAppScreen(
viewModel: RescueViewModel
){
val currentMode by viewModel.currentMode.collectAsStateWithLifecycle()
val formState by viewModel.formState.collectAsStateWithLifecycle()
val dashboardState by viewModel.dashboardState.collectAsStateWithLifecycle()
FloodRescueMainContent(
currentMode = currentMode,
formState = formState,
dashboardState = dashboardState,
onSwitchMode = viewModel::switchMode,
onUpdateLocation = viewModel::updateLocationInfo,
onUpdateDraftPerson = viewModel::updateDraftPerson,
onAddPerson = viewModel::addPersonToDraftList,
onRemovePerson = viewModel::removePersonFromDraftList,
onSubmitRequest = viewModel::submitRescueRequest,
onSelectPriorityFilter = viewModel::setPriorityFilter,
onUpdateStatus = viewModel::updateCaseStatus
)
}
/**
* Stateless Main Content (สามารถเรียกทดสอบใน createComposeRule() ได้โดยตรง)
*/
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FloodRescueMainContent(
currentMode: AppMode,
formState: VictimFormUiState,
dashboardState: RescueDashboardUiState,
onSwitchMode: (AppMode) -> Unit,
onUpdateLocation: (String?, String?, String?, String?) -> Unit,
onUpdateDraftPerson: (String?, Gender?, String?, String?, Boolean?, Boolean?) -> Unit,
onAddPerson: () -> Unit,
onRemovePerson: (Long) -> Unit,
onSubmitRequest: () -> Unit,
onSelectPriorityFilter: (TriagePriority?) -> Unit,
onUpdateStatus: (Long, RescueStatus) -> Unit
){
Scaffold(
topBar = {
Column {
TopAppBar(
title = { Text("ระบบช่วยเหลือและวางแผนกู้ภัยน้ำท่วม") },
colors = TopAppBarDefaults.topAppBarColors(
containerColor = MaterialTheme.colorScheme.primaryContainer,
titleContentColor = MaterialTheme.colorScheme.onPrimaryContainer
)
)
SecondaryTabRow(selectedTabIndex = currentMode.ordinal) {
Tab(
selected = currentMode == AppMode.VICTIM_FORM,
onClick = { onSwitchMode(AppMode.VICTIM_FORM) },
text = { Text(AppMode.VICTIM_FORM.titleTh) },
modifier = Modifier.testTag(RescueTestTags.TAB_VICTIM_MODE)
)
Tab(
selected = currentMode == AppMode.RESCUE_DASHBOARD,
onClick = { onSwitchMode(AppMode.RESCUE_DASHBOARD) },
text = {
Text("${AppMode.RESCUE_DASHBOARD.titleTh} (${dashboardState.totalLocations})")
},
modifier = Modifier.testTag(RescueTestTags.TAB_RESCUE_MODE)
)
}
}
}
) { innerPadding ->
Box(modifier = Modifier.padding(innerPadding).fillMaxSize()) {
when (currentMode) {
AppMode.VICTIM_FORM -> VictimFormContent(
state = formState,
onUpdateLocation = onUpdateLocation,
onUpdateDraftPerson = onUpdateDraftPerson,
onAddPerson = onAddPerson,
onRemovePerson = onRemovePerson,
onSubmitRequest = onSubmitRequest
)
AppMode.RESCUE_DASHBOARD -> RescueDashboardContent(
state = dashboardState,
onSelectPriorityFilter = onSelectPriorityFilter,
onUpdateStatus = onUpdateStatus
)
}
}
}
}
/**
* โหมดที่ 1: หน้าจอฟอร์มสำหรับผู้ประสบภัยกรอกข้อมูลพิกัดและรายชื่อสมาชิกในจุดเดียวกัน
*/
@Composable
fun VictimFormContent(
state: VictimFormUiState,
onUpdateLocation: (String?, String?, String?, String?) -> Unit,
onUpdateDraftPerson: (String?, Gender?, String?, String?, Boolean?, Boolean?) -> Unit,
onAddPerson: () -> Unit,
onRemovePerson: (Long) -> Unit,
onSubmitRequest: () -> Unit
){
Column(
modifier = Modifier
.fillMaxSize()
.verticalScroll(rememberScrollState())
.padding(16.dp),
verticalArrangement = Arrangement.spacedBy(12.dp)
){
Text(
text = "ส่วนที่ 1: ข้อมูลสถานที่และจุดพิกัดผู้ประสบภัย",
style = MaterialTheme.typography.titleMedium,
fontWeight = FontWeight.Bold
)
OutlinedTextField(
value = state.addressOrLandmark,
onValueChange = { onUpdateLocation(it, null, null, null) },
label = { Text("บ้านเลขที่ / ซอย / จุดสังเกตชัดเจน *") },
modifier = Modifier.fillMaxWidth().testTag(RescueTestTags.INPUT_ADDRESS)
)
Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
OutlinedTextField(
value = state.contactPhone,
onValueChange = { onUpdateLocation(null, it, null, null) },
label = { Text("เบอร์โทรศัพท์ติดต่อ *") },
keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
modifier = Modifier.weight(1f).testTag(RescueTestTags.INPUT_PHONE)
)
OutlinedTextField(
value = state.latitudeText,
onValueChange = { onUpdateLocation(null, null, it, null) },
label = { Text("ละติจูด (Lat)") },
keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
modifier = Modifier.weight(0.7f)
)
OutlinedTextField(
value = state.longitudeText,
onValueChange = { onUpdateLocation(null, null, null, it) },
label = { Text("ลองจิจูด (Lng)") },
keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
modifier = Modifier.weight(0.7f)
)
}
HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
Text(
text = "ส่วนที่ 2: เพิ่มรายชื่อผู้ประสบภัยในจุดนี้ (เพิ่มได้หลายคน)",
style = MaterialTheme.typography.titleMedium,
fontWeight = FontWeight.Bold
)
ElevatedCard(modifier = Modifier.fillMaxWidth()) {
Column(
modifier = Modifier.padding(12.dp),
verticalArrangement = Arrangement.spacedBy(8.dp)
){
Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
OutlinedTextField(
value = state.draftName,
onValueChange = { onUpdateDraftPerson(it, null, null, null, null, null) },
label = { Text("ชื่อ-นามสกุล / ชื่อเรียก *") },
modifier = Modifier.weight(1.5f).testTag(RescueTestTags.INPUT_PERSON_NAME)
)
OutlinedTextField(
value = state.draftAgeText,
onValueChange = { onUpdateDraftPerson(null, null, it, null, null, null) },
label = { Text("อายุ (ปี) *") },
keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
modifier = Modifier.weight(1f).testTag(RescueTestTags.INPUT_PERSON_AGE)
)
}
// ตัวเลือกเพศด้วย FilterChip
Row(
verticalAlignment = Alignment.CenterVertically,
horizontalArrangement = Arrangement.spacedBy(8.dp)
){
Text("เพศ:", style = MaterialTheme.typography.bodyMedium)
Gender.entries.forEach { genderOption ->
FilterChip(
selected = state.draftGender == genderOption,
onClick = { onUpdateDraftPerson(null, genderOption, null, null, null, null) },
label = { Text(genderOption.labelTh) }
)
}
}
OutlinedTextField(
value = state.draftDisease,
onValueChange = { onUpdateDraftPerson(null, null, null, it, null, null) },
label = { Text("โรคประจำตัว / ปัญหาสุขภาพ / ยาที่ขาดไม่ได้ (ถ้ามี)") },
modifier = Modifier.fillMaxWidth().testTag(RescueTestTags.INPUT_PERSON_DISEASE)
)
// Checkbox สถานะความเปราะบางสำคัญ
Row(verticalAlignment = Alignment.CenterVertically) {
Checkbox(
checked = state.draftIsBedridden,
onCheckedChange = { onUpdateDraftPerson(null, null, null, null, it, null) },
modifier = Modifier.testTag(RescueTestTags.CHECKBOX_BEDRIDDEN)
)
Text("เป็นผู้ป่วยติดเตียง", fontWeight = FontWeight.SemiBold)
Spacer(modifier = Modifier.width(16.dp))
Checkbox(
checked = state.draftCannotSelfHelp,
onCheckedChange = { onUpdateDraftPerson(null, null, null, null, null, it) },
modifier = Modifier.testTag(RescueTestTags.CHECKBOX_CANNOT_SELF_HELP)
)
Text("ช่วยเหลือตัวเองไม่ได้", fontWeight = FontWeight.SemiBold)
}
OutlinedButton(
onClick = onAddPerson,
modifier = Modifier.fillMaxWidth().testTag(RescueTestTags.BTN_ADD_PERSON)
){
Text("+ เพิ่มรายชื่อคนนี้ลงในจุดเกิดเหตุ")
}
}
}
// แสดงรายชื่อผู้ประสบภัยที่เพิ่มไว้ในจุดนี้แล้ว
if (state.addedVictims.isNotEmpty()) {
Text(
text = "รายชื่อผู้ประสบภัยในจุดนี้ (${state.addedVictims.size} คน):",
style = MaterialTheme.typography.titleSmall,
fontWeight = FontWeight.Bold
)
state.addedVictims.forEachIndexed { index, item ->
Card(
modifier = Modifier.fillMaxWidth(),
colors = CardDefaults.cardColors(containerColor =
MaterialTheme.colorScheme.surfaceVariant)
){
Row(
modifier = Modifier.fillMaxWidth().padding(12.dp),
horizontalArrangement = Arrangement.SpaceBetween,
verticalAlignment = Alignment.CenterVertically
){
Column(modifier = Modifier.weight(1f)) {
Text(
text = "${index + 1}. ${item.fullName} (เพศ${item.gender.labelTh}, อายุ ${item.age} ปี)",
fontWeight = FontWeight.Bold
)
val tags = buildList {
if (item.isBedridden) add("ผู้ป่วยติดเตียง")
if (item.cannotSelfHelp) add("ช่วยเหลือตัวเองไม่ได้")
if (item.chronicDisease.isNotBlank()) add("โรคประจำตัว: ${item.chronicDisease}")
}
if (tags.isNotEmpty()) {
Text(
text = tags.joinToString(" • "),
color = MaterialTheme.colorScheme.error,
style = MaterialTheme.typography.bodySmall
)
}
}
TextButton(onClick = { onRemovePerson(item.tempId) }) {
Text("ลบ")
}
}
}
}
}
// แสดงข้อความแจ้งเตือน Error หรือบันทึกสำเร็จ
state.errorMessage?.let { msg ->
Text(
text = msg,
color = MaterialTheme.colorScheme.error,
fontWeight = FontWeight.Bold,
modifier = Modifier.testTag(RescueTestTags.TEXT_FORM_ERROR)
)
}
if (state.submissionSuccess) {
Text(
text = "บันทึกคำร้องขอความช่วยเหลือสำเร็จ! ทีมกู้ภัยได้รับข้อมูลเพื่อวางแผนเข้าช่วยเหลือแล้ว",
color = Color(0xFF2E7D32),
fontWeight = FontWeight.Bold,
modifier = Modifier.testTag(RescueTestTags.TEXT_SUBMIT_SUCCESS)
)
}
Button(
onClick = onSubmitRequest,
modifier = Modifier
.fillMaxWidth()
.height(52.dp)
.testTag(RescueTestTags.BTN_SUBMIT_REQUEST)
){
Text("ส่งข้อมูลขอความช่วยเหลือ (${state.addedVictims.size} คน)")
}
}
}
/**
* โหมดที่ 2: หน้าจอศูนย์วางแผนกู้ภัยสำหรับทีมช่วยเหลือ (Triage & Resource Planning Dashboard)
*/
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RescueDashboardContent(
state: RescueDashboardUiState,
onSelectPriorityFilter: (TriagePriority?) -> Unit,
onUpdateStatus: (Long, RescueStatus) -> Unit
){
Column(
modifier = Modifier.fillMaxSize().padding(16.dp),
verticalArrangement = Arrangement.spacedBy(12.dp)
){
// 1. แผงสรุปสถิติเพื่อวางแผนทรัพยากร (Executive Summary Cards)
Row(
modifier = Modifier.fillMaxWidth(),
horizontalArrangement = Arrangement.spacedBy(8.dp)
){
SummaryStatCard(
title = "ผู้ประสบภัยรวม",
value = "${state.totalVictimsCount} คน (${state.totalLocations} จุด)",
containerColor = MaterialTheme.colorScheme.primaryContainer,
modifier = Modifier.weight(1f).testTag(RescueTestTags.SUMMARY_TOTAL_VICTIMS)
)
SummaryStatCard(
title = "ผู้ป่วยติดเตียง/ช่วยตัวเองไม่ได้",
value = "${state.totalBedriddenCount} / ${state.totalCannotSelfHelpCount} คน",
containerColor = MaterialTheme.colorScheme.errorContainer,
modifier = Modifier.weight(1f).testTag(RescueTestTags.SUMMARY_TOTAL_BEDRIDDEN)
)
}
// 2. ตัวกรองระดับความเร่งด่วน (Triage Priority Filter Chips)
FlowRow(
horizontalArrangement = Arrangement.spacedBy(8.dp)
){
FilterChip(
selected = state.selectedPriorityFilter == null,
onClick = { onSelectPriorityFilter(null) },
label = { Text("ทั้งหมด (${state.allCases.size})") }
)
TriagePriority.entries.forEach { priority ->
FilterChip(
selected = state.selectedPriorityFilter == priority,
onClick = { onSelectPriorityFilter(priority) },
label = { Text(priority.labelTh) },
modifier = if (priority == TriagePriority.CRITICAL) {
Modifier.testTag(RescueTestTags.FILTER_CHIP_CRITICAL)
} else Modifier
)
}
}
// 3. รายการจุดเกิดเหตุเรียงตามลำดับความเร่งด่วน (Triage Priority สูงสุดอยู่บนสุด)
LazyColumn(
modifier = Modifier.fillMaxSize().testTag(RescueTestTags.CASE_LIST),
verticalArrangement = Arrangement.spacedBy(12.dp)
){
items(
items = state.filteredCases,
key = { it.locationWithVictims.location.locationId }
) { rescueCase ->
RescueCasePlanCard(
rescueCase = rescueCase,
onUpdateStatus = onUpdateStatus
)
}
}
}
}
@Composable
private fun SummaryStatCard(
title: String,
value: String,
containerColor: Color,
modifier: Modifier = Modifier
){
Card(
modifier = modifier,
colors = CardDefaults.cardColors(containerColor = containerColor)
){
Column(modifier = Modifier.padding(12.dp)) {
Text(text = title, style = MaterialTheme.typography.labelMedium)
Text(
text = value,
style = MaterialTheme.typography.titleMedium,
fontWeight = FontWeight.Bold
)
}
}
}
/**
* การ์ดแสดงรายละเอียดแต่ละจุดเกิดเหตุ พร้อมผลการวิเคราะห์อุปกรณ์กู้ภัยที่ต้องเตรียม
*/
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RescueCasePlanCard(
rescueCase: EnrichedRescueCase,
onUpdateStatus: (Long, RescueStatus) -> Unit
){
val location = rescueCase.locationWithVictims.location
val victims = rescueCase.locationWithVictims.victims
val triage = rescueCase.triage
ElevatedCard(
modifier = Modifier
.fillMaxWidth()
.testTag(RescueTestTags.caseCardTag(location.locationId))
){
Column(
modifier = Modifier.padding(16.dp),
verticalArrangement = Arrangement.spacedBy(8.dp)
){
// แถบแสดงระดับความฉุกเฉิน (Triage Badge) และคะแนนความเร่งด่วน
Row(
modifier = Modifier.fillMaxWidth(),
horizontalArrangement = Arrangement.SpaceBetween,
verticalAlignment = Alignment.CenterVertically
){
Box(
modifier = Modifier
.background(
color = Color(triage.priority.colorHex),
shape = RoundedCornerShape(6.dp)
)
.padding(horizontal = 10.dp, vertical = 4.dp)
.testTag(RescueTestTags.priorityBadgeTag(location.locationId))
){
Text(
text = "${triage.priority.labelTh} (คะแนน: ${triage.score})",
color = Color.White,
style = MaterialTheme.typography.labelLarge,
fontWeight = FontWeight.Bold
)
}
Text(
text = "สถานะ: ${location.rescueStatus.labelTh}",
style = MaterialTheme.typography.labelMedium,
fontWeight = FontWeight.SemiBold
)
}
// ข้อมูลพิกัดและเบอร์ติดต่อ
Text(
text = "สถานที่: ${location.addressOrLandmark}",
style = MaterialTheme.typography.titleMedium,
fontWeight = FontWeight.Bold
)
Text(
text = "โทร: ${location.contactPhone} | พิกัด: ${location.latitude}, ${location.longitude}",
style = MaterialTheme.typography.bodySmall
)
HorizontalDivider()
// รายละเอียดผู้ประสบภัยแต่ละคนในจุดนี้
Text(
text = "ข้อมูลผู้ประสบภัยในจุดนี้ (${victims.size} คน):",
style = MaterialTheme.typography.labelLarge,
fontWeight = FontWeight.Bold
)
victims.forEach { person ->
val conditions = buildList {
if (person.isBedridden) add("ผู้ป่วยติดเตียง")
if (person.cannotSelfHelp) add("ช่วยเหลือตัวเองไม่ได้")
if (person.chronicDisease.isNotBlank()) add("โรค: ${person.chronicDisease}")
}
val conditionText = if (conditions.isEmpty()) "สุขภาพทั่วไปแข็งแรง" else
conditions.joinToString(", ")
Text(
text = "• ${person.fullName} (เพศ${person.gender.labelTh}, ${person.age} ปี) -> $conditionText",
style = MaterialTheme.typography.bodyMedium,
color = if (person.isBedridden || person.cannotSelfHelp) {
MaterialTheme.colorScheme.error
} else {
MaterialTheme.colorScheme.onSurface
}
)
}
// แผนการจัดเตรียมอุปกรณ์กู้ภัยที่ระบบวิเคราะห์ให้
Text(
text = "อุปกรณ์และทรัพยากรที่ทีมกู้ภัยต้องเตรียม:",
style = MaterialTheme.typography.labelLarge,
fontWeight = FontWeight.Bold
)
FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
triage.recommendedEquipment.forEach { item ->
AssistChip(
onClick = {},
label = { Text(item) }
)
}
}
// ปุ่มอัปเดตสถานะการปฏิบัติงานของทีมกู้ภัย
Row(
modifier = Modifier.fillMaxWidth(),
horizontalArrangement = Arrangement.spacedBy(8.dp)
){
RescueStatus.entries.forEach { statusOption ->
FilterChip(
selected = location.rescueStatus == statusOption,
onClick = { onUpdateStatus(location.locationId, statusOption) },
label = { Text(statusOption.labelTh) }
)
}
}
}
}
}
