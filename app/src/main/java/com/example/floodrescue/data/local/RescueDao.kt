package com.example.floodrescue.data.local
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow
@Dao
interface RescueDao {
@Insert(onConflict = OnConflictStrategy.REPLACE)
suspend fun insertLocation(location: RescueLocationEntity): Long
@Insert(onConflict = OnConflictStrategy.REPLACE)
suspend fun insertVictims(victims: List<VictimPersonEntity>)
/**
* บันทึกข้อมูลทั้งจุดพิกัดและรายชื่อผู้ประสบภัยทั้งหมดภายใต้ Transaction เดียวกัน
*/
@Transaction
suspend fun insertLocationWithVictims(
location: RescueLocationEntity,
victims: List<VictimPersonEntity>
): Long {
val generatedLocationId = insertLocation(location)
val linkedVictims = victims.map { it.copy(locationOwnerId = generatedLocationId) }
insertVictims(linkedVictims)
return generatedLocationId
}
/**
* ดึงข้อมูลจุดเกิดเหตุทั้งหมดพร้อมรายชื่อผู้ประสบภัยแบบ Real-time Flow
*/
@Transaction
@Query("SELECT * FROM rescue_locations ORDER BY reportedAt DESC")
fun observeAllLocationsWithVictims(): Flow<List<LocationWithVictims>>
/**
* อัปเดตสถานะการช่วยเหลือของทีมกู้ภัย
*/
@Query("UPDATE rescue_locations SET rescueStatus = :newStatus WHERE locationId = :locationId")
suspend fun updateRescueStatus(locationId: Long, newStatus: RescueStatus)
@Query("DELETE FROM rescue_locations WHERE locationId = :locationId")
suspend fun deleteLocation(locationId: Long)
}
