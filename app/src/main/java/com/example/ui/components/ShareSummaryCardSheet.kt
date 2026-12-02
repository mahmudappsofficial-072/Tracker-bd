package com.example.ui.components

import android.content.Intent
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarViewWeek
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.DeductionRecord
import com.example.data.model.OvertimeRecord
import com.example.data.model.PieceRateRecord
import com.example.data.model.UserProfile
import com.example.ui.theme.EmeraldHeroEndLight
import com.example.ui.theme.EmeraldHeroStartLight
import com.example.ui.theme.NightBlue
import com.example.ui.theme.SuccessGreen
import com.example.ui.viewmodel.MonthlySummaryState
import com.example.util.LaborLawCalculator
import com.example.util.LanguageManager
import com.example.util.ResponsiveUtils
import com.example.util.ShareCardPeriod
import com.example.util.ShareSummaryCardData
import com.example.util.ShareSummaryCardGenerator
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShareSummaryCardBottomSheet(
    initialPeriod: ShareCardPeriod,
    selectedMonth: String,
    profile: UserProfile,
    summary: MonthlySummaryState,
    otRecords: List<OvertimeRecord>,
    pieceRecords: List<PieceRateRecord>,
    deductions: List<DeductionRecord>,
    langTag: String,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val spacing = ResponsiveUtils.rememberAppSpacing()
    val isBnDigits = LanguageManager.isBengaliDigits(langTag)
    val defaultCompanyName = stringResource(R.string.default_company_name)
    var period by remember(initialPeriod) { mutableStateOf(initialPeriod) }
    var isRenderingBitmap by remember { mutableStateOf(false) }
    val coroutineScope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val cardData = remember(
        period,
        selectedMonth,
        profile,
        summary,
        otRecords,
        pieceRecords,
        deductions,
        langTag,
        defaultCompanyName
    ) {
        ShareSummaryCardGenerator.buildSummaryData(
            period = period,
            selectedMonth = selectedMonth,
            profile = profile,
            summary = summary,
            otRecords = otRecords,
            pieceRecords = pieceRecords,
            deductions = deductions,
            langTag = langTag,
            defaultCompanyName = defaultCompanyName
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = spacing.heroRadius, topEnd = spacing.heroRadius),
        modifier = Modifier.testTag("share_summary_bottom_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = spacing.sheetBodyH)
                .padding(bottom = spacing.cardPadding),
            verticalArrangement = Arrangement.spacedBy(spacing.sectionGap)
        ) {
            // Sheet Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                AutoFitSingleLineText(
                    text = stringResource(R.string.share_sheet_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxFontSize = 18.sp,
                    minFontSize = 12.sp,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(Icons.Default.Close, contentDescription = stringResource(R.string.close))
                }
            }

            // Period Switcher: Monthly vs Last 7 Days
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val isMonthly = period == ShareCardPeriod.MONTHLY
                    Surface(
                        shape = RoundedCornerShape(9.dp),
                        color = if (isMonthly) MaterialTheme.colorScheme.primary else Color.Transparent,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(9.dp))
                            .clickable { period = ShareCardPeriod.MONTHLY }
                            .testTag("share_period_monthly_btn")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(10.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Default.DateRange,
                                contentDescription = null,
                                tint = if (isMonthly) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            AutoFitSingleLineText(
                                text = stringResource(R.string.share_period_monthly),
                                color = if (isMonthly) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.Bold,
                                maxFontSize = 13.5.sp,
                                minFontSize = 9.5.sp
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(9.dp),
                        color = if (!isMonthly) MaterialTheme.colorScheme.primary else Color.Transparent,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(9.dp))
                            .clickable { period = ShareCardPeriod.WEEKLY_7_DAYS }
                            .testTag("share_period_weekly_btn")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(10.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Default.CalendarViewWeek,
                                contentDescription = null,
                                tint = if (!isMonthly) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            AutoFitSingleLineText(
                                text = stringResource(R.string.share_period_weekly),
                                color = if (!isMonthly) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.Bold,
                                maxFontSize = 13.5.sp,
                                minFontSize = 9.5.sp
                            )
                        }
                    }
                }
            }

            // Live Card Visual Preview
            ShareCardPreviewBox(
                data = cardData,
                isBnDigits = isBnDigits
            )

            if (!cardData.hasEntries) {
                Text(
                    text = stringResource(R.string.share_card_no_entries),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Share Action Buttons: Share Image (PNG) + Share Text
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(spacing.gridGap)
            ) {
                Button(
                    onClick = {
                        if (!isRenderingBitmap) {
                            isRenderingBitmap = true
                            coroutineScope.launch {
                                try {
                                    val uri = ShareSummaryCardGenerator.renderCardBitmapAndGetUri(
                                        context = context,
                                        data = cardData,
                                        langTag = langTag
                                    )
                                    if (uri != null) {
                                        val lctx = LanguageManager.getLocalizedContext(context, langTag)
                                        val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                            type = "image/png"
                                            putExtra(Intent.EXTRA_STREAM, uri)
                                            putExtra(
                                                Intent.EXTRA_TEXT,
                                                ShareSummaryCardGenerator.formatSharePlainText(context, cardData, langTag)
                                            )
                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                        }
                                        context.startActivity(
                                            Intent.createChooser(sendIntent, lctx.getString(R.string.share_slip_chooser))
                                        )
                                    }
                                } finally {
                                    isRenderingBitmap = false
                                }
                            }
                        }
                    },
                    enabled = !isRenderingBitmap,
                    shape = RoundedCornerShape(spacing.subCardRadius),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("share_as_image_btn")
                ) {
                    if (isRenderingBitmap) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    } else {
                        Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    AutoFitSingleLineText(
                        text = stringResource(R.string.share_as_image_btn),
                        fontWeight = FontWeight.Bold,
                        maxFontSize = 13.5.sp,
                        minFontSize = 9.5.sp
                    )
                }

                OutlinedButton(
                    onClick = {
                        val lctx = LanguageManager.getLocalizedContext(context, langTag)
                        val txt = ShareSummaryCardGenerator.formatSharePlainText(context, cardData, langTag)
                        val sendIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, txt)
                        }
                        context.startActivity(
                            Intent.createChooser(sendIntent, lctx.getString(R.string.share_slip_chooser))
                        )
                    },
                    shape = RoundedCornerShape(spacing.subCardRadius),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("share_as_text_btn")
                ) {
                    Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    AutoFitSingleLineText(
                        text = stringResource(R.string.share_as_text_btn),
                        fontWeight = FontWeight.SemiBold,
                        maxFontSize = 13.5.sp,
                        minFontSize = 9.5.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun ShareCardPreviewBox(
    data: ShareSummaryCardData,
    isBnDigits: Boolean
) {
    val spacing = ResponsiveUtils.rememberAppSpacing()
    Surface(
        shape = RoundedCornerShape(spacing.heroRadius),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
        shadowElevation = 2.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("share_card_preview")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(EmeraldHeroStartLight, EmeraldHeroEndLight)
                        )
                    )
                    .padding(spacing.cardPadding)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    AutoFitSingleLineText(
                        text = data.companyName,
                        color = Color.White,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxFontSize = 16.sp,
                        minFontSize = 11.sp
                    )
                    Text(
                        text = if (data.period == ShareCardPeriod.WEEKLY_7_DAYS) {
                            stringResource(R.string.share_card_subtitle_weekly)
                        } else {
                            stringResource(R.string.share_card_subtitle_monthly)
                        },
                        color = Color(0xFFD1FAE5),
                        fontSize = 12.sp
                    )
                    Text(
                        text = stringResource(R.string.share_card_date_range_fmt, data.periodLabel),
                        color = Color.White.copy(alpha = 0.9f),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(spacing.cardPadding),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (data.workerName.isNotBlank()) {
                    AutoFitSingleLineText(
                        text = if (data.designation.isNotBlank()) "${data.workerName} • ${data.designation}" else data.workerName,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        maxFontSize = 14.sp,
                        minFontSize = 10.sp
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PreviewKpiCell(
                        label = stringResource(R.string.total_days_label),
                        value = "${LaborLawCalculator.formatNumber(data.workDays.toDouble(), isBnDigits, 0)} ${stringResource(R.string.days_unit)}",
                        valueColor = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    PreviewKpiCell(
                        label = stringResource(R.string.total_ot_hours),
                        value = "${LaborLawCalculator.formatNumber(data.otHours, isBnDigits)} ${stringResource(R.string.hours_unit)}",
                        valueColor = NightBlue,
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PreviewKpiCell(
                        label = stringResource(R.string.ot_amount_label),
                        value = LaborLawCalculator.formatCurrency(data.otAmount, isBnDigits),
                        valueColor = SuccessGreen,
                        modifier = Modifier.weight(1f)
                    )
                    PreviewKpiCell(
                        label = stringResource(R.string.pdf_kpi_total_deductions),
                        value = if (data.deductionAmount > 0.0) {
                            "- ${LaborLawCalculator.formatCurrency(data.deductionAmount, isBnDigits)}"
                        } else {
                            LaborLawCalculator.formatCurrency(0.0, isBnDigits)
                        },
                        valueColor = MaterialTheme.colorScheme.error,
                        modifier = Modifier.weight(1f)
                    )
                }

                val extras = data.allowancesAndExtras + data.pieceAmount + data.bonusAmount
                if (extras > 0.0) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.home_section_earnings_allowances),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "+ ${LaborLawCalculator.formatCurrency(extras, isBnDigits)}",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Bold,
                            color = SuccessGreen
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(spacing.subCardRadius),
                    color = SuccessGreen.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, SuccessGreen.copy(alpha = 0.55f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (data.period == ShareCardPeriod.MONTHLY) {
                                stringResource(R.string.net_payable_salary)
                            } else {
                                stringResource(R.string.pdf_kpi_total_earnings)
                            },
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = SuccessGreen
                        )
                        AutoFitSingleLineText(
                            text = LaborLawCalculator.formatCurrency(data.headlineAmount, isBnDigits),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = SuccessGreen,
                            maxFontSize = 17.sp,
                            minFontSize = 12.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PreviewKpiCell(
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            AutoFitSingleLineText(
                text = label,
                maxFontSize = 11.sp,
                minFontSize = 8.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(3.dp))
            AutoFitSingleLineText(
                text = value,
                maxFontSize = 14.5.sp,
                minFontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = valueColor
            )
        }
    }
}
