package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.DeductionRecord
import com.example.data.model.MonthlySalarySettings
import com.example.data.model.OvertimeRecord
import com.example.data.model.PieceRateRecord
import com.example.data.model.UserProfile
import com.example.ui.theme.NightBlue
import com.example.ui.theme.SuccessGreen
import com.example.util.AnnualAnalyticsAggregator
import com.example.util.FestivalBonusEntry
import com.example.util.LaborLawCalculator
import com.example.util.LanguageManager
import com.example.util.ResponsiveUtils

private enum class AnnualChartMetricMode {
    INCOME,
    OT_HOURS
}

@Composable
fun AnnualAnalyticsChartCard(
    selectedMonth: String,
    currentCalendarYm: String,
    profile: UserProfile,
    allMonthSettings: List<MonthlySalarySettings>,
    allOtRecords: List<OvertimeRecord>,
    allPieceRecords: List<PieceRateRecord>,
    allDeductions: List<DeductionRecord>,
    festivalBonusesByMonth: Map<String, FestivalBonusEntry>,
    lang: String,
    isBnDigits: Boolean,
    onOpenMonth: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val spacing = ResponsiveUtils.rememberAppSpacing()
    val initialYear = remember(selectedMonth) {
        selectedMonth.take(4).toIntOrNull() ?: 2026
    }
    var chartYear by remember(initialYear) { mutableIntStateOf(initialYear) }
    var chartMode by remember { mutableStateOf(AnnualChartMetricMode.INCOME) }
    var inspectedMonthNum by remember(selectedMonth, chartYear) {
        val m = if (selectedMonth.startsWith("$chartYear-")) {
            selectedMonth.drop(5).toIntOrNull()
        } else null
        mutableStateOf(m)
    }

    val yearStr = chartYear.toString()
    val metrics = remember(
        yearStr,
        currentCalendarYm,
        profile,
        allMonthSettings,
        allOtRecords,
        allPieceRecords,
        allDeductions,
        festivalBonusesByMonth
    ) {
        AnnualAnalyticsAggregator.aggregateYear(
            targetYear = yearStr,
            currentCalendarYm = currentCalendarYm,
            profile = profile,
            allMonthSettings = allMonthSettings,
            allOtRecords = allOtRecords,
            allPieceRecords = allPieceRecords,
            allDeductions = allDeductions,
            festivalBonusesByMonth = festivalBonusesByMonth
        )
    }

    val hasAnyActivity = remember(metrics) { metrics.any { it.hasActivity && (it.totalIncome > 0.0 || it.otHours > 0.0) } }
    val yearTotalText = remember(metrics, chartMode, isBnDigits) {
        if (chartMode == AnnualChartMetricMode.INCOME) {
            LaborLawCalculator.formatCurrency(metrics.sumOf { it.totalIncome.coerceAtLeast(0.0) }, isBnDigits)
        } else {
            "${LaborLawCalculator.formatNumber(metrics.sumOf { it.otHours }, isBnDigits)} hrs"
        }
    }
    val formattedYearLabel = remember(yearStr, isBnDigits) {
        if (isBnDigits) LaborLawCalculator.toBengaliDigits(yearStr) else yearStr
    }

    Card(
        shape = RoundedCornerShape(spacing.cardRadius),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("annual_analytics_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(spacing.cardPadding),
            verticalArrangement = Arrangement.spacedBy(spacing.rowGapMd)
        ) {
            // Header + Year Stepper
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.BarChart,
                        contentDescription = stringResource(R.string.annual_chart_title),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    AutoFitSingleLineText(
                        text = stringResource(R.string.annual_chart_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxFontSize = spacing.adaptiveSp(15f, 13.5f, 12.5f),
                        minFontSize = 10.sp
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = { chartYear -= 1 },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("annual_chart_prev_year")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                            contentDescription = stringResource(R.string.cd_previous_month)
                        )
                    }
                    Text(
                        text = formattedYearLabel,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    IconButton(
                        onClick = { chartYear += 1 },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("annual_chart_next_year")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = stringResource(R.string.cd_next_month)
                        )
                    }
                }
            }

            // Metric Mode Toggle (Income | OT Hours) + Year Total
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                ) {
                    Row(
                        modifier = Modifier.padding(3.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        val isIncome = chartMode == AnnualChartMetricMode.INCOME
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (isIncome) MaterialTheme.colorScheme.primary else Color.Transparent,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { chartMode = AnnualChartMetricMode.INCOME }
                                .testTag("annual_chart_mode_income")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                AutoFitSingleLineText(
                                    text = stringResource(R.string.annual_chart_income_tab),
                                    color = if (isIncome) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = FontWeight.Bold,
                                    maxFontSize = 12.5.sp,
                                    minFontSize = 9.5.sp
                                )
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (!isIncome) NightBlue else Color.Transparent,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { chartMode = AnnualChartMetricMode.OT_HOURS }
                                .testTag("annual_chart_mode_ot")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                AutoFitSingleLineText(
                                    text = stringResource(R.string.annual_chart_ot_tab),
                                    color = if (!isIncome) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = FontWeight.Bold,
                                    maxFontSize = 12.5.sp,
                                    minFontSize = 9.5.sp
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                Surface(
                    shape = RoundedCornerShape(spacing.badgeRadius),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                ) {
                    AutoFitSingleLineText(
                        text = stringResource(R.string.annual_chart_total_fmt, yearTotalText),
                        maxFontSize = 11.5.sp,
                        minFontSize = 8.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                    )
                }
            }

            if (!hasAnyActivity) {
                Surface(
                    shape = RoundedCornerShape(spacing.subCardRadius),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = stringResource(R.string.annual_chart_empty, formattedYearLabel),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(vertical = 24.dp, horizontal = 12.dp)
                    )
                }
            } else {
                val values = remember(metrics, chartMode) {
                    metrics.map { m ->
                        if (chartMode == AnnualChartMetricMode.INCOME) {
                            m.totalIncome.coerceAtLeast(0.0).toFloat()
                        } else {
                            m.otHours.coerceAtLeast(0.0).toFloat()
                        }
                    }
                }
                val maxVal = remember(values) { (values.maxOrNull() ?: 1f).coerceAtLeast(1f) }
                val progressAnim by animateFloatAsState(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 420, easing = FastOutSlowInEasing),
                    label = "annual_chart_bars_anim"
                )

                val primaryColor = MaterialTheme.colorScheme.primary
                val activeBarColor = if (chartMode == AnnualChartMetricMode.INCOME) primaryColor else NightBlue
                val mutedBarColor = MaterialTheme.colorScheme.surfaceVariant
                val gridLineColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)

                // Interactive 12-Month Canvas Bar Chart
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(145.dp)
                        .pointerInput(metrics.size) {
                            detectTapGestures { offset ->
                                val colW = size.width / 12f
                                val idx = (offset.x / colW).toInt().coerceIn(0, 11)
                                inspectedMonthNum = idx + 1
                            }
                        }
                        .testTag("annual_analytics_canvas")
                ) {
                    val chartH = size.height - 8.dp.toPx()
                    val topPad = 8.dp.toPx()
                    val usableH = (chartH - topPad).coerceAtLeast(10f)
                    val colW = size.width / 12f
                    val barW = (colW * 0.56f).coerceAtLeast(8f)

                    // Mid & baseline grid lines
                    val dashEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f)
                    drawLine(
                        color = gridLineColor,
                        start = Offset(0f, topPad + usableH * 0.5f),
                        end = Offset(size.width, topPad + usableH * 0.5f),
                        strokeWidth = 1.dp.toPx(),
                        pathEffect = dashEffect
                    )
                    drawLine(
                        color = gridLineColor,
                        start = Offset(0f, chartH),
                        end = Offset(size.width, chartH),
                        strokeWidth = 1.dp.toPx()
                    )

                    metrics.forEachIndexed { index, metric ->
                        val rawFrac = (values[index] / maxVal).coerceIn(0f, 1f) * progressAnim
                        val barHeight = if (values[index] > 0f) (usableH * rawFrac).coerceAtLeast(6.dp.toPx()) else 3.dp.toPx()
                        val left = index * colW + (colW - barW) / 2f
                        val top = chartH - barHeight
                        val isInspected = inspectedMonthNum == metric.monthNumber
                        val barColor = when {
                            values[index] <= 0f -> mutedBarColor
                            isInspected -> activeBarColor
                            else -> activeBarColor.copy(alpha = 0.62f)
                        }

                        drawRoundRect(
                            color = barColor,
                            topLeft = Offset(left, top),
                            size = Size(barW, barHeight),
                            cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                        )

                        // Festival bonus accent dot on top of bar when present
                        if (chartMode == AnnualChartMetricMode.INCOME && metric.festivalBonus > 0.0) {
                            drawCircle(
                                color = SuccessGreen,
                                radius = 3.5.dp.toPx(),
                                center = Offset(left + barW / 2f, (top - 5.dp.toPx()).coerceAtLeast(3.dp.toPx()))
                            )
                        }
                    }
                }

                // 12 Month Labels (1..12)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    (1..12).forEach { m ->
                        val isSelected = inspectedMonthNum == m
                        AutoFitSingleLineText(
                            text = LaborLawCalculator.formatNumber(m.toDouble(), isBnDigits, 0),
                            maxFontSize = 10.5.sp,
                            minFontSize = 7.5.sp,
                            fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Medium,
                            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .weight(1f)
                                .clickable { inspectedMonthNum = m }
                        )
                    }
                }

                // Selected Month Inspector Panel
                val activeMetric = metrics.firstOrNull { it.monthNumber == inspectedMonthNum }
                if (activeMetric != null) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                    Surface(
                        shape = RoundedCornerShape(spacing.subCardRadius),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = spacing.subCardPadding, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                val monthTitle = LanguageManager.formatYearMonth(activeMetric.yearMonth, lang)
                                Text(
                                    text = stringResource(
                                        R.string.annual_chart_month_detail_fmt,
                                        monthTitle,
                                        LaborLawCalculator.formatCurrency(activeMetric.totalIncome, isBnDigits),
                                        LaborLawCalculator.formatNumber(activeMetric.otHours, isBnDigits)
                                    ),
                                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            if (activeMetric.yearMonth != selectedMonth) {
                                TextButton(
                                    onClick = { onOpenMonth(activeMetric.yearMonth) },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("annual_chart_open_month_btn")
                                ) {
                                    Text(
                                        text = stringResource(R.string.annual_chart_jump_btn),
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                        contentDescription = null,
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                            }
                        }
                    }
                } else {
                    Text(
                        text = stringResource(R.string.annual_chart_tap_hint),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}
