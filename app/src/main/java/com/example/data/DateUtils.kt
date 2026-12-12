package com.example.data

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class DaySlot(
    val dateKey: String,
    val dayOfWeekShort: String,
    val dayOfMonth: String,
    val isToday: Boolean
)

object DateUtils {
    private fun keyFormatter() = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    private fun headerFormatter() = SimpleDateFormat("EEEE, MMM d", Locale.getDefault())
    private fun dayOfWeekFormatter() = SimpleDateFormat("EEE", Locale.getDefault())
    private fun dayNumFormatter() = SimpleDateFormat("d", Locale.getDefault())

    fun todayKey(): String = keyFormatter().format(Date())

    fun shiftDateKey(dateKey: String, deltaDays: Int): String {
        val cal = calendarFromKey(dateKey)
        cal.add(Calendar.DAY_OF_YEAR, deltaDays)
        return keyFormatter().format(cal.time)
    }

    fun formatDayHeader(dateKey: String): String {
        val today = todayKey()
        val yesterday = shiftDateKey(today, -1)
        val tomorrow = shiftDateKey(today, 1)
        val dateText = headerFormatter().format(calendarFromKey(dateKey).time)
        return when (dateKey) {
            today -> "Today · $dateText"
            yesterday -> "Yesterday · $dateText"
            tomorrow -> "Tomorrow · $dateText"
            else -> dateText
        }
    }

    fun greetingForCurrentHour(): String {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        return when (hour) {
            in 4..11 -> "Good morning"
            in 12..16 -> "Quiet afternoon"
            else -> "Evening wind-down"
        }
    }

    fun weekSlotsCentered(centerOffsetWeeks: Int): List<DaySlot> {
        val today = todayKey()
        val cal = Calendar.getInstance()
        cal.set(Calendar.HOUR_OF_DAY, 12)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        cal.add(Calendar.DAY_OF_YEAR, (centerOffsetWeeks * 7) - 3)

        return (0..6).map {
            val key = keyFormatter().format(cal.time)
            val slot = DaySlot(
                dateKey = key,
                dayOfWeekShort = dayOfWeekFormatter().format(cal.time),
                dayOfMonth = dayNumFormatter().format(cal.time),
                isToday = key == today
            )
            cal.add(Calendar.DAY_OF_YEAR, 1)
            slot
        }
    }

    private fun calendarFromKey(dateKey: String): Calendar {
        val parsed = runCatching { keyFormatter().parse(dateKey) }.getOrNull() ?: Date()
        return Calendar.getInstance().apply {
            time = parsed
            set(Calendar.HOUR_OF_DAY, 12)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
    }
}
