package com.example.util

import android.content.Context
import com.example.R
import com.example.data.model.DeductionRecord
import com.example.data.model.OvertimeRecord
import com.example.data.model.PieceRateRecord
import com.example.data.model.UserProfile
import java.util.Locale

enum class SearchCategory {
    SETTINGS,
    RECORDS,
    ACTIONS,
    INFO_GUIDE
}

enum class SearchFilterTab {
    ALL,
    SETTINGS,
    RECORDS,
    INFO_GUIDE
}

enum class GlobalSearchIcon {
    LANGUAGE,
    PERSON,
    SALARY,
    NIGHT,
    TIFFIN,
    BONUS,
    CLOUD,
    TRASH,
    SUPPORT,
    PRIVACY,
    DELETE,
    ADD_OT,
    TARGET,
    ADVANCE,
    APON_BAZAR,
    OT_LIST,
    PIECE_LEDGER,
    PAY_SLIP,
    RECORD_OT,
    RECORD_PIECE,
    RECORD_DEDUCTION,
    CALCULATOR,
    GRADES,
    LAW,
    SLIP_SERVICE,
    HELPLINE
}

sealed interface GlobalSearchDestination {
    data class OpenTab(val tabIndex: Int, val yearMonth: String? = null) : GlobalSearchDestination
    data class OpenPieceOrSlipTab(val subTab: Int, val yearMonth: String? = null) : GlobalSearchDestination
    data class OpenInfoWorkspace(val workspace: InfoHubWorkspace, val lawTopicId: String? = null) : GlobalSearchDestination
    data class DialHelpline(val phoneNumber: String) : GlobalSearchDestination
    data object OpenLanguagePicker : GlobalSearchDestination
    data object OpenEditIdentity : GlobalSearchDestination
    data class OpenSalarySetup(val highlightField: String? = null) : GlobalSearchDestination
    data object OpenSettingsHub : GlobalSearchDestination
    data object OpenTrashBin : GlobalSearchDestination
    data object OpenQuickOtAdd : GlobalSearchDestination
    data class EditOtRecord(val recordId: Long, val yearMonth: String) : GlobalSearchDestination
    data object OpenTargetGoal : GlobalSearchDestination
    data object OpenAddPieceWork : GlobalSearchDestination
}

data class GlobalSearchItem(
    val id: String,
    val category: SearchCategory,
    val icon: GlobalSearchIcon,
    val title: String,
    val subtitle: String,
    val breadcrumb: String,
    val badgeText: String? = null,
    val keywords: List<String> = emptyList(),
    val isQuickPopular: Boolean = false,
    val destination: GlobalSearchDestination
)

data class GlobalSearchResult(
    val item: GlobalSearchItem,
    val score: Int,
    val titleMatchRanges: List<IntRange>,
    val subtitleMatchRanges: List<IntRange>,
    val breadcrumbMatchRanges: List<IntRange>
)

data class GlobalSearchResponse(
    val allMatchesCount: Int,
    val settingsMatchesCount: Int,
    val recordsMatchesCount: Int,
    val infoMatchesCount: Int,
    val results: List<GlobalSearchResult>
)

object GlobalSearchEngine {

    private val crossLanguagePairs: List<List<String>> = listOf(
        listOf("ot", "overtime", "ওটি", "ওভারটাইম", "ओवरटाइम", "ओटी"),
        listOf("salary", "basic", "gross", "wage", "বেতন", "বেসিক", "গ্রস", "মজুরি", "वेतन", "सैलरी", "சம்பளம்", "راتب"),
        listOf("language", "lang", "bangla", "bengali", "english", "ভাষা", "বাংলা", "ইংরেজি", "भाषा", "மொழி", "لغة"),
        listOf("night", "নাইট", "রাত", "नाइट", "இரவு", "ليل"),
        listOf("tiffin", "টিফিন", "নাস্তা", "टिफिन", "டிபன்"),
        listOf("bonus", "attendance", "হাজিরা", "বোনাস", "बोनस", "हाज़िरी", "போனஸ்", "مكافأة"),
        listOf("slip", "payslip", "pay slip", "pdf", "পে-স্লিপ", "স্লিপ", "পিডিএফ", "स्लिप", "சிலிப்", "قسيمة"),
        listOf("piece", "পিস", "पीस", "பீஸ்", "قطعة"),
        listOf("advance", "অগ্রিম", "অ্যাডভান্স", "अग्रिम", "முன்பணம்", "سلفة"),
        listOf("apon", "bazar", "grocery", "আপন", "বাজার", "बाजार"),
        listOf("trash", "bin", "recycle", "restore", "রিসাইকেল", "বিন", "ট্র্যাশ", "ডিলিট", "रीसायकल", "संदूक"),
        listOf("cloud", "backup", "sync", "google", "ক্লাউড", "ব্যাকআপ", "সিঙ্ক", "গুগল", "गूगल", "क्लाउड"),
        listOf("profile", "name", "company", "factory", "id", "প্রোফাইল", "নাম", "কারখানা", "পদবী", "আইডি", "प्रोफ़ाइल"),
        listOf("grade", "gazette", "গ্রেড", "গেজেট", "ग्रेड", "கிரேடு", "درجة"),
        listOf("law", "labor", "labour", "leave", "maternity", "resign", "service", "আইন", "শ্রম", "ছুটি", "মাতৃত্ব", "রিজাইন", "সার্ভিস", "कानून", "छुट्टी"),
        listOf("target", "goal", "টার্গেট", "লক্ষ্য", "लक्ष्य"),
        listOf("holiday", "হলিডে", "বন্ধ", "ছুটির দিন"),
        listOf("absent", "অনুপস্থিত", "অ্যাবসেন্ট"),
        listOf("helpline", "help", "16357", "16430", "হেল্পলাইন", "সহায়তা", "অভিযোগ", "আইনি"),
        listOf("whatsapp", "support", "privacy", "হোয়াটসঅ্যাপ", "সাপোর্ট", "প্রাইভেসি", "গোপনীয়তা")
    )

    fun normalizeForSearch(input: String): String {
        if (input.isEmpty()) return ""
        val sb = StringBuilder(input.length)
        var lastWasSpace = true
        for (ch in input) {
            val mapped = mapDigitChar(ch).lowercaseChar()
            if (mapped.isWhitespace()) {
                if (!lastWasSpace) {
                    sb.append(' ')
                    lastWasSpace = true
                }
            } else {
                sb.append(mapped)
                lastWasSpace = false
            }
        }
        val len = sb.length
        if (len > 0 && sb[len - 1] == ' ') {
            sb.setLength(len - 1)
        }
        return sb.toString()
    }

    private fun mapDigitChar(ch: Char): Char {
        return when (ch) {
            in '\u09E6'..'\u09EF' -> ('0'.code + (ch.code - '\u09E6'.code)).toChar() // Bengali ০-৯
            in '\u0966'..'\u096F' -> ('0'.code + (ch.code - '\u0966'.code)).toChar() // Devanagari ०-९
            in '\u0660'..'\u0669' -> ('0'.code + (ch.code - '\u0660'.code)).toChar() // Arabic-Indic ٠-٩
            in '\u0BE6'..'\u0BEF' -> ('0'.code + (ch.code - '\u0BE6'.code)).toChar() // Tamil ௦-௯
            else -> ch
        }
    }

    private fun tokenizeQuery(normalizedQuery: String): List<String> {
        if (normalizedQuery.isBlank()) return emptyList()
        return normalizedQuery.split(' ').filter { it.isNotBlank() }.distinct()
    }

    private fun expandHighlightTokens(tokens: List<String>): List<String> {
        if (tokens.isEmpty()) return emptyList()
        val expanded = LinkedHashSet<String>(tokens)
        for (token in tokens) {
            for (group in crossLanguagePairs) {
                if (group.any { term -> term == token || (token.length >= 2 && term.startsWith(token)) }) {
                    expanded.addAll(group)
                }
            }
        }
        return expanded.toList()
    }

    /**
     * Finds safe, non-overlapping UTF-16 [IntRange]s in [displayText] matching any query token
     * (including cross-language canonical equivalents & localized digits).
     */
    fun findMatchRanges(displayText: String, query: String): List<IntRange> {
        val normQuery = normalizeForSearch(query)
        val rawTokens = tokenizeQuery(normQuery)
        if (displayText.isEmpty() || rawTokens.isEmpty()) return emptyList()

        val highlightTokens = expandHighlightTokens(rawTokens)
        return findRangesForNormalizedTokens(displayText, highlightTokens)
    }

    private fun findRangesForNormalizedTokens(
        displayText: String,
        normalizedTokens: List<String>
    ): List<IntRange> {
        if (displayText.isEmpty() || normalizedTokens.isEmpty()) return emptyList()

        // Build 1:1 normalized character stream tracking original UTF-16 index for each char
        val normChars = StringBuilder(displayText.length)
        val normToOrigStart = IntArray(displayText.length * 2)
        val normToOrigEndExcl = IntArray(displayText.length * 2)
        var count = 0

        for (i in displayText.indices) {
            val ch = displayText[i]
            val lowered = mapDigitChar(ch).toString().lowercase(Locale.ROOT)
            for (k in lowered.indices) {
                if (count < normToOrigStart.size) {
                    normChars.append(lowered[k])
                    normToOrigStart[count] = i
                    normToOrigEndExcl[count] = i + 1
                    count++
                }
            }
        }

        val haystack = normChars.toString()
        if (haystack.isEmpty()) return emptyList()

        val rawRanges = mutableListOf<IntRange>()
        for (token in normalizedTokens) {
            if (token.isBlank()) continue
            var startIdx = 0
            while (startIdx < haystack.length) {
                val found = haystack.indexOf(token, startIndex = startIdx)
                if (found < 0) break
                val endNormIdx = found + token.length - 1
                if (found in 0 until count && endNormIdx in 0 until count) {
                    val origStart = normToOrigStart[found].coerceIn(0, displayText.length - 1)
                    val origEndInclusive = (normToOrigEndExcl[endNormIdx] - 1).coerceIn(origStart, displayText.length - 1)
                    rawRanges.add(origStart..origEndInclusive)
                }
                startIdx = found + token.length.coerceAtLeast(1)
            }
        }

        if (rawRanges.isEmpty()) return emptyList()

        // Sort & merge overlapping or adjacent ranges
        val sorted = rawRanges.sortedWith(compareBy<IntRange> { it.first }.thenBy { it.last })
        val merged = mutableListOf<IntRange>()
        var current = sorted[0]
        for (idx in 1 until sorted.size) {
            val next = sorted[idx]
            if (next.first <= current.last + 1) {
                current = current.first..maxOf(current.last, next.last)
            } else {
                merged.add(current)
                current = next
            }
        }
        merged.add(current)
        return merged
    }

    fun search(
        items: List<GlobalSearchItem>,
        query: String,
        filterTab: SearchFilterTab = SearchFilterTab.ALL
    ): GlobalSearchResponse {
        val normQuery = normalizeForSearch(query)
        val tokens = tokenizeQuery(normQuery)
        if (tokens.isEmpty()) {
            val allPopular = items.filter { filterTab == SearchFilterTab.ALL || matchesTab(it.category, filterTab) }
            val popularResults = allPopular.map { item ->
                GlobalSearchResult(
                    item = item,
                    score = 0,
                    titleMatchRanges = emptyList(),
                    subtitleMatchRanges = emptyList(),
                    breadcrumbMatchRanges = emptyList()
                )
            }
            return GlobalSearchResponse(
                allMatchesCount = items.size,
                settingsMatchesCount = items.count { it.category == SearchCategory.SETTINGS },
                recordsMatchesCount = items.count { it.category == SearchCategory.RECORDS },
                infoMatchesCount = items.count { it.category == SearchCategory.INFO_GUIDE },
                results = popularResults
            )
        }

        val highlightTokens = expandHighlightTokens(tokens)
        val allMatched = mutableListOf<GlobalSearchResult>()

        for (item in items) {
            val normTitle = normalizeForSearch(item.title)
            val normSubtitle = normalizeForSearch(item.subtitle)
            val normBreadcrumb = normalizeForSearch(item.breadcrumb)
            val normBadge = normalizeForSearch(item.badgeText.orEmpty())
            val normKeywords = item.keywords.map { normalizeForSearch(it) }

            val combinedPool = buildString {
                append(normTitle)
                append(' ')
                append(normSubtitle)
                append(' ')
                append(normBreadcrumb)
                if (normBadge.isNotEmpty()) {
                    append(' ')
                    append(normBadge)
                }
                for (kw in normKeywords) {
                    if (kw.isNotEmpty()) {
                        append(' ')
                        append(kw)
                    }
                }
            }

            // Every token in the user's query must match directly OR via canonical alias inside the item's pool
            val allTokensMatch = tokens.all { token ->
                if (combinedPool.contains(token)) return@all true
                val tokenAliases = crossLanguagePairs
                    .filter { group -> group.any { term -> term == token || (token.length >= 2 && term.startsWith(token)) } }
                    .flatten()
                tokenAliases.any { alias -> combinedPool.contains(alias) }
            }

            if (!allTokensMatch) continue

            // Compute relevance score
            var score = 0
            if (normTitle.startsWith(normQuery)) score += 120
            else if (normTitle.contains(normQuery)) score += 80

            for (token in tokens) {
                when {
                    normTitle.startsWith(token) -> score += 50
                    normTitle.contains(token) -> score += 35
                    normSubtitle.contains(token) -> score += 20
                    normBreadcrumb.contains(token) -> score += 14
                    normBadge.contains(token) -> score += 18
                    normKeywords.any { it.contains(token) } -> score += 12
                    else -> score += 8 // alias match
                }
            }

            // Slight priority boost for settings & tools on single-word generic queries, while keeping recent records competitive
            score += when (item.category) {
                SearchCategory.SETTINGS -> 6
                SearchCategory.ACTIONS -> 5
                SearchCategory.INFO_GUIDE -> 4
                SearchCategory.RECORDS -> 3
            }

            allMatched.add(
                GlobalSearchResult(
                    item = item,
                    score = score,
                    titleMatchRanges = findRangesForNormalizedTokens(item.title, highlightTokens),
                    subtitleMatchRanges = findRangesForNormalizedTokens(item.subtitle, highlightTokens),
                    breadcrumbMatchRanges = findRangesForNormalizedTokens(item.breadcrumb, highlightTokens)
                )
            )
        }

        val sortedAll = allMatched.sortedWith(
            compareByDescending<GlobalSearchResult> { it.score }
                .thenBy { it.item.category.ordinal }
                .thenBy { it.item.title }
        )

        val settingsCount = sortedAll.count { it.item.category == SearchCategory.SETTINGS }
        val recordsCount = sortedAll.count { it.item.category == SearchCategory.RECORDS }
        val infoCount = sortedAll.count { it.item.category == SearchCategory.INFO_GUIDE }

        val filtered = if (filterTab == SearchFilterTab.ALL) {
            sortedAll
        } else {
            sortedAll.filter { matchesTab(it.item.category, filterTab) }
        }

        return GlobalSearchResponse(
            allMatchesCount = sortedAll.size,
            settingsMatchesCount = settingsCount,
            recordsMatchesCount = recordsCount,
            infoMatchesCount = infoCount,
            results = filtered
        )
    }

    private fun matchesTab(category: SearchCategory, tab: SearchFilterTab): Boolean {
        return when (tab) {
            SearchFilterTab.ALL -> true
            SearchFilterTab.SETTINGS -> category == SearchCategory.SETTINGS
            SearchFilterTab.RECORDS -> category == SearchCategory.RECORDS
            SearchFilterTab.INFO_GUIDE -> category == SearchCategory.INFO_GUIDE || category == SearchCategory.ACTIONS
        }
    }

    fun getQuickSuggestionQueries(effectiveLang: String): List<String> {
        val isBn = effectiveLang == "bn" || effectiveLang.startsWith("bn")
        return if (isBn) {
            listOf("বেতন", "ভাষা", "ওটি", "পে-স্লিপ", "নাইট বিল", "রিসাইকেল", "১৬৩৫৭", "মাতৃত্ব")
        } else {
            listOf("Salary", "Language", "OT", "Pay Slip", "Night Bill", "Trash", "16357", "Bonus")
        }
    }

    fun buildCatalog(
        context: Context,
        effectiveLang: String,
        profile: UserProfile,
        otRecords: List<OvertimeRecord>,
        pieceRecords: List<PieceRateRecord>,
        deductions: List<DeductionRecord>,
        hourlyRateFallback: Double
    ): List<GlobalSearchItem> {
        val lctx = LanguageManager.getLocalizedContext(context, effectiveLang)
        val isBnDigits = LanguageManager.isBengaliDigits(effectiveLang)

        val homeCrumb = lctx.getString(R.string.search_crumb_home)
        val otListCrumb = lctx.getString(R.string.search_crumb_ot_list)
        val pieceSlipCrumb = lctx.getString(R.string.search_crumb_piece_slip)
        val infoCrumb = lctx.getString(R.string.search_crumb_info)
        val profileCrumb = lctx.getString(R.string.search_crumb_profile)
        val settingsCrumb = lctx.getString(R.string.search_crumb_settings)

        val items = mutableListOf<GlobalSearchItem>()

        // ------------------------------------------------------------------
        // 1. SETTINGS & PROFILE CONFIGURATION
        // ------------------------------------------------------------------
        items.add(
            GlobalSearchItem(
                id = "setting_language",
                category = SearchCategory.SETTINGS,
                icon = GlobalSearchIcon.LANGUAGE,
                title = lctx.getString(R.string.app_language_label),
                subtitle = lctx.getString(R.string.search_item_language_sub),
                breadcrumb = settingsCrumb,
                keywords = listOf("language", "lang", "bangla", "bengali", "english", "hindi", "tamil", "arabic", "system", "ভাষা", "বাংলা", "ইংরেজি", "হিন্দি", "তামিল", "আরবি", "ভাষা পরিবর্তন"),
                isQuickPopular = true,
                destination = GlobalSearchDestination.OpenLanguagePicker
            )
        )
        items.add(
            GlobalSearchItem(
                id = "setting_app_customize",
                category = SearchCategory.SETTINGS,
                icon = GlobalSearchIcon.OT_LIST,
                title = lctx.getString(R.string.settings_app_customize_title),
                subtitle = "${lctx.getString(R.string.app_customize_ot_section)} • ${lctx.getString(R.string.app_customize_ot_entry_section)}",
                breadcrumb = settingsCrumb,
                keywords = listOf(
                    "customize", "app customize", "calendar", "list", "view mode", "ot ledger",
                    "quick hours", "punch time", "punch in", "punch out",
                    "কাস্টমাইজ", "অ্যাপ কাস্টমাইজ", "ক্যালেন্ডার", "তালিকা", "ওটি খাতা", "দ্রুত ঘণ্টা", "পাঞ্চ টাইম"
                ),
                destination = GlobalSearchDestination.OpenSettingsHub
            )
        )
        items.add(
            GlobalSearchItem(
                id = "setting_identity",
                category = SearchCategory.SETTINGS,
                icon = GlobalSearchIcon.PERSON,
                title = lctx.getString(R.string.edit_identity_title),
                subtitle = lctx.getString(R.string.search_item_identity_sub),
                breadcrumb = "$profileCrumb › ${lctx.getString(R.string.edit_identity_title)}",
                keywords = listOf("name", "company", "factory", "designation", "worker id", "card", "grade", "profile", "নাম", "কারখানা", "পদবী", "আইডি", "গ্রেড", "প্রোফাইল", profile.userName, profile.companyName, profile.workerId),
                isQuickPopular = true,
                destination = GlobalSearchDestination.OpenEditIdentity
            )
        )
        items.add(
            GlobalSearchItem(
                id = "setting_salary_auto",
                category = SearchCategory.SETTINGS,
                icon = GlobalSearchIcon.SALARY,
                title = lctx.getString(R.string.salary_structure_title),
                subtitle = lctx.getString(R.string.search_item_auto_mode_sub),
                breadcrumb = "$profileCrumb › ${lctx.getString(R.string.salary_structure_title)}",
                keywords = listOf("salary", "basic", "gross", "house rent", "medical", "750", "conveyance", "food", "labor law", "বেতন", "বেসিক", "গ্রস", "বাড়ি ভাড়া", "চিকিৎসা", "৭৫০", "খাদ্য", "যাতায়াত", "বেতন সেটআপ"),
                isQuickPopular = true,
                destination = GlobalSearchDestination.OpenSalarySetup(highlightField = "SALARY")
            )
        )
        items.add(
            GlobalSearchItem(
                id = "setting_salary_custom",
                category = SearchCategory.SETTINGS,
                icon = GlobalSearchIcon.SALARY,
                title = lctx.getString(R.string.mode_custom_tab),
                subtitle = lctx.getString(R.string.search_item_custom_mode_sub),
                breadcrumb = "$profileCrumb › ${lctx.getString(R.string.salary_structure_title)}",
                keywords = listOf("custom", "ot rate", "fixed", "hourly", "কাস্টম", "ওটি রেট", "ঘণ্টা রেট", "নিজস্ব নিয়ম"),
                destination = GlobalSearchDestination.OpenSalarySetup(highlightField = "SALARY")
            )
        )
        items.add(
            GlobalSearchItem(
                id = "setting_night_bill",
                category = SearchCategory.SETTINGS,
                icon = GlobalSearchIcon.NIGHT,
                title = lctx.getString(R.string.night_bill_label),
                subtitle = lctx.getString(R.string.search_item_night_bill_sub),
                breadcrumb = "$profileCrumb › ${lctx.getString(R.string.salary_structure_title)}",
                badgeText = if (profile.nightBillRate > 0) LaborLawCalculator.formatCurrency(profile.nightBillRate, isBnDigits) else null,
                keywords = listOf("night", "night bill", "নাইট", "নাইট বিল", "রাত", "রাতের বিল"),
                destination = GlobalSearchDestination.OpenSalarySetup(highlightField = "NIGHT_BILL")
            )
        )
        items.add(
            GlobalSearchItem(
                id = "setting_tiffin_bill",
                category = SearchCategory.SETTINGS,
                icon = GlobalSearchIcon.TIFFIN,
                title = lctx.getString(R.string.tiffin_bill_label),
                subtitle = lctx.getString(R.string.search_item_tiffin_bill_sub),
                breadcrumb = "$profileCrumb › ${lctx.getString(R.string.salary_structure_title)}",
                badgeText = if (profile.tiffinBillRate > 0) LaborLawCalculator.formatCurrency(profile.tiffinBillRate, isBnDigits) else null,
                keywords = listOf("tiffin", "tiffin bill", "snack", "টিফিন", "টিফিন বিল", "নাস্তা"),
                destination = GlobalSearchDestination.OpenSalarySetup(highlightField = "TIFFIN_BILL")
            )
        )
        items.add(
            GlobalSearchItem(
                id = "setting_attendance_bonus",
                category = SearchCategory.SETTINGS,
                icon = GlobalSearchIcon.BONUS,
                title = lctx.getString(R.string.search_item_bonus_rules_title),
                subtitle = lctx.getString(R.string.search_item_bonus_rules_sub),
                breadcrumb = "$profileCrumb › ${lctx.getString(R.string.salary_structure_title)}",
                badgeText = if (profile.attendanceBonus > 0) LaborLawCalculator.formatCurrency(profile.attendanceBonus, isBnDigits) else null,
                keywords = listOf("attendance", "bonus", "absent limit", "leave limit", "হাজিরা", "হাজিরা বোনাস", "বোনাস", "অনুপস্থিতি", "ছুটির সীমা"),
                destination = GlobalSearchDestination.OpenSalarySetup(highlightField = null)
            )
        )
        items.add(
            GlobalSearchItem(
                id = "setting_cloud_sync",
                category = SearchCategory.SETTINGS,
                icon = GlobalSearchIcon.CLOUD,
                title = "${lctx.getString(R.string.google_account_title)} & ${lctx.getString(R.string.auto_cloud_sync_title)}",
                subtitle = lctx.getString(R.string.search_item_cloud_sync_sub),
                breadcrumb = settingsCrumb,
                keywords = listOf("google", "account", "login", "sign in", "sign out", "cloud", "sync", "backup", "restore", "গুগল", "লগইন", "ক্লাউড", "ব্যাকআপ", "সিঙ্ক"),
                destination = GlobalSearchDestination.OpenSettingsHub
            )
        )
        items.add(
            GlobalSearchItem(
                id = "setting_trash_bin",
                category = SearchCategory.SETTINGS,
                icon = GlobalSearchIcon.TRASH,
                title = lctx.getString(R.string.trash_bin_title),
                subtitle = lctx.getString(R.string.trash_bin_subtitle),
                breadcrumb = settingsCrumb,
                keywords = listOf("trash", "recycle bin", "restore", "deleted", "রিসাইকেল বিন", "ট্র্যাশ", "ডিলিট", "ফেরত", "পুনরুদ্ধার"),
                isQuickPopular = true,
                destination = GlobalSearchDestination.OpenTrashBin
            )
        )
        items.add(
            GlobalSearchItem(
                id = "setting_whatsapp_privacy",
                category = SearchCategory.SETTINGS,
                icon = GlobalSearchIcon.SUPPORT,
                title = lctx.getString(R.string.whatsapp_support_btn),
                subtitle = lctx.getString(R.string.view_privacy_policy),
                breadcrumb = settingsCrumb,
                keywords = listOf("whatsapp", "support", "help", "privacy", "policy", "contact", "হোয়াটসঅ্যাপ", "সাপোর্ট", "যোগাযোগ", "প্রাইভেসি", "পলিসি"),
                destination = GlobalSearchDestination.OpenSettingsHub
            )
        )
        items.add(
            GlobalSearchItem(
                id = "setting_delete_all",
                category = SearchCategory.SETTINGS,
                icon = GlobalSearchIcon.DELETE,
                title = lctx.getString(R.string.delete_all_data_btn),
                subtitle = lctx.getString(R.string.settings_danger_zone_section),
                breadcrumb = settingsCrumb,
                keywords = listOf("delete all", "reset", "clear data", "wipe", "সব মুছুন", "ডিলিট", "রিসেট"),
                destination = GlobalSearchDestination.OpenSettingsHub
            )
        )

        // ------------------------------------------------------------------
        // 2. QUICK ACTIONS & MAIN SCREENS
        // ------------------------------------------------------------------
        items.add(
            GlobalSearchItem(
                id = "action_quick_add_ot",
                category = SearchCategory.ACTIONS,
                icon = GlobalSearchIcon.ADD_OT,
                title = lctx.getString(R.string.action_add_ot),
                subtitle = lctx.getString(R.string.action_todays_ot),
                breadcrumb = homeCrumb,
                keywords = listOf("add ot", "quick ot", "overtime", "entry", "ওটি যোগ", "আজকের ওটি", "ওভারটাইম"),
                isQuickPopular = true,
                destination = GlobalSearchDestination.OpenQuickOtAdd
            )
        )
        items.add(
            GlobalSearchItem(
                id = "action_target_goal",
                category = SearchCategory.ACTIONS,
                icon = GlobalSearchIcon.TARGET,
                title = lctx.getString(R.string.ot_target),
                subtitle = lctx.getString(R.string.change_target),
                breadcrumb = homeCrumb,
                keywords = listOf("target", "goal", "monthly target", "টার্গেট", "মাসিক টার্গেট", "লক্ষ্য"),
                destination = GlobalSearchDestination.OpenTargetGoal
            )
        )
        items.add(
            GlobalSearchItem(
                id = "action_advance_apon",
                category = SearchCategory.ACTIONS,
                icon = GlobalSearchIcon.ADVANCE,
                title = "${lctx.getString(R.string.advance_deduction)} & ${lctx.getString(R.string.apon_bazar)}",
                subtitle = "${lctx.getString(R.string.action_advance)} • ${lctx.getString(R.string.action_apon_bazar)}",
                breadcrumb = homeCrumb,
                keywords = listOf("advance", "apon bazar", "grocery", "deduction", "loan", "অগ্রিম", "অ্যাডভান্স", "আপন বাজার", "কর্তন", "বাকি"),
                destination = GlobalSearchDestination.OpenTab(0)
            )
        )
        items.add(
            GlobalSearchItem(
                id = "action_ot_list",
                category = SearchCategory.ACTIONS,
                icon = GlobalSearchIcon.OT_LIST,
                title = lctx.getString(R.string.tab_ot_list),
                subtitle = lctx.getString(R.string.recent_ot_entries),
                breadcrumb = otListCrumb,
                keywords = listOf("ot list", "records", "attendance", "history", "ওটি তালিকা", "হিসাব", "রেকর্ড"),
                destination = GlobalSearchDestination.OpenTab(1)
            )
        )
        items.add(
            GlobalSearchItem(
                id = "action_piece_ledger",
                category = SearchCategory.ACTIONS,
                icon = GlobalSearchIcon.PIECE_LEDGER,
                title = lctx.getString(R.string.tab_piece_rate_ledger),
                subtitle = lctx.getString(R.string.piece_rate_earnings),
                breadcrumb = pieceSlipCrumb,
                keywords = listOf("piece", "piece rate", "production", "পিস", "পিস রেট", "উৎপাদন"),
                destination = GlobalSearchDestination.OpenPieceOrSlipTab(subTab = 0)
            )
        )
        items.add(
            GlobalSearchItem(
                id = "action_add_piece",
                category = SearchCategory.ACTIONS,
                icon = GlobalSearchIcon.ADD_OT,
                title = lctx.getString(R.string.add_piece_work_title),
                subtitle = lctx.getString(R.string.tab_piece_rate_ledger),
                breadcrumb = pieceSlipCrumb,
                keywords = listOf("add piece", "পিস যোগ", "নতুন পিস"),
                destination = GlobalSearchDestination.OpenAddPieceWork
            )
        )
        items.add(
            GlobalSearchItem(
                id = "action_pay_slip_pdf",
                category = SearchCategory.ACTIONS,
                icon = GlobalSearchIcon.PAY_SLIP,
                title = lctx.getString(R.string.search_item_pay_slip_pdf_title),
                subtitle = lctx.getString(R.string.search_item_pay_slip_pdf_sub),
                breadcrumb = "$pieceSlipCrumb › ${lctx.getString(R.string.tab_pay_slip)}",
                keywords = listOf("pay slip", "payslip", "slip", "pdf", "download", "share", "পে-স্লিপ", "স্লিপ", "পিডিএফ", "ডাউনলোড", "শেয়ার"),
                isQuickPopular = true,
                destination = GlobalSearchDestination.OpenPieceOrSlipTab(subTab = 1)
            )
        )

        // ------------------------------------------------------------------
        // 3. INFO HUB TOOLS, GRADES, LABOR LAWS & RMG HELPLINES
        // ------------------------------------------------------------------
        items.add(
            GlobalSearchItem(
                id = "info_quick_ot_calc",
                category = SearchCategory.INFO_GUIDE,
                icon = GlobalSearchIcon.CALCULATOR,
                title = lctx.getString(R.string.info_calc_section_title),
                subtitle = lctx.getString(R.string.info_hub_tile_calc_sub),
                breadcrumb = "$infoCrumb › ${lctx.getString(R.string.info_quick_ot_btn)}",
                keywords = listOf("calculator", "quick ot", "hourly rate", "ক্যালকুলেটর", "ওটি হিসাব", "তাৎক্ষণিক ওটি"),
                isQuickPopular = true,
                destination = GlobalSearchDestination.OpenInfoWorkspace(InfoHubWorkspace.CALCULATOR)
            )
        )
        items.add(
            GlobalSearchItem(
                id = "info_grades_matrix",
                category = SearchCategory.INFO_GUIDE,
                icon = GlobalSearchIcon.GRADES,
                title = lctx.getString(R.string.info_grades_section_title),
                subtitle = lctx.getString(R.string.info_hub_tile_grades_sub),
                breadcrumb = "$infoCrumb › ${lctx.getString(R.string.info_quick_grades_btn)}",
                keywords = listOf(
                    "grade", "grade 1", "grade 2", "grade 3", "grade 4", "gazette", "2023",
                    "12500", "13500", "14250", "15050", "6700", "7400", "7882", "8390",
                    "গ্রেড", "গ্রেড ১", "গ্রেড ২", "গ্রেড ৩", "গ্রেড ৪", "গেজেট", "১২৫০০", "১৩৫০০", "১৪২৫০", "১৫০৫০"
                ),
                destination = GlobalSearchDestination.OpenInfoWorkspace(InfoHubWorkspace.GRADES)
            )
        )
        items.add(
            GlobalSearchItem(
                id = "info_slip_service",
                category = SearchCategory.INFO_GUIDE,
                icon = GlobalSearchIcon.SLIP_SERVICE,
                title = lctx.getString(R.string.info_slip_service_title),
                subtitle = lctx.getString(R.string.info_hub_tile_slip_sub),
                breadcrumb = "$infoCrumb › ${lctx.getString(R.string.info_quick_slip_service_btn)}",
                keywords = listOf("service benefit", "resign", "termination", "earned leave", "encashment", "verify pay slip", "সার্ভিস বেনিফিট", "রিজাইন", "চাকরি ছাড়া", "অর্জিত ছুটি", "বেতন-স্লিপ যাচাই"),
                destination = GlobalSearchDestination.OpenInfoWorkspace(InfoHubWorkspace.SLIP_AND_SERVICE)
            )
        )

        // Individual Labor Law topics (direct expand on tap!)
        RmgInfoCatalog.laborLawTopics.forEach { topic ->
            val topicTitle = lctx.getString(topic.titleRes)
            val topicSummary = lctx.getString(topic.summaryRes)
            val topicRef = lctx.getString(topic.sectionRefRes)
            val topicPoints = topic.pointsRes.map { lctx.getString(it) }
            val extraAlias = when (topic.id) {
                "ot_hours" -> listOf("section 100", "108", "double ot", "ওটি আইন", "৮ ঘণ্টা", "দ্বিগুণ ওটি")
                "leaves" -> listOf("casual leave", "sick leave", "earned leave", "10 days", "14 days", "নৈমিত্তিক ছুটি", "অসুস্থতা ছুটি", "অর্জিত ছুটি", "উৎসব ছুটি")
                "maternity" -> listOf("maternity", "16 weeks", "120 days", "মাতৃত্বকালীন", "মাতৃত্ব ছুটি", "১২০ দিন", "১৬ সপ্তাহ")
                "bonus" -> listOf("eid bonus", "festival bonus", "attendance bonus", "ঈদ বোনাস", "উৎসব বোনাস", "হাজিরা বোনাস")
                "notice_separation" -> listOf("resignation", "60 days notice", "27", "26", "চাকরি ছাড়া", "৬০ দিন", "নোটিশ", "সার্ভিস বেনিফিট")
                else -> emptyList()
            }
            items.add(
                GlobalSearchItem(
                    id = "info_law_${topic.id}",
                    category = SearchCategory.INFO_GUIDE,
                    icon = GlobalSearchIcon.LAW,
                    title = topicTitle,
                    subtitle = "$topicRef • $topicSummary",
                    breadcrumb = "$infoCrumb › ${lctx.getString(R.string.info_filter_labor_law)}",
                    keywords = topicPoints + extraAlias + listOf("labor law", "শ্রম আইন"),
                    destination = GlobalSearchDestination.OpenInfoWorkspace(
                        workspace = InfoHubWorkspace.LABOR_LAW,
                        lawTopicId = topic.id
                    )
                )
            )
        }

        // RMG Helplines (16357 & 16430 — Launch safe dialer directly)
        RmgInfoCatalog.helplines.forEach { helpline ->
            val displayNumber = if (isBnDigits) {
                LaborLawCalculator.toBengaliDigits(helpline.dialNumber)
            } else {
                helpline.dialNumber
            }
            items.add(
                GlobalSearchItem(
                    id = "info_helpline_${helpline.id}",
                    category = SearchCategory.INFO_GUIDE,
                    icon = GlobalSearchIcon.HELPLINE,
                    title = lctx.getString(helpline.titleRes),
                    subtitle = lctx.getString(helpline.descriptionRes),
                    breadcrumb = "$infoCrumb › ${lctx.getString(R.string.info_helpline_section_title)}",
                    badgeText = displayNumber,
                    keywords = listOf(
                        helpline.dialNumber,
                        LaborLawCalculator.toBengaliDigits(helpline.dialNumber),
                        lctx.getString(helpline.departmentRes),
                        "helpline", "call", "complaint", "legal aid", "dife", "কলিজা", "কল", "হেল্পলাইন", "অভিযোগ", "আইনি সহায়তা"
                    ),
                    isQuickPopular = helpline.dialNumber == "16357",
                    destination = GlobalSearchDestination.DialHelpline(helpline.dialNumber)
                )
            )
        }

        // ------------------------------------------------------------------
        // 4. LIVE USER RECORDS (OT, PIECE RATE, DEDUCTIONS)
        // ------------------------------------------------------------------
        otRecords.sortedByDescending { it.date }.forEach { record ->
            val formattedDate = if (isBnDigits) LaborLawCalculator.toBengaliDigits(record.date) else record.date
            val shiftLabel = resolveShiftLabel(lctx, record.shiftType, record.isHoliday)
            val hoursLabel = when (record.shiftType) {
                "ABSENT" -> lctx.getString(R.string.short_abs)
                "LEAVE" -> lctx.getString(R.string.short_leave)
                "WEEKLY_OFF" -> lctx.getString(R.string.short_off)
                else -> "${LaborLawCalculator.formatNumber(record.otHours, isBnDigits)} ${lctx.getString(R.string.hours_unit)}"
            }
            val effectiveRate = if (record.hourlyRateSnapshot > 0.0) record.hourlyRateSnapshot else hourlyRateFallback
            val amountText = if (record.shiftType == "ABSENT") {
                shiftLabel
            } else if (record.calculatedAmount > 0.0) {
                LaborLawCalculator.formatCurrency(record.calculatedAmount, isBnDigits)
            } else {
                LaborLawCalculator.formatCurrency(record.otHours * effectiveRate, isBnDigits)
            }
            val subPieces = buildList {
                add(shiftLabel)
                if (record.hasNightBill) add(lctx.getString(R.string.night_bill_label))
                if (record.hasTiffinBill) add(lctx.getString(R.string.tiffin_bill_label))
                if (record.note.isNotBlank()) add(record.note)
            }

            items.add(
                GlobalSearchItem(
                    id = "rec_ot_${record.id}_${record.date}",
                    category = SearchCategory.RECORDS,
                    icon = GlobalSearchIcon.RECORD_OT,
                    title = lctx.getString(R.string.search_item_ot_record_title_fmt, formattedDate, hoursLabel),
                    subtitle = subPieces.joinToString(" • "),
                    breadcrumb = "$otListCrumb › ${LanguageManager.formatYearMonth(record.yearMonth, effectiveLang)}",
                    badgeText = amountText,
                    keywords = listOfNotNull(
                        record.date,
                        LaborLawCalculator.toBengaliDigits(record.date),
                        record.yearMonth,
                        record.note,
                        record.shiftType,
                        if (OtCalendarHelper.isHolidayListOrFilterMatch(record)) "holiday হলিডে সরকারি ছুটি" else null,
                        if (record.hasNightBill) "night নাইট বিল" else null,
                        if (record.hasTiffinBill) "tiffin টিফিন বিল" else null,
                        "ot record ওটি"
                    ),
                    destination = GlobalSearchDestination.EditOtRecord(record.id, record.yearMonth)
                )
            )
        }

        pieceRecords.sortedByDescending { it.date }.forEach { piece ->
            val formattedDate = if (isBnDigits) LaborLawCalculator.toBengaliDigits(piece.date) else piece.date
            val countStr = LaborLawCalculator.formatNumber(piece.pieceCount.toDouble(), isBnDigits, 0)
            val amountStr = LaborLawCalculator.formatCurrency(piece.totalAmount, isBnDigits)
            val subtitle = lctx.getString(R.string.search_item_piece_record_sub_fmt, formattedDate, countStr, amountStr)
                .let { base -> if (piece.note.isNotBlank()) "$base • ${piece.note}" else base }

            items.add(
                GlobalSearchItem(
                    id = "rec_piece_${piece.id}",
                    category = SearchCategory.RECORDS,
                    icon = GlobalSearchIcon.RECORD_PIECE,
                    title = piece.itemName,
                    subtitle = subtitle,
                    breadcrumb = "$pieceSlipCrumb › ${LanguageManager.formatYearMonth(piece.yearMonth, effectiveLang)}",
                    badgeText = amountStr,
                    keywords = listOf(
                        piece.date,
                        LaborLawCalculator.toBengaliDigits(piece.date),
                        piece.yearMonth,
                        piece.itemName,
                        piece.note,
                        "piece পিস রেট"
                    ),
                    destination = GlobalSearchDestination.OpenPieceOrSlipTab(subTab = 0, yearMonth = piece.yearMonth)
                )
            )
        }

        deductions.sortedByDescending { it.date }.forEach { ded ->
            val formattedDate = if (isBnDigits) LaborLawCalculator.toBengaliDigits(ded.date) else ded.date
            val typeTitle = if (ded.type == "APON_BAZAR") {
                lctx.getString(R.string.apon_bazar)
            } else {
                lctx.getString(R.string.advance_deduction)
            }
            val amountStr = LaborLawCalculator.formatCurrency(ded.amount, isBnDigits)
            val subText = if (ded.description.isNotBlank()) {
                lctx.getString(R.string.search_item_deduction_sub_fmt, formattedDate, ded.description)
            } else {
                formattedDate
            }

            items.add(
                GlobalSearchItem(
                    id = "rec_ded_${ded.id}",
                    category = SearchCategory.RECORDS,
                    icon = GlobalSearchIcon.RECORD_DEDUCTION,
                    title = typeTitle,
                    subtitle = subText,
                    breadcrumb = "$homeCrumb › ${LanguageManager.formatYearMonth(ded.yearMonth, effectiveLang)}",
                    badgeText = "-$amountStr",
                    keywords = listOf(
                        ded.date,
                        LaborLawCalculator.toBengaliDigits(ded.date),
                        ded.yearMonth,
                        ded.description,
                        ded.type,
                        "advance apon bazar অগ্রিম আপন বাজার কর্তন"
                    ),
                    destination = GlobalSearchDestination.OpenTab(tabIndex = 0, yearMonth = ded.yearMonth)
                )
            )
        }

        return items
    }

    private fun resolveShiftLabel(lctx: Context, shiftType: String, isHoliday: Boolean): String {
        return when (shiftType) {
            "DAY" -> if (isHoliday) lctx.getString(R.string.shift_holiday) else lctx.getString(R.string.shift_day)
            "NIGHT" -> if (isHoliday) "${lctx.getString(R.string.shift_holiday)} • ${lctx.getString(R.string.shift_night)}" else lctx.getString(R.string.shift_night)
            "HOLIDAY" -> lctx.getString(R.string.shift_holiday)
            "WEEKLY_OFF" -> lctx.getString(R.string.shift_weekly_off)
            "LEAVE" -> lctx.getString(R.string.shift_leave)
            "ABSENT" -> lctx.getString(R.string.shift_absent)
            else -> shiftType
        }
    }
}
