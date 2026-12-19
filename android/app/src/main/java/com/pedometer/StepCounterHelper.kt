package com.pedometer

import com.tencent.mmkv.MMKV
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class StepData(val dailySteps: Int, val totalNumberOfSteps: Int, val installDate: String, val history: IntArray, val motionTime: Int, val motionTimeHistory: IntArray)

object StepCounterHelper {
    fun processStepEvent(currentSteps: Int): StepData {
        val mmkv = MMKV.defaultMMKV()
        val dateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
        val displayDateFormat = SimpleDateFormat("dd.MM.yyyy", Locale.getDefault())
        
        var installDate = mmkv.decodeString("install_date", "")
        if (installDate.isNullOrEmpty()) {
            installDate = displayDateFormat.format(Date())
            mmkv.encode("install_date", installDate)
        }

        var lastSteps = mmkv.decodeInt("last_sensor_value", -1)

        if (lastSteps == -1) {
            // Первый запуск, инициализация
            lastSteps = currentSteps
            // На всякий случай обновляем дату при первой инициализации сенсора
            installDate = displayDateFormat.format(Date())
            mmkv.encode("install_date", installDate)
        }

        var delta = currentSteps - lastSteps
        if (delta < 0) {
            // Устройство было перезагружено (текущее значение сбросилось на 0 или меньше предыдущего)
            delta = currentSteps
        }

        var totalNumberOfSteps = mmkv.decodeInt("total_since_install", 0)
        totalNumberOfSteps += delta
        mmkv.encode("total_since_install", totalNumberOfSteps)

        val currentMillis = System.currentTimeMillis()
        val lastEventTimestamp = mmkv.decodeLong("last_event_timestamp", 0L)
        var addedTimeMs = 0L
        
        if (lastEventTimestamp > 0L && delta > 0) {
            val timeDiffMs = currentMillis - lastEventTimestamp
            val minPlausibleTimeMs = delta * 300L // Максимум ~3.3 шага в сек
            val maxPlausibleTimeMs = delta * 2000L // Минимум 0.5 шага в сек
            
            if (timeDiffMs in minPlausibleTimeMs..maxPlausibleTimeMs) {
                addedTimeMs = timeDiffMs
            } else {
                // Среднее время: 1 шаг = 600 миллисекунд (~100 шагов в минуту)
                addedTimeMs = delta * 600L
            }
        }
        mmkv.encode("last_event_timestamp", currentMillis)

        val currentDayString = dateFormat.format(Date())
        val savedDayString = mmkv.decodeString("current_day", "")

        var dailySteps = mmkv.decodeInt("daily_steps", 0)
        var motionTimeMs = mmkv.decodeLong("motion_time_today_ms", -1L)
        if (motionTimeMs == -1L) {
            motionTimeMs = mmkv.decodeInt("motion_time_today", 0) * 1000L
        }
        
        if (savedDayString != currentDayString) {
            // Сохраняем вчерашние шаги в историю для графика
            if (!savedDayString.isNullOrEmpty()) {
                mmkv.encode("history_$savedDayString", dailySteps)
                val yesterdayMotionSec = (motionTimeMs / 1000).toInt()
                mmkv.encode("motion_history_$savedDayString", yesterdayMotionSec)
            }
            
            // Новый день
            dailySteps = delta
            motionTimeMs = addedTimeMs
            mmkv.encode("current_day", currentDayString)
        } else {
            // Тот же день
            dailySteps += delta
            motionTimeMs += addedTimeMs
        }
        mmkv.encode("daily_steps", dailySteps)
        mmkv.encode("motion_time_today_ms", motionTimeMs)
        
        val motionTime = (motionTimeMs / 1000).toInt()
        mmkv.encode("motion_time_today", motionTime)

        // Сохраняем текущее значение датчика для следующего вычисления
        mmkv.encode("last_sensor_value", currentSteps)

        val historyArray = IntArray(7)
        val motionTimeHistoryArray = IntArray(7)
        val dateFormatHistory = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
        val calendar = java.util.Calendar.getInstance()
        for (i in 6 downTo 1) {
            calendar.time = Date()
            calendar.add(java.util.Calendar.DAY_OF_YEAR, -i)
            val dateStr = dateFormatHistory.format(calendar.time)
            historyArray[6 - i] = mmkv.decodeInt("history_$dateStr", 0)
            motionTimeHistoryArray[6 - i] = mmkv.decodeInt("motion_history_$dateStr", 0)
        }
        historyArray[6] = dailySteps
        motionTimeHistoryArray[6] = motionTime

        return StepData(dailySteps, totalNumberOfSteps, installDate ?: "", historyArray, motionTime, motionTimeHistoryArray)
    }

    fun getCurrentData(): StepData {
        val mmkv = MMKV.defaultMMKV()
        val dailySteps = mmkv.decodeInt("daily_steps", 0)
        val totalNumberOfSteps = mmkv.decodeInt("total_since_install", 0)
        val installDate = mmkv.decodeString("install_date", "")
        
        var motionTimeMs = mmkv.decodeLong("motion_time_today_ms", -1L)
        if (motionTimeMs == -1L) {
            motionTimeMs = mmkv.decodeInt("motion_time_today", 0) * 1000L
        }
        val motionTime = (motionTimeMs / 1000).toInt()

        val historyArray = IntArray(7)
        val motionTimeHistoryArray = IntArray(7)
        val dateFormatHistory = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
        val calendar = java.util.Calendar.getInstance()
        for (i in 6 downTo 1) {
            calendar.time = Date()
            calendar.add(java.util.Calendar.DAY_OF_YEAR, -i)
            val dateStr = dateFormatHistory.format(calendar.time)
            historyArray[6 - i] = mmkv.decodeInt("history_$dateStr", 0)
            motionTimeHistoryArray[6 - i] = mmkv.decodeInt("motion_history_$dateStr", 0)
        }
        historyArray[6] = dailySteps
        motionTimeHistoryArray[6] = motionTime

        return StepData(dailySteps, totalNumberOfSteps, installDate ?: "", historyArray, motionTime, motionTimeHistoryArray)
    }
}
