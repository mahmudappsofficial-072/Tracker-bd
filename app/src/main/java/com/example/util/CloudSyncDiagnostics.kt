package com.example.util

import com.google.firebase.firestore.FirebaseFirestoreException
import org.json.JSONObject
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.Locale

enum class SyncFailureCategory {
    NONE,
    OFFLINE,
    APP_CHECK_OR_INTEGRITY,
    RULES_PERMISSION_DENIED,
    UNAUTHENTICATED,
    DATA_VALIDATION,
    NETWORK_OR_TIMEOUT,
    UNKNOWN
}

data class CloudSyncDiagnosticState(
    val isSyncing: Boolean = false,
    val pendingCount: Int = 0,
    val lastFailureCategory: SyncFailureCategory = SyncFailureCategory.NONE,
    val lastErrorDetail: String = "",
    val lastFailureTimestamp: Long = 0L,
    val quarantinedItemCount: Int = 0,
    val lastSuccessfulSyncTime: Long = 0L
)

object CloudSyncDiagnostics {

    val ALLOWED_SHIFT_TYPES = setOf(
        "REGULAR", "DAY", "NIGHT", "HOLIDAY", "LEAVE", "ABSENT", "WEEKLY_OFF"
    )
    val ALLOWED_DEDUCTION_TYPES = setOf("ADVANCE", "APON_BAZAR", "DEDUCTION")
    val ALLOWED_TRASH_TYPES = setOf("OT", "PIECE", "ADVANCE", "APON_BAZAR", "DEDUCTION")

    fun clampBoundedString(value: String, maxLen: Int): String {
        val trimmed = value.trim()
        return if (trimmed.length <= maxLen) trimmed else trimmed.take(maxLen)
    }

    fun clampNonNegDouble(value: Double): Double {
        return if (value.isFinite() && value >= 0.0) value else 0.0
    }

    fun clampOtHours(value: Double): Double {
        return if (value.isFinite()) value.coerceIn(0.0, 24.0) else 0.0
    }

    fun clampMaxAbsentForBonus(value: Int): Int = value.coerceIn(0, 31)

    fun clampMaxLeaveForBonus(value: Int?): Int = value?.coerceIn(-1, 31) ?: -1

    fun sanitizeShiftType(shiftType: String): String {
        val normalized = shiftType.trim().uppercase(Locale.US)
        return if (normalized in ALLOWED_SHIFT_TYPES) normalized else "REGULAR"
    }

    fun sanitizeDeductionType(type: String): String {
        val normalized = type.trim().uppercase(Locale.US)
        return if (normalized in ALLOWED_DEDUCTION_TYPES) normalized else "DEDUCTION"
    }

    fun sanitizeTrashItemType(type: String): String {
        val normalized = type.trim().uppercase(Locale.US)
        return if (normalized in ALLOWED_TRASH_TYPES) normalized else "OT"
    }

    fun parseDoubleField(value: Any?): Double? {
        val raw = when (value) {
            is Number -> value.toDouble()
            is String -> value.trim().toDoubleOrNull()
            else -> null
        } ?: return null
        return if (raw.isFinite() && raw >= 0.0) raw else 0.0
    }

    fun parseBooleanField(value: Any?): Boolean? {
        return when (value) {
            is Boolean -> value
            is String -> when (value.trim().lowercase(Locale.US)) {
                "true" -> true
                "false" -> false
                else -> null
            }
            else -> null
        }
    }

    fun normalizeCloudDate(rawDate: String?): String? {
        val trimmed = rawDate?.trim() ?: return null
        if (trimmed.length < 8) return null
        return trimmed.take(20)
    }

    fun normalizeCloudYearMonth(rawYearMonth: String?, fallbackDate: String? = null): String? {
        val rawYm = rawYearMonth?.trim().orEmpty()
        if (rawYm.length in 7..10) return rawYm
        val dateFallback = fallbackDate?.trim().orEmpty()
        if (dateFallback.length >= 7) {
            val derived = dateFallback.take(7)
            if (derived.length == 7) return derived
        }
        return if (rawYm.length > 10) rawYm.take(10) else null
    }

    fun clampTrashTitleOrSubtitle(value: String, maxLen: Int = 300): String {
        val trimmed = value.trim()
        return if (trimmed.length <= maxLen) trimmed else trimmed.take(maxLen - 1) + "…"
    }

    fun clampTrashJsonData(jsonData: String, maxLen: Int = 5000): String {
        if (jsonData.length <= maxLen) return jsonData
        return try {
            val obj = JSONObject(jsonData)
            if (obj.has("note")) {
                val excess = jsonData.length - maxLen + 24
                val note = obj.optString("note", "")
                obj.put("note", note.take((note.length - excess).coerceAtLeast(0)))
            }
            if (obj.toString().length > maxLen && obj.has("description")) {
                val excess = obj.toString().length - maxLen + 24
                val desc = obj.optString("description", "")
                obj.put("description", desc.take((desc.length - excess).coerceAtLeast(0)))
            }
            if (obj.toString().length > maxLen && obj.has("itemName")) {
                obj.put("itemName", obj.optString("itemName", "").take(120))
            }
            val result = obj.toString()
            if (result.length <= maxLen) result else "{}"
        } catch (_: Exception) {
            "{}"
        }
    }

    fun classifyThrowable(
        throwable: Throwable,
        isDeviceOnline: Boolean = true,
        appCheckFailureDetail: String? = null
    ): Pair<SyncFailureCategory, String> {
        val causes = generateSequence(throwable) { it.cause }.take(8).toList()
        val rawMessage = causes.firstNotNullOfOrNull { it.message?.takeIf { m -> m.isNotBlank() } }
            ?: throwable::class.java.simpleName

        val hasIntegrityKeywords = causes.any { c ->
            val msg = (c.message ?: "").lowercase(Locale.US)
            val cls = c::class.java.name.lowercase(Locale.US)
            msg.contains("app check") ||
                msg.contains("appcheck") ||
                msg.contains("play integrity") ||
                msg.contains("integrity") ||
                msg.contains("attestation") ||
                msg.contains("placeholder token") ||
                cls.contains("appcheck") ||
                cls.contains("integrity")
        }

        val firestoreCodeName = causes
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
            ?.code
            ?.name

        val isNetworkError = causes.any { c ->
            c is UnknownHostException ||
                c is SocketTimeoutException ||
                c is ConnectException ||
                c is IOException ||
                c is kotlinx.coroutines.TimeoutCancellationException
        } || firestoreCodeName == "UNAVAILABLE" ||
            firestoreCodeName == "DEADLINE_EXCEEDED"

        if (!appCheckFailureDetail.isNullOrBlank() &&
            (firestoreCodeName == "PERMISSION_DENIED" ||
                firestoreCodeName == "FAILED_PRECONDITION" ||
                firestoreCodeName == "UNAUTHENTICATED" ||
                hasIntegrityKeywords)
        ) {
            return SyncFailureCategory.APP_CHECK_OR_INTEGRITY to appCheckFailureDetail.take(180)
        }

        if (hasIntegrityKeywords && firestoreCodeName != "UNAVAILABLE") {
            return SyncFailureCategory.APP_CHECK_OR_INTEGRITY to rawMessage.take(180)
        }

        return classifyFirestoreCodeName(
            codeName = firestoreCodeName,
            rawMessage = rawMessage,
            isDeviceOnline = isDeviceOnline,
            isNetworkError = isNetworkError,
            hasIntegrityKeywords = hasIntegrityKeywords,
            appCheckFailureDetail = appCheckFailureDetail
        )
    }

    internal fun classifyFirestoreCodeName(
        codeName: String?,
        rawMessage: String,
        isDeviceOnline: Boolean = true,
        isNetworkError: Boolean = false,
        hasIntegrityKeywords: Boolean = false,
        appCheckFailureDetail: String? = null
    ): Pair<SyncFailureCategory, String> {
        if (!appCheckFailureDetail.isNullOrBlank() &&
            (codeName == "PERMISSION_DENIED" ||
                codeName == "FAILED_PRECONDITION" ||
                codeName == "UNAUTHENTICATED" ||
                hasIntegrityKeywords)
        ) {
            return SyncFailureCategory.APP_CHECK_OR_INTEGRITY to appCheckFailureDetail.take(180)
        }

        if (hasIntegrityKeywords && codeName != "UNAVAILABLE") {
            return SyncFailureCategory.APP_CHECK_OR_INTEGRITY to rawMessage.take(180)
        }

        return when (codeName) {
            "PERMISSION_DENIED" -> {
                if (!appCheckFailureDetail.isNullOrBlank()) {
                    SyncFailureCategory.APP_CHECK_OR_INTEGRITY to appCheckFailureDetail.take(180)
                } else {
                    SyncFailureCategory.RULES_PERMISSION_DENIED to rawMessage.take(180)
                }
            }
            "UNAUTHENTICATED" -> {
                if (!appCheckFailureDetail.isNullOrBlank()) {
                    SyncFailureCategory.APP_CHECK_OR_INTEGRITY to appCheckFailureDetail.take(180)
                } else {
                    SyncFailureCategory.UNAUTHENTICATED to rawMessage.take(180)
                }
            }
            "INVALID_ARGUMENT",
            "OUT_OF_RANGE" ->
                SyncFailureCategory.DATA_VALIDATION to rawMessage.take(180)
            "FAILED_PRECONDITION" -> {
                if (!appCheckFailureDetail.isNullOrBlank() || hasIntegrityKeywords) {
                    SyncFailureCategory.APP_CHECK_OR_INTEGRITY to (appCheckFailureDetail ?: rawMessage).take(180)
                } else {
                    SyncFailureCategory.DATA_VALIDATION to rawMessage.take(180)
                }
            }
            "UNAVAILABLE",
            "DEADLINE_EXCEEDED" -> {
                val cat = if (!isDeviceOnline) SyncFailureCategory.OFFLINE else SyncFailureCategory.NETWORK_OR_TIMEOUT
                cat to rawMessage.take(180)
            }
            else -> {
                when {
                    !isDeviceOnline && isNetworkError -> SyncFailureCategory.OFFLINE to rawMessage.take(180)
                    isNetworkError -> SyncFailureCategory.NETWORK_OR_TIMEOUT to rawMessage.take(180)
                    else -> SyncFailureCategory.UNKNOWN to rawMessage.take(180)
                }
            }
        }
    }
}
