package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.BuildConfig
import com.example.R
import com.example.data.model.UserProfile
import com.example.ui.components.AutoFitSingleLineText
import com.example.ui.theme.SuccessGreen
import com.example.util.AppCustomizeManager
import com.example.util.AppToastManager
import com.example.util.CloudSyncDiagnosticState
import com.example.util.LaborLawCalculator
import com.example.util.LanguageManager
import com.example.util.OtEntryInputMode
import com.example.util.OtListDisplayMode
import com.example.util.PrivacySecurityManager
import com.example.util.StealthCoverType
import com.example.util.SyncFailureCategory
import com.google.firebase.auth.FirebaseUser

@Composable
fun SettingsSheet(
    profile: UserProfile,
    effectiveLang: String,
    selectedSettingTag: String,
    currentUser: FirebaseUser?,
    isAuthLoading: Boolean,
    isSigningOut: Boolean,
    isOnline: Boolean,
    syncDiagnostics: CloudSyncDiagnosticState = CloudSyncDiagnosticState(),
    trashCount: Int,
    hasBlockingDialogOpen: Boolean,
    onOpenLanguagePicker: () -> Unit,
    onSignInWithGoogle: () -> Unit,
    onRequestSignOut: () -> Unit,
    onOpenTrash: () -> Unit,
    onRequestDeleteAll: () -> Unit,
    onTestStealthCover: () -> Unit = {},
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val localizedCtx = remember(context, effectiveLang) {
        LanguageManager.getLocalizedContext(context, effectiveLang)
    }
    val initialPrivacyConfig = remember { PrivacySecurityManager.getConfig(context) }
    val privacyConfig by PrivacySecurityManager.configFlow.collectAsStateWithLifecycle(initialValue = initialPrivacyConfig)
    val initialOtDisplayMode = remember { AppCustomizeManager.getOtDisplayMode(context) }
    val otDisplayMode by AppCustomizeManager.otDisplayModeFlow.collectAsStateWithLifecycle(initialValue = initialOtDisplayMode)
    val initialOtEntryInputMode = remember { AppCustomizeManager.getOtEntryInputMode(context) }
    val otEntryInputMode by AppCustomizeManager.otEntryInputModeFlow.collectAsStateWithLifecycle(initialValue = initialOtEntryInputMode)
    var showPrivacySecurityDialog by remember { mutableStateOf(false) }
    var showAppCustomizeScreen by remember { mutableStateOf(false) }

    BackHandler(enabled = !hasBlockingDialogOpen && !showPrivacySecurityDialog && !showAppCustomizeScreen) {
        onDismiss()
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            modifier = Modifier
                .fillMaxSize()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
                .testTag("settings_sheet"),
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.safeDrawing,
            topBar = {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 1.dp
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp)
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Image(
                                    painter = painterResource(id = R.drawable.ic_app_logo),
                                    contentDescription = stringResource(R.string.cd_app_logo),
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(CircleShape)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                AutoFitSingleLineText(
                                    text = stringResource(R.string.cd_settings),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    maxFontSize = 15.5.sp,
                                    minFontSize = 11.5.sp,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            IconButton(
                                onClick = onDismiss,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("settings_close_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = stringResource(R.string.close),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        HorizontalDivider(
                            thickness = 0.6.dp,
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                        )
                    }
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.TopCenter
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 600.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // 1. General Section
                    val currentLangDisplay = if (selectedSettingTag == LanguageManager.SYSTEM_TAG) {
                        "${stringResource(R.string.system_default_title)} (${LanguageManager.getDisplayName(LanguageManager.SYSTEM_TAG, effectiveLang)})"
                    } else {
                        LanguageManager.getDisplayName(effectiveLang, effectiveLang)
                    }
                    val otModeLabel = if (otDisplayMode == OtListDisplayMode.CALENDAR) {
                        stringResource(R.string.ot_view_calendar)
                    } else {
                        stringResource(R.string.ot_view_list)
                    }
                    val entryModeLabel = if (otEntryInputMode == OtEntryInputMode.PUNCH_TIME) {
                        stringResource(R.string.ot_mode_punch_time)
                    } else {
                        stringResource(R.string.ot_mode_quick_hours)
                    }

                    SettingsSectionBlock(title = stringResource(R.string.settings_general_section)) {
                        SettingsActionRow(
                            icon = Icons.Default.Language,
                            iconTint = MaterialTheme.colorScheme.primary,
                            title = stringResource(R.string.app_language_label),
                            subtitle = stringResource(R.string.current_language_fmt, currentLangDisplay),
                            onClick = onOpenLanguagePicker,
                            testTag = "settings_language_row"
                        )
                        SettingsRowDivider()
                        SettingsActionRow(
                            icon = Icons.Default.Tune,
                            iconTint = MaterialTheme.colorScheme.primary,
                            title = stringResource(R.string.settings_app_customize_title),
                            subtitle = stringResource(R.string.settings_app_customize_sub_fmt, otModeLabel, entryModeLabel),
                            onClick = { showAppCustomizeScreen = true },
                            testTag = "settings_app_customize_row"
                        )
                    }

                    // 2. Privacy & Security Section
                    val coverLabel = when (privacyConfig.coverType) {
                        StealthCoverType.CALCULATOR -> stringResource(R.string.app_name_calc)
                        StealthCoverType.EXPENSE_LEDGER -> stringResource(R.string.app_name_ledger)
                    }
                    val statusSubtitle = if (privacyConfig.isEnabled) {
                        stringResource(R.string.privacy_security_status_on_fmt, coverLabel)
                    } else {
                        stringResource(R.string.privacy_security_status_off)
                    }

                    SettingsSectionBlock(title = stringResource(R.string.settings_security_reminders_section)) {
                        SettingsActionRow(
                            icon = Icons.Default.Shield,
                            iconTint = if (privacyConfig.isEnabled) SuccessGreen else MaterialTheme.colorScheme.primary,
                            title = stringResource(R.string.privacy_security_title),
                            subtitle = statusSubtitle,
                            badgeText = if (privacyConfig.isEnabled) "ON" else null,
                            badgeContainerColor = SuccessGreen,
                            badgeContentColor = Color.White,
                            onClick = { showPrivacySecurityDialog = true },
                            testTag = "settings_privacy_security_row"
                        )
                    }

                    // 3. Data, Support & Legal Section
                    SettingsSectionBlock(title = stringResource(R.string.settings_data_support_section)) {
                        SettingsActionRow(
                            icon = Icons.Default.DeleteSweep,
                            iconTint = MaterialTheme.colorScheme.error,
                            title = stringResource(R.string.trash_bin_title),
                            subtitle = stringResource(R.string.trash_bin_subtitle),
                            badgeText = if (trashCount > 0) stringResource(R.string.items_count_fmt, trashCount) else null,
                            onClick = onOpenTrash
                        )
                        SettingsRowDivider()
                        SettingsActionRow(
                            icon = Icons.Default.SupportAgent,
                            iconTint = SuccessGreen,
                            title = stringResource(R.string.whatsapp_support_btn),
                            onClick = {
                                val whatsappUrl = "https://wa.me/8801988697470"
                                try {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(whatsappUrl)))
                                } catch (_: Exception) {
                                    AppToastManager.showError(
                                        localizedCtx.getString(R.string.whatsapp_error_fmt, whatsappUrl),
                                        isLong = true
                                    )
                                }
                            },
                            testTag = "whatsapp_help_button"
                        )
                        SettingsRowDivider()
                        SettingsActionRow(
                            icon = Icons.Default.Security,
                            iconTint = MaterialTheme.colorScheme.primary,
                            title = stringResource(R.string.view_privacy_policy),
                            onClick = {
                                val privacyUrl = "https://mahmudappsofficial-072.github.io/overtime-tracker-privacy-policy/"
                                try {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(privacyUrl)))
                                } catch (_: Exception) {
                                    AppToastManager.showError(localizedCtx.getString(R.string.browser_open_error))
                                }
                            },
                            testTag = "privacy_policy_button"
                        )
                    }

                    // 4. Danger Zone (Isolated cleanly from Account)
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        SettingsSectionHeader(
                            title = stringResource(R.string.settings_danger_zone_section),
                            color = MaterialTheme.colorScheme.error
                        )
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.2f),
                            border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Box(modifier = Modifier.padding(10.dp)) {
                                OutlinedButton(
                                    onClick = onRequestDeleteAll,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("delete_all_data_button"),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                                    border = BorderStroke(0.9.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.55f)),
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.DeleteForever,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(17.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    AutoFitSingleLineText(
                                        text = stringResource(R.string.delete_all_data_btn),
                                        color = MaterialTheme.colorScheme.error,
                                        fontWeight = FontWeight.Bold,
                                        maxFontSize = 13.sp,
                                        minFontSize = 9.5.sp
                                    )
                                }
                            }
                        }
                    }

                    // 5. Account Section (Positioned right above Version Name & Code)
                    SettingsSectionBlock(
                        title = stringResource(R.string.settings_account_backup_section),
                        modifier = Modifier.testTag("settings_account_section")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 11.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (currentUser == null) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(9.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                                        modifier = Modifier.size(34.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Default.AccountCircle,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        AutoFitSingleLineText(
                                            text = stringResource(R.string.google_account_title),
                                            fontWeight = FontWeight.SemiBold,
                                            style = MaterialTheme.typography.bodyMedium,
                                            maxFontSize = 13.sp,
                                            minFontSize = 10.sp
                                        )
                                        Text(
                                            text = stringResource(R.string.sign_in_sync_subtitle),
                                            fontSize = 11.sp,
                                            lineHeight = 14.5.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(0.9.dp, Color(0xFFDADCE0)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .testTag("settings_google_signin_button")
                                        .clickable(enabled = !isAuthLoading) { onSignInWithGoogle() }
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center
                                    ) {
                                        if (isAuthLoading) {
                                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                            Spacer(modifier = Modifier.width(8.dp))
                                            AutoFitSingleLineText(
                                                text = stringResource(R.string.signing_in_label),
                                                maxFontSize = 13.sp,
                                                minFontSize = 10.sp,
                                                fontWeight = FontWeight.Medium
                                            )
                                        } else {
                                            Box(
                                                modifier = Modifier
                                                    .size(20.dp)
                                                    .background(Color(0xFF4285F4), CircleShape),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text("G", color = Color.White, fontWeight = FontWeight.Black, fontSize = 10.5.sp)
                                            }
                                            Spacer(modifier = Modifier.width(8.dp))
                                            AutoFitSingleLineText(
                                                text = stringResource(R.string.sign_in_with_google),
                                                maxFontSize = 13.sp,
                                                minFontSize = 10.sp,
                                                fontWeight = FontWeight.Medium
                                            )
                                        }
                                    }
                                }
                            } else {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(end = 8.dp)
                                    ) {
                                        if (!currentUser.photoUrl?.toString().isNullOrBlank()) {
                                            AsyncImage(
                                                model = currentUser.photoUrl,
                                                contentDescription = stringResource(R.string.cd_profile_photo),
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier
                                                    .size(34.dp)
                                                    .clip(CircleShape)
                                            )
                                        } else {
                                            Surface(
                                                shape = CircleShape,
                                                color = MaterialTheme.colorScheme.primaryContainer,
                                                modifier = Modifier.size(34.dp)
                                            ) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Text(
                                                        text = (currentUser.displayName?.take(1) ?: "U").uppercase(),
                                                        fontWeight = FontWeight.Bold,
                                                        fontSize = 13.sp,
                                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                                    )
                                                }
                                            }
                                        }
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(1.dp)
                                        ) {
                                            AutoFitSingleLineText(
                                                text = currentUser.displayName ?: stringResource(R.string.google_user_fallback),
                                                fontWeight = FontWeight.Bold,
                                                style = MaterialTheme.typography.bodyMedium,
                                                maxFontSize = 13.sp,
                                                minFontSize = 10.sp
                                            )
                                            AutoFitSingleLineText(
                                                text = currentUser.email ?: "",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxFontSize = 11.sp,
                                                minFontSize = 9.sp
                                            )
                                        }
                                    }
                                    TextButton(
                                        onClick = { if (!isSigningOut) onRequestSignOut() },
                                        enabled = !isSigningOut,
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("sign_out_button")
                                    ) {
                                        if (!isOnline) {
                                            Icon(
                                                imageVector = Icons.Default.WifiOff,
                                                contentDescription = stringResource(R.string.cd_offline),
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                        }
                                        AutoFitSingleLineText(
                                            text = stringResource(R.string.sign_out_btn),
                                            color = if (isOnline) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                            fontWeight = FontWeight.SemiBold,
                                            maxFontSize = 12.5.sp,
                                            minFontSize = 9.5.sp
                                        )
                                    }
                                }

                                HorizontalDivider(
                                    thickness = 0.6.dp,
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                                )

                                val syncDateStr = LanguageManager.formatSyncTimestamp(
                                    context,
                                    profile.lastCloudSyncTime,
                                    effectiveLang
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(end = 8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.CloudDone,
                                            contentDescription = null,
                                            tint = SuccessGreen,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        AutoFitSingleLineText(
                                            text = stringResource(R.string.auto_cloud_sync_title),
                                            fontWeight = FontWeight.Medium,
                                            style = MaterialTheme.typography.bodySmall,
                                            maxFontSize = 11.5.sp,
                                            minFontSize = 9.sp
                                        )
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = if (profile.lastCloudSyncTime > 0L) SuccessGreen.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant
                                    ) {
                                        AutoFitSingleLineText(
                                            text = syncDateStr,
                                            maxFontSize = 10.sp,
                                            minFontSize = 8.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (profile.lastCloudSyncTime > 0L) SuccessGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                        )
                                    }
                                }

                                if (syncDiagnostics.isSyncing) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("settings_sync_in_progress_row"),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(14.dp),
                                            strokeWidth = 1.8.dp
                                        )
                                        Text(
                                            text = stringResource(R.string.sync_in_progress_label),
                                            style = MaterialTheme.typography.bodySmall,
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.primary,
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                } else if (syncDiagnostics.pendingCount > 0) {
                                    val pendingCountText = if (LanguageManager.isBengaliDigits(effectiveLang)) {
                                        LaborLawCalculator.toBengaliDigits(syncDiagnostics.pendingCount.toString())
                                    } else {
                                        syncDiagnostics.pendingCount.toString()
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.55f),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("settings_sync_pending_row")
                                    ) {
                                        Text(
                                            text = stringResource(R.string.sync_pending_count_fmt, pendingCountText),
                                            style = MaterialTheme.typography.bodySmall,
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                                            fontWeight = FontWeight.Medium,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                        )
                                    }
                                }

                                if (syncDiagnostics.lastFailureCategory != SyncFailureCategory.NONE &&
                                    syncDiagnostics.lastErrorDetail.isNotBlank()
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.72f),
                                        border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f)),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("settings_sync_error_banner")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalAlignment = Alignment.Top
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.ErrorOutline,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.error,
                                                modifier = Modifier
                                                    .padding(top = 1.dp)
                                                    .size(16.dp)
                                            )
                                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                Text(
                                                    text = stringResource(R.string.sync_diag_banner_title),
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.onErrorContainer
                                                )
                                                Text(
                                                    text = syncDiagnostics.lastErrorDetail,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    fontSize = 11.sp,
                                                    lineHeight = 14.5.sp,
                                                    color = MaterialTheme.colorScheme.onErrorContainer
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    val isBnDigits = LanguageManager.isBengaliDigits(effectiveLang)
                    val versionNameText = if (isBnDigits) {
                        LaborLawCalculator.toBengaliDigits(BuildConfig.VERSION_NAME)
                    } else {
                        BuildConfig.VERSION_NAME
                    }
                    val versionCodeText = if (isBnDigits) {
                        LaborLawCalculator.toBengaliDigits(BuildConfig.VERSION_CODE.toString())
                    } else {
                        BuildConfig.VERSION_CODE.toString()
                    }
                    val versionLabel = stringResource(
                        R.string.settings_app_version_fmt,
                        versionNameText,
                        versionCodeText
                    )
                    Text(
                        text = versionLabel,
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .testTag("settings_app_version_text")
                    )
                }
            }
        }

        if (showPrivacySecurityDialog) {
            PrivacySecurityDialog(
                effectiveLang = effectiveLang,
                onTestCover = {
                    showPrivacySecurityDialog = false
                    onDismiss()
                    onTestStealthCover()
                },
                onDismiss = { showPrivacySecurityDialog = false }
            )
        }

        if (showAppCustomizeScreen) {
            AppCustomizeScreen(
                effectiveLang = effectiveLang,
                onBack = { showAppCustomizeScreen = false }
            )
        }
    }
}

@Composable
private fun SettingsSectionHeader(
    title: String,
    color: Color = MaterialTheme.colorScheme.primary
) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelMedium,
        fontSize = 11.5.sp,
        fontWeight = FontWeight.SemiBold,
        color = color,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(horizontal = 4.dp)
    )
}

@Composable
private fun SettingsSectionBlock(
    title: String,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        SettingsSectionHeader(title = title)
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
            tonalElevation = 1.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                content()
            }
        }
    }
}

@Composable
private fun SettingsRowDivider() {
    HorizontalDivider(
        thickness = 0.6.dp,
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
        modifier = Modifier.padding(start = 52.dp, end = 12.dp)
    )
}

@Composable
private fun SettingsActionRow(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    subtitle: String? = null,
    badgeText: String? = null,
    badgeContainerColor: Color = MaterialTheme.colorScheme.error,
    badgeContentColor: Color = MaterialTheme.colorScheme.onError,
    testTag: String? = null,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 54.dp)
            .let { if (testTag != null) it.testTag(testTag) else it }
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .weight(1f)
                .padding(end = 8.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(9.dp),
                color = iconTint.copy(alpha = 0.12f),
                modifier = Modifier.size(32.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = iconTint,
                        modifier = Modifier.size(17.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(1.5.dp)
            ) {
                AutoFitSingleLineText(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxFontSize = 13.sp,
                    minFontSize = 10.sp
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        fontSize = 11.sp,
                        lineHeight = 14.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (!badgeText.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(5.dp),
                    color = badgeContainerColor
                ) {
                    AutoFitSingleLineText(
                        text = badgeText,
                        color = badgeContentColor,
                        maxFontSize = 9.5.sp,
                        minFontSize = 8.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.5.dp)
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                modifier = Modifier.size(18.dp)
            )
        }
    }
}
