package com.example.util

import java.util.Locale
import kotlin.math.roundToInt

data class PunchOtCalculationResult(
    val inMinutes: Int,
    val outMinutes: Int,
    val breakMinutes: Int,
    val regularDutyMinutes: Int,
    val totalSpanMinutes: Int,
    val netWorkedMinutes: Int,
    val otMinutes: Int,
    val otHours: Double,
    val isCrossMidnight: Boolean,
    val suggestNightShift: Boolean,
    val suggestNightBill: Boolean,
    val suggestTiffinBill: Boolean,
    val hasValidSpan: Boolean
)

object PunchTimeOtCalculator {

    const val DEFAULT_IN_MINUTES = 8 * 60       // 08:00 AM
    const val DEFAULT_OUT_MINUTES = 20 * 60 + 30 // 08:30 PM
    const val DEFAULT_BREAK_MINUTES = 60
    const val DEFAULT_REGULAR_DUTY_MINUTES = 8 * 60

    fun calculateFromPunchTime(
        inMinutes: Int,
        outMinutes: Int,
        breakMinutes: Int = DEFAULT_BREAK_MINUTES,
        regularDutyMinutes: Int = DEFAULT_REGULAR_DUTY_MINUTES,
        isHolidayOrWeeklyOff: Boolean = false
    ): PunchOtCalculationResult {
        val safeIn = inMinutes.coerceIn(0, 1439)
        val safeOut = outMinutes.coerceIn(0, 1439)
        val safeBreak = breakMinutes.coerceAtLeast(0)
        val safeDuty = if (isHolidayOrWeeklyOff) 0 else regularDutyMinutes.coerceAtLeast(0)

        val isCrossMidnight = safeOut < safeIn
        val totalSpan = when {
            safeOut > safeIn -> safeOut - safeIn
            safeOut < safeIn -> (1440 - safeIn) + safeOut
            else -> 0
        }

        val hasValidSpan = totalSpan > 0 && totalSpan > safeBreak
        val netWorked = (totalSpan - safeBreak).coerceAtLeast(0)
        val otMinutes = (netWorked - safeDuty).coerceAtLeast(0)
        val otHours = ((otMinutes / 60.0) * 100.0).roundToInt() / 100.0

        val suggestNightShift = isCrossMidnight || safeIn >= 19 * 60
        val suggestNightBill = hasValidSpan && (suggestNightShift || (isCrossMidnight && safeOut >= 2 * 60) || safeOut >= 23 * 60)
        val endAbsoluteMinutes = safeIn + totalSpan
        val suggestTiffinBill = hasValidSpan && !suggestNightShift && (endAbsoluteMinutes >= 21 * 60 || otMinutes >= 120)

        return PunchOtCalculationResult(
            inMinutes = safeIn,
            outMinutes = safeOut,
            breakMinutes = safeBreak,
            regularDutyMinutes = safeDuty,
            totalSpanMinutes = totalSpan,
            netWorkedMinutes = netWorked,
            otMinutes = otMinutes,
            otHours = otHours,
            isCrossMidnight = isCrossMidnight,
            suggestNightShift = suggestNightShift,
            suggestNightBill = suggestNightBill,
            suggestTiffinBill = suggestTiffinBill,
            hasValidSpan = hasValidSpan
        )
    }

    fun formatDurationCompact(totalMinutes: Int, isBnDigits: Boolean): String {
        val clamped = totalMinutes.coerceAtLeast(0)
        val h = clamped / 60
        val m = clamped % 60
        val hStr = LaborLawCalculator.formatNumber(h.toDouble(), isBnDigits, 0)
        val mStr = LaborLawCalculator.formatNumber(m.toDouble(), isBnDigits, 0)
        return if (m == 0) {
            if (isBnDigits) "${hStr}ঘ." else "${hStr}h"
        } else {
            if (isBnDigits) "${hStr}ঘ. ${mStr}মি." else "${hStr}h ${mStr}m"
        }
    }

    fun formatTime12h(minutesOfDay: Int, isBnDigits: Boolean): String {
        val safe = minutesOfDay.coerceIn(0, 1439)
        val h24 = safe / 60
        val m = safe % 60
        val isPm = h24 >= 12
        val h12 = when {
            h24 == 0 -> 12
            h24 > 12 -> h24 - 12
            else -> h24
        }
        val raw = String.format(Locale.US, "%02d:%02d %s", h12, m, if (isPm) "PM" else "AM")
        return if (isBnDigits) LaborLawCalculator.toBengaliDigits(raw) else raw
    }

    fun formatPunchNoteSummary(inMinutes: Int, outMinutes: Int): String {
        return "${formatTime12h(inMinutes, false)} - ${formatTime12h(outMinutes, false)}"
    }
}
