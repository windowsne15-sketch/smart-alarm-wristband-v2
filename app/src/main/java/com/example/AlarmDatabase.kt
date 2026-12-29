package com.example

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Update
import com.example.model.AlarmConfig
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "alarms")
data class AlarmEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val titleAr: String,
    val titleEn: String,
    val hour: Int,
    val minute: Int,
    val vibrationPattern: Int,
    val durationSeconds: Int,
    val isActive: Boolean,
    val mission: String,
    val daysActiveCsv: String,
    val snoozeDurationMinutes: Int = 5,
    val snoozeCount: Int = 3
)

fun AlarmEntity.toConfig(): AlarmConfig {
    val parsed = daysActiveCsv
        .split(",")
        .map { it.trim().equals("true", ignoreCase = true) }
    val days = if (parsed.size == 7) parsed else listOf(false, true, true, true, true, true, false)

    return AlarmConfig(
        id = id,
        initialTitleAr = titleAr,
        titleEn = titleEn,
        initialHour = hour.coerceIn(0, 23),
        initialMinute = minute.coerceIn(0, 59),
        initialPattern = vibrationPattern.coerceIn(1, 4),
        initialDuration = durationSeconds.coerceIn(5, 120),
        initialIsActive = isActive,
        initialMission = mission,
        initialDays = days,
        initialSnoozeDuration = snoozeDurationMinutes.coerceIn(1, 30),
        initialSnoozeCount = snoozeCount
    )
}

fun AlarmConfig.toEntity(): AlarmEntity = AlarmEntity(
    id = id,
    titleAr = titleAr.ifBlank { "منبه" },
    titleEn = titleEn.ifBlank { "Alarm" },
    hour = hour.coerceIn(0, 23),
    minute = minute.coerceIn(0, 59),
    vibrationPattern = vibrationPattern.coerceIn(1, 4),
    durationSeconds = durationSeconds.coerceIn(5, 120),
    isActive = isActive,
    mission = mission,
    daysActiveCsv = daysActive.take(7).joinToString(","),
    snoozeDurationMinutes = snoozeDurationMinutes.coerceIn(1, 30),
    snoozeCount = snoozeCount
)

@Dao
interface AlarmDao {
    @Query("SELECT * FROM alarms ORDER BY hour ASC, minute ASC, id ASC")
    fun getAllAlarmsFlow(): Flow<List<AlarmEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAlarm(alarm: AlarmEntity): Long

    @Update
    suspend fun updateAlarm(alarm: AlarmEntity)

    @Delete
    suspend fun deleteAlarm(alarm: AlarmEntity)

    @Query("DELETE FROM alarms WHERE id = :alarmId")
    suspend fun deleteById(alarmId: Int)
}

@Database(entities = [AlarmEntity::class], version = 2, exportSchema = false)
abstract class AlarmDatabase : RoomDatabase() {
    abstract val alarmDao: AlarmDao

    companion object {
        @Volatile
        private var INSTANCE: AlarmDatabase? = null

        fun getDatabase(context: Context): AlarmDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AlarmDatabase::class.java,
                    "alarms_database"
                )
                    .fallbackToDestructiveMigration()
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
