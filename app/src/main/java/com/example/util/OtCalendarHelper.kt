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

data class ShiftAttendanceCounts(
    val regularDutyDays: Int = 0,
    val dayShiftDays: Int = 0,
    val nightShiftDays: Int = 0,
    val holidayDutyDays: Int = 0, // HOLIDAY with otHours > 0.0 (worked on holiday, NOT counted as PDF off-holiday)
    val holidayOffDays: Int = 0,  // HOLIDAY with otHours <= 0.0 (0.0h OT, counted as PDF "Holiday")
    val weeklyOffDays: Int = 0,   // WEEKLY_OFF (strictly separate from Holiday)
    val leaveDays: Int = 0,
    val absentDays: Int = 0
)

object OtCalendarHelper {

    private val NON_HOLIDAY_OFF_SHIFTS = setOf("WEEKLY_OFF", "LEAVE", "ABSENT")

    /**
     * Ensures WEEKLY_OFF, LEAVE, and ABSENT never store or behave with isHoliday = true.
     */
    fun normalizeIsHolidayForSave(shiftType: String, isHoliday: Boolean): Boolean {
        return when (shiftType.uppercase(Locale.US)) {
            "WEEKLY_OFF", "LEAVE", "ABSENT" -> false
            "HOLIDAY" -> true
            else -> isHoliday
        }
    }

    /**
     * Shows the extra "Holiday" pill ONLY on worked non-HOLIDAY shifts (REGULAR/DAY/NIGHT)
     * when isHoliday=true. Prevents duplicate "Holiday" labels on HOLIDAY shift records and
     * prevents legacy WEEKLY_OFF records (saved with isHoliday=true) from showing Holiday.
     */
    fun shouldShowExtraHolidayBadge(record: OvertimeRecord): Boolean {
        return record.isHoliday &&
            record.shiftType != "HOLIDAY" &&
            record.shiftType !in NON_HOLIDAY_OFF_SHIFTS
    }

    /**
     * Matches Holiday entries for OT Khata filtering & calendar highlighting.
     * Both 0.0h and >0.0h HOLIDAY records appear under Holiday, while WEEKLY_OFF is strictly excluded.
     */
    fun isHolidayListOrFilterMatch(record: OvertimeRecord): Boolean {
        return record.shiftType == "HOLIDAY" ||
            (record.isHoliday && record.shiftType !in NON_HOLIDAY_OFF_SHIFTS)
    }

    /**
     * True only when a HOLIDAY shift has 0.0 OT hours (counts as an off-holiday in PDF reports).
     * HOLIDAY entries with >0.0 OT hours are treated as Holiday OT duty instead.
     */
    fun isPdfUnworkedHoliday(record: OvertimeRecord): Boolean {
        return record.shiftType == "HOLIDAY" && record.otHours <= 0.0
    }

    fun computeShiftAttendanceCounts(records: List<OvertimeRecord>): ShiftAttendanceCounts {
        var regularDutyDays = 0
        var dayShiftDays = 0
        var nightShiftDays = 0
        var holidayDutyDays = 0
        var holidayOffDays = 0
        var weeklyOffDays = 0
        var leaveDays = 0
        var absentDays = 0

        for (rec in records) {
            when (rec.shiftType) {
                "REGULAR" -> regularDutyDays++
                "DAY" -> dayShiftDays++
                "NIGHT" -> nightShiftDays++
                "HOLIDAY" -> {
                    if (rec.otHours > 0.0) {
                        holidayDutyDays++
                    } else {
                        holidayOffDays++
                    }
                }
                "WEEKLY_OFF" -> weeklyOffDays++
                "LEAVE" -> leaveDays++
                "ABSENT" -> absentDays++
                else -> regularDutyDays++
            }
        }

        return ShiftAttendanceCounts(
            regularDutyDays = regularDutyDays,
            dayShiftDays = dayShiftDays,
            nightShiftDays = nightShiftDays,
            holidayDutyDays = holidayDutyDays,
            holidayOffDays = holidayOffDays,
            weeklyOffDays = weeklyOffDays,
            leaveDays = leaveDays,
            absentDays = absentDays
        )
    }

    fun matchesFilter(record: OvertimeRecord, filter: OtFilterCategory): Boolean {
        return when (filter) {
            OtFilterCategory.ALL -> true
            OtFilterCategory.OVERTIME -> record.otHours > 0.0 &&
                record.shiftType != "ABSENT" &&
                record.shiftType != "LEAVE"
            OtFilterCategory.NIGHT -> record.shiftType == "NIGHT" || record.hasNightBill
            OtFilterCategory.HOLIDAY -> isHolidayListOrFilterMatch(record)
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
