package com.example.util

import com.example.data.model.OvertimeRecord
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class EarnedLeaveSummary(
    val year: String = "",
    val presentDays: Int = 0,
    val regularAndShiftDays: Int = 0,
    val holidayWorkedDays: Int = 0,
    val holidayZeroOtDays: Int = 0,
    val absentDays: Int = 0,
    val leaveDays: Int = 0,
    val weeklyOffDays: Int = 0,
    val earnedLeaveDays: Int = 0,
    val progressDaysInCycle: Int = 0,
    val daysUntilNextLeave: Int = EarnedLeaveCalculator.DAYS_PER_EARNED_LEAVE,
    val daysPerEarnedLeave: Int = EarnedLeaveCalculator.DAYS_PER_EARNED_LEAVE
)

/**
 * Bangladesh Labour Act, 2006 (Section 117) factory/RMG annual earned leave calculator:
 * - 1 day of earned leave accrues per 18 actual working/present days within a calendar year (Jan 1 - Dec 31).
 * - REGULAR, DAY, and NIGHT shifts count as present days.
 * - HOLIDAY shift counts as present ONLY when otHours > 0.0; if otHours == 0.0, it is NOT counted as present.
 * - ABSENT, LEAVE, and WEEKLY_OFF never count as present days.
 */
object EarnedLeaveCalculator {

    const val DAYS_PER_EARNED_LEAVE = 18

    private val YEAR_REGEX = Regex("^\\d{4}")

    fun currentCalendarYear(): String {
        return SimpleDateFormat("yyyy", Locale.US).format(Date())
    }

    fun extractTargetYear(
        selectedYearMonth: String,
        fallbackYear: String = currentCalendarYear()
    ): String {
        val trimmed = selectedYearMonth.trim()
        val match = YEAR_REGEX.find(trimmed)
        return match?.value ?: fallbackYear
    }

    fun isRecordInCalendarYear(record: OvertimeRecord, targetYear: String): Boolean {
        val cleanYear = extractTargetYear(targetYear, fallbackYear = "")
        if (cleanYear.isEmpty()) return false
        val dateTrimmed = record.date.trim()
        if (dateTrimmed.length >= 4 && YEAR_REGEX.containsMatchIn(dateTrimmed)) {
            return dateTrimmed.startsWith("$cleanYear-")
        }
        val ymTrimmed = record.yearMonth.trim()
        return ymTrimmed.startsWith("$cleanYear-")
    }

    fun isRecordCountedAsPresent(record: OvertimeRecord): Boolean {
        return when (record.shiftType.trim().uppercase(Locale.US)) {
            "REGULAR", "DAY", "NIGHT", "" -> true
            "HOLIDAY" -> record.otHours > 0.0
            "ABSENT", "LEAVE", "WEEKLY_OFF" -> false
            else -> false
        }
    }

    fun calculateAnnualEarnedLeave(
        allRecords: List<OvertimeRecord>,
        targetYear: String
    ): EarnedLeaveSummary {
        val resolvedYear = extractTargetYear(targetYear)
        val yearRecords = allRecords.filter { isRecordInCalendarYear(it, resolvedYear) }

        // Defensive deduplication by date (keeps the latest entry if multiple exist for the same date)
        val deduplicatedByDate = LinkedHashMap<String, OvertimeRecord>(yearRecords.size)
        for ((index, record) in yearRecords.withIndex()) {
            val key = record.date.trim().ifEmpty { "noid_${record.id}_$index" }
            val existing = deduplicatedByDate[key]
            if (existing == null || record.id >= existing.id) {
                deduplicatedByDate[key] = record
            }
        }

        var regularAndShiftDays = 0
        var holidayWorkedDays = 0
        var holidayZeroOtDays = 0
        var absentDays = 0
        var leaveDays = 0
        var weeklyOffDays = 0

        for (record in deduplicatedByDate.values) {
            when (record.shiftType.trim().uppercase(Locale.US)) {
                "REGULAR", "DAY", "NIGHT", "" -> regularAndShiftDays++
                "HOLIDAY" -> {
                    if (record.otHours > 0.0) {
                        holidayWorkedDays++
                    } else {
                        holidayZeroOtDays++
                    }
                }
                "ABSENT" -> absentDays++
                "LEAVE" -> leaveDays++
                "WEEKLY_OFF" -> weeklyOffDays++
            }
        }

        val presentDays = regularAndShiftDays + holidayWorkedDays
        val earnedLeaveDays = presentDays / DAYS_PER_EARNED_LEAVE
        val progressDaysInCycle = presentDays % DAYS_PER_EARNED_LEAVE
        val daysUntilNextLeave = DAYS_PER_EARNED_LEAVE - progressDaysInCycle

        return EarnedLeaveSummary(
            year = resolvedYear,
            presentDays = presentDays,
            regularAndShiftDays = regularAndShiftDays,
            holidayWorkedDays = holidayWorkedDays,
            holidayZeroOtDays = holidayZeroOtDays,
            absentDays = absentDays,
            leaveDays = leaveDays,
            weeklyOffDays = weeklyOffDays,
            earnedLeaveDays = earnedLeaveDays,
            progressDaysInCycle = progressDaysInCycle,
            daysUntilNextLeave = daysUntilNextLeave,
            daysPerEarnedLeave = DAYS_PER_EARNED_LEAVE
        )
    }
}
