package com.example

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.UserProfile
import com.example.ui.components.AppToastHost
import com.example.ui.screens.PrivacySecurityDialog
import com.example.ui.screens.QuickOtCalculatorSection
import com.example.ui.screens.rememberInfoHubPalette
import com.example.ui.viewmodel.MonthlySummaryState
import com.example.ui.viewmodel.UiToastEvent
import com.example.util.AppToastManager
import com.example.util.AppToastType
import com.example.util.PrivacySecurityConfig
import com.example.util.PrivacySecurityManager
import com.example.util.ResponsiveUtils
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AppToastHostTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @After
    fun tearDown() {
        AppToastManager.dismiss()
    }

    @Test
    fun appToastManager_ignoresBlank_replacesWithIncreasingId_andGuardsStaleDismiss() {
        AppToastManager.dismiss()
        AppToastManager.show("   ")
        assertNull(AppToastManager.currentToast.value)

        AppToastManager.showSuccess("Saved!")
        val first = AppToastManager.currentToast.value
        assertNotNull(first)
        assertEquals(AppToastType.SUCCESS, first!!.type)
        assertEquals(AppToastManager.SHORT_DURATION_MS, first.durationMs)

        AppToastManager.showError("Network failed", isLong = true)
        val second = AppToastManager.currentToast.value
        assertNotNull(second)
        assertEquals(AppToastType.ERROR, second!!.type)
        assertEquals(AppToastManager.LONG_DURATION_MS, second.durationMs)
        assertTrue(second.id > first.id)

        // Stale timer from first toast must NOT dismiss second toast
        AppToastManager.dismiss(first.id)
        assertEquals(second.id, AppToastManager.currentToast.value?.id)

        AppToastManager.dismiss(second.id)
        assertNull(AppToastManager.currentToast.value)
    }

    @Test
    fun uiToastEvent_andDurationConstants_matchPolicySpecifications() {
        assertEquals(2400L, AppToastManager.SHORT_DURATION_MS)
        assertEquals(3800L, AppToastManager.LONG_DURATION_MS)

        val lockedWarning = UiToastEvent("Past month is locked!")
        assertEquals(AppToastType.ERROR, lockedWarning.type)

        val lockInfo = UiToastEvent("Month locked", AppToastType.INFO)
        assertEquals(AppToastType.INFO, lockInfo.type)

        AppToastManager.showInfo("Month locked")
        val infoMsg = AppToastManager.currentToast.value
        assertNotNull(infoMsg)
        assertEquals(AppToastType.INFO, infoMsg!!.type)
        assertEquals(2400L, infoMsg.durationMs)

        AppToastManager.showSuccess("Signed out", isLong = true)
        val longSuccess = AppToastManager.currentToast.value
        assertNotNull(longSuccess)
        assertEquals(AppToastType.SUCCESS, longSuccess!!.type)
        assertEquals(3800L, longSuccess.durationMs)
    }

    @Test
    @Config(sdk = [36], qualifiers = "w411dp-h800dp")
    fun appToastHost_floatsSafelyAboveBottomAdmobBar_withSemanticIcons_andDismissesOnTap() {
        var minClearancePx = 0f

        composeTestRule.setContent {
            minClearancePx = with(LocalDensity.current) { 12.dp.toPx() }
            MaterialTheme {
                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    snackbarHost = {
                        AppToastHost(modifier = Modifier.testTag("main_app_toast_host"))
                    },
                    bottomBar = {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(110.dp)
                                .testTag("simulated_admob_bottom_bar")
                        )
                    }
                ) { innerPadding ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        // Initially hidden
        assertTrue(composeTestRule.onAllNodesWithTag("app_toast_pill").fetchSemanticsNodes().isEmpty())

        // 1. Success pill sits cleanly >= 12dp above simulated AdMob bottomBar
        composeTestRule.runOnIdle {
            AppToastManager.showSuccess("বেতন কাঠামো সংরক্ষিত হয়েছে!")
        }
        composeTestRule.waitForIdle()

        val pillNode = composeTestRule.onNodeWithTag("app_toast_pill")
            .assertIsDisplayed()
            .assertTextContains("বেতন কাঠামো সংরক্ষিত হয়েছে!")
        composeTestRule.onNodeWithTag("app_toast_icon_success", useUnmergedTree = true).assertIsDisplayed()

        val pillBottom = pillNode.fetchSemanticsNode().boundsInRoot.bottom
        val bottomBarTop = composeTestRule.onNodeWithTag("simulated_admob_bottom_bar")
            .fetchSemanticsNode().boundsInRoot.top
        assertTrue(
            "Toast pill bottom ($pillBottom) must stay cleanly above Admob bottomBar top ($bottomBarTop) by >= $minClearancePx px",
            pillBottom <= bottomBarTop - minClearancePx + 1f
        )

        // 2. Replaces smoothly with Error variant
        composeTestRule.runOnIdle {
            AppToastManager.showError("ইন্টারনেট সংযোগ বিচ্ছিন্ন!")
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("app_toast_pill")
            .assertIsDisplayed()
            .assertTextContains("ইন্টারনেট সংযোগ বিচ্ছিন্ন!")
        composeTestRule.onNodeWithTag("app_toast_icon_error", useUnmergedTree = true).assertIsDisplayed()

        // 3. Tapping pill dismisses it cleanly
        composeTestRule.onNodeWithTag("app_toast_pill").performClick()
        composeTestRule.waitForIdle()
        assertTrue(composeTestRule.onAllNodesWithTag("app_toast_pill").fetchSemanticsNodes().isEmpty())
    }

    @Test
    @Config(sdk = [36], qualifiers = "w411dp-h800dp")
    fun privacySecurityDialog_toggleWithoutCode_emitsRedErrorPillAtShortDuration() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        PrivacySecurityManager.saveConfig(context, PrivacySecurityConfig())

        composeTestRule.setContent {
            MaterialTheme {
                Scaffold(
                    snackbarHost = { AppToastHost() }
                ) { innerPadding ->
                    Box(modifier = Modifier.padding(innerPadding)) {
                        PrivacySecurityDialog(
                            effectiveLang = "en",
                            onTestCover = {},
                            onDismiss = {}
                        )
                    }
                }
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("privacy_master_switch").performClick()
        composeTestRule.waitForIdle()

        val toast = AppToastManager.currentToast.value
        assertNotNull(toast)
        assertEquals(AppToastType.ERROR, toast!!.type)
        assertEquals(AppToastManager.SHORT_DURATION_MS, toast.durationMs)
        composeTestRule.onNodeWithTag("app_toast_icon_error", useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    @Config(sdk = [36], qualifiers = "w411dp-h900dp")
    fun quickOtCalculator_emptyProfileFillAndCopy_emitErrorAndSuccessPills() {
        composeTestRule.setContent {
            MaterialTheme {
                val spacing = ResponsiveUtils.rememberAppSpacing()
                val palette = rememberInfoHubPalette()
                Scaffold(
                    snackbarHost = { AppToastHost() }
                ) { innerPadding ->
                    Column(
                        modifier = Modifier
                            .padding(innerPadding)
                            .verticalScroll(rememberScrollState())
                    ) {
                        QuickOtCalculatorSection(
                            profile = UserProfile(basicSalary = 0.0),
                            summary = MonthlySummaryState(),
                            isBengali = false,
                            spacing = spacing,
                            palette = palette,
                            salaryInput = "",
                            onSalaryInputChange = {},
                            isGrossMode = false,
                            onModeChange = {}
                        )
                    }
                }
            }
        }
        composeTestRule.waitForIdle()

        // 1. Empty profile salary triggers red ERROR pill at 2.4s
        composeTestRule.onNodeWithTag("info_calc_fill_profile_button")
            .performScrollTo()
            .performClick()
        composeTestRule.waitForIdle()

        val errToast = AppToastManager.currentToast.value
        assertNotNull(errToast)
        assertEquals(AppToastType.ERROR, errToast!!.type)
        assertEquals(AppToastManager.SHORT_DURATION_MS, errToast.durationMs)
        composeTestRule.onNodeWithTag("app_toast_icon_error", useUnmergedTree = true).assertIsDisplayed()

        // 2. Copying summary triggers green SUCCESS pill at 2.4s
        composeTestRule.onNodeWithTag("info_calc_copy_btn")
            .performScrollTo()
            .performClick()
        composeTestRule.waitForIdle()

        val successToast = AppToastManager.currentToast.value
        assertNotNull(successToast)
        assertEquals(AppToastType.SUCCESS, successToast!!.type)
        assertEquals(AppToastManager.SHORT_DURATION_MS, successToast.durationMs)
        composeTestRule.onNodeWithTag("app_toast_icon_success", useUnmergedTree = true).assertIsDisplayed()
    }
}
