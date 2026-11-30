package com.example.ui.screens

import android.content.Context
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Screenshot
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.ui.components.AutoFitSingleLineText
import com.example.ui.theme.SuccessGreen
import com.example.util.LanguageManager
import com.example.util.PrivacySecurityConfig
import com.example.util.PrivacySecurityManager
import com.example.util.ResponsiveUtils
import com.example.util.SecretCodeHasher
import com.example.util.SecurityAnswerHasher
import com.example.util.SecurityQuestionPreset
import com.example.util.StealthCoverType

fun resolveSecurityQuestionLabel(
    localizedCtx: Context,
    preset: SecurityQuestionPreset,
    customQuestion: String = ""
): String = when (preset) {
    SecurityQuestionPreset.MOTHERS_NICKNAME -> localizedCtx.getString(R.string.privacy_q_mother_nickname)
    SecurityQuestionPreset.BIRTH_YEAR -> localizedCtx.getString(R.string.privacy_q_birth_year)
    SecurityQuestionPreset.HOME_DISTRICT -> localizedCtx.getString(R.string.privacy_q_home_district)
    SecurityQuestionPreset.FAVORITE_FOOD -> localizedCtx.getString(R.string.privacy_q_favorite_food)
    SecurityQuestionPreset.CUSTOM -> customQuestion.trim().ifBlank {
        localizedCtx.getString(R.string.privacy_q_custom)
    }
}

fun resolveConfiguredSecurityQuestionText(
    localizedCtx: Context,
    config: PrivacySecurityConfig
): String = resolveSecurityQuestionLabel(
    localizedCtx = localizedCtx,
    preset = SecurityQuestionPreset.fromCode(config.securityQuestionCode),
    customQuestion = config.customSecurityQuestion
)

@Composable
fun PrivacySecurityDialog(
    effectiveLang: String,
    onTestCover: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val localizedCtx = remember(context, effectiveLang) {
        LanguageManager.getLocalizedContext(context, effectiveLang)
    }
    val spacing = ResponsiveUtils.rememberAppSpacing()
    val initialConfig = remember { PrivacySecurityManager.getConfig(context) }
    val config by PrivacySecurityManager.configFlow.collectAsStateWithLifecycle(initialValue = initialConfig)

    var showCodeEditor by remember { mutableStateOf(!config.hasConfiguredCode) }
    var codeInput by remember { mutableStateOf("") }
    var codeConfirmInput by remember { mutableStateOf("") }
    var codeErrorMsg by remember { mutableStateOf<String?>(null) }
    var showDigits by remember { mutableStateOf(false) }

    var showRecoveryEditor by remember { mutableStateOf(!config.hasConfiguredRecoveryQuestion) }
    var selectedPreset by remember(config.securityQuestionCode) {
        mutableStateOf(SecurityQuestionPreset.fromCode(config.securityQuestionCode))
    }
    var customQuestionInput by remember(config.customSecurityQuestion) {
        mutableStateOf(config.customSecurityQuestion)
    }
    var answerInput by remember { mutableStateOf("") }
    var recoveryErrorMsg by remember { mutableStateOf<String?>(null) }

    BackHandler {
        onDismiss()
    }

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {}
            )
            .testTag("privacy_security_dialog"),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top Bar
            Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 2.dp) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = spacing.sheetHeaderH, vertical = spacing.sheetHeaderV),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.size(spacing.avatarSize)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.Shield,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(spacing.iconMd)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(spacing.rowGapMd))
                        AutoFitSingleLineText(
                            text = stringResource(R.string.privacy_security_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxFontSize = spacing.adaptiveSp(18f, 16f, 14.5f),
                            minFontSize = 11.sp
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = stringResource(R.string.close)
                        )
                    }
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = spacing.sheetBodyH, vertical = spacing.sheetBodyV)
                    .imePadding(),
                verticalArrangement = Arrangement.spacedBy(spacing.sectionGap)
            ) {
                // Master Switch Card
                Card(
                    shape = RoundedCornerShape(spacing.cardRadius),
                    colors = CardDefaults.cardColors(
                        containerColor = if (config.isEnabled) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                        } else {
                            MaterialTheme.colorScheme.surface
                        }
                    ),
                    border = if (config.isEnabled) {
                        BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f))
                    } else null,
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(spacing.cardPadding),
                        verticalArrangement = Arrangement.spacedBy(spacing.rowGapMd)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = spacing.minTouchTarget),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = spacing.rowGapMd)
                            ) {
                                Text(
                                    text = stringResource(R.string.privacy_master_switch_label),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Switch(
                                checked = config.isEnabled,
                                onCheckedChange = { wantEnable ->
                                    if (wantEnable) {
                                        if (!config.canEnableSafely) {
                                            if (!config.hasConfiguredCode) {
                                                showCodeEditor = true
                                                codeErrorMsg = localizedCtx.getString(R.string.privacy_turn_on_need_code)
                                            }
                                            if (!config.hasConfiguredRecoveryQuestion) {
                                                showRecoveryEditor = true
                                                recoveryErrorMsg = localizedCtx.getString(R.string.privacy_turn_on_need_code)
                                            }
                                            Toast.makeText(
                                                context,
                                                localizedCtx.getString(R.string.privacy_turn_on_need_code),
                                                Toast.LENGTH_LONG
                                            ).show()
                                        } else {
                                            PrivacySecurityManager.saveConfig(
                                                context,
                                                config.copy(isEnabled = true)
                                            )
                                            Toast.makeText(
                                                context,
                                                localizedCtx.getString(R.string.privacy_enabled_toast),
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    } else {
                                        PrivacySecurityManager.saveConfig(
                                            context,
                                            config.copy(isEnabled = false)
                                        )
                                        Toast.makeText(
                                            context,
                                            localizedCtx.getString(R.string.privacy_disabled_toast),
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                },
                                modifier = Modifier.testTag("privacy_master_switch")
                            )
                        }

                        Text(
                            text = stringResource(R.string.privacy_security_dialog_desc),
                            style = MaterialTheme.typography.bodySmall,
                            lineHeight = 18.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Cover Disguise Selector
                Text(
                    text = stringResource(R.string.privacy_cover_type_title),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = spacing.badgeH)
                )

                Card(
                    shape = RoundedCornerShape(spacing.cardRadius),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        CoverTypeOptionRow(
                            icon = Icons.Default.Calculate,
                            title = stringResource(R.string.privacy_cover_calc),
                            subtitle = stringResource(R.string.privacy_cover_calc_sub),
                            selected = config.coverType == StealthCoverType.CALCULATOR,
                            testTag = "privacy_cover_calc_option",
                            onClick = {
                                PrivacySecurityManager.saveConfig(
                                    context,
                                    config.copy(coverType = StealthCoverType.CALCULATOR)
                                )
                            }
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                        CoverTypeOptionRow(
                            icon = Icons.Default.AccountBalanceWallet,
                            title = stringResource(R.string.privacy_cover_ledger),
                            subtitle = stringResource(R.string.privacy_cover_ledger_sub),
                            selected = config.coverType == StealthCoverType.EXPENSE_LEDGER,
                            testTag = "privacy_cover_ledger_option",
                            onClick = {
                                PrivacySecurityManager.saveConfig(
                                    context,
                                    config.copy(coverType = StealthCoverType.EXPENSE_LEDGER)
                                )
                            }
                        )
                    }
                }

                // Secret Unlock Code Card
                Text(
                    text = stringResource(R.string.privacy_secret_code_title),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = spacing.badgeH)
                )

                Card(
                    shape = RoundedCornerShape(spacing.cardRadius),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(spacing.cardPadding),
                        verticalArrangement = Arrangement.spacedBy(spacing.rowGapMd)
                    ) {
                        if (config.hasConfiguredCode) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(spacing.rowGapSm)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    tint = SuccessGreen,
                                    modifier = Modifier.size(spacing.iconMd)
                                )
                                Text(
                                    text = stringResource(R.string.privacy_secret_code_configured),
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = SuccessGreen,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        if (config.hasConfiguredCode && !showCodeEditor) {
                            OutlinedButton(
                                onClick = {
                                    codeInput = ""
                                    codeConfirmInput = ""
                                    codeErrorMsg = null
                                    showCodeEditor = true
                                },
                                shape = RoundedCornerShape(spacing.subCardRadius),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = spacing.minTouchTarget)
                                    .testTag("privacy_change_code_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Lock,
                                    contentDescription = null,
                                    modifier = Modifier.size(spacing.iconMd)
                                )
                                Spacer(modifier = Modifier.width(spacing.rowGapSm))
                                Text(stringResource(R.string.privacy_change_code_btn))
                            }
                        }

                        AnimatedVisibility(visible = showCodeEditor || !config.hasConfiguredCode) {
                            Column(verticalArrangement = Arrangement.spacedBy(spacing.rowGapMd)) {
                                val visualTransform = if (showDigits) {
                                    VisualTransformation.None
                                } else {
                                    PasswordVisualTransformation()
                                }
                                OutlinedTextField(
                                    value = codeInput,
                                    onValueChange = { raw ->
                                        val digitsOnly = SecretCodeHasher.normalizeDigits(raw)
                                            .filter { it.isDigit() }
                                            .take(6)
                                        codeInput = digitsOnly
                                        codeErrorMsg = null
                                    },
                                    label = { Text(stringResource(R.string.privacy_secret_code_hint)) },
                                    singleLine = true,
                                    visualTransformation = visualTransform,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                                    trailingIcon = {
                                        IconButton(onClick = { showDigits = !showDigits }) {
                                            Icon(
                                                imageVector = if (showDigits) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                                contentDescription = null
                                            )
                                        }
                                    },
                                    shape = RoundedCornerShape(spacing.subCardRadius),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("privacy_code_input")
                                )

                                OutlinedTextField(
                                    value = codeConfirmInput,
                                    onValueChange = { raw ->
                                        val digitsOnly = SecretCodeHasher.normalizeDigits(raw)
                                            .filter { it.isDigit() }
                                            .take(6)
                                        codeConfirmInput = digitsOnly
                                        codeErrorMsg = null
                                    },
                                    label = { Text(stringResource(R.string.privacy_secret_code_confirm_hint)) },
                                    singleLine = true,
                                    visualTransformation = visualTransform,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                                    shape = RoundedCornerShape(spacing.subCardRadius),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("privacy_code_confirm_input")
                                )

                                if (!codeErrorMsg.isNullOrBlank()) {
                                    Text(
                                        text = codeErrorMsg!!,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                }

                                Button(
                                    onClick = {
                                        val cleanCode = SecretCodeHasher.normalizeDigits(codeInput)
                                        val cleanConfirm = SecretCodeHasher.normalizeDigits(codeConfirmInput)
                                        when {
                                            !SecretCodeHasher.isValidCodeFormat(cleanCode) -> {
                                                codeErrorMsg = localizedCtx.getString(R.string.privacy_secret_code_invalid)
                                            }
                                            cleanCode != cleanConfirm -> {
                                                codeErrorMsg = localizedCtx.getString(R.string.privacy_secret_code_mismatch)
                                            }
                                            else -> {
                                                val hash = SecretCodeHasher.hashCode(cleanCode)
                                                PrivacySecurityManager.saveConfig(
                                                    context,
                                                    config.copy(secretCodeHash = hash)
                                                )
                                                codeInput = ""
                                                codeConfirmInput = ""
                                                codeErrorMsg = null
                                                showCodeEditor = false
                                                Toast.makeText(
                                                    context,
                                                    localizedCtx.getString(R.string.privacy_secret_code_saved),
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                            }
                                        }
                                    },
                                    shape = RoundedCornerShape(spacing.subCardRadius),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = spacing.minTouchTarget)
                                        .testTag("privacy_save_code_btn")
                                ) {
                                    Text(
                                        text = stringResource(R.string.privacy_save_code_btn),
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }
                }

                // Backup Recovery Security Question Card (Zero-Data-Loss Protection)
                Text(
                    text = stringResource(R.string.privacy_recovery_title),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = spacing.badgeH)
                )

                Card(
                    shape = RoundedCornerShape(spacing.cardRadius),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(spacing.cardPadding),
                        verticalArrangement = Arrangement.spacedBy(spacing.rowGapMd)
                    ) {
                        if (config.hasConfiguredRecoveryQuestion) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(spacing.rowGapSm)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    tint = SuccessGreen,
                                    modifier = Modifier.size(spacing.iconMd)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(R.string.privacy_recovery_configured),
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = SuccessGreen
                                    )
                                    Text(
                                        text = resolveConfiguredSecurityQuestionText(localizedCtx, config),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        if (config.hasConfiguredRecoveryQuestion && !showRecoveryEditor) {
                            OutlinedButton(
                                onClick = {
                                    answerInput = ""
                                    recoveryErrorMsg = null
                                    showRecoveryEditor = true
                                },
                                shape = RoundedCornerShape(spacing.subCardRadius),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = spacing.minTouchTarget)
                                    .testTag("privacy_change_recovery_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Key,
                                    contentDescription = null,
                                    modifier = Modifier.size(spacing.iconMd)
                                )
                                Spacer(modifier = Modifier.width(spacing.rowGapSm))
                                Text(stringResource(R.string.privacy_recovery_change_btn))
                            }
                        }

                        AnimatedVisibility(visible = showRecoveryEditor || !config.hasConfiguredRecoveryQuestion) {
                            Column(verticalArrangement = Arrangement.spacedBy(spacing.rowGapSm)) {
                                Text(
                                    text = stringResource(R.string.privacy_recovery_question_label),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )

                                SecurityQuestionPreset.entries.forEach { preset ->
                                    val isSelected = selectedPreset == preset
                                    val label = when (preset) {
                                        SecurityQuestionPreset.MOTHERS_NICKNAME -> stringResource(R.string.privacy_q_mother_nickname)
                                        SecurityQuestionPreset.BIRTH_YEAR -> stringResource(R.string.privacy_q_birth_year)
                                        SecurityQuestionPreset.HOME_DISTRICT -> stringResource(R.string.privacy_q_home_district)
                                        SecurityQuestionPreset.FAVORITE_FOOD -> stringResource(R.string.privacy_q_favorite_food)
                                        SecurityQuestionPreset.CUSTOM -> stringResource(R.string.privacy_q_custom)
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(spacing.subCardRadius),
                                        color = if (isSelected) {
                                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                                        } else {
                                            MaterialTheme.colorScheme.surfaceContainerLow
                                        },
                                        border = if (isSelected) {
                                            BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f))
                                        } else null,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 48.dp)
                                            .clickable {
                                                selectedPreset = preset
                                                recoveryErrorMsg = null
                                            }
                                            .testTag("privacy_preset_${preset.code.lowercase()}")
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = spacing.rowGapMd, vertical = spacing.rowGapSm),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(spacing.rowGapSm)
                                        ) {
                                            RadioButton(
                                                selected = isSelected,
                                                onClick = {
                                                    selectedPreset = preset
                                                    recoveryErrorMsg = null
                                                }
                                            )
                                            Text(
                                                text = label,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                    }
                                }

                                AnimatedVisibility(visible = selectedPreset == SecurityQuestionPreset.CUSTOM) {
                                    OutlinedTextField(
                                        value = customQuestionInput,
                                        onValueChange = {
                                            customQuestionInput = it
                                            recoveryErrorMsg = null
                                        },
                                        label = { Text(stringResource(R.string.privacy_custom_question_hint)) },
                                        singleLine = true,
                                        shape = RoundedCornerShape(spacing.subCardRadius),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(top = spacing.rowGapSm)
                                            .testTag("privacy_custom_question_input")
                                    )
                                }

                                Spacer(modifier = Modifier.height(spacing.rowGapSm))

                                OutlinedTextField(
                                    value = answerInput,
                                    onValueChange = {
                                        answerInput = it
                                        recoveryErrorMsg = null
                                    },
                                    label = { Text(stringResource(R.string.privacy_answer_hint)) },
                                    singleLine = true,
                                    shape = RoundedCornerShape(spacing.subCardRadius),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("privacy_answer_input")
                                )

                                if (!recoveryErrorMsg.isNullOrBlank()) {
                                    Text(
                                        text = recoveryErrorMsg!!,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                }

                                Button(
                                    onClick = {
                                        when {
                                            selectedPreset == SecurityQuestionPreset.CUSTOM && customQuestionInput.trim().isBlank() -> {
                                                recoveryErrorMsg = localizedCtx.getString(R.string.privacy_custom_q_invalid)
                                            }
                                            !SecurityAnswerHasher.isValidAnswer(answerInput) -> {
                                                recoveryErrorMsg = localizedCtx.getString(R.string.privacy_answer_invalid)
                                            }
                                            else -> {
                                                val ansHash = SecurityAnswerHasher.hashAnswer(answerInput)
                                                PrivacySecurityManager.saveConfig(
                                                    context,
                                                    config.copy(
                                                        securityQuestionCode = selectedPreset.code,
                                                        customSecurityQuestion = if (selectedPreset == SecurityQuestionPreset.CUSTOM) {
                                                            customQuestionInput.trim()
                                                        } else {
                                                            ""
                                                        },
                                                        securityAnswerHash = ansHash
                                                    )
                                                )
                                                answerInput = ""
                                                recoveryErrorMsg = null
                                                showRecoveryEditor = false
                                                Toast.makeText(
                                                    context,
                                                    localizedCtx.getString(R.string.privacy_recovery_saved),
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                            }
                                        }
                                    },
                                    shape = RoundedCornerShape(spacing.subCardRadius),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = spacing.minTouchTarget)
                                        .testTag("privacy_save_recovery_btn")
                                ) {
                                    Text(
                                        text = stringResource(R.string.privacy_save_recovery_btn),
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }
                }

                // Protection Toggles (Safe Auto-Switch in Recents + Neutral Notifications)
                Card(
                    shape = RoundedCornerShape(spacing.cardRadius),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        PrivacyToggleRow(
                            icon = Icons.Default.Screenshot,
                            title = stringResource(R.string.privacy_recents_toggle),
                            subtitle = stringResource(R.string.privacy_recents_sub),
                            checked = config.autoSwitchCoverInRecents,
                            testTag = "privacy_recents_switch",
                            onCheckedChange = { checked ->
                                PrivacySecurityManager.saveConfig(
                                    context,
                                    config.copy(autoSwitchCoverInRecents = checked)
                                )
                            }
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                        PrivacyToggleRow(
                            icon = Icons.Default.NotificationsOff,
                            title = stringResource(R.string.privacy_notif_toggle),
                            subtitle = stringResource(R.string.privacy_notif_sub),
                            checked = config.neutralNotifications,
                            testTag = "privacy_notif_switch",
                            onCheckedChange = { checked ->
                                PrivacySecurityManager.saveConfig(
                                    context,
                                    config.copy(neutralNotifications = checked)
                                )
                            }
                        )
                    }
                }

                // How to Recover Tip Card
                Surface(
                    shape = RoundedCornerShape(spacing.subCardRadius),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(spacing.cardPadding),
                        horizontalArrangement = Arrangement.spacedBy(spacing.rowGapSm),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            imageVector = Icons.Default.HelpOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(spacing.iconMd)
                        )
                        Text(
                            text = stringResource(R.string.privacy_recovery_how_to_tip),
                            style = MaterialTheme.typography.bodySmall,
                            lineHeight = 18.sp,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // Test Cover Now button (visible & enabled when turned ON)
                if (config.isEnabled) {
                    FilledTonalButton(
                        onClick = {
                            onDismiss()
                            onTestCover()
                        },
                        shape = RoundedCornerShape(spacing.cardRadius),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = spacing.minTouchTarget)
                            .testTag("privacy_test_cover_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.VisibilityOff,
                            contentDescription = null,
                            modifier = Modifier.size(spacing.iconMd)
                        )
                        Spacer(modifier = Modifier.width(spacing.rowGapSm))
                        Text(
                            text = stringResource(R.string.privacy_preview_cover_btn),
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            // Sticky Done Footer
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
            Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 2.dp) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = spacing.sheetFooterH, vertical = spacing.sheetFooterV)
                ) {
                    Button(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(spacing.cardRadius),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = spacing.minTouchTarget)
                    ) {
                        AutoFitSingleLineText(
                            text = stringResource(R.string.done),
                            fontWeight = FontWeight.SemiBold,
                            maxFontSize = spacing.adaptiveSp(15.5f, 14f, 13f),
                            minFontSize = 10.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CoverTypeOptionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    val spacing = ResponsiveUtils.rememberAppSpacing()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = spacing.minTouchTarget)
            .clickable(onClick = onClick)
            .padding(spacing.listItemPadding)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .weight(1f)
                .padding(end = spacing.rowGapMd)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(spacing.iconMd)
            )
            Spacer(modifier = Modifier.width(spacing.rowGapMd))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    lineHeight = 15.sp
                )
            }
        }
        RadioButton(
            selected = selected,
            onClick = onClick
        )
    }
}

@Composable
private fun PrivacyToggleRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    testTag: String,
    onCheckedChange: (Boolean) -> Unit
) {
    val spacing = ResponsiveUtils.rememberAppSpacing()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = spacing.minTouchTarget)
            .clickable { onCheckedChange(!checked) }
            .padding(spacing.listItemPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .weight(1f)
                .padding(end = spacing.rowGapMd)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(spacing.iconMd)
            )
            Spacer(modifier = Modifier.width(spacing.rowGapMd))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    lineHeight = 15.sp
                )
            }
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}
