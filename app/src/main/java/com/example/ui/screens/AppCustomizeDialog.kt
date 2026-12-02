package com.example.ui.screens

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.components.AutoFitSingleLineText
import com.example.util.AppCustomizeManager
import com.example.util.LanguageManager
import com.example.util.OtListDisplayMode
import com.example.util.ResponsiveUtils

@Composable
fun AppCustomizeDialog(
    currentMode: OtListDisplayMode,
    effectiveLang: String,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val localizedCtx = remember(context, effectiveLang) {
        LanguageManager.getLocalizedContext(context, effectiveLang)
    }
    val spacing = ResponsiveUtils.rememberAppSpacing()
    var selectedMode by remember(currentMode) { mutableStateOf(currentMode) }

    BackHandler {
        onDismiss()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.52f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            )
            .padding(horizontal = spacing.sheetBodyH, vertical = spacing.sheetBodyV)
            .testTag("app_customize_dialog"),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            shadowElevation = 12.dp,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 520.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(spacing.cardPadding),
                verticalArrangement = Arrangement.spacedBy(spacing.rowGapMd)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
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
                            modifier = Modifier.size(40.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.Tune,
                                    contentDescription = stringResource(R.string.settings_app_customize_title),
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(spacing.rowGapMd))
                        Column(modifier = Modifier.weight(1f)) {
                            AutoFitSingleLineText(
                                text = stringResource(R.string.settings_app_customize_title),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                maxFontSize = spacing.adaptiveSp(18f, 16.5f, 15f),
                                minFontSize = 11.sp
                            )
                        }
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

                Text(
                    text = stringResource(R.string.app_customize_dialog_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    lineHeight = 18.sp
                )

                Text(
                    text = stringResource(R.string.app_customize_ot_section),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )

                AppCustomizeOptionCard(
                    icon = Icons.AutoMirrored.Filled.ViewList,
                    title = stringResource(R.string.ot_view_list),
                    description = stringResource(R.string.app_customize_list_desc),
                    badgeText = stringResource(R.string.app_customize_default_badge),
                    selected = selectedMode == OtListDisplayMode.LIST,
                    onClick = { selectedMode = OtListDisplayMode.LIST },
                    testTag = "app_customize_option_list"
                )

                AppCustomizeOptionCard(
                    icon = Icons.Default.CalendarMonth,
                    title = stringResource(R.string.ot_view_calendar),
                    description = stringResource(R.string.app_customize_calendar_desc),
                    badgeText = null,
                    selected = selectedMode == OtListDisplayMode.CALENDAR,
                    onClick = { selectedMode = OtListDisplayMode.CALENDAR },
                    testTag = "app_customize_option_calendar"
                )

                Spacer(modifier = Modifier.height(spacing.rowGapSm))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(spacing.rowGapMd)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(spacing.cardRadius),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = spacing.minTouchTarget)
                            .testTag("app_customize_cancel_btn")
                    ) {
                        AutoFitSingleLineText(
                            text = stringResource(R.string.cancel),
                            maxFontSize = spacing.adaptiveSp(14.5f, 13.5f, 12f),
                            minFontSize = 10.sp
                        )
                    }
                    Button(
                        onClick = {
                            AppCustomizeManager.setOtDisplayMode(context, selectedMode)
                            val modeLabel = if (selectedMode == OtListDisplayMode.CALENDAR) {
                                localizedCtx.getString(R.string.ot_view_calendar)
                            } else {
                                localizedCtx.getString(R.string.ot_view_list)
                            }
                            Toast.makeText(
                                context,
                                localizedCtx.getString(R.string.app_customize_saved_toast_fmt, modeLabel),
                                Toast.LENGTH_SHORT
                            ).show()
                            onDismiss()
                        },
                        shape = RoundedCornerShape(spacing.cardRadius),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = spacing.minTouchTarget)
                            .testTag("app_customize_save_btn")
                    ) {
                        AutoFitSingleLineText(
                            text = stringResource(R.string.save),
                            fontWeight = FontWeight.SemiBold,
                            maxFontSize = spacing.adaptiveSp(14.5f, 13.5f, 12f),
                            minFontSize = 10.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AppCustomizeOptionCard(
    icon: ImageVector,
    title: String,
    description: String,
    badgeText: String?,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    val spacing = ResponsiveUtils.rememberAppSpacing()
    val containerColor = if (selected) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
    } else {
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
    }
    val borderColor = if (selected) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = containerColor,
        border = BorderStroke(if (selected) 1.5.dp else 1.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = CircleShape,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                modifier = Modifier.size(40.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (!badgeText.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer
                        ) {
                            Text(
                                text = badgeText,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    lineHeight = 17.sp
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            RadioButton(
                selected = selected,
                onClick = null
            )
        }
    }
}
