package com.example.util

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object AppCustomizeManager {

    private const val PREFS_NAME = "app_customize_prefs"
    private const val KEY_OT_DISPLAY_MODE = "ot_list_display_mode"

    private val _otDisplayModeFlow = MutableStateFlow(OtListDisplayMode.LIST)
    val otDisplayModeFlow: StateFlow<OtListDisplayMode> = _otDisplayModeFlow.asStateFlow()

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

    fun resetToDefault(context: Context) {
        prefs(context).edit()
            .remove(KEY_OT_DISPLAY_MODE)
            .apply()
        _otDisplayModeFlow.value = OtListDisplayMode.LIST
        isInitialized = true
    }
}
