package com.example.ui.screens

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.ui.components.AutoFitSingleLineText
import com.example.util.AppCustomizeManager
import com.example.util.LanguageManager
import com.example.util.OtEntryInputMode
import com.example.util.OtListDisplayMode

@Composable
fun AppCustomizeScreen(
    effectiveLang: String,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val localizedCtx = remember(context, effectiveLang) {
        LanguageManager.getLocalizedContext(context, effectiveLang)
    }

    val initialDisplayMode = remember { AppCustomizeManager.getOtDisplayMode(context) }
    val selectedDisplayMode by AppCustomizeManager.otDisplayModeFlow.collectAsStateWithLifecycle(
        initialValue = initialDisplayMode
    )

    val initialEntryMode = remember { AppCustomizeManager.getOtEntryInputMode(context) }
    val selectedEntryMode by AppCustomizeManager.otEntryInputModeFlow.collectAsStateWithLifecycle(
        initialValue = initialEntryMode
    )

    var activeToast by remember { mutableStateOf<Toast?>(null) }
    fun showInstantToast(label: String) {
        activeToast?.cancel()
        activeToast = Toast.makeText(
            context,
            localizedCtx.getString(R.string.app_customize_instant_saved_fmt, label),
            Toast.LENGTH_SHORT
        ).also { it.show() }
    }

    BackHandler {
        onBack()
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {}
            )
            .testTag("app_customize_screen"),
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
                            .padding(horizontal = 6.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("app_customize_back_btn")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.cd_back),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(2.dp))
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(1.dp)
                        ) {
                            AutoFitSingleLineText(
                                text = stringResource(R.string.settings_app_customize_title),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                maxFontSize = 15.sp,
                                minFontSize = 11.5.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = stringResource(R.string.app_customize_screen_subtitle),
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 10.5.sp,
                                lineHeight = 13.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                            modifier = Modifier.padding(end = 8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Tune,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .padding(6.dp)
                                    .size(16.dp)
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
                // Section 1: OT Ledger View Mode (List / Calendar)
                CustomizeSectionCard(
                    icon = Icons.AutoMirrored.Filled.ViewList,
                    title = stringResource(R.string.app_customize_ot_section)
                ) {
                    CustomizeOptionRow(
                        icon = Icons.AutoMirrored.Filled.ViewList,
                        title = stringResource(R.string.ot_view_list),
                        subtitle = stringResource(R.string.app_customize_list_desc),
                        badgeText = stringResource(R.string.app_customize_default_badge),
                        selected = selectedDisplayMode == OtListDisplayMode.LIST,
                        onClick = {
                            if (selectedDisplayMode != OtListDisplayMode.LIST) {
                                AppCustomizeManager.setOtDisplayMode(context, OtListDisplayMode.LIST)
                                showInstantToast(localizedCtx.getString(R.string.ot_view_list))
                            }
                        },
                        testTag = "app_customize_option_list"
                    )
                    HorizontalDivider(
                        thickness = 0.6.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                        modifier = Modifier.padding(start = 52.dp, end = 12.dp)
                    )
                    CustomizeOptionRow(
                        icon = Icons.Default.CalendarMonth,
                        title = stringResource(R.string.ot_view_calendar),
                        subtitle = stringResource(R.string.app_customize_calendar_desc),
                        badgeText = null,
                        selected = selectedDisplayMode == OtListDisplayMode.CALENDAR,
                        onClick = {
                            if (selectedDisplayMode != OtListDisplayMode.CALENDAR) {
                                AppCustomizeManager.setOtDisplayMode(context, OtListDisplayMode.CALENDAR)
                                showInstantToast(localizedCtx.getString(R.string.ot_view_calendar))
                            }
                        },
                        testTag = "app_customize_option_calendar"
                    )
                }

                // Section 2: OT Entry Input Method (Quick Hours / Punch Time)
                CustomizeSectionCard(
                    icon = Icons.Default.EditNote,
                    title = stringResource(R.string.app_customize_ot_entry_section)
                ) {
                    CustomizeOptionRow(
                        icon = Icons.Default.FlashOn,
                        title = stringResource(R.string.ot_mode_quick_hours),
                        subtitle = stringResource(R.string.app_customize_quick_hours_desc),
                        badgeText = stringResource(R.string.app_customize_default_badge),
                        selected = selectedEntryMode == OtEntryInputMode.QUICK_HOURS,
                        onClick = {
                            if (selectedEntryMode != OtEntryInputMode.QUICK_HOURS) {
                                AppCustomizeManager.setOtEntryInputMode(context, OtEntryInputMode.QUICK_HOURS)
                                showInstantToast(localizedCtx.getString(R.string.ot_mode_quick_hours))
                            }
                        },
                        testTag = "app_customize_entry_quick_hours"
                    )
                    HorizontalDivider(
                        thickness = 0.6.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                        modifier = Modifier.padding(start = 52.dp, end = 12.dp)
                    )
                    CustomizeOptionRow(
                        icon = Icons.Default.AccessTime,
                        title = stringResource(R.string.ot_mode_punch_time),
                        subtitle = stringResource(R.string.app_customize_punch_time_desc),
                        badgeText = null,
                        selected = selectedEntryMode == OtEntryInputMode.PUNCH_TIME,
                        onClick = {
                            if (selectedEntryMode != OtEntryInputMode.PUNCH_TIME) {
                                AppCustomizeManager.setOtEntryInputMode(context, OtEntryInputMode.PUNCH_TIME)
                                showInstantToast(localizedCtx.getString(R.string.ot_mode_punch_time))
                            }
                        },
                        testTag = "app_customize_entry_punch_time"
                    )
                }

                // Subtle Footer Note for Upcoming Sequential Customizations
                Text(
                    text = stringResource(R.string.app_customize_future_note),
                    style = MaterialTheme.typography.labelSmall,
                    fontSize = 10.5.sp,
                    lineHeight = 14.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                )
            }
        }
    }
}

@Composable
private fun CustomizeSectionCard(
    icon: ImageVector,
    title: String,
    content: @Composable () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(horizontal = 4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary
            )
        }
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
private fun CustomizeOptionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    badgeText: String?,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    val rowBg = if (selected) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.24f)
    } else {
        MaterialTheme.colorScheme.surface
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 54.dp)
            .background(rowBg)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 9.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            shape = RoundedCornerShape(9.dp),
            color = if (selected) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
            },
            modifier = Modifier.size(32.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (selected) {
                        MaterialTheme.colorScheme.onPrimary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.size(17.dp)
                )
            }
        }
        Spacer(modifier = Modifier.width(10.dp))
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontSize = 13.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                    color = if (selected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!badgeText.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(5.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.8f)
                    ) {
                        Text(
                            text = badgeText,
                            style = MaterialTheme.typography.labelSmall,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier
                                .clip(RoundedCornerShape(5.dp))
                                .padding(horizontal = 5.dp, vertical = 1.dp)
                        )
                    }
                }
            }
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                fontSize = 11.sp,
                lineHeight = 14.5.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Icon(
            imageVector = if (selected) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
            contentDescription = null,
            tint = if (selected) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.outlineVariant
            },
            modifier = Modifier.size(19.dp)
        )
    }
}
