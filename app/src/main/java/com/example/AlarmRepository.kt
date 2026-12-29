package com.example

import com.example.model.AlarmConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class AlarmRepository(private val alarmDao: AlarmDao) {

    val allAlarmsFlow: Flow<List<AlarmConfig>> = alarmDao.getAllAlarmsFlow().map { entities ->
        entities.map { it.toConfig() }
    }

    suspend fun insertAlarm(alarm: AlarmConfig): Long = alarmDao.insertAlarm(alarm.toEntity())

    suspend fun updateAlarm(alarm: AlarmConfig) = alarmDao.updateAlarm(alarm.toEntity())

    suspend fun deleteAlarm(alarm: AlarmConfig) = alarmDao.deleteAlarm(alarm.toEntity())

    suspend fun deleteById(id: Int) = alarmDao.deleteById(id)
}
