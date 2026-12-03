package com.example

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.UserProfile
import com.example.ui.screens.QuickOtCalculatorSection
import com.example.ui.screens.rememberInfoHubPalette
import com.example.ui.viewmodel.MonthlySummaryState
import com.example.util.LanguageManager
import com.example.util.ResponsiveUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class QuickOtCalculatorTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
    }

    @Test
    fun breakdownString_showsBasicBeforeHouseRentAcrossAllFiveLocales() {
        listOf("en", "bn", "hi", "ta", "ar").forEach { tag ->
            val lctx = LanguageManager.getLocalizedContext(context, tag)
            val text = lctx.getString(
                R.string.info_calc_allowances_breakdown,
                "BASIC_VAL",
                "RENT_VAL",
                "MED_VAL",
                "TRANS_VAL",
                "FOOD_VAL"
            )
            val basicIdx = text.indexOf("BASIC_VAL")
            val rentIdx = text.indexOf("RENT_VAL")
            assertTrue("Missing BASIC_VAL for $tag", basicIdx >= 0)
            assertTrue("Basic must appear before House Rent for $tag", basicIdx < rentIdx)
        }
    }

    @Test
    fun quickOtCalculator_autoConvertsSalaryOnModeSwitch_andShowsBasicBeforeHouseRent() {
        var latestSalary = ""
        var latestGrossMode = false

        composeTestRule.setContent {
            MaterialTheme {
                val spacing = ResponsiveUtils.rememberAppSpacing()
                val palette = rememberInfoHubPalette()
                var salaryInput by remember { mutableStateOf("10000") }
                var isGrossMode by remember { mutableStateOf(false) }

                latestSalary = salaryInput
                latestGrossMode = isGrossMode

                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    QuickOtCalculatorSection(
                        profile = UserProfile(),
                        summary = MonthlySummaryState(),
                        isBengali = false,
                        spacing = spacing,
                        palette = palette,
                        salaryInput = salaryInput,
                        onSalaryInputChange = { salaryInput = it },
                        isGrossMode = isGrossMode,
                        onModeChange = { isGrossMode = it }
                    )
                }
            }
        }

        // In Basic mode (10,000), breakdown shows Basic: ৳ 10,000.00 before House Rent (50%): ৳ 5,000.00
        composeTestRule.onNodeWithTag("info_calc_allowances_breakdown_text")
            .performScrollTo()
            .assertTextContains("Basic: ৳ 10,000.00", substring = true)
            .assertTextContains("House Rent (50%): ৳ 5,000.00", substring = true)

        // Switch Basic (10000) -> Gross => input automatically becomes 17450
        composeTestRule.onNodeWithTag("info_calc_mode_gross_chip").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        assertEquals(true, latestGrossMode)
        assertEquals("17450", latestSalary)
        composeTestRule.onNodeWithTag("info_calc_salary_input").assertTextContains("17450", substring = true)
        composeTestRule.onNodeWithTag("info_calc_allowances_breakdown_text")
            .performScrollTo()
            .assertTextContains("Basic: ৳ 10,000.00", substring = true)

        // Clicking Gross chip again does nothing
        composeTestRule.onNodeWithTag("info_calc_mode_gross_chip").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        assertEquals("17450", latestSalary)

        // Enter Gross = 15000 => Basic is 8,366.67 in breakdown before House Rent
        composeTestRule.onNodeWithTag("info_calc_salary_input").performScrollTo().performTextReplacement("15000")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("info_calc_allowances_breakdown_text")
            .performScrollTo()
            .assertTextContains("Basic: ৳ 8,366.67", substring = true)
            .assertTextContains("House Rent (50%): ৳ 4,183.33", substring = true)

        // Switch Gross (15000) -> Basic => input automatically becomes 8366.67 (up to 2 decimals)
        composeTestRule.onNodeWithTag("info_calc_mode_basic_chip").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        assertEquals(false, latestGrossMode)
        assertEquals("8366.67", latestSalary)
        composeTestRule.onNodeWithTag("info_calc_salary_input").assertTextContains("8366.67", substring = true)

        // Clearing input keeps it empty when switching modes
        composeTestRule.onNodeWithTag("info_calc_salary_input").performScrollTo().performTextClearance()
        composeTestRule.onNodeWithTag("info_calc_mode_gross_chip").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        assertEquals(true, latestGrossMode)
        assertEquals("", latestSalary)
    }
}
