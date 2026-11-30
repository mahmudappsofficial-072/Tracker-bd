package com.example.util

import android.content.ComponentName
import android.content.Context
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

object PrivacySecurityManager {

    private const val PREFS_NAME = "privacy_security_prefs"
    private const val KEY_ENABLED = "privacy_enabled"
    private const val KEY_COVER_TYPE = "cover_type"
    private const val KEY_CHANGE_ICON = "change_launcher_icon"
    private const val KEY_HIDE_RECENTS = "hide_recents"
    private const val KEY_NEUTRAL_NOTIF = "neutral_notifications"
    private const val KEY_SECRET_CODE_HASH = "secret_code_hash"
    private const val KEY_DECOY_EXPENSES = "decoy_expenses_json"

    private const val ALIAS_DEFAULT = "com.example.DefaultLauncherAlias"
    private const val ALIAS_CALC = "com.example.CalculatorLauncherAlias"
    private const val ALIAS_LEDGER = "com.example.LedgerLauncherAlias"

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
        return PrivacySecurityConfig(
            isEnabled = sp.getBoolean(KEY_ENABLED, false),
            coverType = StealthCoverType.fromCode(sp.getString(KEY_COVER_TYPE, StealthCoverType.CALCULATOR.code)),
            changeLauncherIcon = sp.getBoolean(KEY_CHANGE_ICON, true),
            hideRecentsAndScreenshots = sp.getBoolean(KEY_HIDE_RECENTS, true),
            neutralNotifications = sp.getBoolean(KEY_NEUTRAL_NOTIF, true),
            secretCodeHash = sp.getString(KEY_SECRET_CODE_HASH, "") ?: ""
        )
    }

    fun saveConfig(
        context: Context,
        config: PrivacySecurityConfig,
        syncLauncherAlias: Boolean = true
    ) {
        val normalized = if (config.secretCodeHash.isBlank() && config.isEnabled) {
            config.copy(isEnabled = false)
        } else {
            config
        }

        prefs(context).edit()
            .putBoolean(KEY_ENABLED, normalized.isEnabled)
            .putString(KEY_COVER_TYPE, normalized.coverType.code)
            .putBoolean(KEY_CHANGE_ICON, normalized.changeLauncherIcon)
            .putBoolean(KEY_HIDE_RECENTS, normalized.hideRecentsAndScreenshots)
            .putBoolean(KEY_NEUTRAL_NOTIF, normalized.neutralNotifications)
            .putString(KEY_SECRET_CODE_HASH, normalized.secretCodeHash)
            .apply()

        _configFlow.value = normalized
        isInitialized = true

        if (syncLauncherAlias) {
            applyLauncherAlias(context.applicationContext, normalized)
        }
    }

    fun setPrivacyEnabled(context: Context, enabled: Boolean) {
        val current = getConfig(context)
        saveConfig(context, current.copy(isEnabled = enabled), syncLauncherAlias = true)
    }

    fun applyLauncherAlias(context: Context, config: PrivacySecurityConfig) {
        try {
            val pm = context.packageManager
            val pkg = context.packageName
            val targetAlias = when {
                !config.isEnabled || !config.changeLauncherIcon -> ALIAS_DEFAULT
                config.coverType == StealthCoverType.CALCULATOR -> ALIAS_CALC
                config.coverType == StealthCoverType.EXPENSE_LEDGER -> ALIAS_LEDGER
                else -> ALIAS_DEFAULT
            }

            listOf(ALIAS_DEFAULT, ALIAS_CALC, ALIAS_LEDGER).forEach { alias ->
                val state = if (alias == targetAlias) {
                    PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                } else {
                    PackageManager.COMPONENT_ENABLED_STATE_DISABLED
                }
                val comp = ComponentName(pkg, alias)
                if (pm.getComponentEnabledSetting(comp) != state) {
                    pm.setComponentEnabledSetting(comp, state, PackageManager.DONT_KILL_APP)
                }
            }
        } catch (e: Exception) {
            Log.w("PrivacySecurityManager", "Launcher alias switch skipped: ${e.message}")
        }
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
