package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EventAvailable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.util.EarnedLeaveSummary
import com.example.util.LaborLawCalculator
import com.example.util.ResponsiveUtils

@Composable
fun EarnedLeaveCompactCard(
    summary: EarnedLeaveSummary,
    isBnDigits: Boolean,
    modifier: Modifier = Modifier,
    cardTestTag: String = "earned_leave_compact_card",
    onOpenServiceBenefit: (() -> Unit)? = null
) {
    val spacing = ResponsiveUtils.rememberAppSpacing()
    var showBreakdownDialog by remember { mutableStateOf(false) }

    val formattedYear = remember(summary.year, isBnDigits) {
        if (isBnDigits) LaborLawCalculator.toBengaliDigits(summary.year) else summary.year
    }
    val earnedDaysStr = remember(summary.earnedLeaveDays, isBnDigits) {
        LaborLawCalculator.formatNumber(summary.earnedLeaveDays.toDouble(), isBnDigits, 0)
    }
    val presentDaysStr = remember(summary.presentDays, isBnDigits) {
        LaborLawCalculator.formatNumber(summary.presentDays.toDouble(), isBnDigits, 0)
    }
    val remainingDaysStr = remember(summary.daysUntilNextLeave, isBnDigits) {
        LaborLawCalculator.formatNumber(summary.daysUntilNextLeave.toDouble(), isBnDigits, 0)
    }
    val progressDaysStr = remember(summary.progressDaysInCycle, isBnDigits) {
        LaborLawCalculator.formatNumber(summary.progressDaysInCycle.toDouble(), isBnDigits, 0)
    }
    val cycleGoalStr = remember(summary.daysPerEarnedLeave, isBnDigits) {
        LaborLawCalculator.formatNumber(summary.daysPerEarnedLeave.toDouble(), isBnDigits, 0)
    }

    val targetFraction = (summary.progressDaysInCycle.toFloat() / summary.daysPerEarnedLeave.coerceAtLeast(1))
        .coerceIn(0f, 1f)
    val animatedProgress by animateFloatAsState(
        targetValue = targetFraction,
        animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing),
        label = "earned_leave_cycle_progress"
    )

    val hasEarned = summary.earnedLeaveDays > 0
    val badgeBg = if (hasEarned) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceVariant
    }
    val badgeFg = if (hasEarned) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        shape = RoundedCornerShape(spacing.cardRadius),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        shadowElevation = 1.dp,
        border = BorderStroke(
            width = 1.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
        ),
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(spacing.cardRadius))
            .clickable { showBreakdownDialog = true }
            .testTag(cardTestTag)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = spacing.cardPadding, vertical = spacing.subCardPadding),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .background(
                                color = MaterialTheme.colorScheme.primaryContainer,
                                shape = RoundedCornerShape(8.dp)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.EventAvailable,
                            contentDescription = stringResource(R.string.el_card_title_fmt, formattedYear),
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                    AutoFitSingleLineText(
                        text = stringResource(R.string.el_card_title_fmt, formattedYear),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxFontSize = spacing.adaptiveSp(14.5f, 13f, 12f),
                        minFontSize = 10.sp
                    )
                }

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = badgeBg
                ) {
                    AutoFitSingleLineText(
                        text = stringResource(R.string.el_card_earned_badge_fmt, earnedDaysStr),
                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                        fontWeight = FontWeight.Bold,
                        color = badgeFg,
                        maxFontSize = spacing.adaptiveSp(12.5f, 11.5f, 10.5f),
                        minFontSize = 9.sp,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                AutoFitSingleLineText(
                    text = stringResource(R.string.el_card_present_days_fmt, presentDaysStr),
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxFontSize = spacing.adaptiveSp(12f, 11f, 10f),
                    minFontSize = 8.5.sp,
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp)
                )
                AutoFitSingleLineText(
                    text = stringResource(R.string.el_card_next_leave_fmt, remainingDaysStr),
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                    maxFontSize = spacing.adaptiveSp(12f, 11f, 10f),
                    minFontSize = 8.5.sp
                )
            }

            LinearProgressIndicator(
                progress = { animatedProgress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp)),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                strokeCap = StrokeCap.Round
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.el_card_cycle_progress_fmt, progressDaysStr, cycleGoalStr),
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = stringResource(R.string.el_card_law_rule_short),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }

    if (showBreakdownDialog) {
        EarnedLeaveBreakdownDialog(
            summary = summary,
            isBnDigits = isBnDigits,
            formattedYear = formattedYear,
            earnedDaysStr = earnedDaysStr,
            presentDaysStr = presentDaysStr,
            remainingDaysStr = remainingDaysStr,
            onDismiss = { showBreakdownDialog = false },
            onOpenServiceBenefit = onOpenServiceBenefit?.let { action ->
                {
                    showBreakdownDialog = false
                    action()
                }
            }
        )
    }
}

@Composable
private fun EarnedLeaveBreakdownDialog(
    summary: EarnedLeaveSummary,
    isBnDigits: Boolean,
    formattedYear: String,
    earnedDaysStr: String,
    presentDaysStr: String,
    remainingDaysStr: String,
    onDismiss: () -> Unit,
    onOpenServiceBenefit: (() -> Unit)?
) {
    val regularStr = LaborLawCalculator.formatNumber(summary.regularAndShiftDays.toDouble(), isBnDigits, 0)
    val holidayWorkedStr = LaborLawCalculator.formatNumber(summary.holidayWorkedDays.toDouble(), isBnDigits, 0)
    val holidayZeroStr = LaborLawCalculator.formatNumber(summary.holidayZeroOtDays.toDouble(), isBnDigits, 0)
    val absentStr = LaborLawCalculator.formatNumber(summary.absentDays.toDouble(), isBnDigits, 0)
    val leaveOffStr = LaborLawCalculator.formatNumber((summary.leaveDays + summary.weeklyOffDays).toDouble(), isBnDigits, 0)

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("earned_leave_breakdown_dialog"),
        title = {
            Text(
                text = stringResource(R.string.el_dialog_title_fmt, formattedYear),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.el_dialog_earned_summary_fmt, earnedDaysStr, presentDaysStr),
                            style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = stringResource(R.string.el_card_next_leave_fmt, remainingDaysStr),
                            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                        )
                    }
                }

                BreakdownRow(
                    label = stringResource(R.string.el_dialog_row_regular_shifts),
                    value = stringResource(R.string.el_days_value_fmt, regularStr)
                )
                BreakdownRow(
                    label = stringResource(R.string.el_dialog_row_holiday_worked),
                    value = stringResource(R.string.el_days_value_fmt, holidayWorkedStr)
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                BreakdownRow(
                    label = stringResource(R.string.el_dialog_row_holiday_zero_ot),
                    value = stringResource(R.string.el_days_value_fmt, holidayZeroStr),
                    isMuted = true
                )
                BreakdownRow(
                    label = stringResource(R.string.el_dialog_row_absent),
                    value = stringResource(R.string.el_days_value_fmt, absentStr),
                    isMuted = true
                )
                BreakdownRow(
                    label = stringResource(R.string.el_dialog_row_leave_off),
                    value = stringResource(R.string.el_days_value_fmt, leaveOffStr),
                    isMuted = true
                )

                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = stringResource(R.string.el_dialog_law_note, formattedYear),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            if (onOpenServiceBenefit != null) {
                TextButton(
                    onClick = onOpenServiceBenefit,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("earned_leave_go_service_btn")
                ) {
                    Text(stringResource(R.string.el_dialog_open_service_benefit))
                }
            } else {
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(stringResource(R.string.close))
                }
            }
        },
        dismissButton = if (onOpenServiceBenefit != null) {
            {
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(stringResource(R.string.close))
                }
            }
        } else null
    )
}

@Composable
private fun BreakdownRow(
    label: String,
    value: String,
    isMuted: Boolean = false
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = if (isMuted) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier
                .weight(1f)
                .padding(end = 8.dp)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
            fontWeight = FontWeight.SemiBold,
            color = if (isMuted) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary
        )
    }
}
