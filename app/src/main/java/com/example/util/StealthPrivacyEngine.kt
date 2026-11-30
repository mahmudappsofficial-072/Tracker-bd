package com.example.util

import java.security.MessageDigest
import java.util.Locale
import kotlin.math.abs

enum class StealthCoverType(val code: String) {
    CALCULATOR("CALCULATOR"),
    EXPENSE_LEDGER("EXPENSE_LEDGER");

    companion object {
        fun fromCode(code: String?): StealthCoverType =
            entries.firstOrNull { it.code == code } ?: CALCULATOR
    }
}

enum class SecurityQuestionPreset(val code: String) {
    MOTHERS_NICKNAME("MOTHERS_NICKNAME"),
    BIRTH_YEAR("BIRTH_YEAR"),
    HOME_DISTRICT("HOME_DISTRICT"),
    FAVORITE_FOOD("FAVORITE_FOOD"),
    CUSTOM("CUSTOM");

    companion object {
        fun fromCode(code: String?): SecurityQuestionPreset =
            entries.firstOrNull { it.code == code } ?: MOTHERS_NICKNAME
    }
}

data class PrivacySecurityConfig(
    val isEnabled: Boolean = false,
    val coverType: StealthCoverType = StealthCoverType.CALCULATOR,
    val autoSwitchCoverInRecents: Boolean = true,
    val neutralNotifications: Boolean = true,
    val secretCodeHash: String = "",
    val securityQuestionCode: String = SecurityQuestionPreset.MOTHERS_NICKNAME.code,
    val customSecurityQuestion: String = "",
    val securityAnswerHash: String = ""
) {
    val hasConfiguredCode: Boolean
        get() = secretCodeHash.isNotBlank()

    val hasConfiguredRecoveryQuestion: Boolean
        get() = securityAnswerHash.isNotBlank() &&
            (SecurityQuestionPreset.fromCode(securityQuestionCode) != SecurityQuestionPreset.CUSTOM ||
                customSecurityQuestion.isNotBlank())

    val canEnableSafely: Boolean
        get() = hasConfiguredCode && hasConfiguredRecoveryQuestion
}

data class DecoyExpenseEntry(
    val id: Long,
    val title: String,
    val amount: Double,
    val createdAt: Long
)

object SecretCodeHasher {
    private const val SALT = "ot_bd_privacy_security_v1:"
    private val VALID_CODE_REGEX = Regex("^\\d{4,6}$")

    fun normalizeDigits(raw: String): String {
        return LaborLawCalculator.toEnglishDigits(raw.trim())
    }

    fun isValidCodeFormat(rawCode: String): Boolean {
        return VALID_CODE_REGEX.matches(normalizeDigits(rawCode))
    }

    fun hashCode(rawCode: String): String {
        val normalized = normalizeDigits(rawCode)
        require(VALID_CODE_REGEX.matches(normalized)) { "Secret code must be 4-6 digits." }
        val bytes = MessageDigest.getInstance("SHA-256")
            .digest((SALT + normalized).toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }

    fun matches(rawInput: String, storedHash: String): Boolean {
        if (storedHash.isBlank()) return false
        val normalized = normalizeDigits(rawInput)
        if (!VALID_CODE_REGEX.matches(normalized)) return false
        val bytes = MessageDigest.getInstance("SHA-256")
            .digest((SALT + normalized).toByteArray(Charsets.UTF_8))
        val candidateHash = bytes.joinToString("") { "%02x".format(it) }
        return MessageDigest.isEqual(
            candidateHash.toByteArray(Charsets.US_ASCII),
            storedHash.toByteArray(Charsets.US_ASCII)
        )
    }
}

object SecurityAnswerHasher {
    private const val SALT = "ot_bd_privacy_answer_v1:"
    private val WHITESPACE_REGEX = Regex("\\s+")

    fun normalizeAnswer(raw: String): String {
        val normalizedDigits = LaborLawCalculator.toEnglishDigits(raw.trim())
        return normalizedDigits.replace(WHITESPACE_REGEX, " ").lowercase(Locale.ROOT)
    }

    fun isValidAnswer(raw: String): Boolean {
        return normalizeAnswer(raw).length >= 2
    }

    fun hashAnswer(raw: String): String {
        val normalized = normalizeAnswer(raw)
        require(normalized.length >= 2) { "Security answer must be at least 2 characters." }
        val bytes = MessageDigest.getInstance("SHA-256")
            .digest((SALT + normalized).toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }

    fun matches(rawInput: String, storedHash: String): Boolean {
        if (storedHash.isBlank()) return false
        val normalized = normalizeAnswer(rawInput)
        if (normalized.length < 2) return false
        val bytes = MessageDigest.getInstance("SHA-256")
            .digest((SALT + normalized).toByteArray(Charsets.UTF_8))
        val candidateHash = bytes.joinToString("") { "%02x".format(it) }
        return MessageDigest.isEqual(
            candidateHash.toByteArray(Charsets.US_ASCII),
            storedHash.toByteArray(Charsets.US_ASCII)
        )
    }
}

data class CalculatorState(
    val expression: String = "",
    val currentInput: String = "0",
    val pendingOperator: Char? = null,
    val accumulator: Double? = null,
    val isResultShown: Boolean = false,
    val isError: Boolean = false
)

sealed class CalculatorSubmitResult {
    data object UnlockTriggered : CalculatorSubmitResult()
    data class Evaluated(val nextState: CalculatorState) : CalculatorSubmitResult()
}

object StealthCalculatorEngine {

    fun pressDigit(state: CalculatorState, digit: String): CalculatorState {
        val clean = digit.filter { it.isDigit() }
        if (clean.isEmpty()) return state

        if (state.isError) {
            val start = if (clean == "00" || clean == "0") "0" else clean
            return CalculatorState(currentInput = start)
        }
        if (state.isResultShown && state.pendingOperator == null) {
            val start = if (clean == "00" || clean == "0") "0" else clean
            return CalculatorState(currentInput = start)
        }

        val current = if (state.isResultShown) "0" else state.currentInput
        val nextInput = if (current == "0") {
            if (clean == "00" || clean == "0") "0" else clean
        } else {
            if (current.length + clean.length <= 15) current + clean else current
        }
        return state.copy(currentInput = nextInput, isResultShown = false)
    }

    fun pressDot(state: CalculatorState): CalculatorState {
        if (state.isError) return CalculatorState(currentInput = "0.")
        if (state.isResultShown && state.pendingOperator == null) {
            return CalculatorState(currentInput = "0.")
        }
        val base = if (state.isResultShown) "0" else state.currentInput
        if (base.contains('.')) return state
        return state.copy(currentInput = "$base.", isResultShown = false)
    }

    fun pressBackspace(state: CalculatorState): CalculatorState {
        if (state.isError) return CalculatorState()
        if (state.isResultShown) return state
        val next = if (state.currentInput.length <= 1) "0" else state.currentInput.dropLast(1)
        return state.copy(currentInput = next)
    }

    fun pressClear(): CalculatorState = CalculatorState()

    fun pressPercent(state: CalculatorState): CalculatorState {
        if (state.isError) return CalculatorState()
        val value = state.currentInput.toDoubleOrNull() ?: return state
        val pct = if (state.accumulator != null && (state.pendingOperator == '+' || state.pendingOperator == '-')) {
            state.accumulator * (value / 100.0)
        } else {
            value / 100.0
        }
        return state.copy(
            currentInput = formatCalcNumber(pct),
            isResultShown = false
        )
    }

    fun pressOperator(state: CalculatorState, op: Char): CalculatorState {
        val normalizedOp = normalizeOp(op)
        if (state.isError) return CalculatorState()

        val currentVal = state.currentInput.toDoubleOrNull() ?: 0.0
        if (state.pendingOperator != null && state.accumulator != null && !state.isResultShown) {
            val computed = applyOp(state.accumulator, currentVal, state.pendingOperator)
                ?: return CalculatorState(currentInput = "Error", isError = true)
            val formatted = formatCalcNumber(computed)
            return CalculatorState(
                expression = "$formatted ${displayOp(normalizedOp)}",
                currentInput = formatted,
                pendingOperator = normalizedOp,
                accumulator = computed,
                isResultShown = true
            )
        }
        val base = state.accumulator?.takeIf { state.isResultShown && state.pendingOperator != null } ?: currentVal
        val baseFormatted = formatCalcNumber(base)
        return CalculatorState(
            expression = "$baseFormatted ${displayOp(normalizedOp)}",
            currentInput = baseFormatted,
            pendingOperator = normalizedOp,
            accumulator = base,
            isResultShown = true
        )
    }

    fun pressEqualsOrUnlock(
        state: CalculatorState,
        secretCodeHash: String,
        allowUnlock: Boolean = true
    ): CalculatorSubmitResult {
        if (allowUnlock && state.pendingOperator == null && !state.isResultShown && !state.isError) {
            if (SecretCodeHasher.matches(state.currentInput, secretCodeHash)) {
                return CalculatorSubmitResult.UnlockTriggered
            }
        }

        if (state.isError) return CalculatorSubmitResult.Evaluated(CalculatorState())

        val op = state.pendingOperator
        val acc = state.accumulator
        if (op == null || acc == null) {
            val value = state.currentInput.toDoubleOrNull() ?: 0.0
            val formatted = formatCalcNumber(value)
            return CalculatorSubmitResult.Evaluated(
                CalculatorState(
                    expression = "",
                    currentInput = formatted,
                    isResultShown = true
                )
            )
        }

        val rhs = state.currentInput.toDoubleOrNull() ?: 0.0
        val result = applyOp(acc, rhs, op)
            ?: return CalculatorSubmitResult.Evaluated(
                CalculatorState(
                    expression = "${formatCalcNumber(acc)} ${displayOp(op)} ${formatCalcNumber(rhs)} =",
                    currentInput = "Error",
                    isError = true,
                    isResultShown = true
                )
            )
        val formattedResult = formatCalcNumber(result)
        return CalculatorSubmitResult.Evaluated(
            CalculatorState(
                expression = "${formatCalcNumber(acc)} ${displayOp(op)} ${formatCalcNumber(rhs)} =",
                currentInput = formattedResult,
                pendingOperator = null,
                accumulator = null,
                isResultShown = true
            )
        )
    }

    /**
     * Evaluates a typed inline arithmetic expression like "250+150" or checks secret code unlock
     * for Daily Ledger's quick-entry bar.
     */
    fun evaluateInlineExpression(raw: String): Double? {
        val cleaned = LaborLawCalculator.toEnglishDigits(raw)
            .replace("×", "*")
            .replace("÷", "/")
            .replace("−", "-")
            .replace("\\s+".toRegex(), "")
        if (cleaned.isBlank()) return null

        val direct = cleaned.toDoubleOrNull()
        if (direct != null) return direct

        // Simple left-to-right arithmetic evaluation supporting + - * /
        val tokens = mutableListOf<String>()
        var current = StringBuilder()
        for ((idx, ch) in cleaned.withIndex()) {
            val isUnarySign = (ch == '-' || ch == '+') && (idx == 0 || cleaned[idx - 1] in listOf('+', '-', '*', '/'))
            if (!isUnarySign && ch in listOf('+', '-', '*', '/')) {
                if (current.isEmpty()) return null
                tokens.add(current.toString())
                tokens.add(ch.toString())
                current = StringBuilder()
            } else {
                current.append(ch)
            }
        }
        if (current.isEmpty()) return null
        tokens.add(current.toString())
        if (tokens.size < 3 || tokens.size % 2 == 0) return null

        // First pass: * and /
        val collapsed = mutableListOf<String>()
        var i = 0
        while (i < tokens.size) {
            val tok = tokens[i]
            if ((tok == "*" || tok == "/") && collapsed.isNotEmpty() && i + 1 < tokens.size) {
                val lhs = collapsed.removeAt(collapsed.lastIndex).toDoubleOrNull() ?: return null
                val rhs = tokens[i + 1].toDoubleOrNull() ?: return null
                val res = applyOp(lhs, rhs, tok[0]) ?: return null
                collapsed.add(res.toString())
                i += 2
            } else {
                collapsed.add(tok)
                i += 1
            }
        }

        var total = collapsed.firstOrNull()?.toDoubleOrNull() ?: return null
        var j = 1
        while (j + 1 < collapsed.size) {
            val op = collapsed[j].firstOrNull() ?: return null
            val rhs = collapsed[j + 1].toDoubleOrNull() ?: return null
            total = applyOp(total, rhs, op) ?: return null
            j += 2
        }
        return total
    }

    private fun normalizeOp(op: Char): Char = when (op) {
        '×' -> '*'
        '÷' -> '/'
        '−' -> '-'
        else -> op
    }

    private fun displayOp(op: Char): String = when (op) {
        '*' -> "×"
        '/' -> "÷"
        '-' -> "−"
        else -> op.toString()
    }

    private fun applyOp(lhs: Double, rhs: Double, op: Char): Double? = when (op) {
        '+' -> lhs + rhs
        '-' -> lhs - rhs
        '*' -> lhs * rhs
        '/' -> if (abs(rhs) < 1e-12) null else lhs / rhs
        else -> rhs
    }

    fun formatCalcNumber(value: Double): String {
        if (value.isNaN() || value.isInfinite()) return "Error"
        val clean = if (abs(value) < 1e-10) 0.0 else value
        val asLong = clean.toLong()
        return if (abs(clean - asLong.toDouble()) < 1e-9 && abs(clean) < 1e14) {
            asLong.toString()
        } else {
            String.format(Locale.US, "%.8f", clean)
                .trimEnd('0')
                .trimEnd('.')
        }
    }
}
