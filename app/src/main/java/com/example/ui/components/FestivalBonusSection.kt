package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.SuccessGreen
import com.example.util.FestivalBonusBaseType
import com.example.util.FestivalBonusCalculator
import com.example.util.FestivalBonusEntry
import com.example.util.FestivalBonusType
import com.example.util.LaborLawCalculator
import com.example.util.ResponsiveUtils

@Composable
fun FestivalBonusPaySlipCard(
    yearMonth: String,
    existingEntry: FestivalBonusEntry?,
    basicSalary: Double,
    grossSalary: Double,
    isLocked: Boolean,
    isBnDigits: Boolean,
    onLockedAttempt: () -> Unit,
    onSaveBonus: (FestivalBonusEntry) -> Unit,
    onRemoveBonus: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val spacing = ResponsiveUtils.rememberAppSpacing()
    var showEditor by remember { mutableStateOf(false) }

    val calculatedAmount = remember(existingEntry, basicSalary, grossSalary) {
        FestivalBonusCalculator.calculateBonusAmount(
            entry = existingEntry,
            basicSalary = basicSalary,
            grossSalary = grossSalary
        )
    }
    val isActive = existingEntry != null && existingEntry.isEnabled && calculatedAmount > 0.0

    Card(
        shape = RoundedCornerShape(spacing.cardRadius),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        border = BorderStroke(
            width = 1.dp,
            color = if (isActive) SuccessGreen.copy(alpha = 0.45f) else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
        ),
        modifier = modifier
            .fillMaxWidth()
            .testTag("festival_bonus_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(spacing.cardPadding),
            verticalArrangement = Arrangement.spacedBy(spacing.rowGapMd)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (isActive) SuccessGreen.copy(alpha = 0.14f) else MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(38.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.CardGiftcard,
                                contentDescription = stringResource(R.string.festival_bonus_title),
                                tint = if (isActive) SuccessGreen else MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        AutoFitSingleLineText(
                            text = stringResource(R.string.festival_bonus_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            maxFontSize = spacing.adaptiveSp(15f, 13.5f, 12.5f),
                            minFontSize = 10.sp
                        )
                        if (isActive && existingEntry != null) {
                            val typeLabel = festivalTypeLabel(existingEntry.bonusType)
                            val baseLabel = festivalBaseLabel(existingEntry.baseType)
                            val detailStr = if (existingEntry.baseType == FestivalBonusBaseType.CUSTOM) {
                                "$typeLabel • $baseLabel"
                            } else {
                                "$typeLabel • $baseLabel • ${LaborLawCalculator.formatNumber(existingEntry.percentage.toDouble(), isBnDigits, 0)}% (${LaborLawCalculator.formatNumber(existingEntry.serviceMonths.toDouble(), isBnDigits, 0)}/12)"
                            }
                            Text(
                                text = detailStr,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 11.5.sp
                            )
                        } else {
                            Text(
                                text = stringResource(R.string.festival_bonus_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 11.5.sp
                            )
                        }
                    }
                }

                if (isActive) {
                    Surface(
                        shape = RoundedCornerShape(spacing.badgeRadius),
                        color = SuccessGreen.copy(alpha = 0.14f)
                    ) {
                        AutoFitSingleLineText(
                            text = stringResource(R.string.festival_active_badge),
                            maxFontSize = 11.sp,
                            minFontSize = 8.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = SuccessGreen,
                            modifier = Modifier.padding(horizontal = spacing.badgeH, vertical = spacing.badgeV)
                        )
                    }
                }
            }

            if (isActive) {
                Surface(
                    shape = RoundedCornerShape(spacing.subCardRadius),
                    color = SuccessGreen.copy(alpha = 0.08f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = spacing.subCardPadding, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AutoFitSingleLineText(
                            text = stringResource(R.string.pdf_festival_bonus_row),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxFontSize = 13.5.sp,
                            minFontSize = 10.sp,
                            modifier = Modifier.weight(1f)
                        )
                        AutoFitSingleLineText(
                            text = "+ ${LaborLawCalculator.formatCurrency(calculatedAmount, isBnDigits)}",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = SuccessGreen,
                            maxFontSize = 16.sp,
                            minFontSize = 11.sp
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(spacing.gridGap)
            ) {
                OutlinedButton(
                    onClick = {
                        if (isLocked) onLockedAttempt() else showEditor = true
                    },
                    shape = RoundedCornerShape(spacing.subCardRadius),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("festival_bonus_edit_btn")
                ) {
                    Icon(
                        imageVector = if (isActive) Icons.Default.Edit else Icons.Default.Add,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    AutoFitSingleLineText(
                        text = if (isActive) stringResource(R.string.edit) else stringResource(R.string.festival_add_edit_btn),
                        maxFontSize = 13.5.sp,
                        minFontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                if (isActive) {
                    OutlinedButton(
                        onClick = {
                            if (isLocked) onLockedAttempt() else onRemoveBonus(yearMonth)
                        },
                        shape = RoundedCornerShape(spacing.subCardRadius),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("festival_bonus_quick_remove_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = stringResource(R.string.festival_remove_btn),
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }

    if (showEditor) {
        FestivalBonusEditorDialog(
            yearMonth = yearMonth,
            initialEntry = existingEntry,
            basicSalary = basicSalary,
            grossSalary = grossSalary,
            isBnDigits = isBnDigits,
            onDismiss = { showEditor = false },
            onSave = { entry ->
                onSaveBonus(entry)
                showEditor = false
            },
            onRemove = if (existingEntry != null) {
                {
                    onRemoveBonus(yearMonth)
                    showEditor = false
                }
            } else null
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FestivalBonusEditorDialog(
    yearMonth: String,
    initialEntry: FestivalBonusEntry?,
    basicSalary: Double,
    grossSalary: Double,
    isBnDigits: Boolean,
    onDismiss: () -> Unit,
    onSave: (FestivalBonusEntry) -> Unit,
    onRemove: (() -> Unit)? = null
) {
    val spacing = ResponsiveUtils.rememberAppSpacing()
    var bonusType by remember(initialEntry) {
        mutableStateOf(initialEntry?.bonusType ?: FestivalBonusType.EID_UL_FITR)
    }
    var baseType by remember(initialEntry) {
        mutableStateOf(initialEntry?.baseType ?: FestivalBonusBaseType.BASIC)
    }
    var percentage by remember(initialEntry) {
        mutableIntStateOf(initialEntry?.percentage ?: 100)
    }
    var serviceMonths by remember(initialEntry) {
        mutableIntStateOf(initialEntry?.serviceMonths ?: 12)
    }
    var customAmountText by remember(initialEntry) {
        mutableStateOf(
            if ((initialEntry?.customAmount ?: 0.0) > 0.0) {
                initialEntry!!.customAmount.toLong().toString()
            } else ""
        )
    }

    val draftEntry = remember(yearMonth, bonusType, baseType, percentage, serviceMonths, customAmountText) {
        FestivalBonusEntry(
            yearMonth = yearMonth,
            isEnabled = true,
            bonusType = bonusType,
            baseType = baseType,
            percentage = percentage,
            serviceMonths = serviceMonths,
            customAmount = customAmountText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
        )
    }

    val previewAmount = remember(draftEntry, basicSalary, grossSalary) {
        FestivalBonusCalculator.calculateBonusAmount(
            entry = draftEntry,
            basicSalary = basicSalary,
            grossSalary = grossSalary
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(spacing.heroRadius),
        title = {
            AutoFitSingleLineText(
                text = stringResource(R.string.festival_bonus_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                maxFontSize = 17.sp,
                minFontSize = 12.sp
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Festival Type Selector
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FestivalBonusType.entries.forEach { type ->
                        FilterChip(
                            selected = bonusType == type,
                            onClick = { bonusType = type },
                            label = {
                                Text(
                                    text = festivalTypeLabel(type),
                                    fontSize = 12.sp,
                                    fontWeight = if (bonusType == type) FontWeight.Bold else FontWeight.Medium
                                )
                            },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("festival_type_${type.code.lowercase()}")
                        )
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

                // Calculation Base Selector
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FestivalBonusBaseType.entries.forEach { base ->
                        FilterChip(
                            selected = baseType == base,
                            onClick = { baseType = base },
                            label = {
                                Text(
                                    text = festivalBaseLabel(base),
                                    fontSize = 12.sp,
                                    fontWeight = if (baseType == base) FontWeight.Bold else FontWeight.Medium
                                )
                            },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("festival_base_${base.code.lowercase()}")
                        )
                    }
                }

                if (baseType == FestivalBonusBaseType.CUSTOM) {
                    OutlinedTextField(
                        value = customAmountText,
                        onValueChange = { customAmountText = it },
                        label = { Text(stringResource(R.string.festival_custom_amount_label)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("festival_custom_amount_input")
                    )
                } else {
                    // Percentage Presets
                    val pctStr = LaborLawCalculator.formatNumber(percentage.toDouble(), isBnDigits, 0)
                    Text(
                        text = stringResource(R.string.festival_bonus_percent_fmt, pctStr),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(50, 100, 125, 150).forEach { pct ->
                            val selected = percentage == pct
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { percentage = pct }
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    AutoFitSingleLineText(
                                        text = "${LaborLawCalculator.formatNumber(pct.toDouble(), isBnDigits, 0)}%",
                                        color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontWeight = FontWeight.Bold,
                                        maxFontSize = 12.5.sp,
                                        minFontSize = 9.sp
                                    )
                                }
                            }
                        }
                    }

                    // Service Months Stepper (1..12 pro-rata)
                    val tenureStr = LaborLawCalculator.formatNumber(serviceMonths.toDouble(), isBnDigits, 0)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.festival_service_months_fmt, tenureStr),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f)
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = { if (serviceMonths > 1) serviceMonths -= 1 },
                                enabled = serviceMonths > 1,
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(Icons.Default.Remove, contentDescription = null)
                            }
                            Text(
                                text = "$tenureStr / ${LaborLawCalculator.formatNumber(12.0, isBnDigits, 0)}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            IconButton(
                                onClick = { if (serviceMonths < 12) serviceMonths += 1 },
                                enabled = serviceMonths < 12,
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null)
                            }
                        }
                    }
                }

                // Live Preview Result Banner
                Surface(
                    shape = RoundedCornerShape(spacing.subCardRadius),
                    color = SuccessGreen.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, SuccessGreen.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = stringResource(
                            R.string.festival_calculated_bonus_fmt,
                            LaborLawCalculator.formatCurrency(previewAmount, isBnDigits)
                        ),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = SuccessGreen,
                        modifier = Modifier.padding(12.dp)
                    )
                }

                if (onRemove != null) {
                    TextButton(
                        onClick = onRemove,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("festival_remove_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.festival_remove_btn),
                            color = MaterialTheme.colorScheme.error,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(draftEntry) },
                enabled = previewAmount > 0.0,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("festival_save_btn")
            ) {
                Text(stringResource(R.string.festival_save_btn))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}

@Composable
private fun festivalTypeLabel(type: FestivalBonusType): String {
    return when (type) {
        FestivalBonusType.EID_UL_FITR -> stringResource(R.string.festival_type_fitr)
        FestivalBonusType.EID_UL_ADHA -> stringResource(R.string.festival_type_adha)
        FestivalBonusType.OTHER_FESTIVAL -> stringResource(R.string.festival_type_other)
    }
}

@Composable
private fun festivalBaseLabel(base: FestivalBonusBaseType): String {
    return when (base) {
        FestivalBonusBaseType.BASIC -> stringResource(R.string.festival_base_basic)
        FestivalBonusBaseType.GROSS -> stringResource(R.string.festival_base_gross)
        FestivalBonusBaseType.CUSTOM -> stringResource(R.string.festival_base_custom)
    }
}
