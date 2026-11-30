package com.example.floodrescue.data.local
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation
import androidx.room.TypeConverter
enum class Gender(val labelTh: String) {
MALE("ชาย"),
FEMALE("หญิง"),
OTHER("อื่นๆ")
}
enum class RescueStatus(val labelTh: String) {
PENDING("รอการช่วยเหลือ"),
IN_PROGRESS("กำลังเข้าช่วยเหลือ"),
RESCUED("ช่วยเหลือสำเร็จแล้ว")
}
class RescueTypeConverters {
@TypeConverter
fun fromGender(value: Gender): String = value.name
@TypeConverter
fun toGender(value: String): Gender = Gender.valueOf(value)
@TypeConverter
fun fromStatus(value: RescueStatus): String = value.name
@TypeConverter
fun toStatus(value: String): RescueStatus = RescueStatus.valueOf(value)
}
/**
* ตารางหลัก (One): ข้อมูลจุดเกิดเหตุ/คำร้องขอความช่วยเหลือ
*/
@Entity(tableName = "rescue_locations")
data class RescueLocationEntity(
@PrimaryKey(autoGenerate = true)
val locationId: Long = 0,
val addressOrLandmark: String,
val latitude: Double = 0.0,
val longitude: Double = 0.0,
val contactPhone: String,
val rescueStatus: RescueStatus = RescueStatus.PENDING,
val reportedAt: Long = System.currentTimeMillis()
)
/**
* ตารางย่อย (Many): ข้อมูลผู้ประสบภัยรายบุคคลที่อยู่ในจุดเกิดเหตุนั้นๆ
* ผูก ForeignKey แบบ CASCADE (หากลบจุดเกิดเหตุ รายชื่อคนในจุดนั้นจะถูกลบด้วยอัตโนมัติ)
*/
@Entity(
tableName = "victim_persons",
foreignKeys = [
ForeignKey(
entity = RescueLocationEntity::class,
parentColumns = ["locationId"],
childColumns = ["locationOwnerId"],
onDelete = ForeignKey.CASCADE
)
],
indices = [Index(value = ["locationOwnerId"])] // สร้าง Index เพื่อป้องกัน Full Table Scan
)
data class VictimPersonEntity(
@PrimaryKey(autoGenerate = true)
val personId: Long = 0,
val locationOwnerId: Long = 0,
val fullName: String,
val gender: Gender,
val age: Int,
val chronicDisease: String = "",
val isBedridden: Boolean = false, // ผู้ป่วยติดเตียง
val cannotSelfHelp: Boolean = false // ไม่สามารถช่วยเหลือตัวเองได้
)
/**
* POJO สำหรับดึงข้อมูลแบบ One-to-Many (1 จุดพิกัด มีผู้ประสบภัยหลายคน)
*/
data class LocationWithVictims(
@Embedded val location: RescueLocationEntity,
@Relation(
parentColumn = "locationId",
entityColumn = "locationOwnerId"
)
val victims: List<VictimPersonEntity>
)
