package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.NightsStay
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PhoneInTalk
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.components.AutoFitSingleLineText
import com.example.ui.theme.SearchMatchRoseDark
import com.example.ui.theme.SearchMatchRoseLight
import com.example.util.AppSpacing
import com.example.util.GlobalSearchEngine
import com.example.util.GlobalSearchIcon
import com.example.util.GlobalSearchItem
import com.example.util.GlobalSearchResult
import com.example.util.LaborLawCalculator
import com.example.util.LanguageManager
import com.example.util.ResponsiveUtils
import com.example.util.SearchFilterTab

@Composable
fun HomeGlobalSearchPill(
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val spacing = ResponsiveUtils.rememberAppSpacing()
    Surface(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 50.dp)
            .testTag("home_global_search_pill"),
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        shadowElevation = 2.dp,
        border = BorderStroke(
            width = 1.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .background(
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                        CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.Search,
                    contentDescription = stringResource(R.string.global_search_shortcut_badge),
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
            }

            AutoFitSingleLineText(
                text = stringResource(R.string.global_search_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxFontSize = spacing.adaptiveSp(14f, 12.5f, 11.5f),
                minFontSize = 9.5.sp,
                modifier = Modifier.weight(1f)
            )

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
            ) {
                Text(
                    text = stringResource(R.string.global_search_shortcut_badge),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GlobalSearchOverlay(
    catalogItems: List<GlobalSearchItem>,
    effectiveLang: String,
    onResultClick: (GlobalSearchItem) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val spacing = ResponsiveUtils.rememberAppSpacing()
    val isBnDigits = LanguageManager.isBengaliDigits(effectiveLang)
    var query by rememberSaveable { mutableStateOf("") }
    var activeFilterTab by rememberSaveable { mutableStateOf(SearchFilterTab.ALL) }

    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val hideKeyboard = {
        focusManager.clearFocus()
        keyboardController?.hide()
    }

    LaunchedEffect(Unit) {
        try {
            focusRequester.requestFocus()
        } catch (_: Exception) {
        }
    }

    DisposableEffect(Unit) {
        onDispose { hideKeyboard() }
    }

    BackHandler {
        hideKeyboard()
        onDismiss()
    }

    val searchResponse = remember(catalogItems, query, activeFilterTab) {
        GlobalSearchEngine.search(
            items = catalogItems,
            query = query,
            filterTab = activeFilterTab
        )
    }

    val isDarkSurface = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val highlightFg = if (isDarkSurface) SearchMatchRoseDark else SearchMatchRoseLight
    val highlightBg = Color.Transparent
    val isQueryActive = query.isNotBlank()

    Surface(
        modifier = modifier
            .fillMaxSize()
            .imePadding()
            .testTag("global_search_overlay"),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Android 13-style Top Search Header
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 2.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        IconButton(
                            onClick = {
                                hideKeyboard()
                                onDismiss()
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("global_search_back_btn")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.global_search_cd_back),
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        TextField(
                            value = query,
                            onValueChange = { query = it },
                            placeholder = {
                                Text(
                                    text = stringResource(R.string.global_search_input_placeholder),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Filled.Search,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            },
                            trailingIcon = {
                                if (query.isNotEmpty()) {
                                    IconButton(
                                        onClick = { query = "" },
                                        modifier = Modifier
                                            .size(48.dp)
                                            .testTag("global_search_clear_btn")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Close,
                                            contentDescription = stringResource(R.string.global_search_clear_btn),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(24.dp),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = { hideKeyboard() }),
                            colors = TextFieldDefaults.colors(
                                focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                focusedIndicatorColor = Color.Transparent,
                                unfocusedIndicatorColor = Color.Transparent,
                                disabledIndicatorColor = Color.Transparent
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .focusRequester(focusRequester)
                                .testTag("global_search_input")
                        )
                    }

                    // Category Filter Chips + Match Counter Row (Shown when user types)
                    if (isQueryActive) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 12.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SearchCategoryChip(
                                label = stringResource(R.string.global_search_filter_all),
                                count = searchResponse.allMatchesCount,
                                isBnDigits = isBnDigits,
                                selected = activeFilterTab == SearchFilterTab.ALL,
                                onClick = { activeFilterTab = SearchFilterTab.ALL },
                                tag = "global_search_chip_all"
                            )
                            SearchCategoryChip(
                                label = stringResource(R.string.global_search_filter_settings),
                                count = searchResponse.settingsMatchesCount,
                                isBnDigits = isBnDigits,
                                selected = activeFilterTab == SearchFilterTab.SETTINGS,
                                onClick = { activeFilterTab = SearchFilterTab.SETTINGS },
                                tag = "global_search_chip_settings"
                            )
                            SearchCategoryChip(
                                label = stringResource(R.string.global_search_filter_records),
                                count = searchResponse.recordsMatchesCount,
                                isBnDigits = isBnDigits,
                                selected = activeFilterTab == SearchFilterTab.RECORDS,
                                onClick = { activeFilterTab = SearchFilterTab.RECORDS },
                                tag = "global_search_chip_records"
                            )
                            SearchCategoryChip(
                                label = stringResource(R.string.global_search_filter_info),
                                count = searchResponse.infoMatchesCount,
                                isBnDigits = isBnDigits,
                                selected = activeFilterTab == SearchFilterTab.INFO_GUIDE,
                                onClick = { activeFilterTab = SearchFilterTab.INFO_GUIDE },
                                tag = "global_search_chip_info"
                            )
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                }
            }

            // Results or Discovery Feed
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .testTag("global_search_results_list"),
                contentPadding = PaddingValues(
                    horizontal = spacing.screenH,
                    vertical = spacing.screenV
                ),
                verticalArrangement = Arrangement.spacedBy(spacing.gridGap)
            ) {
                if (!isQueryActive) {
                    // Quick Discovery Suggestion Chips
                    item(key = "quick_chips") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 4.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.global_search_quick_chips_title),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                GlobalSearchEngine.getQuickSuggestionQueries(effectiveLang).forEach { chipQuery ->
                                    Surface(
                                        onClick = { query = chipQuery },
                                        shape = RoundedCornerShape(18.dp),
                                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                                        border = BorderStroke(
                                            1.dp,
                                            MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
                                        ),
                                        modifier = Modifier.heightIn(min = 38.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.Search,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Text(
                                                text = chipQuery,
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    item(key = "popular_header") {
                        Text(
                            text = stringResource(R.string.global_search_popular_title),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }

                    val discoveryItems = searchResponse.results.filter {
                        it.item.isQuickPopular || it.item.category != com.example.util.SearchCategory.RECORDS
                    }
                    items(discoveryItems, key = { it.item.id }) { result ->
                        GlobalSearchResultCard(
                            result = result,
                            highlightFg = highlightFg,
                            highlightBg = highlightBg,
                            spacing = spacing,
                            onClick = {
                                hideKeyboard()
                                onResultClick(result.item)
                            }
                        )
                    }
                } else if (searchResponse.results.isEmpty()) {
                    item(key = "empty_state") {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 24.dp)
                                .testTag("global_search_empty_state"),
                            shape = RoundedCornerShape(spacing.cardRadius),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.SearchOff,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(40.dp)
                                )
                                Text(
                                    text = stringResource(R.string.global_search_empty_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center
                                )
                                Text(
                                    text = stringResource(R.string.global_search_empty_hint),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                                OutlinedButton(
                                    onClick = {
                                        query = ""
                                        activeFilterTab = SearchFilterTab.ALL
                                    },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Text(text = stringResource(R.string.global_search_clear_btn))
                                }
                            }
                        }
                    }
                } else {
                    item(key = "match_count_header") {
                        Text(
                            text = stringResource(
                                R.string.global_search_matches_fmt,
                                searchResponse.results.size
                            ).let { raw ->
                                if (isBnDigits) LaborLawCalculator.toBengaliDigits(raw) else raw
                            },
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp, vertical = 2.dp)
                        )
                    }

                    items(searchResponse.results, key = { it.item.id }) { result ->
                        GlobalSearchResultCard(
                            result = result,
                            highlightFg = highlightFg,
                            highlightBg = highlightBg,
                            spacing = spacing,
                            onClick = {
                                hideKeyboard()
                                onResultClick(result.item)
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchCategoryChip(
    label: String,
    count: Int,
    isBnDigits: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    tag: String
) {
    val countText = LaborLawCalculator.formatNumber(count.toDouble(), isBnDigits, 0)
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = {
            Text(
                text = "$label ($countText)",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
            )
        },
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
        ),
        modifier = Modifier
            .heightIn(min = 38.dp)
            .testTag(tag)
    )
}

@Composable
private fun GlobalSearchResultCard(
    result: GlobalSearchResult,
    highlightFg: Color,
    highlightBg: Color,
    spacing: AppSpacing,
    onClick: () -> Unit
) {
    val item = result.item
    val iconVector = resolveSearchIcon(item.icon)

    val titleAnnotated = remember(item.title, result.titleMatchRanges, highlightFg, highlightBg) {
        buildHighlightedAnnotatedString(
            text = item.title,
            ranges = result.titleMatchRanges,
            highlightFg = highlightFg,
            highlightBg = highlightBg
        )
    }
    val subtitleAnnotated = remember(item.subtitle, result.subtitleMatchRanges, highlightFg, highlightBg) {
        buildHighlightedAnnotatedString(
            text = item.subtitle,
            ranges = result.subtitleMatchRanges,
            highlightFg = highlightFg,
            highlightBg = highlightBg
        )
    }
    val breadcrumbAnnotated = remember(item.breadcrumb, result.breadcrumbMatchRanges, highlightFg, highlightBg) {
        buildHighlightedAnnotatedString(
            text = item.breadcrumb,
            ranges = result.breadcrumbMatchRanges,
            highlightFg = highlightFg,
            highlightBg = highlightBg
        )
    }

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(spacing.cardRadius),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = 1.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .testTag("global_search_result_${item.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .background(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(11.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = iconVector,
                    contentDescription = item.title,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(21.dp)
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = titleAnnotated,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                Text(
                    text = subtitleAnnotated,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                Row(
                    modifier = Modifier.padding(top = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = breadcrumbAnnotated,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (!item.badgeText.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f)
                        ) {
                            Text(
                                text = item.badgeText,
                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }

            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

fun buildHighlightedAnnotatedString(
    text: String,
    ranges: List<IntRange>,
    highlightFg: Color,
    highlightBg: Color = Color.Transparent
): AnnotatedString {
    if (text.isEmpty() || ranges.isEmpty()) {
        return AnnotatedString(text)
    }
    return buildAnnotatedString {
        append(text)
        for (range in ranges) {
            val start = range.first.coerceIn(0, text.length)
            val endExcl = (range.last + 1).coerceIn(start, text.length)
            if (start < endExcl) {
                addStyle(
                    style = SpanStyle(
                        color = highlightFg,
                        background = highlightBg,
                        fontWeight = FontWeight.ExtraBold,
                        textDecoration = TextDecoration.Underline
                    ),
                    start = start,
                    end = endExcl
                )
            }
        }
    }
}

private fun resolveSearchIcon(icon: GlobalSearchIcon): ImageVector {
    return when (icon) {
        GlobalSearchIcon.LANGUAGE -> Icons.Filled.Language
        GlobalSearchIcon.PERSON -> Icons.Filled.Person
        GlobalSearchIcon.SALARY -> Icons.Filled.Payments
        GlobalSearchIcon.NIGHT -> Icons.Filled.NightsStay
        GlobalSearchIcon.TIFFIN -> Icons.Filled.Restaurant
        GlobalSearchIcon.BONUS -> Icons.Filled.EmojiEvents
        GlobalSearchIcon.CLOUD -> Icons.Filled.AccountCircle
        GlobalSearchIcon.TRASH -> Icons.Filled.DeleteSweep
        GlobalSearchIcon.SUPPORT -> Icons.Filled.SupportAgent
        GlobalSearchIcon.PRIVACY -> Icons.Filled.Security
        GlobalSearchIcon.DELETE -> Icons.Filled.DeleteForever
        GlobalSearchIcon.ADD_OT -> Icons.Filled.AddCircleOutline
        GlobalSearchIcon.TARGET -> Icons.Filled.Flag
        GlobalSearchIcon.ADVANCE -> Icons.Filled.AccountBalanceWallet
        GlobalSearchIcon.APON_BAZAR -> Icons.Filled.ShoppingCart
        GlobalSearchIcon.OT_LIST -> Icons.Filled.Schedule
        GlobalSearchIcon.PIECE_LEDGER -> Icons.Filled.Inventory2
        GlobalSearchIcon.PAY_SLIP -> Icons.AutoMirrored.Filled.ReceiptLong
        GlobalSearchIcon.RECORD_OT -> Icons.Filled.Schedule
        GlobalSearchIcon.RECORD_PIECE -> Icons.Filled.Inventory2
        GlobalSearchIcon.RECORD_DEDUCTION -> Icons.Filled.Receipt
        GlobalSearchIcon.CALCULATOR -> Icons.Filled.Calculate
        GlobalSearchIcon.GRADES -> Icons.Filled.Badge
        GlobalSearchIcon.LAW -> Icons.Filled.Gavel
        GlobalSearchIcon.SLIP_SERVICE -> Icons.Filled.Tune
        GlobalSearchIcon.HELPLINE -> Icons.Filled.PhoneInTalk
    }
}
