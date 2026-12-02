package com.example.util

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import kotlin.math.round

enum class FestivalBonusType(val code: String) {
    EID_UL_FITR("EID_UL_FITR"),
    EID_UL_ADHA("EID_UL_ADHA"),
    OTHER_FESTIVAL("OTHER_FESTIVAL");

    companion object {
        fun fromCode(code: String?): FestivalBonusType {
            return entries.firstOrNull { it.code == code } ?: EID_UL_FITR
        }
    }
}

enum class FestivalBonusBaseType(val code: String) {
    BASIC("BASIC"),
    GROSS("GROSS"),
    CUSTOM("CUSTOM");

    companion object {
        fun fromCode(code: String?): FestivalBonusBaseType {
            return entries.firstOrNull { it.code == code } ?: BASIC
        }
    }
}

data class FestivalBonusEntry(
    val yearMonth: String,
    val isEnabled: Boolean = true,
    val bonusType: FestivalBonusType = FestivalBonusType.EID_UL_FITR,
    val baseType: FestivalBonusBaseType = FestivalBonusBaseType.BASIC,
    val percentage: Int = 100,
    val serviceMonths: Int = 12,
    val customAmount: Double = 0.0,
    val note: String = ""
)

object FestivalBonusCalculator {

    fun calculateBonusAmount(
        entry: FestivalBonusEntry?,
        basicSalary: Double,
        grossSalary: Double
    ): Double {
        if (entry == null || !entry.isEnabled) return 0.0
        if (entry.baseType == FestivalBonusBaseType.CUSTOM) {
            return entry.customAmount.coerceAtLeast(0.0)
        }
        val base = when (entry.baseType) {
            FestivalBonusBaseType.BASIC -> basicSalary.coerceAtLeast(0.0)
            FestivalBonusBaseType.GROSS -> grossSalary.coerceAtLeast(0.0)
            FestivalBonusBaseType.CUSTOM -> 0.0
        }
        if (base <= 0.0) return 0.0
        val tenureFactor = entry.serviceMonths.coerceIn(0, 12) / 12.0
        val rateFactor = entry.percentage.coerceIn(0, 200) / 100.0
        return round(base * rateFactor * tenureFactor)
    }
}

object FestivalBonusStore {

    private const val PREF_NAME = "festival_bonus_store"
    private const val KEY_ENTRIES_JSON = "entries_by_month_json"

    private val _entriesByMonth = MutableStateFlow<Map<String, FestivalBonusEntry>>(emptyMap())
    val entriesByMonth: StateFlow<Map<String, FestivalBonusEntry>> = _entriesByMonth.asStateFlow()

    @Volatile
    private var isInitialized = false

    fun ensureLoaded(context: Context) {
        if (isInitialized) return
        synchronized(this) {
            if (isInitialized) return
            val prefs = context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            val raw = prefs.getString(KEY_ENTRIES_JSON, null)
            _entriesByMonth.value = decodeMap(raw)
            isInitialized = true
        }
    }

    fun readAllRawFromPrefs(context: Context): Map<String, FestivalBonusEntry> {
        val prefs = context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        return decodeMap(prefs.getString(KEY_ENTRIES_JSON, null))
    }

    fun getForMonth(context: Context, yearMonth: String): FestivalBonusEntry? {
        ensureLoaded(context)
        return _entriesByMonth.value[yearMonth]
    }

    fun saveForMonth(context: Context, entry: FestivalBonusEntry) {
        ensureLoaded(context)
        val next = _entriesByMonth.value.toMutableMap()
        next[entry.yearMonth] = entry
        persist(context, next)
    }

    fun removeForMonth(context: Context, yearMonth: String) {
        ensureLoaded(context)
        val next = _entriesByMonth.value.toMutableMap()
        if (next.remove(yearMonth) != null) {
            persist(context, next)
        }
    }

    fun clearAll(context: Context) {
        synchronized(this) {
            isInitialized = true
            _entriesByMonth.value = emptyMap()
            context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
                .edit()
                .remove(KEY_ENTRIES_JSON)
                .apply()
        }
    }

    private fun persist(context: Context, map: Map<String, FestivalBonusEntry>) {
        _entriesByMonth.value = map
        val encoded = encodeMap(map)
        context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_ENTRIES_JSON, encoded)
            .apply()
    }

    internal fun encodeMap(map: Map<String, FestivalBonusEntry>): String {
        val root = JSONObject()
        for ((ym, entry) in map) {
            val obj = JSONObject().apply {
                put("isEnabled", entry.isEnabled)
                put("bonusType", entry.bonusType.code)
                put("baseType", entry.baseType.code)
                put("percentage", entry.percentage)
                put("serviceMonths", entry.serviceMonths)
                put("customAmount", entry.customAmount)
                put("note", entry.note)
            }
            root.put(ym, obj)
        }
        return root.toString()
    }

    internal fun decodeMap(raw: String?): Map<String, FestivalBonusEntry> {
        if (raw.isNullOrBlank()) return emptyMap()
        return try {
            val root = JSONObject(raw)
            val result = LinkedHashMap<String, FestivalBonusEntry>()
            val keys = root.keys()
            while (keys.hasNext()) {
                val ym = keys.next()
                val obj = root.optJSONObject(ym) ?: continue
                result[ym] = FestivalBonusEntry(
                    yearMonth = ym,
                    isEnabled = obj.optBoolean("isEnabled", true),
                    bonusType = FestivalBonusType.fromCode(obj.optString("bonusType")),
                    baseType = FestivalBonusBaseType.fromCode(obj.optString("baseType")),
                    percentage = obj.optInt("percentage", 100).coerceIn(0, 200),
                    serviceMonths = obj.optInt("serviceMonths", 12).coerceIn(0, 12),
                    customAmount = obj.optDouble("customAmount", 0.0).coerceAtLeast(0.0),
                    note = obj.optString("note", "")
                )
            }
            result
        } catch (_: Exception) {
            emptyMap()
        }
    }
}
