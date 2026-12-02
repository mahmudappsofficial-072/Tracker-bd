package com.example

import android.content.Context
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.OvertimeRecord
import com.example.data.model.UserProfile
import com.example.ui.screens.OtListScreen
import com.example.ui.screens.SettingsSheet
import com.example.util.AppCustomizeManager
import com.example.util.GlobalSearchEngine
import com.example.util.LanguageManager
import com.example.util.OtListDisplayMode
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
class AppCustomizeAndOtListTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        AppCustomizeManager.resetToDefault(context)
    }

    @Test
    fun appCustomizeManager_persistsLocallyWithoutCloudSyncAndResetsSafely() {
        assertEquals(OtListDisplayMode.LIST, AppCustomizeManager.getOtDisplayMode(context))

        AppCustomizeManager.setOtDisplayMode(context, OtListDisplayMode.CALENDAR)
        assertEquals(OtListDisplayMode.CALENDAR, AppCustomizeManager.getOtDisplayMode(context))
        assertEquals(OtListDisplayMode.CALENDAR, AppCustomizeManager.otDisplayModeFlow.value)

        // Corrupt/unknown stored values safely fall back to LIST
        assertEquals(OtListDisplayMode.LIST, AppCustomizeManager.parseOtDisplayMode("UNKNOWN_MODE"))
        assertEquals(OtListDisplayMode.CALENDAR, AppCustomizeManager.parseOtDisplayMode("calendar"))

        AppCustomizeManager.resetToDefault(context)
        assertEquals(OtListDisplayMode.LIST, AppCustomizeManager.getOtDisplayMode(context))
        assertEquals(OtListDisplayMode.LIST, AppCustomizeManager.otDisplayModeFlow.value)
    }

    @Test
    fun localizedStringsAndGlobalSearch_includeAppCustomizeAcrossAllFiveLocales() {
        listOf("en", "bn", "hi", "ta", "ar").forEach { tag ->
            val lctx = LanguageManager.getLocalizedContext(context, tag)
            val title = lctx.getString(R.string.settings_app_customize_title)
            val listLabel = lctx.getString(R.string.ot_view_list)
            val calLabel = lctx.getString(R.string.ot_view_calendar)
            assertTrue("Blank title for $tag", title.isNotBlank())
            assertTrue("Blank sub for $tag", lctx.getString(R.string.settings_app_customize_sub_fmt, listLabel).isNotBlank())
            assertTrue("Blank dialog sub for $tag", lctx.getString(R.string.app_customize_dialog_subtitle).isNotBlank())
            assertTrue("Blank section for $tag", lctx.getString(R.string.app_customize_ot_section).isNotBlank())
            assertTrue("Blank list desc for $tag", lctx.getString(R.string.app_customize_list_desc).isNotBlank())
            assertTrue("Blank cal desc for $tag", lctx.getString(R.string.app_customize_calendar_desc).isNotBlank())
            assertTrue("Blank toast for $tag", lctx.getString(R.string.app_customize_saved_toast_fmt, calLabel).isNotBlank())
        }

        val catalog = GlobalSearchEngine.buildCatalog(
            context = context,
            effectiveLang = "bn",
            profile = UserProfile(),
            otRecords = emptyList(),
            pieceRecords = emptyList(),
            deductions = emptyList(),
            hourlyRateFallback = 100.0
        )
        assertTrue(catalog.any { it.id == "setting_app_customize" })
    }

    @Test
    fun otListScreen_hidesRemovedWidgets_keepsFilterChips_andFollowsAppCustomizeMode() {
        val sampleRecords = listOf(
            OvertimeRecord(
                id = 1L,
                date = "2026-04-05",
                yearMonth = "2026-04",
                otHours = 3.0,
                shiftType = "REGULAR"
            )
        )

        composeTestRule.setContent {
            MaterialTheme {
                OtListScreen(
                    selectedMonth = "2026-04",
                    records = sampleRecords,
                    hourlyRate = 100.0,
                    lang = "bn",
                    onPreviousMonth = {},
                    onNextMonth = {},
                    onAddClick = {},
                    onEditClick = {},
                    onDeleteClick = {}
                )
            }
        }

        // Removed elements must NOT be present in OT Ledger
        assertTrue(composeTestRule.onAllNodesWithTag("earned_leave_compact_card_ot_list").fetchSemanticsNodes().isEmpty())
        assertTrue(composeTestRule.onAllNodesWithTag("ot_display_mode_switcher").fetchSemanticsNodes().isEmpty())
        assertTrue(composeTestRule.onAllNodesWithTag("ot_list_share_card_btn").fetchSemanticsNodes().isEmpty())

        // Filter chips remain visible
        composeTestRule.onNodeWithTag("ot_filter_chips_row").assertIsDisplayed()

        // Default is LIST mode, so calendar grid is absent
        assertTrue(composeTestRule.onAllNodesWithTag("ot_calendar_grid_card").fetchSemanticsNodes().isEmpty())

        // Switching mode via AppCustomizeManager updates OtListScreen to CALENDAR reactively
        composeTestRule.runOnIdle {
            AppCustomizeManager.setOtDisplayMode(context, OtListDisplayMode.CALENDAR)
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("ot_calendar_grid_card").assertIsDisplayed()

        // Switching back restores LIST mode
        composeTestRule.runOnIdle {
            AppCustomizeManager.setOtDisplayMode(context, OtListDisplayMode.LIST)
        }
        composeTestRule.waitForIdle()
        assertTrue(composeTestRule.onAllNodesWithTag("ot_calendar_grid_card").fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun settingsSheet_appCustomizeRow_opensDialogAndPersistsSelection() {
        composeTestRule.setContent {
            MaterialTheme {
                SettingsSheet(
                    profile = UserProfile(),
                    effectiveLang = "bn",
                    selectedSettingTag = "bn",
                    currentUser = null,
                    isAuthLoading = false,
                    isSigningOut = false,
                    isOnline = true,
                    trashCount = 0,
                    hasBlockingDialogOpen = false,
                    onOpenLanguagePicker = {},
                    onSignInWithGoogle = {},
                    onRequestSignOut = {},
                    onOpenTrash = {},
                    onRequestDeleteAll = {},
                    onDismiss = {}
                )
            }
        }

        composeTestRule.onNodeWithTag("settings_app_customize_row")
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()

        composeTestRule.onNodeWithTag("app_customize_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithTag("app_customize_option_calendar")
            .performScrollTo()
            .performClick()
        composeTestRule.onNodeWithTag("app_customize_save_btn")
            .performScrollTo()
            .performClick()

        composeTestRule.waitForIdle()
        assertEquals(OtListDisplayMode.CALENDAR, AppCustomizeManager.getOtDisplayMode(context))
        assertFalse(composeTestRule.onAllNodesWithTag("app_customize_dialog").fetchSemanticsNodes().isNotEmpty())
    }
}
