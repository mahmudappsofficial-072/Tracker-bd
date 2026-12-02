package com.example.util

import com.example.data.model.OvertimeRecord
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

enum class OtListDisplayMode {
    LIST,
    CALENDAR
}

enum class OtFilterCategory {
    ALL,
    OVERTIME,
    NIGHT,
    HOLIDAY,
    ABSENT,
    LEAVE,
    WEEKLY_OFF
}

data class OtCalendarDayCell(
    val dayOfMonth: Int,
    val dateStr: String,
    val record: OvertimeRecord?,
    val isToday: Boolean
)

object OtCalendarHelper {

    fun matchesFilter(record: OvertimeRecord, filter: OtFilterCategory): Boolean {
        return when (filter) {
            OtFilterCategory.ALL -> true
            OtFilterCategory.OVERTIME -> record.otHours > 0.0 &&
                record.shiftType != "ABSENT" &&
                record.shiftType != "LEAVE"
            OtFilterCategory.NIGHT -> record.shiftType == "NIGHT" || record.hasNightBill
            OtFilterCategory.HOLIDAY -> record.isHoliday || record.shiftType == "HOLIDAY"
            OtFilterCategory.ABSENT -> record.shiftType == "ABSENT"
            OtFilterCategory.LEAVE -> record.shiftType == "LEAVE"
            OtFilterCategory.WEEKLY_OFF -> record.shiftType == "WEEKLY_OFF"
        }
    }

    fun filterRecords(
        records: List<OvertimeRecord>,
        filter: OtFilterCategory
    ): List<OvertimeRecord> {
        if (filter == OtFilterCategory.ALL) return records
        return records.filter { matchesFilter(it, filter) }
    }

    /**
     * Builds a 7-column calendar grid (Sunday = index 0 .. Saturday = index 6)
     * with leading/trailing nulls to align weeks cleanly.
     */
    fun buildMonthGridCells(
        yearMonth: String,
        records: List<OvertimeRecord>,
        todayDateStr: String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(java.util.Date())
    ): List<OtCalendarDayCell?> {
        val parts = yearMonth.split("-")
        val year = parts.getOrNull(0)?.toIntOrNull() ?: return emptyList()
        val monthOneBased = parts.getOrNull(1)?.toIntOrNull()?.coerceIn(1, 12) ?: return emptyList()

        val recordMap = HashMap<String, OvertimeRecord>(records.size)
        for (rec in records) {
            if (rec.date.startsWith(yearMonth)) {
                recordMap[rec.date] = rec
            }
        }

        val cal = Calendar.getInstance(Locale.US).apply {
            clear()
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, monthOneBased - 1)
            set(Calendar.DAY_OF_MONTH, 1)
        }
        val firstDayOffset = (cal.get(Calendar.DAY_OF_WEEK) - Calendar.SUNDAY).coerceIn(0, 6)
        val daysInMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH)

        val cells = ArrayList<OtCalendarDayCell?>(firstDayOffset + daysInMonth + 6)
        repeat(firstDayOffset) { cells.add(null) }

        for (day in 1..daysInMonth) {
            val dateStr = String.format(Locale.US, "%04d-%02d-%02d", year, monthOneBased, day)
            cells.add(
                OtCalendarDayCell(
                    dayOfMonth = day,
                    dateStr = dateStr,
                    record = recordMap[dateStr],
                    isToday = dateStr == todayDateStr
                )
            )
        }

        while (cells.size % 7 != 0) {
            cells.add(null)
        }
        return cells
    }
}
