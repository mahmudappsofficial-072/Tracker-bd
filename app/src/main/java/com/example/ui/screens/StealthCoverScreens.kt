package com.example.ui.screens

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.components.AutoFitSingleLineText
import com.example.util.CalculatorState
import com.example.util.CalculatorSubmitResult
import com.example.util.DecoyExpenseEntry
import com.example.util.LaborLawCalculator
import com.example.util.LanguageManager
import com.example.util.PrivacySecurityConfig
import com.example.util.PrivacySecurityManager
import com.example.util.ResponsiveUtils
import com.example.util.SecretCodeHasher
import com.example.util.StealthCalculatorEngine
import com.example.util.StealthCoverType
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun StealthCoverHost(
    config: PrivacySecurityConfig,
    effectiveLang: String,
    onUnlockSuccess: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Crossfade(
            targetState = config.coverType,
            label = "stealth_cover_crossfade"
        ) { coverType ->
            when (coverType) {
                StealthCoverType.CALCULATOR -> CalculatorCoverScreen(
                    secretCodeHash = config.secretCodeHash,
                    onUnlockSuccess = onUnlockSuccess
                )
                StealthCoverType.EXPENSE_LEDGER -> DailyLedgerCoverScreen(
                    secretCodeHash = config.secretCodeHash,
                    effectiveLang = effectiveLang,
                    onUnlockSuccess = onUnlockSuccess
                )
            }
        }
    }
}

private enum class CalcKeyTone {
    DIGIT,
    FUNCTION,
    OPERATOR,
    EQUALS
}

private data class CalcKeySpec(
    val label: String,
    val tone: CalcKeyTone,
    val testTag: String,
    val isBackspace: Boolean = false
)

@Composable
fun CalculatorCoverScreen(
    secretCodeHash: String,
    onUnlockSuccess: () -> Unit
) {
    val spacing = ResponsiveUtils.rememberAppSpacing()
    var calcState by remember { mutableStateOf(CalculatorState()) }

    val rows = remember {
        listOf(
            listOf(
                CalcKeySpec("AC", CalcKeyTone.FUNCTION, "calc_btn_ac"),
                CalcKeySpec("⌫", CalcKeyTone.FUNCTION, "calc_btn_bksp", isBackspace = true),
                CalcKeySpec("%", CalcKeyTone.FUNCTION, "calc_btn_pct"),
                CalcKeySpec("÷", CalcKeyTone.OPERATOR, "calc_btn_div")
            ),
            listOf(
                CalcKeySpec("7", CalcKeyTone.DIGIT, "calc_btn_7"),
                CalcKeySpec("8", CalcKeyTone.DIGIT, "calc_btn_8"),
                CalcKeySpec("9", CalcKeyTone.DIGIT, "calc_btn_9"),
                CalcKeySpec("×", CalcKeyTone.OPERATOR, "calc_btn_mul")
            ),
            listOf(
                CalcKeySpec("4", CalcKeyTone.DIGIT, "calc_btn_4"),
                CalcKeySpec("5", CalcKeyTone.DIGIT, "calc_btn_5"),
                CalcKeySpec("6", CalcKeyTone.DIGIT, "calc_btn_6"),
                CalcKeySpec("−", CalcKeyTone.OPERATOR, "calc_btn_sub")
            ),
            listOf(
                CalcKeySpec("1", CalcKeyTone.DIGIT, "calc_btn_1"),
                CalcKeySpec("2", CalcKeyTone.DIGIT, "calc_btn_2"),
                CalcKeySpec("3", CalcKeyTone.DIGIT, "calc_btn_3"),
                CalcKeySpec("+", CalcKeyTone.OPERATOR, "calc_btn_add")
            ),
            listOf(
                CalcKeySpec("0", CalcKeyTone.DIGIT, "calc_btn_0"),
                CalcKeySpec("00", CalcKeyTone.DIGIT, "calc_btn_00"),
                CalcKeySpec(".", CalcKeyTone.DIGIT, "calc_btn_dot"),
                CalcKeySpec("=", CalcKeyTone.EQUALS, "calc_btn_eq")
            )
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = spacing.sheetBodyH, vertical = spacing.sheetHeaderV)
            .testTag("stealth_calc_screen"),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        // Subtle everyday calculator header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = spacing.rowGapSm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacing.rowGapSm)
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(36.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Calculate,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Text(
                text = stringResource(R.string.calc_cover_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        // Display Panel
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(vertical = spacing.rowGapMd),
            shape = RoundedCornerShape(spacing.cardRadius),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            tonalElevation = 1.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = spacing.cardPadding, vertical = spacing.cardPadding),
                verticalArrangement = Arrangement.Bottom,
                horizontalAlignment = Alignment.End
            ) {
                if (calcState.expression.isNotBlank()) {
                    Text(
                        text = calcState.expression,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFeatureSettings = "tnum"
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.End
                    )
                    Spacer(modifier = Modifier.height(spacing.rowGapSm))
                }
                AutoFitSingleLineText(
                    text = calcState.currentInput,
                    style = MaterialTheme.typography.displayMedium.copy(
                        fontFeatureSettings = "tnum"
                    ),
                    fontWeight = FontWeight.SemiBold,
                    color = if (calcState.isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                    maxFontSize = 52.sp,
                    minFontSize = 22.sp,
                    textAlign = TextAlign.End,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("calc_display")
                )
            }
        }

        // Keypad Grid
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 520.dp)
                .align(Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(spacing.rowGapMd)
        ) {
            rows.forEach { rowKeys ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(spacing.rowGapMd)
                ) {
                    rowKeys.forEach { key ->
                        val (bgColor, fgColor) = when (key.tone) {
                            CalcKeyTone.DIGIT -> MaterialTheme.colorScheme.surfaceContainerHigh to MaterialTheme.colorScheme.onSurface
                            CalcKeyTone.FUNCTION -> if (key.label == "AC") {
                                MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.onErrorContainer
                            } else {
                                MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
                            }
                            CalcKeyTone.OPERATOR -> MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
                            CalcKeyTone.EQUALS -> MaterialTheme.colorScheme.primary to MaterialTheme.colorScheme.onPrimary
                        }

                        Surface(
                            onClick = {
                                when {
                                    key.label == "AC" -> {
                                        calcState = StealthCalculatorEngine.pressClear()
                                    }
                                    key.isBackspace -> {
                                        calcState = StealthCalculatorEngine.pressBackspace(calcState)
                                    }
                                    key.label == "%" -> {
                                        calcState = StealthCalculatorEngine.pressPercent(calcState)
                                    }
                                    key.label == "." -> {
                                        calcState = StealthCalculatorEngine.pressDot(calcState)
                                    }
                                    key.tone == CalcKeyTone.OPERATOR -> {
                                        calcState = StealthCalculatorEngine.pressOperator(calcState, key.label[0])
                                    }
                                    key.tone == CalcKeyTone.EQUALS -> {
                                        when (
                                            val res = StealthCalculatorEngine.pressEqualsOrUnlock(
                                                state = calcState,
                                                secretCodeHash = secretCodeHash,
                                                allowUnlock = true
                                            )
                                        ) {
                                            CalculatorSubmitResult.UnlockTriggered -> {
                                                calcState = CalculatorState()
                                                onUnlockSuccess()
                                            }
                                            is CalculatorSubmitResult.Evaluated -> {
                                                calcState = res.nextState
                                            }
                                        }
                                    }
                                    else -> {
                                        calcState = StealthCalculatorEngine.pressDigit(calcState, key.label)
                                    }
                                }
                            },
                            shape = RoundedCornerShape(18.dp),
                            color = bgColor,
                            contentColor = fgColor,
                            tonalElevation = if (key.tone == CalcKeyTone.DIGIT) 1.dp else 2.dp,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 60.dp)
                                .testTag(key.testTag)
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 14.dp)
                            ) {
                                if (key.isBackspace) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.Backspace,
                                        contentDescription = "Backspace",
                                        tint = fgColor,
                                        modifier = Modifier.size(22.dp)
                                    )
                                } else {
                                    Text(
                                        text = key.label,
                                        fontSize = if (key.tone == CalcKeyTone.OPERATOR || key.tone == CalcKeyTone.EQUALS) 24.sp else 22.sp,
                                        fontWeight = if (key.tone == CalcKeyTone.DIGIT) FontWeight.Medium else FontWeight.Bold,
                                        color = fgColor,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun DailyLedgerCoverScreen(
    secretCodeHash: String,
    effectiveLang: String,
    onUnlockSuccess: () -> Unit
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val spacing = ResponsiveUtils.rememberAppSpacing()
    val isBnDigits = LanguageManager.isBengaliDigits(effectiveLang)
    val localizedCtx = remember(context, effectiveLang) {
        LanguageManager.getLocalizedContext(context, effectiveLang)
    }

    var expenses by remember {
        mutableStateOf(PrivacySecurityManager.getDecoyExpenses(context))
    }
    var itemTitle by remember { mutableStateOf("") }
    var quickInput by remember { mutableStateOf("") }

    val totalAmount = remember(expenses) {
        expenses.sumOf { it.amount }
    }

    fun handleEvaluateOrUnlock() {
        val trimmed = quickInput.trim()
        if (trimmed.isEmpty()) return
        if (SecretCodeHasher.matches(trimmed, secretCodeHash)) {
            quickInput = ""
            itemTitle = ""
            focusManager.clearFocus()
            onUnlockSuccess()
            return
        }
        val evaluated = StealthCalculatorEngine.evaluateInlineExpression(trimmed)
        if (evaluated != null) {
            quickInput = StealthCalculatorEngine.formatCalcNumber(evaluated)
        }
    }

    fun handleAddExpense() {
        val raw = quickInput.trim()
        if (raw.isEmpty()) return
        val amount = StealthCalculatorEngine.evaluateInlineExpression(raw) ?: return
        if (amount <= 0.0) return

        val entry = DecoyExpenseEntry(
            id = System.currentTimeMillis(),
            title = itemTitle.trim().ifEmpty { localizedCtx.getString(R.string.ledger_default_item_name) },
            amount = amount,
            createdAt = System.currentTimeMillis()
        )
        val updated = listOf(entry) + expenses
        expenses = updated
        PrivacySecurityManager.saveDecoyExpenses(context, updated)
        itemTitle = ""
        quickInput = ""
        focusManager.clearFocus()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = spacing.sheetBodyH, vertical = spacing.sheetHeaderV)
            .testTag("stealth_ledger_screen")
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = spacing.rowGapMd),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacing.rowGapMd)
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier.size(40.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.AccountBalanceWallet,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            Text(
                text = stringResource(R.string.ledger_cover_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        // Total Summary Hero Card
        Card(
            shape = RoundedCornerShape(spacing.heroRadius),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(spacing.cardPadding),
                verticalArrangement = Arrangement.spacedBy(spacing.rowGapSm)
            ) {
                Text(
                    text = stringResource(R.string.ledger_total_expense_label),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                )
                AutoFitSingleLineText(
                    text = LaborLawCalculator.formatCurrency(totalAmount, isBnDigits),
                    style = MaterialTheme.typography.headlineMedium.copy(
                        fontFeatureSettings = "tnum"
                    ),
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    minFontSize = 18.sp
                )
            }
        }

        Spacer(modifier = Modifier.height(spacing.sectionGap))

        // Add Expense & Inline Quick Calc Card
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
                OutlinedTextField(
                    value = itemTitle,
                    onValueChange = { itemTitle = it },
                    placeholder = { Text(stringResource(R.string.ledger_item_title_hint)) },
                    singleLine = true,
                    shape = RoundedCornerShape(spacing.subCardRadius),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ledger_title_input")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(spacing.rowGapSm),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = quickInput,
                        onValueChange = { quickInput = it },
                        label = { Text(stringResource(R.string.ledger_quick_calc_label)) },
                        placeholder = { Text(stringResource(R.string.ledger_quick_calc_hint)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Text,
                            imeAction = ImeAction.Done
                        ),
                        keyboardActions = KeyboardActions(
                            onDone = { handleEvaluateOrUnlock() }
                        ),
                        shape = RoundedCornerShape(spacing.subCardRadius),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("ledger_quick_input")
                    )

                    FilledTonalButton(
                        onClick = { handleEvaluateOrUnlock() },
                        shape = RoundedCornerShape(spacing.subCardRadius),
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
                        modifier = Modifier
                            .heightIn(min = 52.dp)
                            .testTag("ledger_eval_eq_btn")
                    ) {
                        Text(
                            text = "=",
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                // Quick arithmetic chips for easy mobile typing
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(spacing.rowGapSm)
                ) {
                    listOf("+", "-", "×", "÷").forEach { sym ->
                        FilledTonalButton(
                            onClick = { quickInput += sym },
                            shape = RoundedCornerShape(spacing.badgeRadius),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                        ) {
                            Text(text = sym, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                Button(
                    onClick = { handleAddExpense() },
                    shape = RoundedCornerShape(spacing.subCardRadius),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = spacing.minTouchTarget)
                        .testTag("ledger_add_btn")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        modifier = Modifier.size(spacing.iconMd)
                    )
                    Spacer(modifier = Modifier.width(spacing.rowGapSm))
                    Text(
                        text = stringResource(R.string.ledger_add_btn),
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(spacing.sectionGap))

        // Expense List
        if (expenses.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(R.string.ledger_empty_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = spacing.cardPadding)
                )
            }
        } else {
            val timeFmt = remember(effectiveLang) {
                SimpleDateFormat("dd MMM, hh:mm a", Locale.forLanguageTag(effectiveLang))
            }
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                verticalArrangement = Arrangement.spacedBy(spacing.rowGapSm),
                contentPadding = PaddingValues(bottom = spacing.cardPadding)
            ) {
                items(expenses, key = { it.id }) { entry ->
                    Card(
                        shape = RoundedCornerShape(spacing.subCardRadius),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = spacing.listItemPadding, vertical = spacing.rowGapSm),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = entry.title,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = timeFmt.format(Date(entry.createdAt)),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(modifier = Modifier.width(spacing.rowGapSm))
                            Text(
                                text = LaborLawCalculator.formatCurrency(entry.amount, isBnDigits),
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontFeatureSettings = "tnum"
                                ),
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            IconButton(
                                onClick = {
                                    val updated = expenses.filterNot { it.id == entry.id }
                                    expenses = updated
                                    PrivacySecurityManager.saveDecoyExpenses(context, updated)
                                },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = stringResource(R.string.ledger_delete_cd),
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
