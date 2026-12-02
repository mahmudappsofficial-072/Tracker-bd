package com.example

import com.example.data.model.DeductionRecord
import com.example.data.model.OvertimeRecord
import com.example.data.model.PieceRateRecord
import com.example.data.model.UserProfile
import com.example.ui.viewmodel.computeMonthlySummary
import com.example.util.AnnualAnalyticsAggregator
import com.example.util.FestivalBonusBaseType
import com.example.util.FestivalBonusCalculator
import com.example.util.FestivalBonusEntry
import com.example.util.FestivalBonusType
import com.example.util.OtCalendarHelper
import com.example.util.OtFilterCategory
import com.example.util.PunchTimeOtCalculator
import com.example.util.ShareCardPeriod
import com.example.util.ShareSummaryCardGenerator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpgradesAndCalculationsTest {

    @Test
    fun punchTimeOt_standardDayWithLunchBreak_calculatesExactOtAndTiffinHint() {
        // 08:00 AM (480) to 09:00 PM (1260), 60 min break, 8h duty => 13h - 1h - 8h = 4.0h OT + tiffin hint
        val result = PunchTimeOtCalculator.calculateFromPunchTime(
            inMinutes = 8 * 60,
            outMinutes = 21 * 60,
            breakMinutes = 60,
            regularDutyMinutes = 8 * 60,
            isHolidayOrWeeklyOff = false
        )
        assertTrue(result.hasValidSpan)
        assertFalse(result.isCrossMidnight)
        assertEquals(4.0, result.otHours, 0.001)
        assertTrue(result.suggestTiffinBill)
        assertFalse(result.suggestNightShift)
    }

    @Test
    fun punchTimeOt_crossMidnightNightShift_detectsMidnightCrossingAndNightBill() {
        // 08:00 PM (1200) to 07:00 AM (420), 60 min break => span 11h, net 10h, OT 2.0h
        val result = PunchTimeOtCalculator.calculateFromPunchTime(
            inMinutes = 20 * 60,
            outMinutes = 7 * 60,
            breakMinutes = 60,
            regularDutyMinutes = 8 * 60,
            isHolidayOrWeeklyOff = false
        )
        assertTrue(result.hasValidSpan)
        assertTrue(result.isCrossMidnight)
        assertTrue(result.suggestNightShift)
        assertTrue(result.suggestNightBill)
        assertEquals(2.0, result.otHours, 0.001)
    }

    @Test
    fun punchTimeOt_holidayDuty_countsAllWorkedHoursAsOt() {
        // 08:00 AM to 05:00 PM, 60 min break on Holiday => 8.0h OT
        val result = PunchTimeOtCalculator.calculateFromPunchTime(
            inMinutes = 8 * 60,
            outMinutes = 17 * 60,
            breakMinutes = 60,
            regularDutyMinutes = 8 * 60,
            isHolidayOrWeeklyOff = true
        )
        assertEquals(8.0, result.otHours, 0.001)
    }

    @Test
    fun otCalendarHelper_buildsAlignedMonthGridAndFiltersCorrectly() {
        val records = listOf(
            OvertimeRecord(id = 1, date = "2026-04-02", yearMonth = "2026-04", otHours = 3.0, shiftType = "REGULAR", hasTiffinBill = true),
            OvertimeRecord(id = 2, date = "2026-04-05", yearMonth = "2026-04", otHours = 2.0, shiftType = "NIGHT", hasNightBill = true),
            OvertimeRecord(id = 3, date = "2026-04-10", yearMonth = "2026-04", otHours = 8.0, shiftType = "HOLIDAY", isHoliday = true),
            OvertimeRecord(id = 4, date = "2026-04-12", yearMonth = "2026-04", otHours = 0.0, shiftType = "ABSENT"),
            OvertimeRecord(id = 5, date = "2026-04-14", yearMonth = "2026-04", otHours = 0.0, shiftType = "LEAVE"),
            OvertimeRecord(id = 6, date = "2026-04-17", yearMonth = "2026-04", otHours = 4.0, shiftType = "WEEKLY_OFF")
        )

        val cells = OtCalendarHelper.buildMonthGridCells("2026-04", records, todayDateStr = "2026-04-10")
        // April has 30 days, aligned to full 7-day weeks
        assertEquals(0, cells.size % 7)
        val nonNullCells = cells.filterNotNull()
        assertEquals(30, nonNullCells.size)
        assertTrue(nonNullCells.first { it.dateStr == "2026-04-10" }.isToday)

        assertEquals(6, OtCalendarHelper.filterRecords(records, OtFilterCategory.ALL).size)
        assertEquals(4, OtCalendarHelper.filterRecords(records, OtFilterCategory.OVERTIME).size)
        assertEquals(1, OtCalendarHelper.filterRecords(records, OtFilterCategory.NIGHT).size)
        assertEquals(1, OtCalendarHelper.filterRecords(records, OtFilterCategory.HOLIDAY).size)
        assertEquals(1, OtCalendarHelper.filterRecords(records, OtFilterCategory.ABSENT).size)
        assertEquals(1, OtCalendarHelper.filterRecords(records, OtFilterCategory.LEAVE).size)
        assertEquals(1, OtCalendarHelper.filterRecords(records, OtFilterCategory.WEEKLY_OFF).size)
    }

    @Test
    fun festivalBonusCalculator_basicGrossCustomAndProRataTenure() {
        val basicEntry = FestivalBonusEntry(
            yearMonth = "2026-03",
            bonusType = FestivalBonusType.EID_UL_FITR,
            baseType = FestivalBonusBaseType.BASIC,
            percentage = 100,
            serviceMonths = 12
        )
        assertEquals(10000.0, FestivalBonusCalculator.calculateBonusAmount(basicEntry, 10000.0, 17450.0), 0.001)

        // 6 months tenure => 50% pro-rata
        val proRataEntry = basicEntry.copy(serviceMonths = 6)
        assertEquals(5000.0, FestivalBonusCalculator.calculateBonusAmount(proRataEntry, 10000.0, 17450.0), 0.001)

        // Gross 50%
        val grossEntry = basicEntry.copy(baseType = FestivalBonusBaseType.GROSS, percentage = 50, serviceMonths = 12)
        assertEquals(8725.0, FestivalBonusCalculator.calculateBonusAmount(grossEntry, 10000.0, 17450.0), 0.001)

        // Custom amount
        val customEntry = basicEntry.copy(baseType = FestivalBonusBaseType.CUSTOM, customAmount = 7500.0)
        assertEquals(7500.0, FestivalBonusCalculator.calculateBonusAmount(customEntry, 10000.0, 17450.0), 0.001)
    }

    @Test
    fun annualAnalyticsAndSummary_includesFestivalBonusAndAggregates12Months() {
        val profile = UserProfile(basicSalary = 10000.0, attendanceBonus = 1000.0)
        val otList = listOf(
            OvertimeRecord(id = 1, date = "2026-03-05", yearMonth = "2026-03", otHours = 4.0, shiftType = "REGULAR"),
            OvertimeRecord(id = 2, date = "2026-04-08", yearMonth = "2026-04", otHours = 2.0, shiftType = "REGULAR")
        )
        val bonusMap = mapOf(
            "2026-03" to FestivalBonusEntry(
                yearMonth = "2026-03",
                bonusType = FestivalBonusType.EID_UL_FITR,
                baseType = FestivalBonusBaseType.BASIC,
                percentage = 100,
                serviceMonths = 12
            )
        )

        val metrics = AnnualAnalyticsAggregator.aggregateYear(
            targetYear = "2026",
            currentCalendarYm = "2026-04",
            profile = profile,
            allMonthSettings = emptyList(),
            allOtRecords = otList,
            allPieceRecords = emptyList(),
            allDeductions = emptyList(),
            festivalBonusesByMonth = bonusMap
        )

        assertEquals(12, metrics.size)
        val march = metrics[2]
        assertEquals("2026-03", march.yearMonth)
        assertEquals(4.0, march.otHours, 0.001)
        assertEquals(10000.0, march.festivalBonus, 0.001)
        assertTrue(march.totalIncome > 10000.0)
    }

    @Test
    fun shareSummaryCardGenerator_weekly7DayWindowFiltersAccurately() {
        val profile = UserProfile(basicSalary = 10000.0, nightBillRate = 100.0, tiffinBillRate = 50.0)
        val otRecords = listOf(
            OvertimeRecord(id = 1, date = "2026-04-01", yearMonth = "2026-04", otHours = 5.0), // outside 7-day window ending Apr 14
            OvertimeRecord(id = 2, date = "2026-04-08", yearMonth = "2026-04", otHours = 2.0, hasTiffinBill = true), // inside
            OvertimeRecord(id = 3, date = "2026-04-14", yearMonth = "2026-04", otHours = 3.0, hasNightBill = true)  // inside
        )
        val pieceRecords = listOf(
            PieceRateRecord(id = 1, date = "2026-04-02", yearMonth = "2026-04", itemName = "Collar", pieceCount = 100, ratePerPiece = 5.0, totalAmount = 500.0), // outside
            PieceRateRecord(id = 2, date = "2026-04-12", yearMonth = "2026-04", itemName = "Sleeve", pieceCount = 50, ratePerPiece = 4.0, totalAmount = 200.0)   // inside
        )
        val deductions = listOf(
            DeductionRecord(id = 1, type = "ADVANCE", date = "2026-04-10", yearMonth = "2026-04", amount = 150.0) // inside
        )

        val summary = computeMonthlySummary(
            selectedYearMonth = "2026-04",
            currentCalendarYm = "2026-04",
            profile = profile,
            monthSnapshot = null,
            otList = otRecords,
            pieceList = pieceRecords,
            deductionList = deductions
        )

        val weekly = ShareSummaryCardGenerator.buildSummaryData(
            period = ShareCardPeriod.WEEKLY_7_DAYS,
            selectedMonth = "2026-04",
            profile = profile,
            summary = summary,
            otRecords = otRecords,
            pieceRecords = pieceRecords,
            deductions = deductions,
            langTag = "en",
            defaultCompanyName = "Factory",
            todayDateStr = "2026-04-14"
        )

        assertEquals("2026-04-08 – 2026-04-14", weekly.periodLabel)
        assertEquals(2, weekly.workDays)
        assertEquals(5.0, weekly.otHours, 0.001)
        assertEquals(200.0, weekly.pieceAmount, 0.001)
        assertEquals(150.0, weekly.deductionAmount, 0.001)
    }
}
