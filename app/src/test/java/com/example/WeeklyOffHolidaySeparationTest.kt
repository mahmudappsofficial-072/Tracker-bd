package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.OvertimeRecord
import com.example.data.model.UserProfile
import com.example.ui.components.OtCalendarGridCard
import com.example.ui.screens.OtListScreen
import com.example.ui.screens.QuickOtEntryDialog
import com.example.ui.viewmodel.computeMonthlySummary
import com.example.util.AppCustomizeManager
import com.example.util.LanguageManager
import com.example.util.OtCalendarHelper
import com.example.util.OtFilterCategory
import com.example.util.PdfPageSession
import com.example.util.PdfStatementRenderer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class WeeklyOffHolidaySeparationTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        AppCustomizeManager.resetToDefault(context)
    }

    @Test
    fun normalizeAndFilters_strictlySeparateWeeklyOffFromHolidayIncludingLegacyRecords() {
        // Save normalization guarantees WEEKLY_OFF/LEAVE/ABSENT never hold isHoliday = true
        assertFalse(OtCalendarHelper.normalizeIsHolidayForSave("WEEKLY_OFF", true))
        assertFalse(OtCalendarHelper.normalizeIsHolidayForSave("LEAVE", true))
        assertFalse(OtCalendarHelper.normalizeIsHolidayForSave("ABSENT", true))
        assertTrue(OtCalendarHelper.normalizeIsHolidayForSave("HOLIDAY", false))
        assertTrue(OtCalendarHelper.normalizeIsHolidayForSave("DAY", true))

        // Legacy WEEKLY_OFF record saved by old bug with isHoliday = true
        val legacyWeeklyOff = OvertimeRecord(
            id = 1L,
            date = "2026-04-03",
            yearMonth = "2026-04",
            otHours = 0.0,
            isHoliday = true,
            shiftType = "WEEKLY_OFF"
        )
        val zeroOtHoliday = OvertimeRecord(
            id = 2L,
            date = "2026-04-14",
            yearMonth = "2026-04",
            otHours = 0.0,
            isHoliday = true,
            shiftType = "HOLIDAY"
        )
        val halfHourHolidayOt = OvertimeRecord(
            id = 3L,
            date = "2026-04-21",
            yearMonth = "2026-04",
            otHours = 0.5,
            isHoliday = true,
            shiftType = "HOLIDAY"
        )
        val dayHolidayOt = OvertimeRecord(
            id = 4L,
            date = "2026-04-22",
            yearMonth = "2026-04",
            otHours = 3.0,
            isHoliday = true,
            shiftType = "DAY"
        )

        // Legacy WEEKLY_OFF matches ONLY WEEKLY_OFF & ALL — NEVER HOLIDAY
        assertTrue(OtCalendarHelper.matchesFilter(legacyWeeklyOff, OtFilterCategory.WEEKLY_OFF))
        assertFalse(OtCalendarHelper.matchesFilter(legacyWeeklyOff, OtFilterCategory.HOLIDAY))
        assertFalse(OtCalendarHelper.shouldShowExtraHolidayBadge(legacyWeeklyOff))
        assertFalse(OtCalendarHelper.isPdfUnworkedHoliday(legacyWeeklyOff))

        // HOLIDAY 0.0h matches HOLIDAY, NOT WEEKLY_OFF, does NOT show duplicate extra badge, IS PDF off-holiday
        assertTrue(OtCalendarHelper.matchesFilter(zeroOtHoliday, OtFilterCategory.HOLIDAY))
        assertFalse(OtCalendarHelper.matchesFilter(zeroOtHoliday, OtFilterCategory.WEEKLY_OFF))
        assertFalse(OtCalendarHelper.shouldShowExtraHolidayBadge(zeroOtHoliday))
        assertTrue(OtCalendarHelper.isPdfUnworkedHoliday(zeroOtHoliday))

        // HOLIDAY 0.5h matches HOLIDAY & OVERTIME in OT Khata, NOT WEEKLY_OFF, NOT PDF off-holiday!
        assertTrue(OtCalendarHelper.matchesFilter(halfHourHolidayOt, OtFilterCategory.HOLIDAY))
        assertTrue(OtCalendarHelper.matchesFilter(halfHourHolidayOt, OtFilterCategory.OVERTIME))
        assertFalse(OtCalendarHelper.matchesFilter(halfHourHolidayOt, OtFilterCategory.WEEKLY_OFF))
        assertFalse(OtCalendarHelper.shouldShowExtraHolidayBadge(halfHourHolidayOt))
        assertFalse(OtCalendarHelper.isPdfUnworkedHoliday(halfHourHolidayOt))

        // Worked DAY shift with isHoliday=true keeps the extra holiday badge
        assertTrue(OtCalendarHelper.shouldShowExtraHolidayBadge(dayHolidayOt))
        assertTrue(OtCalendarHelper.matchesFilter(dayHolidayOt, OtFilterCategory.HOLIDAY))
    }

    @Test
    fun computeMonthlySummary_splitsWeeklyOff_zeroOtHolidays_and_holidayOtDuty() {
        val records = listOf(
            OvertimeRecord(id = 1, date = "2026-04-03", yearMonth = "2026-04", otHours = 0.0, isHoliday = true, shiftType = "WEEKLY_OFF"),
            OvertimeRecord(id = 2, date = "2026-04-10", yearMonth = "2026-04", otHours = 0.0, isHoliday = false, shiftType = "WEEKLY_OFF"),
            OvertimeRecord(id = 3, date = "2026-04-14", yearMonth = "2026-04", otHours = 0.0, isHoliday = true, shiftType = "HOLIDAY"),
            OvertimeRecord(id = 4, date = "2026-04-15", yearMonth = "2026-04", otHours = 0.0, isHoliday = true, shiftType = "HOLIDAY"),
            OvertimeRecord(id = 5, date = "2026-04-21", yearMonth = "2026-04", otHours = 0.5, isHoliday = true, shiftType = "HOLIDAY"),
            OvertimeRecord(id = 6, date = "2026-04-26", yearMonth = "2026-04", otHours = 2.0, isHoliday = true, shiftType = "HOLIDAY"),
            OvertimeRecord(id = 7, date = "2026-04-27", yearMonth = "2026-04", otHours = 2.0, isHoliday = false, shiftType = "REGULAR")
        )

        val summary = computeMonthlySummary(
            selectedYearMonth = "2026-04",
            currentCalendarYm = "2026-04",
            profile = UserProfile(basicSalary = 10000.0),
            monthSnapshot = null,
            otList = records,
            pieceList = emptyList(),
            deductionList = emptyList()
        )

        assertEquals(2, summary.weeklyOffDays)
        assertEquals(2, summary.holidayOffDays)  // Only the two 0.0h HOLIDAY records!
        assertEquals(2, summary.holidayDutyDays) // The 0.5h and 2.0h HOLIDAY records
        assertEquals(1, summary.regularDutyDays)
        assertEquals(4.5, summary.totalOtHours, 0.001)
    }

    @Test
    fun allFiveLocales_containSeparatedPdfAttendanceStrings() {
        listOf("en", "bn", "hi", "ta", "ar").forEach { tag ->
            val lctx = LanguageManager.getLocalizedContext(context, tag)
            assertTrue(lctx.getString(R.string.pdf_weekly_off_days_fmt, 4).isNotBlank())
            assertTrue(lctx.getString(R.string.pdf_holiday_days_fmt, 2).isNotBlank())
            assertTrue(lctx.getString(R.string.pdf_holiday_duty_days_fmt, 1).isNotBlank())
            assertTrue(lctx.getString(R.string.pdf_shift_holiday_ot_duty).isNotBlank())
            assertTrue(lctx.getString(R.string.filter_holiday).isNotBlank())
        }
    }

    @Test
    fun otListAndCalendar_renderNoDuplicateHolidayBadge_andSeparateWeeklyOff() {
        val holidayBadgeText = context.getString(R.string.badge_holiday)
        val shiftHolidayText = context.getString(R.string.shift_holiday)
        val shiftWeeklyOffText = context.getString(R.string.shift_weekly_off)

        val records = listOf(
            // Legacy WEEKLY_OFF saved with isHoliday=true
            OvertimeRecord(
                id = 1L,
                date = "2026-04-03",
                yearMonth = "2026-04",
                otHours = 0.0,
                isHoliday = true,
                shiftType = "WEEKLY_OFF"
            ),
            // HOLIDAY with 0.0h OT (must display "Holiday" once, NEVER twice!)
            OvertimeRecord(
                id = 2L,
                date = "2026-04-14",
                yearMonth = "2026-04",
                otHours = 0.0,
                isHoliday = true,
                shiftType = "HOLIDAY"
            ),
            // HOLIDAY with 0.5h OT (still displays under Holiday in OT list!)
            OvertimeRecord(
                id = 3L,
                date = "2026-04-21",
                yearMonth = "2026-04",
                otHours = 0.5,
                isHoliday = true,
                shiftType = "HOLIDAY"
            )
        )

        composeTestRule.setContent {
            MaterialTheme {
                OtListScreen(
                    selectedMonth = "2026-04",
                    records = records,
                    hourlyRate = 100.0,
                    lang = "en",
                    onPreviousMonth = {},
                    onNextMonth = {},
                    onAddClick = {},
                    onEditClick = {},
                    onDeleteClick = {}
                )
            }
        }

        // Extra holiday pill ("🎉 Holiday") must NOT appear on WEEKLY_OFF or HOLIDAY records
        composeTestRule.onAllNodesWithText(holidayBadgeText).assertCountEquals(0)
        // WEEKLY_OFF card displays "Weekly Off" (and never Holiday badge)
        assertTrue(composeTestRule.onAllNodesWithText(shiftWeeklyOffText).fetchSemanticsNodes().isNotEmpty())
        // 2 HOLIDAY cards + at most 1 filter chip = 2 or 3 occurrences (never doubled per card)
        val holidayNodesCount = composeTestRule.onAllNodesWithText(shiftHolidayText).fetchSemanticsNodes().size
        assertTrue("Expected 2..3 Holiday labels, got $holidayNodesCount", holidayNodesCount in 2..3)
    }

    @Test
    fun calendarGrid_showsWForWeeklyOff_HForZeroHoliday_andHoursForWorkedHoliday() {
        val records = listOf(
            OvertimeRecord(id = 1L, date = "2026-04-03", yearMonth = "2026-04", otHours = 0.0, isHoliday = true, shiftType = "WEEKLY_OFF"),
            OvertimeRecord(id = 2L, date = "2026-04-14", yearMonth = "2026-04", otHours = 0.0, isHoliday = true, shiftType = "HOLIDAY"),
            OvertimeRecord(id = 3L, date = "2026-04-21", yearMonth = "2026-04", otHours = 0.5, isHoliday = true, shiftType = "HOLIDAY")
        )

        composeTestRule.setContent {
            MaterialTheme {
                OtCalendarGridCard(
                    yearMonth = "2026-04",
                    records = records,
                    selectedFilter = OtFilterCategory.ALL,
                    isBnDigits = true,
                    onDayCellClick = {}
                )
            }
        }

        composeTestRule.onNodeWithText("W").assertIsDisplayed()
        composeTestRule.onNodeWithText("H").assertIsDisplayed()
        composeTestRule.onNodeWithText("+০.৫").assertIsDisplayed()
    }

    @Test
    fun quickOtDialog_selectingWeeklyOffForcesIsHolidayFalseOnSave() {
        var savedShift: String? = null
        var savedIsHoliday: Boolean? = null

        val weeklyOffLabel = context.getString(R.string.shift_weekly_off)

        composeTestRule.setContent {
            MaterialTheme {
                QuickOtEntryDialog(
                    initialRecord = OvertimeRecord(
                        id = 10L,
                        date = "2026-04-03",
                        yearMonth = "2026-04",
                        otHours = 0.0,
                        isHoliday = true, // Simulate opening an old buggy record or toggling from HOLIDAY
                        shiftType = "HOLIDAY"
                    ),
                    existingRecords = emptyList(),
                    hourlyRate = 100.0,
                    profile = UserProfile(basicSalary = 10000.0),
                    lang = "en",
                    onDismiss = {},
                    onSave = { _, _, _, _, isHoliday, shiftType, _ ->
                        savedShift = shiftType
                        savedIsHoliday = isHoliday
                    }
                )
            }
        }

        composeTestRule.onNodeWithText(weeklyOffLabel).performClick()
        composeTestRule.onNodeWithTag("save_ot_button").performClick()
        composeTestRule.waitForIdle()

        assertEquals("WEEKLY_OFF", savedShift)
        assertEquals(false, savedIsHoliday)
    }

    @Test
    fun pdfStatementAndSlip_resolveShiftLabelsAndRenderCleanlyForBnAndAr() {
        val bnCtx = LanguageManager.getLocalizedContext(context, "bn")
        assertEquals(
            bnCtx.getString(R.string.shift_holiday),
            PdfStatementRenderer.resolveShiftLabel(bnCtx, "HOLIDAY", 0.0)
        )
        assertEquals(
            bnCtx.getString(R.string.pdf_shift_holiday_ot_duty),
            PdfStatementRenderer.resolveShiftLabel(bnCtx, "HOLIDAY", 0.5)
        )
        assertEquals(
            bnCtx.getString(R.string.shift_weekly_off),
            PdfStatementRenderer.resolveShiftLabel(bnCtx, "WEEKLY_OFF", 0.0)
        )

        val records = listOf(
            OvertimeRecord(id = 1L, date = "2026-04-03", yearMonth = "2026-04", otHours = 0.0, isHoliday = true, shiftType = "WEEKLY_OFF"),
            OvertimeRecord(id = 2L, date = "2026-04-14", yearMonth = "2026-04", otHours = 0.0, isHoliday = true, shiftType = "HOLIDAY"),
            OvertimeRecord(id = 3L, date = "2026-04-21", yearMonth = "2026-04", otHours = 0.5, isHoliday = true, shiftType = "HOLIDAY")
        )
        val summary = computeMonthlySummary(
            selectedYearMonth = "2026-04",
            currentCalendarYm = "2026-04",
            profile = UserProfile(basicSalary = 10000.0, userName = "Test Worker"),
            monthSnapshot = null,
            otList = records,
            pieceList = emptyList(),
            deductionList = emptyList()
        )

        class TestSession : PdfPageSession {
            var count = 0
            private var bmp: Bitmap? = null
            override fun beginPage(pageNumber: Int, width: Int, height: Int): Canvas {
                count++
                return Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { bmp = it }.let { Canvas(it) }
            }
            override fun endPage() {
                bmp?.recycle()
                bmp = null
            }
        }

        val bnSession = TestSession()
        val lastBn = PdfStatementRenderer.renderBankStatementPages(
            session = bnSession,
            lctx = bnCtx,
            resolvedTag = "bn",
            isRtl = false,
            selectedMonth = "2026-04",
            summary = summary,
            otRecords = records,
            pieceRecords = emptyList(),
            deductions = emptyList(),
            startPageNumber = 2
        )
        assertTrue(lastBn >= 2)
        assertTrue(bnSession.count >= 1)

        val arCtx = LanguageManager.getLocalizedContext(context, "ar")
        val arSession = TestSession()
        val lastAr = PdfStatementRenderer.renderBankStatementPages(
            session = arSession,
            lctx = arCtx,
            resolvedTag = "ar",
            isRtl = true,
            selectedMonth = "2026-04",
            summary = summary,
            otRecords = records,
            pieceRecords = emptyList(),
            deductions = emptyList(),
            startPageNumber = 2
        )
        assertTrue(lastAr >= 2)
        assertTrue(arSession.count >= 1)
    }
}
