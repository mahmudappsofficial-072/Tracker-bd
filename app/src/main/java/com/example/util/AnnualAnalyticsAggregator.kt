package com.example.util

import com.example.data.model.DeductionRecord
import com.example.data.model.MonthlySalarySettings
import com.example.data.model.OvertimeRecord
import com.example.data.model.PieceRateRecord
import com.example.data.model.UserProfile
import com.example.ui.viewmodel.computeMonthlySummary
import java.util.Locale

data class AnnualMonthMetric(
    val monthNumber: Int,
    val yearMonth: String,
    val otHours: Double,
    val otAmount: Double,
    val totalIncome: Double,
    val festivalBonus: Double,
    val workDays: Int,
    val hasActivity: Boolean
)

object AnnualAnalyticsAggregator {

    fun aggregateYear(
        targetYear: String,
        currentCalendarYm: String,
        profile: UserProfile,
        allMonthSettings: List<MonthlySalarySettings>,
        allOtRecords: List<OvertimeRecord>,
        allPieceRecords: List<PieceRateRecord>,
        allDeductions: List<DeductionRecord>,
        festivalBonusesByMonth: Map<String, FestivalBonusEntry>
    ): List<AnnualMonthMetric> {
        val settingsByYm = allMonthSettings.associateBy { it.yearMonth }
        val otByYm = allOtRecords.groupBy { it.yearMonth }
        val pieceByYm = allPieceRecords.groupBy { it.yearMonth }
        val dedByYm = allDeductions.groupBy { it.yearMonth }

        return (1..12).map { monthNum ->
            val ym = String.format(Locale.US, "%s-%02d", targetYear, monthNum)
            val otList = otByYm[ym].orEmpty()
            val pieceList = pieceByYm[ym].orEmpty()
            val dedList = dedByYm[ym].orEmpty()
            val snapshot = settingsByYm[ym]
            val bonusEntry = festivalBonusesByMonth[ym]

            val hasActivity = otList.isNotEmpty() ||
                pieceList.isNotEmpty() ||
                dedList.isNotEmpty() ||
                (bonusEntry?.isEnabled == true) ||
                snapshot != null ||
                (ym == currentCalendarYm && (profile.basicSalary > 0.0 || profile.customOtRate > 0.0))

            if (!hasActivity) {
                AnnualMonthMetric(
                    monthNumber = monthNum,
                    yearMonth = ym,
                    otHours = 0.0,
                    otAmount = 0.0,
                    totalIncome = 0.0,
                    festivalBonus = 0.0,
                    workDays = 0,
                    hasActivity = false
                )
            } else {
                val summary = computeMonthlySummary(
                    selectedYearMonth = ym,
                    currentCalendarYm = currentCalendarYm,
                    profile = profile,
                    monthSnapshot = snapshot,
                    otList = otList,
                    pieceList = pieceList,
                    deductionList = dedList,
                    festivalBonusEntry = bonusEntry
                )
                val workDays = otList.count {
                    it.shiftType != "ABSENT" && it.shiftType != "LEAVE"
                }
                AnnualMonthMetric(
                    monthNumber = monthNum,
                    yearMonth = ym,
                    otHours = summary.totalOtHours,
                    otAmount = summary.totalOtAmount,
                    totalIncome = summary.totalEstimatedEarnings,
                    festivalBonus = summary.festivalBonus,
                    workDays = workDays,
                    hasActivity = true
                )
            }
        }
    }
}
