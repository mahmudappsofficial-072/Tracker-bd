package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.OvertimeRecord
import com.example.ui.screens.ShiftType
import com.example.ui.theme.NightBlue
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.WarningOrange
import com.example.util.LaborLawCalculator
import com.example.util.OtCalendarDayCell
import com.example.util.OtCalendarHelper
import com.example.util.OtFilterCategory
import com.example.util.OtListDisplayMode
import com.example.util.ResponsiveUtils

@Composable
fun OtDisplayModeSwitcher(
    displayMode: OtListDisplayMode,
    onSelectMode: (OtListDisplayMode) -> Unit,
    modifier: Modifier = Modifier
) {
    val spacing = ResponsiveUtils.rememberAppSpacing()
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        modifier = modifier
            .fillMaxWidth()
            .testTag("ot_display_mode_switcher")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            val isList = displayMode == OtListDisplayMode.LIST
            val isCalendar = displayMode == OtListDisplayMode.CALENDAR

            Surface(
                shape = RoundedCornerShape(9.dp),
                color = if (isList) MaterialTheme.colorScheme.primary else Color.Transparent,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .clickable { onSelectMode(OtListDisplayMode.LIST) }
                    .testTag("ot_mode_list_btn")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ViewList,
                        contentDescription = stringResource(R.string.ot_view_list),
                        tint = if (isList) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    AutoFitSingleLineText(
                        text = stringResource(R.string.ot_view_list),
                        fontWeight = if (isList) FontWeight.Bold else FontWeight.Medium,
                        color = if (isList) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxFontSize = spacing.adaptiveSp(13.5f, 12f, 11f),
                        minFontSize = 9.sp
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(9.dp),
                color = if (isCalendar) MaterialTheme.colorScheme.primary else Color.Transparent,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .clickable { onSelectMode(OtListDisplayMode.CALENDAR) }
                    .testTag("ot_mode_calendar_btn")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.CalendarMonth,
                        contentDescription = stringResource(R.string.ot_view_calendar),
                        tint = if (isCalendar) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    AutoFitSingleLineText(
                        text = stringResource(R.string.ot_view_calendar),
                        fontWeight = if (isCalendar) FontWeight.Bold else FontWeight.Medium,
                        color = if (isCalendar) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxFontSize = spacing.adaptiveSp(13.5f, 12f, 11f),
                        minFontSize = 9.sp
                    )
                }
            }
        }
    }
}

@Composable
fun OtFilterChipsRow(
    selectedFilter: OtFilterCategory,
    onSelectFilter: (OtFilterCategory) -> Unit,
    modifier: Modifier = Modifier
) {
    val filters = remember { OtFilterCategory.entries }
    LazyRow(
        modifier = modifier
            .fillMaxWidth()
            .testTag("ot_filter_chips_row"),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(horizontal = 2.dp)
    ) {
        items(filters, key = { it.name }) { filter ->
            val selected = selectedFilter == filter
            val labelRes = when (filter) {
                OtFilterCategory.ALL -> R.string.filter_all
                OtFilterCategory.OVERTIME -> R.string.filter_overtime
                OtFilterCategory.NIGHT -> R.string.filter_night
                OtFilterCategory.HOLIDAY -> R.string.filter_holiday
                OtFilterCategory.ABSENT -> R.string.filter_absent
                OtFilterCategory.LEAVE -> R.string.filter_leave
                OtFilterCategory.WEEKLY_OFF -> R.string.filter_weekly_off
            }
            FilterChip(
                selected = selected,
                onClick = { onSelectFilter(filter) },
                label = {
                    Text(
                        text = stringResource(labelRes),
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        fontSize = 12.sp
                    )
                },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                ),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("ot_filter_${filter.name.lowercase()}")
            )
        }
    }
}

@Composable
fun OtCalendarGridCard(
    yearMonth: String,
    records: List<OvertimeRecord>,
    selectedFilter: OtFilterCategory,
    isBnDigits: Boolean,
    onDayCellClick: (OtCalendarDayCell) -> Unit,
    modifier: Modifier = Modifier
) {
    val spacing = ResponsiveUtils.rememberAppSpacing()
    val cells = remember(yearMonth, records) {
        OtCalendarHelper.buildMonthGridCells(yearMonth = yearMonth, records = records)
    }
    val weeks = remember(cells) { cells.chunked(7) }

    val weekdayLabels = listOf(
        stringResource(R.string.weekday_sun_short),
        stringResource(R.string.weekday_mon_short),
        stringResource(R.string.weekday_tue_short),
        stringResource(R.string.weekday_wed_short),
        stringResource(R.string.weekday_thu_short),
        stringResource(R.string.weekday_fri_short),
        stringResource(R.string.weekday_sat_short)
    )

    Card(
        shape = RoundedCornerShape(spacing.cardRadius),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = modifier
            .fillMaxWidth()
            .testTag("ot_calendar_grid_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(spacing.cardPadding),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Weekday header row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                weekdayLabels.forEachIndexed { idx, label ->
                    val isFriday = idx == 5
                    AutoFitSingleLineText(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        maxFontSize = 11.5.sp,
                        minFontSize = 8.sp,
                        textAlign = TextAlign.Center,
                        color = if (isFriday) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            // 7-column calendar rows
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                weeks.forEach { week ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        week.forEach { cell ->
                            if (cell == null) {
                                Spacer(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(54.dp)
                                )
                            } else {
                                OtCalendarDayBox(
                                    cell = cell,
                                    selectedFilter = selectedFilter,
                                    isBnDigits = isBnDigits,
                                    onClick = { onDayCellClick(cell) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

            // Compact Color Legend + Tap Hint
            @OptIn(ExperimentalLayoutApi::class)
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                CalendarLegendDot(color = SuccessGreen, label = stringResource(R.string.filter_overtime))
                CalendarLegendDot(color = NightBlue, label = stringResource(R.string.filter_night))
                CalendarLegendDot(color = ShiftType.HOLIDAY.color, label = stringResource(R.string.filter_holiday))
                CalendarLegendDot(color = ShiftType.WEEKLY_OFF.color, label = stringResource(R.string.filter_weekly_off))
                CalendarLegendDot(color = MaterialTheme.colorScheme.error, label = stringResource(R.string.filter_absent))
            }

            Text(
                text = stringResource(R.string.calendar_tap_hint),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 11.sp
            )
        }
    }
}

@Composable
private fun OtCalendarDayBox(
    cell: OtCalendarDayCell,
    selectedFilter: OtFilterCategory,
    isBnDigits: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val rec = cell.record
    val matchesFilter = when {
        selectedFilter == OtFilterCategory.ALL -> true
        rec == null -> false
        else -> OtCalendarHelper.matchesFilter(rec, selectedFilter)
    }

    val statusColor: Color? = when {
        rec == null -> null
        rec.shiftType == "ABSENT" -> MaterialTheme.colorScheme.error
        rec.shiftType == "LEAVE" -> ShiftType.LEAVE.color
        rec.shiftType == "WEEKLY_OFF" -> ShiftType.WEEKLY_OFF.color
        OtCalendarHelper.isHolidayListOrFilterMatch(rec) -> ShiftType.HOLIDAY.color
        rec.shiftType == "NIGHT" || rec.hasNightBill -> NightBlue
        rec.otHours > 0.0 -> SuccessGreen
        else -> MaterialTheme.colorScheme.primary
    }

    val bgColor = when {
        statusColor != null -> statusColor.copy(alpha = 0.14f)
        else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.30f)
    }

    val borderStroke = when {
        cell.isToday -> BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
        statusColor != null -> BorderStroke(1.dp, statusColor.copy(alpha = 0.38f))
        else -> BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
    }

    val dayText = remember(cell.dayOfMonth, isBnDigits) {
        LaborLawCalculator.formatNumber(cell.dayOfMonth.toDouble(), isBnDigits, 0)
    }

    val subLabel: String? = remember(rec, isBnDigits) {
        if (rec == null) null
        else when (rec.shiftType) {
            "ABSENT" -> "A"
            "LEAVE" -> "L"
            "WEEKLY_OFF" -> if (rec.otHours > 0.0) {
                "+" + LaborLawCalculator.formatNumber(rec.otHours, isBnDigits, if (rec.otHours % 1.0 == 0.0) 0 else 1)
            } else {
                "W"
            }
            "HOLIDAY" -> if (rec.otHours > 0.0) {
                "+" + LaborLawCalculator.formatNumber(rec.otHours, isBnDigits, if (rec.otHours % 1.0 == 0.0) 0 else 1)
            } else {
                "H"
            }
            else -> if (rec.otHours > 0.0) {
                "+" + LaborLawCalculator.formatNumber(rec.otHours, isBnDigits, if (rec.otHours % 1.0 == 0.0) 0 else 1)
            } else {
                "P"
            }
        }
    }

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = bgColor,
        border = borderStroke,
        modifier = modifier
            .heightIn(min = 54.dp)
            .alpha(if (matchesFilter) 1f else 0.32f)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .testTag("calendar_day_${cell.dateStr}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp, vertical = 5.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            AutoFitSingleLineText(
                text = dayText,
                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                fontWeight = if (cell.isToday || rec != null) FontWeight.Bold else FontWeight.Medium,
                maxFontSize = 12.5.sp,
                minFontSize = 9.sp,
                color = if (cell.isToday) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
            )

            Spacer(modifier = Modifier.height(3.dp))

            if (subLabel != null && statusColor != null) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = statusColor.copy(alpha = 0.22f)
                ) {
                    AutoFitSingleLineText(
                        text = subLabel,
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        fontWeight = FontWeight.Bold,
                        maxFontSize = 10.sp,
                        minFontSize = 7.5.sp,
                        color = statusColor,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                    )
                }
            } else {
                Box(modifier = Modifier.height(14.dp))
            }
        }
    }
}

@Composable
private fun CalendarLegendDot(
    color: Color,
    label: String
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontSize = 10.5.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
    }
}
