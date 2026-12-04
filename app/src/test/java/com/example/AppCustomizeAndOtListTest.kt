package com.example

import android.content.Context
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToKey
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.OvertimeRecord
import com.example.data.model.UserProfile
import com.example.ui.screens.OtListScreen
import com.example.ui.screens.ProfileGoogleAccountSection
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.QuickOtEntryDialog
import com.example.ui.screens.SettingsSheet
import com.example.util.AppCustomizeManager
import com.example.util.GlobalSearchEngine
import com.example.util.LanguageManager
import com.example.util.OtEntryInputMode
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
    fun appCustomizeManager_persistsBothModesLocallyAndResetsSafely() {
        assertEquals(OtListDisplayMode.LIST, AppCustomizeManager.getOtDisplayMode(context))
        assertEquals(OtEntryInputMode.QUICK_HOURS, AppCustomizeManager.getOtEntryInputMode(context))

        AppCustomizeManager.setOtDisplayMode(context, OtListDisplayMode.CALENDAR)
        AppCustomizeManager.setOtEntryInputMode(context, OtEntryInputMode.PUNCH_TIME)

        assertEquals(OtListDisplayMode.CALENDAR, AppCustomizeManager.getOtDisplayMode(context))
        assertEquals(OtListDisplayMode.CALENDAR, AppCustomizeManager.otDisplayModeFlow.value)
        assertEquals(OtEntryInputMode.PUNCH_TIME, AppCustomizeManager.getOtEntryInputMode(context))
        assertEquals(OtEntryInputMode.PUNCH_TIME, AppCustomizeManager.otEntryInputModeFlow.value)

        // Corrupt/unknown stored values safely fall back to defaults
        assertEquals(OtListDisplayMode.LIST, AppCustomizeManager.parseOtDisplayMode("UNKNOWN_MODE"))
        assertEquals(OtListDisplayMode.CALENDAR, AppCustomizeManager.parseOtDisplayMode("calendar"))
        assertEquals(OtEntryInputMode.QUICK_HOURS, AppCustomizeManager.parseOtEntryInputMode("UNKNOWN_ENTRY"))
        assertEquals(OtEntryInputMode.PUNCH_TIME, AppCustomizeManager.parseOtEntryInputMode("punch_time"))

        AppCustomizeManager.resetToDefault(context)
        assertEquals(OtListDisplayMode.LIST, AppCustomizeManager.getOtDisplayMode(context))
        assertEquals(OtListDisplayMode.LIST, AppCustomizeManager.otDisplayModeFlow.value)
        assertEquals(OtEntryInputMode.QUICK_HOURS, AppCustomizeManager.getOtEntryInputMode(context))
        assertEquals(OtEntryInputMode.QUICK_HOURS, AppCustomizeManager.otEntryInputModeFlow.value)
    }

    @Test
    fun localizedStringsAndGlobalSearch_includeAppCustomizeAcrossAllFiveLocales() {
        listOf("en", "bn", "hi", "ta", "ar").forEach { tag ->
            val lctx = LanguageManager.getLocalizedContext(context, tag)
            val title = lctx.getString(R.string.settings_app_customize_title)
            val listLabel = lctx.getString(R.string.ot_view_list)
            val quickLabel = lctx.getString(R.string.ot_mode_quick_hours)
            val punchLabel = lctx.getString(R.string.ot_mode_punch_time)
            assertTrue("Blank title for $tag", title.isNotBlank())
            assertTrue("Blank cd_back for $tag", lctx.getString(R.string.cd_back).isNotBlank())
            assertTrue("Blank sub for $tag", lctx.getString(R.string.settings_app_customize_sub_fmt, listLabel, quickLabel).isNotBlank())
            assertTrue("Blank screen sub for $tag", lctx.getString(R.string.app_customize_screen_subtitle).isNotBlank())
            assertTrue("Blank ot section for $tag", lctx.getString(R.string.app_customize_ot_section).isNotBlank())
            assertTrue("Blank list desc for $tag", lctx.getString(R.string.app_customize_list_desc).isNotBlank())
            assertTrue("Blank cal desc for $tag", lctx.getString(R.string.app_customize_calendar_desc).isNotBlank())
            assertTrue("Blank entry section for $tag", lctx.getString(R.string.app_customize_ot_entry_section).isNotBlank())
            assertTrue("Blank quick desc for $tag", lctx.getString(R.string.app_customize_quick_hours_desc).isNotBlank())
            assertTrue("Blank punch desc for $tag", lctx.getString(R.string.app_customize_punch_time_desc).isNotBlank())
            assertTrue("Blank instant toast for $tag", lctx.getString(R.string.app_customize_instant_saved_fmt, punchLabel).isNotBlank())
            assertTrue("Blank future note for $tag", lctx.getString(R.string.app_customize_future_note).isNotBlank())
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
        val customizeItem = catalog.firstOrNull { it.id == "setting_app_customize" }
        assertTrue(customizeItem != null)
        assertTrue(customizeItem!!.keywords.contains("পাঞ্চ টাইম"))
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
    fun settingsSheet_appCustomizeRow_opensFullScreen_savesInstantlyOnTap_andReturnsOnBack() {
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

        // Dedicated full screen opens (not popup dialog, no Save button)
        composeTestRule.onNodeWithTag("app_customize_screen").assertIsDisplayed()
        assertTrue(composeTestRule.onAllNodesWithTag("app_customize_dialog").fetchSemanticsNodes().isEmpty())
        assertTrue(composeTestRule.onAllNodesWithTag("app_customize_save_btn").fetchSemanticsNodes().isEmpty())

        // Tapping Calendar & Punch Time saves immediately
        composeTestRule.onNodeWithTag("app_customize_option_calendar")
            .performScrollTo()
            .performClick()
        assertEquals(OtListDisplayMode.CALENDAR, AppCustomizeManager.getOtDisplayMode(context))

        composeTestRule.onNodeWithTag("app_customize_entry_punch_time")
            .performScrollTo()
            .performClick()
        assertEquals(OtEntryInputMode.PUNCH_TIME, AppCustomizeManager.getOtEntryInputMode(context))

        // Back button returns to SettingsSheet showing updated subtitle
        composeTestRule.onNodeWithTag("app_customize_back_btn").performClick()
        composeTestRule.waitForIdle()

        assertFalse(composeTestRule.onAllNodesWithTag("app_customize_screen").fetchSemanticsNodes().isNotEmpty())
        composeTestRule.onNodeWithTag("settings_app_customize_row")
            .assertTextContains(context.getString(R.string.ot_view_calendar), substring = true)
        composeTestRule.onNodeWithTag("settings_app_customize_row")
            .assertTextContains(context.getString(R.string.ot_mode_punch_time), substring = true)
    }

    @Test
    fun quickOtEntryDialog_omitsModeSwitcher_andFollowsAppCustomizeEntryInputMode() {
        composeTestRule.setContent {
            MaterialTheme {
                QuickOtEntryDialog(
                    hourlyRate = 100.0,
                    profile = UserProfile(),
                    lang = "bn",
                    onDismiss = {},
                    onSave = { _, _, _, _, _, _, _ -> }
                )
            }
        }

        // In-form switcher must no longer exist inside OT entry dialog
        assertTrue(composeTestRule.onAllNodesWithTag("ot_entry_mode_switcher", useUnmergedTree = true).fetchSemanticsNodes().isEmpty())
        assertTrue(composeTestRule.onAllNodesWithTag("ot_mode_quick_tab", useUnmergedTree = true).fetchSemanticsNodes().isEmpty())
        assertTrue(composeTestRule.onAllNodesWithTag("ot_mode_punch_tab", useUnmergedTree = true).fetchSemanticsNodes().isEmpty())

        // Default is QUICK_HOURS -> preset chips + manual OT hours input visible, punch card absent
        composeTestRule.onNodeWithTag("quick_ot_preset_grid", useUnmergedTree = true).performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("ot_hours_input").performScrollTo().assertIsDisplayed()
        assertTrue(composeTestRule.onAllNodesWithTag("punch_time_calculator_card", useUnmergedTree = true).fetchSemanticsNodes().isEmpty())

        // Switching AppCustomizeManager to PUNCH_TIME updates QuickOtEntryDialog reactively
        composeTestRule.runOnIdle {
            AppCustomizeManager.setOtEntryInputMode(context, OtEntryInputMode.PUNCH_TIME)
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("punch_time_calculator_card", useUnmergedTree = true).performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("ot_hours_input").performScrollTo().assertIsDisplayed()
        assertTrue(composeTestRule.onAllNodesWithTag("quick_ot_preset_grid", useUnmergedTree = true).fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun settingsSheet_omitsRemindersRow_renamesPrivacySecuritySection_andClosesViaTopButton() {
        listOf("en", "bn", "hi", "ta", "ar").forEach { tag ->
            val lctx = LanguageManager.getLocalizedContext(context, tag)
            assertTrue(
                "Blank settings_security_reminders_section for $tag",
                lctx.getString(R.string.settings_security_reminders_section).isNotBlank()
            )
        }
        assertEquals(
            "Privacy & Security",
            LanguageManager.getLocalizedContext(context, "en").getString(R.string.settings_security_reminders_section)
        )
        assertEquals(
            "গোপনীয়তা ও নিরাপত্তা",
            LanguageManager.getLocalizedContext(context, "bn").getString(R.string.settings_security_reminders_section)
        )

        var dismissed = false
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
                    trashCount = 2,
                    hasBlockingDialogOpen = false,
                    onOpenLanguagePicker = {},
                    onSignInWithGoogle = {},
                    onRequestSignOut = {},
                    onOpenTrash = {},
                    onRequestDeleteAll = {},
                    onDismiss = { dismissed = true }
                )
            }
        }
        composeTestRule.waitForIdle()

        // Removed reminders row must NOT exist
        assertTrue(
            composeTestRule.onAllNodesWithTag("settings_reminders_row", useUnmergedTree = true)
                .fetchSemanticsNodes().isEmpty()
        )

        // Key compact Settings controls and version footer are present
        composeTestRule.onNodeWithTag("settings_language_row").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("settings_app_customize_row").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("settings_privacy_security_row").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("whatsapp_help_button").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("privacy_policy_button").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("delete_all_data_button").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("settings_app_version_text", useUnmergedTree = true)
            .performScrollTo()
            .assertIsDisplayed()

        // Top close button triggers dismiss cleanly
        composeTestRule.onNodeWithTag("settings_close_button").assertIsDisplayed().performClick()
        assertTrue(dismissed)

        // Account section is placed below Danger Zone and right above App Version
        composeTestRule.onNodeWithTag("settings_account_section", useUnmergedTree = true)
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithTag("settings_google_signin_button")
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithTag("settings_app_version_text", useUnmergedTree = true)
            .performScrollTo()
            .assertIsDisplayed()
        val dangerTop = composeTestRule.onNodeWithTag("delete_all_data_button")
            .fetchSemanticsNode().boundsInRoot.top
        val accountBounds = composeTestRule.onNodeWithTag("settings_account_section", useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot
        val versionTop = composeTestRule.onNodeWithTag("settings_app_version_text", useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot.top
        assertTrue("Account section should sit below Danger Zone", accountBounds.top > dangerTop)
        assertTrue("Account section should sit above Version text", accountBounds.bottom <= versionTop)

        // Section renamed to "Account" / "অ্যাকাউন্ট" across all 5 locales
        assertEquals("Account", LanguageManager.getLocalizedContext(context, "en").getString(R.string.settings_account_backup_section))
        assertEquals("অ্যাকাউন্ট", LanguageManager.getLocalizedContext(context, "bn").getString(R.string.settings_account_backup_section))
        assertEquals("खाता", LanguageManager.getLocalizedContext(context, "hi").getString(R.string.settings_account_backup_section))
        assertEquals("கணக்கு", LanguageManager.getLocalizedContext(context, "ta").getString(R.string.settings_account_backup_section))
        assertEquals("الحساب", LanguageManager.getLocalizedContext(context, "ar").getString(R.string.settings_account_backup_section))
    }

    @Test
    @Config(sdk = [36], qualifiers = "w411dp-h1200dp")
    fun profileScreen_showsGoogleSignInBelowSalarySetup_withoutSyncText() {
        var signInClicked = false
        composeTestRule.setContent {
            MaterialTheme {
                ProfileScreen(
                    profile = UserProfile(),
                    effectiveLang = "bn",
                    selectedSettingTag = "bn",
                    currentUser = null,
                    onSignInWithGoogle = { signInClicked = true },
                    onSaveProfile = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("profile_screen").performScrollToKey("profile_google_sign_in_item")
        composeTestRule.waitForIdle()

        val salaryBtnBottom = composeTestRule.onNodeWithTag("edit_profile_button")
            .assertIsDisplayed()
            .fetchSemanticsNode().boundsInRoot.bottom

        val googleBtnNode = composeTestRule.onNodeWithTag("profile_google_signin_button")
            .assertIsDisplayed()
        googleBtnNode.assertTextContains("Google Sign In")
        assertTrue(
            "Google Sign In must appear below Salary Setup button",
            googleBtnNode.fetchSemanticsNode().boundsInRoot.top > salaryBtnBottom
        )

        // Must NOT show any sync status/badge on ProfileScreen
        assertTrue(composeTestRule.onAllNodesWithText("সিঙ্ক", substring = true, useUnmergedTree = true).fetchSemanticsNodes().isEmpty())
        assertTrue(composeTestRule.onAllNodesWithText("Sync", substring = true, useUnmergedTree = true).fetchSemanticsNodes().isEmpty())

        googleBtnNode.performClick()
        assertTrue(signInClicked)
    }

    @Test
    fun profileGoogleAccountSection_collapsesToCalmEmailOnlyStripAfterSignIn() {
        var signedInEmail by mutableStateOf<String?>(null)
        composeTestRule.setContent {
            MaterialTheme {
                ProfileGoogleAccountSection(
                    signedInLabel = signedInEmail,
                    isAuthLoading = false,
                    cardRadius = 14.dp,
                    onSignInWithGoogle = { signedInEmail = "worker@example.com" }
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("profile_google_signin_button")
            .assertIsDisplayed()
            .assertTextContains("Google Sign In")
            .performClick()
        composeTestRule.waitForIdle()

        assertTrue(composeTestRule.onAllNodesWithTag("profile_google_signin_button").fetchSemanticsNodes().isEmpty())
        composeTestRule.onNodeWithTag("profile_google_signed_in_strip")
            .assertIsDisplayed()
            .assertTextContains("worker@example.com")
        assertTrue(composeTestRule.onAllNodesWithText("সিঙ্ক", substring = true, useUnmergedTree = true).fetchSemanticsNodes().isEmpty())
        assertTrue(composeTestRule.onAllNodesWithText("Sync", substring = true, useUnmergedTree = true).fetchSemanticsNodes().isEmpty())
    }
}

