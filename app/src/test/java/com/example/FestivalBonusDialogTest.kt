package com.example

import android.content.Context
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import com.example.ui.components.FestivalBonusEditorDialog
import com.example.util.FestivalBonusBaseType
import com.example.util.FestivalBonusEntry
import com.example.util.LanguageManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FestivalBonusDialogTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
    }

    @Test
    fun localizedStrings_includeServiceAgeAndManualRateKeysAcrossAllFiveLocales() {
        listOf("en", "bn", "hi", "ta", "ar").forEach { tag ->
            val lctx = LanguageManager.getLocalizedContext(context, tag)
            assertTrue(lctx.getString(R.string.festival_service_months_fmt, "12").isNotBlank())
            assertTrue(lctx.getString(R.string.festival_percent_input_label).isNotBlank())
            assertTrue(lctx.getString(R.string.festival_percent_input_hint).isNotBlank())
            assertTrue(
                lctx.getString(
                    R.string.festival_formula_breakdown_fmt,
                    "Basic",
                    "10000",
                    "80",
                    "12",
                    "12",
                    "8000"
                ).isNotBlank()
            )
            assertTrue(lctx.getString(R.string.festival_zero_base_hint).isNotBlank())
            assertTrue(lctx.getString(R.string.cd_decrease_service_age).isNotBlank())
            assertTrue(lctx.getString(R.string.cd_increase_service_age).isNotBlank())
        }

        val bnCtx = LanguageManager.getLocalizedContext(context, "bn")
        val bnServiceLabel = bnCtx.getString(R.string.festival_service_months_fmt, "১২")
        assertTrue(bnServiceLabel.contains("চাকরির বয়স"))
        assertTrue(!bnServiceLabel.contains("চাকরির মেয়াদ"))
    }

    @Test
    fun festivalBonusDialog_presetsSyncWithManualInput_clampsMax200_andSavesExactRate() {
        var savedEntry: FestivalBonusEntry? = null

        composeTestRule.setContent {
            MaterialTheme {
                FestivalBonusEditorDialog(
                    yearMonth = "2026-05",
                    initialEntry = null,
                    basicSalary = 10000.0,
                    grossSalary = 18000.0,
                    isBnDigits = false,
                    onDismiss = {},
                    onSave = { savedEntry = it }
                )
            }
        }

        // Only 50%, 80%, 100% presets exist (125% and 150% removed)
        composeTestRule.onNodeWithTag("festival_percent_preset_50").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("festival_percent_preset_80").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("festival_percent_preset_100").performScrollTo().assertIsDisplayed()
        assertTrue(composeTestRule.onAllNodesWithTag("festival_percent_preset_125").fetchSemanticsNodes().isEmpty())
        assertTrue(composeTestRule.onAllNodesWithTag("festival_percent_preset_150").fetchSemanticsNodes().isEmpty())

        // Service Age label uses updated text
        composeTestRule.onNodeWithTag("festival_service_age_label")
            .performScrollTo()
            .assertTextContains("Service Age", substring = true)

        // Tapping 80% preset populates input box and updates breakdown + total to 8,000
        composeTestRule.onNodeWithTag("festival_percent_preset_80").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("festival_percent_input").assertTextContains("80", substring = true)
        composeTestRule.onNodeWithTag("festival_preview_total_text").performScrollTo().assertTextContains("8,000", substring = true)
        composeTestRule.onNodeWithTag("festival_breakdown_text").assertTextContains("10,000", substring = true)

        // Typing custom 65% manually updates calculation to 6,500
        composeTestRule.onNodeWithTag("festival_percent_input").performScrollTo().performTextReplacement("65")
        composeTestRule.onNodeWithTag("festival_bonus_percent_header").assertTextContains("65%", substring = true)
        composeTestRule.onNodeWithTag("festival_preview_total_text").performScrollTo().assertTextContains("6,500", substring = true)

        // Typing > 200 clamps to 200% (20,000)
        composeTestRule.onNodeWithTag("festival_percent_input").performScrollTo().performTextReplacement("350")
        composeTestRule.onNodeWithTag("festival_percent_input").assertTextContains("200", substring = true)
        composeTestRule.onNodeWithTag("festival_preview_total_text").performScrollTo().assertTextContains("20,000", substring = true)

        // Clearing input sets preview to 0 and disables Save button
        composeTestRule.onNodeWithTag("festival_percent_input").performScrollTo().performTextClearance()
        composeTestRule.onNodeWithTag("festival_save_btn").assertIsNotEnabled()

        // Bengali digits '৭৫' (75) work cleanly and re-enable Save
        composeTestRule.onNodeWithTag("festival_percent_input").performScrollTo().performTextReplacement("৭৫")
        composeTestRule.onNodeWithTag("festival_preview_total_text").performScrollTo().assertTextContains("7,500", substring = true)
        composeTestRule.onNodeWithTag("festival_save_btn").assertIsEnabled()

        // Reduce service age by 6 months (12 -> 6) and save: 10000 * 75% * (6/12) = 3,750
        repeat(6) {
            composeTestRule.onNodeWithTag("festival_service_age_minus").performScrollTo().performClick()
        }
        composeTestRule.onNodeWithTag("festival_preview_total_text").performScrollTo().assertTextContains("3,750", substring = true)

        composeTestRule.onNodeWithTag("festival_save_btn").performClick()
        composeTestRule.waitForIdle()

        assertNotNull(savedEntry)
        assertEquals(FestivalBonusBaseType.BASIC, savedEntry!!.baseType)
        assertEquals(75, savedEntry!!.percentage)
        assertEquals(6, savedEntry!!.serviceMonths)
    }

    @Test
    fun festivalBonusDialog_showsZeroBaseHintWhenSalaryMissing() {
        composeTestRule.setContent {
            MaterialTheme {
                FestivalBonusEditorDialog(
                    yearMonth = "2026-05",
                    initialEntry = null,
                    basicSalary = 0.0,
                    grossSalary = 0.0,
                    isBnDigits = false,
                    onDismiss = {},
                    onSave = {}
                )
            }
        }

        composeTestRule.onNodeWithTag("festival_zero_base_hint").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("festival_save_btn").assertIsNotEnabled()
    }
}
