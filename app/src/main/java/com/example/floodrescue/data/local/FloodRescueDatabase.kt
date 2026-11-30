package com.example.floodrescue.data.local
import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
@Database(
entities = [RescueLocationEntity::class, VictimPersonEntity::class],
version = 1,
exportSchema = true // เปิดการส่งออกไฟล์ JSON Schema เพื่อใช้กับ MigrationTestHelper
)
@TypeConverters(RescueTypeConverters::class)
abstract class FloodRescueDatabase : RoomDatabase() {
abstract fun rescueDao(): RescueDao
companion object {
@Volatile
private var INSTANCE: FloodRescueDatabase? = null
/**
* ตัวอย่างสำหรับการสอนวิชา Software Maintenance:
* หากในอนาคตอัปเกรดเป็น Version 2 เพื่อเพิ่มคอลัมน์ waterLevelCm (ระดับน้ำสูง)
* ข้อมูลผู้ประสบภัยเดิมจะไม่สูญหาย
*/
val MIGRATION_1_2 = object : Migration(1, 2) {
override fun migrate(db: SupportSQLiteDatabase) {
db.execSQL(
"ALTER TABLE rescue_locations ADD COLUMN waterLevelCm INTEGER NOT NULL DEFAULT 0"
)
}
}
fun getInstance(context: Context): FloodRescueDatabase {
return INSTANCE ?: synchronized(this) {
Room.databaseBuilder(
context.applicationContext,
FloodRescueDatabase::class.java,
"flood_rescue.db"
)
.addMigrations(MIGRATION_1_2)
.build()
.also { INSTANCE = it }
}
}
}
}
