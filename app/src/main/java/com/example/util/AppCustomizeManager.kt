package com.example.util

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class OtEntryInputMode {
    QUICK_HOURS,
    PUNCH_TIME
}

object AppCustomizeManager {

    private const val PREFS_NAME = "app_customize_prefs"
    private const val KEY_OT_DISPLAY_MODE = "ot_list_display_mode"
    private const val KEY_OT_ENTRY_INPUT_MODE = "ot_entry_input_mode"

    private val _otDisplayModeFlow = MutableStateFlow(OtListDisplayMode.LIST)
    val otDisplayModeFlow: StateFlow<OtListDisplayMode> = _otDisplayModeFlow.asStateFlow()

    private val _otEntryInputModeFlow = MutableStateFlow(OtEntryInputMode.QUICK_HOURS)
    val otEntryInputModeFlow: StateFlow<OtEntryInputMode> = _otEntryInputModeFlow.asStateFlow()

    @Volatile
    private var isInitialized = false

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun parseOtDisplayMode(raw: String?): OtListDisplayMode {
        val normalized = raw?.trim().orEmpty()
        return OtListDisplayMode.entries.firstOrNull {
            it.name.equals(normalized, ignoreCase = true)
        } ?: OtListDisplayMode.LIST
    }

    fun parseOtEntryInputMode(raw: String?): OtEntryInputMode {
        val normalized = raw?.trim().orEmpty()
        return OtEntryInputMode.entries.firstOrNull {
            it.name.equals(normalized, ignoreCase = true)
        } ?: OtEntryInputMode.QUICK_HOURS
    }

    fun getOtDisplayMode(context: Context): OtListDisplayMode {
        val loaded = parseOtDisplayMode(prefs(context).getString(KEY_OT_DISPLAY_MODE, OtListDisplayMode.LIST.name))
        if (!isInitialized || _otDisplayModeFlow.value != loaded) {
            _otDisplayModeFlow.value = loaded
            isInitialized = true
        }
        return loaded
    }

    fun setOtDisplayMode(context: Context, mode: OtListDisplayMode) {
        prefs(context).edit()
            .putString(KEY_OT_DISPLAY_MODE, mode.name)
            .apply()
        _otDisplayModeFlow.value = mode
        isInitialized = true
    }

    fun getOtEntryInputMode(context: Context): OtEntryInputMode {
        val loaded = parseOtEntryInputMode(
            prefs(context).getString(KEY_OT_ENTRY_INPUT_MODE, OtEntryInputMode.QUICK_HOURS.name)
        )
        if (_otEntryInputModeFlow.value != loaded) {
            _otEntryInputModeFlow.value = loaded
        }
        return loaded
    }

    fun setOtEntryInputMode(context: Context, mode: OtEntryInputMode) {
        prefs(context).edit()
            .putString(KEY_OT_ENTRY_INPUT_MODE, mode.name)
            .apply()
        _otEntryInputModeFlow.value = mode
    }

    fun resetToDefault(context: Context) {
        prefs(context).edit()
            .remove(KEY_OT_DISPLAY_MODE)
            .remove(KEY_OT_ENTRY_INPUT_MODE)
            .apply()
        _otDisplayModeFlow.value = OtListDisplayMode.LIST
        _otEntryInputModeFlow.value = OtEntryInputMode.QUICK_HOURS
        isInitialized = true
    }
}
