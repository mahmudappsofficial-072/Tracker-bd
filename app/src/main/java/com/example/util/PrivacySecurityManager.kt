package com.example.util

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

object PrivacySecurityManager {

    private const val PREFS_NAME = "privacy_security_prefs"
    private const val KEY_ENABLED = "privacy_enabled"
    private const val KEY_COVER_TYPE = "cover_type"
    private const val KEY_AUTO_COVER_RECENTS = "auto_switch_cover_recents"
    private const val KEY_HIDE_RECENTS_LEGACY = "hide_recents"
    private const val KEY_NEUTRAL_NOTIF = "neutral_notifications"
    private const val KEY_SECRET_CODE_HASH = "secret_code_hash"
    private const val KEY_SECURITY_QUESTION_CODE = "security_question_code"
    private const val KEY_CUSTOM_SECURITY_QUESTION = "custom_security_question"
    private const val KEY_SECURITY_ANSWER_HASH = "security_answer_hash"
    private const val KEY_DECOY_EXPENSES = "decoy_expenses_json"

    private val _configFlow = MutableStateFlow(PrivacySecurityConfig())
    val configFlow: StateFlow<PrivacySecurityConfig> = _configFlow.asStateFlow()

    @Volatile
    private var isInitialized = false

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getConfig(context: Context): PrivacySecurityConfig {
        val loaded = readConfig(prefs(context))
        if (!isInitialized || _configFlow.value != loaded) {
            _configFlow.value = loaded
            isInitialized = true
        }
        return loaded
    }

    private fun readConfig(sp: SharedPreferences): PrivacySecurityConfig {
        val secretCodeHash = sp.getString(KEY_SECRET_CODE_HASH, "") ?: ""
        val rawEnabled = sp.getBoolean(KEY_ENABLED, false)
        // Self-healing guard: never stay locked if no valid secret code hash exists
        val safeEnabled = rawEnabled && secretCodeHash.isNotBlank()
        val autoCoverRecents = if (sp.contains(KEY_AUTO_COVER_RECENTS)) {
            sp.getBoolean(KEY_AUTO_COVER_RECENTS, true)
        } else {
            sp.getBoolean(KEY_HIDE_RECENTS_LEGACY, true)
        }
        return PrivacySecurityConfig(
            isEnabled = safeEnabled,
            coverType = StealthCoverType.fromCode(sp.getString(KEY_COVER_TYPE, StealthCoverType.CALCULATOR.code)),
            autoSwitchCoverInRecents = autoCoverRecents,
            neutralNotifications = sp.getBoolean(KEY_NEUTRAL_NOTIF, true),
            secretCodeHash = secretCodeHash,
            securityQuestionCode = SecurityQuestionPreset.fromCode(
                sp.getString(KEY_SECURITY_QUESTION_CODE, SecurityQuestionPreset.MOTHERS_NICKNAME.code)
            ).code,
            customSecurityQuestion = sp.getString(KEY_CUSTOM_SECURITY_QUESTION, "") ?: "",
            securityAnswerHash = sp.getString(KEY_SECURITY_ANSWER_HASH, "") ?: ""
        )
    }

    fun saveConfig(
        context: Context,
        config: PrivacySecurityConfig
    ) {
        val normalized = if (config.secretCodeHash.isBlank() && config.isEnabled) {
            config.copy(isEnabled = false)
        } else {
            config
        }

        prefs(context).edit()
            .putBoolean(KEY_ENABLED, normalized.isEnabled)
            .putString(KEY_COVER_TYPE, normalized.coverType.code)
            .putBoolean(KEY_AUTO_COVER_RECENTS, normalized.autoSwitchCoverInRecents)
            .putBoolean(KEY_NEUTRAL_NOTIF, normalized.neutralNotifications)
            .putString(KEY_SECRET_CODE_HASH, normalized.secretCodeHash)
            .putString(KEY_SECURITY_QUESTION_CODE, normalized.securityQuestionCode)
            .putString(KEY_CUSTOM_SECURITY_QUESTION, normalized.customSecurityQuestion.trim())
            .putString(KEY_SECURITY_ANSWER_HASH, normalized.securityAnswerHash)
            .apply()

        _configFlow.value = normalized
        isInitialized = true
    }

    fun setPrivacyEnabled(context: Context, enabled: Boolean) {
        val current = getConfig(context)
        saveConfig(context, current.copy(isEnabled = enabled))
    }

    fun resetSecretCode(context: Context, newHash: String) {
        val current = getConfig(context)
        saveConfig(context, current.copy(secretCodeHash = newHash))
    }

    fun disablePrivacySecurity(context: Context) {
        val current = getConfig(context)
        saveConfig(context, current.copy(isEnabled = false))
    }

    fun getDecoyExpenses(context: Context): List<DecoyExpenseEntry> {
        val raw = prefs(context).getString(KEY_DECOY_EXPENSES, null) ?: return emptyList()
        return parseDecoyExpensesJson(raw)
    }

    fun saveDecoyExpenses(context: Context, items: List<DecoyExpenseEntry>) {
        prefs(context).edit()
            .putString(KEY_DECOY_EXPENSES, encodeDecoyExpensesJson(items))
            .apply()
    }

    fun parseDecoyExpensesJson(raw: String): List<DecoyExpenseEntry> {
        return try {
            val arr = JSONArray(raw)
            buildList(arr.length()) {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    add(
                        DecoyExpenseEntry(
                            id = obj.optLong("id", System.currentTimeMillis() + i),
                            title = obj.optString("title", ""),
                            amount = obj.optDouble("amount", 0.0),
                            createdAt = obj.optLong("createdAt", System.currentTimeMillis())
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun encodeDecoyExpensesJson(items: List<DecoyExpenseEntry>): String {
        val arr = JSONArray()
        items.forEach { entry ->
            arr.put(
                JSONObject().apply {
                    put("id", entry.id)
                    put("title", entry.title)
                    put("amount", entry.amount)
                    put("createdAt", entry.createdAt)
                }
            )
        }
        return arr.toString()
    }
}
