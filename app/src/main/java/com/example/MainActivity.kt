package com.example

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.filled.AccessTimeFilled
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.outlined.AccessTime
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarDefaults
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.auth.AuthManager
import com.example.data.model.OvertimeRecord
import com.example.receiver.MyFirebaseMessagingService
import com.example.receiver.ReminderScheduler
import com.example.ui.components.AdmobBanner
import com.example.ui.components.AppToastHost
import com.example.ui.components.AutoFitSingleLineText
import com.example.util.AppToastManager
import com.example.ui.screens.AddPieceRateDialog
import com.example.ui.screens.ForceUpdateDialog
import com.example.ui.screens.GlobalSearchOverlay
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.InfoHubScreen
import com.example.ui.screens.InitialPrivacyConsentDialog
import com.example.ui.screens.LanguagePickerBottomSheet
import com.example.ui.screens.MissingOtDetector
import com.example.ui.screens.MissingOtReminderDialog
import com.example.ui.screens.OtListScreen
import com.example.ui.screens.PieceRateScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.QuickOtEntryDialog
import com.example.ui.screens.SalarySetupGuideDialog
import com.example.ui.screens.StealthCoverHost
import com.example.ui.screens.TargetGoalDialog
import com.example.ui.screens.launchSafeDialer
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.viewmodel.OvertimeViewModel
import com.example.util.AppUpdateChecker
import com.example.util.AppUpdateInfo
import com.example.util.GlobalSearchDestination
import com.example.util.GlobalSearchEngine
import com.example.util.InfoHubWorkspace
import com.example.util.LanguageManager
import com.example.util.MonthLockPolicy
import com.example.util.PrivacySecurityManager
import com.example.util.ResponsiveUtils
import com.example.util.SalaryOnboardingPolicy
import com.example.util.ScreenDensityTier
import com.example.ui.components.ShareSummaryCardBottomSheet
import com.example.util.ShareCardPeriod
import com.example.util.StartupPopupAction
import com.example.util.StartupPopupGateState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private val openQuickOtTrigger = mutableStateOf(false)
    private val userLeaveTrigger = mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Ensure FLAG_SECURE is never kept from prior versions (prevents black screens)
        window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        if (intent?.getBooleanExtra("OPEN_QUICK_OT", false) == true) {
            openQuickOtTrigger.value = true
        }
        enableEdgeToEdge()
        setContent {
            MyApplicationTheme {
                OvertimeApp(
                    openQuickOtTrigger = openQuickOtTrigger.value,
                    onResetQuickOtTrigger = { openQuickOtTrigger.value = false },
                    userLeaveTrigger = userLeaveTrigger.intValue
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra("OPEN_QUICK_OT", false)) {
            openQuickOtTrigger.value = true
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        userLeaveTrigger.intValue += 1
    }
}

@Composable
fun OvertimeApp(
    viewModel: OvertimeViewModel = viewModel(),
    openQuickOtTrigger: Boolean = false,
    onResetQuickOtTrigger: () -> Unit = {},
    userLeaveTrigger: Int = 0
) {
    var isAppReady by rememberSaveable { mutableStateOf(false) }
    val isInitialSyncComplete by viewModel.isInitialSyncComplete.collectAsStateWithLifecycle()
    val isProfileLoaded by viewModel.isProfileLoaded.collectAsStateWithLifecycle()
    var isInitialUpdateCheckSettled by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(isInitialSyncComplete) {
        if (isInitialSyncComplete) {
            isAppReady = true
        }
    }

    LaunchedEffect(Unit) {
        if (!isAppReady) {
            delay(2000L)
            isAppReady = true
        }
        delay(600L)
        if (!isInitialUpdateCheckSettled) {
            isInitialUpdateCheckSettled = true
        }
    }

    var currentTab by rememberSaveable { mutableIntStateOf(0) } // 0: Home, 1: OT List, 2: Piece & Slip, 3: Info, 4: Profile

    val selectedMonth by viewModel.selectedYearMonth.collectAsStateWithLifecycle()
    val profile by viewModel.userProfile.collectAsStateWithLifecycle()
    val isSalaryConfigured by viewModel.isEffectiveSalaryConfigured.collectAsStateWithLifecycle()
    val hasDismissedModeGuide by viewModel.hasDismissedModeGuide.collectAsStateWithLifecycle()
    val syncDiagnostics by viewModel.syncDiagnostics.collectAsStateWithLifecycle()
    val otRecords by viewModel.monthlyOtRecords.collectAsStateWithLifecycle()
    val allOtRecords by viewModel.allOvertimeRecords.collectAsStateWithLifecycle()
    val previousMonthSettings by viewModel.previousMonthSettings.collectAsStateWithLifecycle()
    val currentMonthSettings by viewModel.currentMonthSettings.collectAsStateWithLifecycle()
    val allMonthSettings by viewModel.allMonthlySalarySettings.collectAsStateWithLifecycle()
    val festivalBonusesByMonth by viewModel.festivalBonusesByMonth.collectAsStateWithLifecycle()
    val effectiveMonthProfile = remember(profile, currentMonthSettings) {
        com.example.ui.viewmodel.resolveEffectiveMonthProfile(profile, currentMonthSettings)
    }
    val pieceRecords by viewModel.monthlyPieceRecords.collectAsStateWithLifecycle()
    val allPieceRecords by viewModel.allPieceRecords.collectAsStateWithLifecycle()
    val summary by viewModel.monthlySummary.collectAsStateWithLifecycle()
    val annualEarnedLeave by viewModel.annualEarnedLeave.collectAsStateWithLifecycle()
    val deductions by viewModel.monthlyDeductions.collectAsStateWithLifecycle()
    val allDeductions by viewModel.allDeductions.collectAsStateWithLifecycle()
    val trashItems by viewModel.trashItems.collectAsStateWithLifecycle()
    val currentUser by viewModel.currentUser.collectAsStateWithLifecycle()
    val isAuthLoading by viewModel.isAuthLoading.collectAsStateWithLifecycle()
    val isSigningOut by viewModel.isSigningOut.collectAsStateWithLifecycle()
    val pendingConsentUser by viewModel.pendingConsentUser.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val activity = context as? Activity
    val configuration = LocalConfiguration.current

    val initialPrivacyConfig = remember { PrivacySecurityManager.getConfig(context) }
    val privacyConfig by PrivacySecurityManager.configFlow.collectAsStateWithLifecycle(initialValue = initialPrivacyConfig)
    var isStealthSessionUnlocked by rememberSaveable { mutableStateOf(false) }
    var isRecoveryGoogleVerifyInProgress by remember { mutableStateOf(false) }
    val isCoverActive = privacyConfig.isEnabled && !isStealthSessionUnlocked
    val isExternalAuthFlowInProgress = isAuthLoading || isRecoveryGoogleVerifyInProgress
    val latestPrivacyEnabled by rememberUpdatedState(privacyConfig.isEnabled)
    val latestAutoSwitchRecents by rememberUpdatedState(privacyConfig.autoSwitchCoverInRecents)
    val latestIsExternalAuthFlow by rememberUpdatedState(isExternalAuthFlowInProgress)

    LaunchedEffect(privacyConfig.isEnabled) {
        if (!privacyConfig.isEnabled) {
            isStealthSessionUnlocked = true
        }
    }

    LaunchedEffect(activity, privacyConfig.isEnabled, privacyConfig.autoSwitchCoverInRecents) {
        val act = activity ?: return@LaunchedEffect
        // Never use FLAG_SECURE (prevents black screen on virtual displays/streamers)
        act.window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            try {
                act.setRecentsScreenshotEnabled(!(privacyConfig.isEnabled && privacyConfig.autoSwitchCoverInRecents))
            } catch (e: Exception) {
                Log.w("MainActivity", "setRecentsScreenshotEnabled skipped: ${e.message}")
            }
        }
    }

    LaunchedEffect(userLeaveTrigger) {
        if (userLeaveTrigger > 0 &&
            latestPrivacyEnabled &&
            latestAutoSwitchRecents &&
            !latestIsExternalAuthFlow
        ) {
            isStealthSessionUnlocked = false
        }
    }

    // One-time legacy locale handoff once Room/initial sync finishes
    var hasRunLocaleMigration by remember { mutableStateOf(false) }
    LaunchedEffect(isInitialSyncComplete, profile, allOtRecords.size) {
        if (isInitialSyncComplete && !hasRunLocaleMigration) {
            hasRunLocaleMigration = true
            val hasConfiguredData = profile.basicSalary > 0.0 ||
                profile.userName.isNotBlank() ||
                profile.lastCloudSyncTime > 0L ||
                allOtRecords.isNotEmpty()
            val migrated = LanguageManager.migrateLegacyLocaleIfNeeded(
                context = context,
                legacyProfileLanguage = profile.language,
                hasConfiguredData = hasConfiguredData
            )
            if (migrated != profile.language) {
                viewModel.syncSystemAppLocaleToProfile(migrated)
            }
        }
    }

    val selectedSettingTag = remember(configuration, profile.language) {
        LanguageManager.getSelectedSettingTag(context)
    }
    val effectiveLangTag = remember(configuration, selectedSettingTag) {
        LanguageManager.getEffectiveLanguageTag(context, fallbackProfileLang = null)
    }
    val latestEffectiveLang by rememberUpdatedState(effectiveLangTag)
    val latestProfileLanguage by rememberUpdatedState(profile.language)

    // Notification permission launcher for Android 13+ (API 33+)
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            ReminderScheduler.scheduleDailyReminders(context, langTag = latestEffectiveLang)
        }
    }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val hasPermission = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!hasPermission) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        viewModel.uiMessage.collect { event ->
            AppToastManager.show(message = event.message, type = event.type, isLong = false)
        }
    }

    LaunchedEffect(effectiveLangTag) {
        ReminderScheduler.scheduleDailyReminders(context, langTag = effectiveLangTag)
        try {
            MyFirebaseMessagingService.createFcmChannel(context, langTag = effectiveLangTag)
        } catch (e: Exception) {
            Log.w("MainActivity", "Failed to create FCM notification channel: ${e.message}")
        }
    }

    // Dialog States
    var appUpdateInfo by remember { mutableStateOf<AppUpdateInfo?>(null) }
    var showQuickOtDialog by rememberSaveable { mutableStateOf(false) }
    var hasCheckedMissingSalaryThisSession by rememberSaveable { mutableStateOf(false) }
    var showMissingSalaryDialog by remember { mutableStateOf(false) }
    var hasCheckedMissingOtThisSession by rememberSaveable { mutableStateOf(false) }
    var showMissingOtDialog by remember { mutableStateOf(false) }
    var missingOtDates by remember { mutableStateOf<List<String>>(emptyList()) }
    var pendingProfileHighlightField by rememberSaveable { mutableStateOf<String?>(null) }
    var profileHighlightTriggerId by rememberSaveable { mutableIntStateOf(0) }
    var showLanguagePicker by remember { mutableStateOf(false) }
    var showGlobalSearch by rememberSaveable { mutableStateOf(false) }
    var pieceRequestedSubTab by rememberSaveable { mutableStateOf<Int?>(null) }
    var pieceRequestedSubTabTriggerId by rememberSaveable { mutableIntStateOf(0) }
    var infoRequestedWorkspace by rememberSaveable { mutableStateOf<InfoHubWorkspace?>(null) }
    var infoRequestedLawTopicId by rememberSaveable { mutableStateOf<String?>(null) }
    var infoRequestedSlipSubTab by rememberSaveable { mutableStateOf<Int?>(null) }
    var infoNavTriggerId by rememberSaveable { mutableIntStateOf(0) }
    var profileNavAction by rememberSaveable { mutableStateOf<String?>(null) }
    var profileNavTriggerId by rememberSaveable { mutableIntStateOf(0) }

    val coroutineScope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP && latestPrivacyEnabled && !latestIsExternalAuthFlow) {
                isStealthSessionUnlocked = false
            }
            if (event == Lifecycle.Event.ON_START) {
                viewModel.triggerAutoSyncOnForeground()
            }
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshMonthRolloverIfNeeded()
                // Keep Android 13+ system App Language changes synced into UserProfile
                val currentSystemAppSetting = LanguageManager.getSelectedSettingTag(context)
                if (hasRunLocaleMigration && currentSystemAppSetting != latestProfileLanguage) {
                    viewModel.syncSystemAppLocaleToProfile(currentSystemAppSetting)
                }
                if (appUpdateInfo == null) {
                    coroutineScope.launch {
                        try {
                            val update = AppUpdateChecker.checkUpdate(context)
                            if (update != null) {
                                appUpdateInfo = update
                            }
                        } finally {
                            isInitialUpdateCheckSettled = true
                        }
                    }
                } else {
                    isInitialUpdateCheckSettled = true
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(openQuickOtTrigger, isCoverActive) {
        if (openQuickOtTrigger) {
            if (!isCoverActive) {
                currentTab = 0
                showMissingSalaryDialog = false
                showQuickOtDialog = true
                hasCheckedMissingOtThisSession = true
            }
            onResetQuickOtTrigger()
        }
    }

    LaunchedEffect(isSalaryConfigured, currentTab) {
        if (isSalaryConfigured) {
            showMissingSalaryDialog = false
            hasCheckedMissingSalaryThisSession = true
        } else {
            showMissingOtDialog = false
            if (currentTab == SalaryOnboardingPolicy.PROFILE_TAB_INDEX) {
                showMissingSalaryDialog = false
            }
        }
    }

    var editingRecordId by rememberSaveable { mutableStateOf<Long?>(null) }
    var editingRecordDate by rememberSaveable { mutableStateOf<String?>(null) }
    val recordToEdit = remember(editingRecordId, editingRecordDate, otRecords, allOtRecords) {
        val id = editingRecordId
        val date = editingRecordDate
        when {
            id != null -> allOtRecords.find { it.id == id } ?: otRecords.find { it.id == id }
            date != null -> OvertimeRecord(
                date = date,
                yearMonth = if (date.length >= 7) date.substring(0, 7) else "",
                otHours = 0.0
            )
            else -> null
        }
    }
    var showPieceDialog by rememberSaveable { mutableStateOf(false) }
    var showTargetDialog by rememberSaveable { mutableStateOf(false) }
    var showShareCardSheet by rememberSaveable { mutableStateOf(false) }
    var shareCardInitialPeriod by rememberSaveable { mutableStateOf(ShareCardPeriod.MONTHLY) }
    var isHomeSheetOpen by remember { mutableStateOf(false) }
    var isProfileSheetOpen by remember { mutableStateOf(false) }

    // Back handling: Return to Home if on secondary tab when no in-screen sheet/panel is open
    BackHandler(enabled = !isCoverActive && isAppReady && currentTab != 0 && !showGlobalSearch && !showQuickOtDialog && !showMissingOtDialog && !showMissingSalaryDialog && !showPieceDialog && !showTargetDialog && !showLanguagePicker && !showShareCardSheet) {
        currentTab = 0
    }

    val currentUpdate = appUpdateInfo
    val isAnyStartupBlockerOrOverlayOpen = showGlobalSearch ||
        showQuickOtDialog ||
        showMissingOtDialog ||
        showMissingSalaryDialog ||
        showPieceDialog ||
        showTargetDialog ||
        showLanguagePicker ||
        showShareCardSheet ||
        isHomeSheetOpen ||
        isProfileSheetOpen

    val isCloudRestoreReady = isInitialSyncComplete || currentUser == null || isSalaryConfigured

    LaunchedEffect(
        isCoverActive,
        isAppReady,
        isProfileLoaded,
        isInitialUpdateCheckSettled,
        isCloudRestoreReady,
        isAuthLoading,
        isSigningOut,
        currentUpdate,
        pendingConsentUser,
        openQuickOtTrigger,
        isAnyStartupBlockerOrOverlayOpen,
        currentTab,
        isSalaryConfigured,
        hasCheckedMissingSalaryThisSession,
        hasCheckedMissingOtThisSession,
        otRecords,
        allOtRecords,
        previousMonthSettings
    ) {
        if (isCoverActive) return@LaunchedEffect
        val action = SalaryOnboardingPolicy.evaluateStartupPopupAction(
            StartupPopupGateState(
                isAppReady = isAppReady,
                isProfileLoaded = isProfileLoaded,
                isInitialUpdateCheckSettled = isInitialUpdateCheckSettled,
                isAuthLoading = isAuthLoading,
                isSigningOut = isSigningOut,
                hasUpdateDialog = currentUpdate != null,
                hasConsentDialog = pendingConsentUser != null,
                hasQuickOtTrigger = openQuickOtTrigger,
                isAnySheetOrDialogOpen = isAnyStartupBlockerOrOverlayOpen,
                currentTab = currentTab,
                isSalaryConfigured = isSalaryConfigured,
                hasCheckedMissingSalaryThisSession = hasCheckedMissingSalaryThisSession,
                hasCheckedMissingOtThisSession = hasCheckedMissingOtThisSession,
                isCloudRestoreReady = isCloudRestoreReady
            )
        )

        when (action) {
            StartupPopupAction.SHOW_SALARY_GUIDE -> {
                delay(250)
                hasCheckedMissingSalaryThisSession = true
                // Hard rule: never show Missing OT Reminder when salary isn't configured,
                // and avoid ambushing fresh-install users in the same session right after setup.
                hasCheckedMissingOtThisSession = true
                showMissingOtDialog = false
                showMissingSalaryDialog = true
            }
            StartupPopupAction.CHECK_MISSING_OT -> {
                delay(350)
                val prevYm = MonthLockPolicy.getPreviousCalendarYearMonth()
                val isPrevUnlocked = !MonthLockPolicy.resolveIsMonthLocked(prevYm, previousMonthSettings?.isLocked)
                val missing = MissingOtDetector.getMissingDatesForReminder(
                    currentMonthRecords = otRecords,
                    allRecords = allOtRecords,
                    isPreviousMonthUnlocked = isPrevUnlocked
                )
                if (missing.isNotEmpty()) {
                    missingOtDates = missing
                    showMissingOtDialog = true
                }
                hasCheckedMissingOtThisSession = true
            }
            StartupPopupAction.NONE -> Unit
        }
    }

    // Only true window-level dialogs and modal bottom sheets cover the bottom banner;
    // in-screen content panels (Salary Guide, Quick OT, Missing OT, Piece, Target) stay above bottomBar.
    val isAnyOverlayOccludingBanner = showLanguagePicker ||
        isHomeSheetOpen ||
        isProfileSheetOpen ||
        pendingConsentUser != null ||
        currentUpdate != null

    if (isCoverActive) {
        StealthCoverHost(
            config = privacyConfig,
            effectiveLang = effectiveLangTag,
            currentUser = currentUser,
            onVerifyGoogleAccount = { onVerified, onError, onCancel ->
                val act = activity
                val user = currentUser
                if (act == null || user == null) {
                    val lctx = LanguageManager.getLocalizedContext(context, latestEffectiveLang)
                    onError(lctx.getString(R.string.recovery_google_not_signed_in))
                } else {
                    isRecoveryGoogleVerifyInProgress = true
                    val lctx = LanguageManager.getLocalizedContext(context, latestEffectiveLang)
                    AuthManager.verifyActiveGoogleAccount(
                        activity = act,
                        scope = coroutineScope,
                        expectedUser = user,
                        mismatchMessage = lctx.getString(R.string.recovery_google_mismatch),
                        onVerified = {
                            isRecoveryGoogleVerifyInProgress = false
                            onVerified()
                        },
                        onError = { err ->
                            isRecoveryGoogleVerifyInProgress = false
                            onError(err)
                        },
                        onCancel = {
                            isRecoveryGoogleVerifyInProgress = false
                            onCancel()
                        }
                    )
                }
            },
            onUnlockSuccess = { isStealthSessionUnlocked = true },
            onRecoverySetNewCodeAndUnlock = { newHash ->
                PrivacySecurityManager.resetSecretCode(context, newHash)
                isStealthSessionUnlocked = true
            },
            onRecoveryDisableAndUnlock = {
                PrivacySecurityManager.disablePrivacySecurity(context)
                isStealthSessionUnlocked = true
            }
        )
    } else if (currentUpdate != null && currentUpdate.isForceUpdate) {
        // Startup Update Gate: Barrier prevents home screen or user data from rendering
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .testTag("force_update_startup_gate"),
            contentAlignment = Alignment.Center
        ) {
            ForceUpdateDialog(
                updateInfo = currentUpdate,
                lang = effectiveLangTag
            )
        }
    } else {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val density = LocalDensity.current
            val imeBottomPx = WindowInsets.ime.getBottom(density)
            val navBarBottomPx = WindowInsets.navigationBars.getBottom(density)
            val isImeVisible = imeBottomPx > navBarBottomPx
            val imeBottomDp = with(density) { imeBottomPx.toDp() }
            val remainingAboveImeDp = maxHeight - imeBottomDp
            val hideBannerForTightIme = isImeVisible && remainingAboveImeDp < 240.dp

            Scaffold(
                modifier = Modifier.fillMaxSize(),
                snackbarHost = {
                    AppToastHost(modifier = Modifier.testTag("main_app_toast_host"))
                },
                topBar = {
                    if (privacyConfig.isEnabled && isStealthSessionUnlocked) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            tonalElevation = 2.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("stealth_active_top_bar")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .windowInsetsPadding(
                                        WindowInsets.statusBars.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
                                    )
                                    .padding(horizontal = 12.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Shield,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    AutoFitSingleLineText(
                                        text = stringResource(R.string.privacy_active_bar_label),
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        minFontSize = 10.sp
                                    )
                                }
                                OutlinedButton(
                                    onClick = { isStealthSessionUnlocked = false },
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                    ),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("stealth_quick_hide_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.VisibilityOff,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = stringResource(R.string.privacy_quick_hide_btn),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                },
                bottomBar = {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        color = MaterialTheme.colorScheme.surface,
                        tonalElevation = if (!isImeVisible) NavigationBarDefaults.Elevation else 1.dp
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .windowInsetsPadding(
                                    WindowInsets.ime
                                        .union(WindowInsets.navigationBars)
                                        .only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)
                                )
                        ) {
                            if (!hideBannerForTightIme) {
                                AdmobBanner(
                                    modifier = Modifier.fillMaxWidth(),
                                    isOccluded = isAnyOverlayOccludingBanner,
                                    canLoadAd = isAppReady
                                )
                            }
                            val spacing = ResponsiveUtils.rememberAppSpacing()
                            val navBarHeight = when (spacing.tier) {
                                ScreenDensityTier.MICRO_COMPACT -> 58.dp
                                ScreenDensityTier.EXTRA_COMPACT -> 64.dp
                                ScreenDensityTier.STANDARD_COMPACT -> 72.dp
                            }
                            val navLabelMaxSp = spacing.adaptiveSp(
                                standard = 12f,
                                compact = 11f,
                                micro = 10f
                            )

                            AnimatedVisibility(
                                visible = !isImeVisible,
                                enter = fadeIn(tween(150)) + expandVertically(tween(180)),
                                exit = fadeOut(tween(120)) + shrinkVertically(tween(150))
                            ) {
                                NavigationBar(
                                    modifier = Modifier
                                        .height(navBarHeight)
                                        .testTag("bottom_navigation_bar"),
                                    containerColor = MaterialTheme.colorScheme.surface,
                                    tonalElevation = 0.dp,
                                    windowInsets = WindowInsets(0, 0, 0, 0)
                                ) {
                        // Tab 0: Home
                        val tabHomeLabel = stringResource(R.string.tab_home)
                        NavigationBarItem(
                            selected = currentTab == 0,
                            onClick = {
                                showQuickOtDialog = false
                                editingRecordId = null
                                editingRecordDate = null
                                showMissingOtDialog = false
                                showMissingSalaryDialog = false
                                showPieceDialog = false
                                showTargetDialog = false
                                currentTab = 0
                            },
                            icon = {
                                Icon(
                                    if (currentTab == 0) Icons.Filled.Home else Icons.Outlined.Home,
                                    contentDescription = tabHomeLabel,
                                    modifier = Modifier.size(spacing.iconLg)
                                )
                            },
                            label = {
                                AutoFitSingleLineText(
                                    text = tabHomeLabel,
                                    fontWeight = if (currentTab == 0) FontWeight.Bold else FontWeight.Normal,
                                    maxFontSize = navLabelMaxSp,
                                    minFontSize = 7.5.sp
                                )
                            },
                            modifier = Modifier.testTag("tab_home_item")
                        )

                        // Tab 1: OT List
                        val tabOtLabel = stringResource(R.string.tab_ot_list)
                        NavigationBarItem(
                            selected = currentTab == 1,
                            onClick = {
                                showQuickOtDialog = false
                                editingRecordId = null
                                editingRecordDate = null
                                showMissingOtDialog = false
                                showMissingSalaryDialog = false
                                showPieceDialog = false
                                showTargetDialog = false
                                currentTab = 1
                            },
                            icon = {
                                Icon(
                                    if (currentTab == 1) Icons.Filled.AccessTimeFilled else Icons.Outlined.AccessTime,
                                    contentDescription = tabOtLabel,
                                    modifier = Modifier.size(spacing.iconLg)
                                )
                            },
                            label = {
                                AutoFitSingleLineText(
                                    text = tabOtLabel,
                                    fontWeight = if (currentTab == 1) FontWeight.Bold else FontWeight.Normal,
                                    maxFontSize = navLabelMaxSp,
                                    minFontSize = 7.5.sp
                                )
                            },
                            modifier = Modifier.testTag("tab_ot_list_item")
                        )

                        // Tab 2: Piece Rate & Slip
                        val tabPieceLabel = stringResource(R.string.tab_piece_rate)
                        NavigationBarItem(
                            selected = currentTab == 2,
                            onClick = {
                                showQuickOtDialog = false
                                editingRecordId = null
                                editingRecordDate = null
                                showMissingOtDialog = false
                                showMissingSalaryDialog = false
                                showPieceDialog = false
                                showTargetDialog = false
                                currentTab = 2
                            },
                            icon = {
                                Icon(
                                    if (currentTab == 2) Icons.AutoMirrored.Filled.ReceiptLong else Icons.AutoMirrored.Outlined.ReceiptLong,
                                    contentDescription = tabPieceLabel,
                                    modifier = Modifier.size(spacing.iconLg)
                                )
                            },
                            label = {
                                AutoFitSingleLineText(
                                    text = tabPieceLabel,
                                    fontWeight = if (currentTab == 2) FontWeight.Bold else FontWeight.Normal,
                                    maxFontSize = navLabelMaxSp,
                                    minFontSize = 7.5.sp
                                )
                            },
                            modifier = Modifier.testTag("tab_piece_item")
                        )

                        // Tab 3: Info ("তথ্য")
                        val tabInfoLabel = stringResource(R.string.tab_info)
                        NavigationBarItem(
                            selected = currentTab == SalaryOnboardingPolicy.INFO_TAB_INDEX,
                            onClick = {
                                showQuickOtDialog = false
                                editingRecordId = null
                                editingRecordDate = null
                                showMissingOtDialog = false
                                showMissingSalaryDialog = false
                                showPieceDialog = false
                                showTargetDialog = false
                                currentTab = SalaryOnboardingPolicy.INFO_TAB_INDEX
                            },
                            icon = {
                                Icon(
                                    if (currentTab == SalaryOnboardingPolicy.INFO_TAB_INDEX) Icons.Filled.Info else Icons.Outlined.Info,
                                    contentDescription = tabInfoLabel,
                                    modifier = Modifier.size(spacing.iconLg)
                                )
                            },
                            label = {
                                AutoFitSingleLineText(
                                    text = tabInfoLabel,
                                    fontWeight = if (currentTab == SalaryOnboardingPolicy.INFO_TAB_INDEX) FontWeight.Bold else FontWeight.Normal,
                                    maxFontSize = navLabelMaxSp,
                                    minFontSize = 7.5.sp
                                )
                            },
                            modifier = Modifier.testTag("tab_info_item")
                        )

                        // Tab 4: Profile & Settings
                        val tabProfileLabel = stringResource(R.string.tab_profile)
                        NavigationBarItem(
                            selected = currentTab == SalaryOnboardingPolicy.PROFILE_TAB_INDEX,
                            onClick = {
                                showQuickOtDialog = false
                                editingRecordId = null
                                editingRecordDate = null
                                showMissingOtDialog = false
                                showMissingSalaryDialog = false
                                showPieceDialog = false
                                showTargetDialog = false
                                currentTab = SalaryOnboardingPolicy.PROFILE_TAB_INDEX
                            },
                            icon = {
                                Icon(
                                    if (currentTab == SalaryOnboardingPolicy.PROFILE_TAB_INDEX) Icons.Filled.Person else Icons.Outlined.Person,
                                    contentDescription = tabProfileLabel,
                                    modifier = Modifier.size(spacing.iconLg)
                                )
                            },
                            label = {
                                AutoFitSingleLineText(
                                    text = tabProfileLabel,
                                    fontWeight = if (currentTab == SalaryOnboardingPolicy.PROFILE_TAB_INDEX) FontWeight.Bold else FontWeight.Normal,
                                    maxFontSize = navLabelMaxSp,
                                    minFontSize = 7.5.sp
                                )
                            },
                                modifier = Modifier.testTag("tab_profile_item")
                                )
                            }
                        }
                    }
                }
            }
        ) { innerPadding ->
            Surface(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .consumeWindowInsets(innerPadding),
                color = MaterialTheme.colorScheme.background
            ) {
                if (!isAppReady) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.background)
                            .testTag("app_initial_loading_screen"),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(
                            color = MaterialTheme.colorScheme.primary,
                            strokeWidth = 3.5.dp,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("app_initial_loading_indicator")
                        )
                    }
                } else {
                    Box(modifier = Modifier.fillMaxSize()) {
                        when (currentTab) {
                            0 -> HomeScreen(
                                selectedMonth = selectedMonth,
                                summary = summary,
                                profile = profile,
                                recentRecords = otRecords,
                                deductions = deductions,
                                effectiveLang = effectiveLangTag,
                                selectedSettingTag = selectedSettingTag,
                                onPreviousMonth = { viewModel.previousMonth() },
                                onNextMonth = { viewModel.nextMonth() },
                                onOpenLanguagePicker = { showLanguagePicker = true },
                                onQuickAddOtClick = {
                                    editingRecordId = null
                                    val currentCalYm = SimpleDateFormat("yyyy-MM", Locale.US).format(Date())
                                    editingRecordDate = if (selectedMonth < currentCalYm) {
                                        MonthLockPolicy.getDefaultDateForMonth(selectedMonth)
                                    } else null
                                    showQuickOtDialog = true
                                },
                                onAddDeduction = { type, date, amount, desc ->
                                    viewModel.addDeduction(type, date, amount, desc)
                                },
                                onDeleteDeduction = { record ->
                                    viewModel.moveDeductionToTrash(record)
                                },
                                onEditTargetClick = { showTargetDialog = true },
                                onRecordClick = { rec ->
                                    editingRecordId = rec.id
                                    editingRecordDate = null
                                    showQuickOtDialog = true
                                },
                                onViewAllClick = { currentTab = 1 },
                                onSetMonthLock = { locked -> viewModel.setMonthLockStatus(selectedMonth, locked) },
                                onModalSheetVisibilityChanged = { isHomeSheetOpen = it },
                                onOpenGlobalSearch = { showGlobalSearch = true },
                                annualEarnedLeave = annualEarnedLeave,
                                onOpenServiceBenefit = {
                                    infoRequestedWorkspace = InfoHubWorkspace.SLIP_AND_SERVICE
                                    infoRequestedLawTopicId = null
                                    infoRequestedSlipSubTab = 1
                                    infoNavTriggerId += 1
                                    currentTab = 3
                                }
                            )

                            1 -> OtListScreen(
                                selectedMonth = selectedMonth,
                                records = otRecords,
                                hourlyRate = summary.hourlyOtRate,
                                dailyAbsentRate = summary.dailyAbsentRate,
                                attendanceBonus = summary.attendanceBonus,
                                isBonusCancelled = summary.isBonusCancelledDueToAbsent || summary.isBonusCancelledDueToLeave,
                                isLocked = summary.isLocked,
                                lang = effectiveLangTag,
                                onPreviousMonth = { viewModel.previousMonth() },
                                onNextMonth = { viewModel.nextMonth() },
                                onAddClick = {
                                    editingRecordId = null
                                    val currentCalYm = SimpleDateFormat("yyyy-MM", Locale.US).format(Date())
                                    editingRecordDate = if (selectedMonth < currentCalYm) {
                                        MonthLockPolicy.getDefaultDateForMonth(selectedMonth)
                                    } else null
                                    showQuickOtDialog = true
                                },
                                onEditClick = { rec ->
                                    editingRecordId = rec.id
                                    editingRecordDate = null
                                    showQuickOtDialog = true
                                },
                                onDeleteClick = { id ->
                                    otRecords.find { it.id == id }?.let { rec ->
                                        viewModel.moveOtToTrash(rec)
                                    } ?: viewModel.deleteOvertime(id)
                                },
                                onSetMonthLock = { locked -> viewModel.setMonthLockStatus(selectedMonth, locked) },
                                onAddForDate = { clickedDate ->
                                    editingRecordId = null
                                    editingRecordDate = clickedDate
                                    showQuickOtDialog = true
                                }
                            )

                            2 -> PieceRateScreen(
                                selectedMonth = selectedMonth,
                                pieceRecords = pieceRecords,
                                profile = profile,
                                summary = summary,
                                lang = effectiveLangTag,
                                onAddPieceClick = { showPieceDialog = true },
                                onDeletePieceClick = { id ->
                                    pieceRecords.find { it.id == id }?.let { rec ->
                                        viewModel.movePieceToTrash(rec)
                                    } ?: viewModel.deletePieceRate(id)
                                },
                                onSetMonthLock = { locked -> viewModel.setMonthLockStatus(selectedMonth, locked) },
                                requestedSubTab = pieceRequestedSubTab,
                                requestedSubTabTriggerId = pieceRequestedSubTabTriggerId,
                                onConsumeRequestedSubTab = { pieceRequestedSubTab = null },
                                otRecords = otRecords,
                                deductions = deductions,
                                allOtRecords = allOtRecords,
                                allPieceRecords = allPieceRecords,
                                allDeductions = allDeductions,
                                allMonthSettings = allMonthSettings,
                                festivalBonusesByMonth = festivalBonusesByMonth,
                                onSaveFestivalBonus = { viewModel.saveFestivalBonus(it) },
                                onRemoveFestivalBonus = { viewModel.removeFestivalBonus(it) },
                                onSelectMonth = { viewModel.setYearMonth(it) },
                                onOpenShareCard = {
                                    shareCardInitialPeriod = ShareCardPeriod.MONTHLY
                                    showShareCardSheet = true
                                }
                            )

                            3 -> InfoHubScreen(
                                profile = effectiveMonthProfile,
                                summary = summary,
                                effectiveLang = effectiveLangTag,
                                earnedLeaveSummary = annualEarnedLeave,
                                requestedWorkspace = infoRequestedWorkspace,
                                requestedLawTopicId = infoRequestedLawTopicId,
                                requestedSlipSubTab = infoRequestedSlipSubTab,
                                navigationTriggerId = infoNavTriggerId,
                                onConsumeNavigation = {
                                    infoRequestedWorkspace = null
                                    infoRequestedLawTopicId = null
                                    infoRequestedSlipSubTab = null
                                }
                            )

                            4 -> ProfileScreen(
                                profile = profile,
                                effectiveLang = effectiveLangTag,
                                selectedSettingTag = selectedSettingTag,
                                currentUser = currentUser,
                                isAuthLoading = isAuthLoading,
                                isSigningOut = isSigningOut,
                                syncDiagnostics = syncDiagnostics,
                                isEffectiveSalaryConfigured = isSalaryConfigured,
                                hasDismissedModeGuide = hasDismissedModeGuide,
                                onDismissModeGuide = { viewModel.markModeGuideDismissed() },
                                onSignInWithGoogle = {
                                    activity?.let { act ->
                                        viewModel.signInWithGoogle(act) { err ->
                                            AppToastManager.showError(err, isLong = true)
                                        }
                                    }
                                },
                                onSignOut = { onResult ->
                                    viewModel.signOut { success, msg ->
                                        onResult(success, msg)
                                        if (success) {
                                            AppToastManager.showSuccess(msg, isLong = true)
                                        } else {
                                            AppToastManager.showError(msg, isLong = true)
                                        }
                                    }
                                },
                                onSaveProfile = { updated -> viewModel.updateProfile(updated) },
                                onOpenLanguagePicker = { showLanguagePicker = true },
                                trashItems = trashItems,
                                onRestoreTrash = { viewModel.restoreTrashItem(it) },
                                onDeleteTrashPermanently = { viewModel.deleteTrashItemPermanently(it) },
                                onClearAllTrash = { viewModel.clearAllTrash() },
                                onDeleteAllData = { onResult ->
                                    viewModel.deleteAllData { success ->
                                        onResult(success)
                                        val lctx = LanguageManager.getLocalizedContext(context, latestEffectiveLang)
                                        val msg = if (success) {
                                            lctx.getString(R.string.delete_all_success_toast)
                                        } else {
                                            lctx.getString(R.string.delete_all_failed_toast)
                                        }
                                        if (success) {
                                            AppToastManager.showSuccess(msg, isLong = true)
                                        } else {
                                            AppToastManager.showError(msg, isLong = true)
                                        }
                                    }
                                },
                                highlightField = pendingProfileHighlightField,
                                highlightTriggerId = profileHighlightTriggerId,
                                onConsumeHighlight = { pendingProfileHighlightField = null },
                                onModalSheetVisibilityChanged = { isProfileSheetOpen = it },
                                navigationAction = profileNavAction,
                                navigationTriggerId = profileNavTriggerId,
                                onConsumeNavigationAction = { profileNavAction = null },
                                onStealthTestCover = { isStealthSessionUnlocked = false }
                            )
                        }

                        // Missing Salary Onboarding Guide In-Screen Panel (Above bottomBar so AdmobBanner stays active)
                        AnimatedVisibility(
                            visible = showMissingSalaryDialog && !isSalaryConfigured && currentUpdate == null && pendingConsentUser == null,
                            enter = fadeIn(tween(220)) + scaleIn(initialScale = 0.94f, animationSpec = tween(220)),
                            exit = fadeOut(tween(160)) + scaleOut(targetScale = 0.95f, animationSpec = tween(160))
                        ) {
                            SalarySetupGuideDialog(
                                lang = effectiveLangTag,
                                onDismiss = { showMissingSalaryDialog = false },
                                onStartSetup = {
                                    showMissingSalaryDialog = false
                                    hasCheckedMissingSalaryThisSession = true
                                    pendingProfileHighlightField = "SALARY"
                                    profileHighlightTriggerId += 1
                                    currentTab = SalaryOnboardingPolicy.PROFILE_TAB_INDEX
                                }
                            )
                        }

                        // Missing Overtime Entry Reminder In-Screen Panel (Strictly suppressed when salary not configured)
                        if (showMissingOtDialog && !showQuickOtDialog && !showMissingSalaryDialog && isSalaryConfigured) {
                            MissingOtReminderDialog(
                                missingDates = missingOtDates,
                                lang = effectiveLangTag,
                                onDismiss = { showMissingOtDialog = false },
                                onAddOtForDate = { targetDate ->
                                    showMissingOtDialog = false
                                    editingRecordId = null
                                    editingRecordDate = targetDate
                                    showQuickOtDialog = true
                                }
                            )
                        }

                        // Quick/Edit OT In-Screen Sheet
                        if (showQuickOtDialog) {
                            QuickOtEntryDialog(
                                initialRecord = recordToEdit,
                                existingRecords = allOtRecords.ifEmpty { otRecords },
                                hourlyRate = summary.hourlyOtRate,
                                profile = effectiveMonthProfile,
                                lang = effectiveLangTag,
                                onDismiss = {
                                    showQuickOtDialog = false
                                    editingRecordId = null
                                    editingRecordDate = null
                                },
                                onNavigateToProfile = { targetField ->
                                    showQuickOtDialog = false
                                    editingRecordId = null
                                    editingRecordDate = null
                                    pendingProfileHighlightField = targetField
                                    profileHighlightTriggerId += 1
                                    currentTab = SalaryOnboardingPolicy.PROFILE_TAB_INDEX
                                },
                                onSave = { date, hours, nightBill, tiffinBill, isHoliday, shiftType, note ->
                                    viewModel.addOrUpdateOvertime(
                                        id = recordToEdit?.id ?: 0,
                                        date = date,
                                        otHours = hours,
                                        hasNightBill = nightBill,
                                        hasTiffinBill = tiffinBill,
                                        isHoliday = isHoliday,
                                        shiftType = shiftType,
                                        note = note
                                    )
                                    showQuickOtDialog = false
                                    editingRecordId = null
                                    editingRecordDate = null
                                }
                            )
                        }

                        // Add Piece Work In-Screen Sheet
                        if (showPieceDialog) {
                            AddPieceRateDialog(
                                lang = effectiveLangTag,
                                defaultDate = MonthLockPolicy.getDefaultDateForMonth(selectedMonth),
                                onDismiss = { showPieceDialog = false },
                                onSave = { item, count, rate, date, note ->
                                    viewModel.addPieceRate(
                                        itemName = item,
                                        pieceCount = count,
                                        ratePerPiece = rate,
                                        date = date,
                                        note = note
                                    )
                                    showPieceDialog = false
                                }
                            )
                        }

                        // Monthly Target In-Screen Sheet
                        if (showTargetDialog) {
                            TargetGoalDialog(
                                currentTarget = summary.targetHours,
                                lang = effectiveLangTag,
                                hourlyRate = summary.hourlyOtRate,
                                currentTotalEarnings = summary.totalEstimatedEarnings,
                                currentOtHours = summary.totalOtHours,
                                grossSalary = summary.grossSalary,
                                totalDeductions = summary.advanceDeduction + summary.aponBazarDeduction + summary.absentDeduction,
                                isBonusCancelled = summary.isBonusCancelledDueToAbsent || summary.isBonusCancelledDueToLeave,
                                onDismiss = { showTargetDialog = false },
                                onSave = { newTarget ->
                                    viewModel.updateTargetHours(newTarget)
                                    showTargetDialog = false
                                }
                            )
                        }

                        // Android 13-Style Universal Global App Search Overlay
                        AnimatedVisibility(
                            visible = showGlobalSearch,
                            enter = fadeIn(tween(200)) + expandVertically(tween(220)),
                            exit = fadeOut(tween(150)) + shrinkVertically(tween(180))
                        ) {
                            val searchCatalog = remember(
                                context,
                                effectiveLangTag,
                                effectiveMonthProfile,
                                allOtRecords,
                                allPieceRecords,
                                allDeductions,
                                summary.hourlyOtRate
                            ) {
                                GlobalSearchEngine.buildCatalog(
                                    context = context,
                                    effectiveLang = effectiveLangTag,
                                    profile = effectiveMonthProfile,
                                    otRecords = allOtRecords,
                                    pieceRecords = allPieceRecords,
                                    deductions = allDeductions,
                                    hourlyRateFallback = summary.hourlyOtRate
                                )
                            }
                            GlobalSearchOverlay(
                                catalogItems = searchCatalog,
                                effectiveLang = effectiveLangTag,
                                onDismiss = { showGlobalSearch = false },
                                onResultClick = { item ->
                                    showGlobalSearch = false
                                    when (val dest = item.destination) {
                                        is GlobalSearchDestination.OpenTab -> {
                                            dest.yearMonth?.let { viewModel.setYearMonth(it) }
                                            currentTab = dest.tabIndex
                                        }
                                        is GlobalSearchDestination.OpenPieceOrSlipTab -> {
                                            dest.yearMonth?.let { viewModel.setYearMonth(it) }
                                            pieceRequestedSubTab = dest.subTab
                                            pieceRequestedSubTabTriggerId += 1
                                            currentTab = 2
                                        }
                                        is GlobalSearchDestination.OpenInfoWorkspace -> {
                                            infoRequestedWorkspace = dest.workspace
                                            infoRequestedLawTopicId = dest.lawTopicId
                                            infoNavTriggerId += 1
                                            currentTab = SalaryOnboardingPolicy.INFO_TAB_INDEX
                                        }
                                        is GlobalSearchDestination.DialHelpline -> {
                                            launchSafeDialer(context, dest.phoneNumber)
                                        }
                                        is GlobalSearchDestination.OpenLanguagePicker -> {
                                            showLanguagePicker = true
                                        }
                                        is GlobalSearchDestination.OpenEditIdentity -> {
                                            profileNavAction = "EDIT_IDENTITY"
                                            profileNavTriggerId += 1
                                            currentTab = SalaryOnboardingPolicy.PROFILE_TAB_INDEX
                                        }
                                        is GlobalSearchDestination.OpenSalarySetup -> {
                                            pendingProfileHighlightField = dest.highlightField
                                            profileHighlightTriggerId += 1
                                            currentTab = SalaryOnboardingPolicy.PROFILE_TAB_INDEX
                                        }
                                        is GlobalSearchDestination.OpenSettingsHub -> {
                                            profileNavAction = "SETTINGS_HUB"
                                            profileNavTriggerId += 1
                                            currentTab = SalaryOnboardingPolicy.PROFILE_TAB_INDEX
                                        }
                                        is GlobalSearchDestination.OpenTrashBin -> {
                                            profileNavAction = "TRASH_BIN"
                                            profileNavTriggerId += 1
                                            currentTab = SalaryOnboardingPolicy.PROFILE_TAB_INDEX
                                        }
                                        is GlobalSearchDestination.OpenQuickOtAdd -> {
                                            editingRecordId = null
                                            val currentCalYm = SimpleDateFormat("yyyy-MM", Locale.US).format(Date())
                                            editingRecordDate = if (selectedMonth < currentCalYm) {
                                                MonthLockPolicy.getDefaultDateForMonth(selectedMonth)
                                            } else null
                                            showQuickOtDialog = true
                                        }
                                        is GlobalSearchDestination.EditOtRecord -> {
                                            viewModel.setYearMonth(dest.yearMonth)
                                            currentTab = 1
                                            editingRecordId = dest.recordId
                                            editingRecordDate = null
                                            showQuickOtDialog = true
                                        }
                                        is GlobalSearchDestination.OpenTargetGoal -> {
                                            showTargetDialog = true
                                        }
                                        is GlobalSearchDestination.OpenAddPieceWork -> {
                                            currentTab = 2
                                            pieceRequestedSubTab = 0
                                            pieceRequestedSubTabTriggerId += 1
                                            showPieceDialog = true
                                        }
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
        }

        // Language Selection Bottom Sheet (System Default + EN/BN/HI/TA/AR)
        if (showLanguagePicker) {
            LanguagePickerBottomSheet(
                selectedSettingTag = selectedSettingTag,
                onSelectLanguage = { tag -> viewModel.setLanguage(tag) },
                onDismiss = { showLanguagePicker = false }
            )
        }

        if (showShareCardSheet) {
            ShareSummaryCardBottomSheet(
                initialPeriod = shareCardInitialPeriod,
                selectedMonth = selectedMonth,
                profile = effectiveMonthProfile,
                summary = summary,
                otRecords = otRecords,
                pieceRecords = pieceRecords,
                deductions = deductions,
                langTag = effectiveLangTag,
                onDismiss = { showShareCardSheet = false }
            )
        }

        // Google Sign-In Privacy Consent Dialog
        val pendingUser = pendingConsentUser
        if (pendingUser != null) {
            InitialPrivacyConsentDialog(
                titleText = stringResource(R.string.privacy_consent_title),
                confirmButtonText = stringResource(R.string.privacy_consent_confirm_signin),
                dismissButtonText = stringResource(R.string.privacy_consent_decline_offline),
                onAgree = {
                    viewModel.confirmPrivacyConsent(pendingUser)
                },
                onDecline = {
                    viewModel.declinePrivacyConsent()
                },
                onViewFullPolicy = {
                    val privacyUrl = "https://mahmudappsofficial-072.github.io/overtime-tracker-privacy-policy/"
                    try {
                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(privacyUrl))
                        context.startActivity(intent)
                    } catch (e: Exception) {
                        Log.w("MainActivity", "Unable to open privacy policy link: ${e.message}")
                    }
                }
            )
        }

        // Optional / Flexible Update Dialog
        if (currentUpdate != null && !currentUpdate.isForceUpdate) {
            ForceUpdateDialog(
                updateInfo = currentUpdate,
                lang = effectiveLangTag,
                onDismissOptional = {
                    AppUpdateChecker.snoozeOptionalUpdate(context, currentUpdate.latestVersionCode)
                    appUpdateInfo = null
                }
            )
        }
    }
}
