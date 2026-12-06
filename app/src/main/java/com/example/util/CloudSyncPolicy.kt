package com.example.util

enum class StartupSyncReason {
    NOT_SIGNED_IN,
    NO_CONSENT,
    OFFLINE,
    NEEDS_INITIAL_RESTORE,
    HAS_PENDING_LOCAL_CHANGES,
    SERVER_TIMESTAMP_CHECK_ONLY,
    NO_PENDING_RECONNECT_WORK
}

data class StartupSyncDecision(
    val shouldRunSync: Boolean,
    val reason: StartupSyncReason
)

enum class RestoreMode {
    NONE,
    DELTA,
    FULL
}

enum class ForegroundSyncAction {
    NONE,
    FLUSH_PENDING_LOCAL,
    FULL_RESTORE_OR_PROBE
}

data class CollectionRestorePlan(
    val restoreMode: RestoreMode,
    val otSince: Long? = null,
    val pieceSince: Long? = null,
    val monthlySince: Long? = null,
    val deductionSince: Long? = null,
    val trashSince: Long? = null,
    val festivalBonusSince: Long? = null,
    val tombstoneSince: Long? = null
) {
    val shouldDownloadAny: Boolean get() = restoreMode != RestoreMode.NONE
}

/**
 * Pure, deterministic decision engine for zero-waste Firestore sync & delta restore.
 */
object CloudSyncPolicy {

    const val DEFAULT_WATERMARK_SAFETY_OVERLAP_MS = 60_000L
    const val DEFAULT_FOREGROUND_PROBE_INTERVAL_MS = 30_000L

    fun evaluateForegroundSyncAction(
        isSignedIn: Boolean,
        isManualSignInActive: Boolean,
        hasPrivacyConsent: Boolean,
        isOnline: Boolean,
        hasCompletedInitialRestoreForUid: Boolean,
        hasPendingLocalDirtyData: Boolean,
        nowMillis: Long,
        lastForegroundProbeMillis: Long,
        minProbeIntervalMs: Long = DEFAULT_FOREGROUND_PROBE_INTERVAL_MS
    ): ForegroundSyncAction {
        if (!isSignedIn || isManualSignInActive || !hasPrivacyConsent || !isOnline) {
            return ForegroundSyncAction.NONE
        }
        if (!hasCompletedInitialRestoreForUid) {
            return ForegroundSyncAction.FULL_RESTORE_OR_PROBE
        }
        val elapsed = if (lastForegroundProbeMillis <= 0L) {
            Long.MAX_VALUE
        } else {
            (nowMillis - lastForegroundProbeMillis).coerceAtLeast(0L)
        }
        if (elapsed >= minProbeIntervalMs) {
            return ForegroundSyncAction.FULL_RESTORE_OR_PROBE
        }
        return if (hasPendingLocalDirtyData) {
            ForegroundSyncAction.FLUSH_PENDING_LOCAL
        } else {
            ForegroundSyncAction.NONE
        }
    }

    fun evaluateStartupSyncDecision(
        isSignedIn: Boolean,
        hasPrivacyConsent: Boolean,
        isOnline: Boolean,
        hasCompletedInitialRestoreForUid: Boolean,
        hasPendingLocalDirtyData: Boolean
    ): StartupSyncDecision {
        if (!isSignedIn) {
            return StartupSyncDecision(false, StartupSyncReason.NOT_SIGNED_IN)
        }
        if (!hasPrivacyConsent) {
            return StartupSyncDecision(false, StartupSyncReason.NO_CONSENT)
        }
        if (!isOnline) {
            return StartupSyncDecision(false, StartupSyncReason.OFFLINE)
        }
        return when {
            !hasCompletedInitialRestoreForUid ->
                StartupSyncDecision(true, StartupSyncReason.NEEDS_INITIAL_RESTORE)
            hasPendingLocalDirtyData ->
                StartupSyncDecision(true, StartupSyncReason.HAS_PENDING_LOCAL_CHANGES)
            else ->
                // Check ONLY the 1 root user document to detect changes from another device.
                StartupSyncDecision(true, StartupSyncReason.SERVER_TIMESTAMP_CHECK_ONLY)
        }
    }

    /**
     * When connectivity returns mid-session, only flush if initial restore hasn't completed
     * or offline local changes are queued — toggling Wi-Fi with zero dirty work costs 0 reads/writes.
     */
    fun evaluateReconnectSyncDecision(
        isSignedIn: Boolean,
        hasPrivacyConsent: Boolean,
        isOnline: Boolean,
        hasCompletedInitialRestoreForUid: Boolean,
        hasPendingLocalDirtyData: Boolean
    ): StartupSyncDecision {
        if (!isSignedIn) return StartupSyncDecision(false, StartupSyncReason.NOT_SIGNED_IN)
        if (!hasPrivacyConsent) return StartupSyncDecision(false, StartupSyncReason.NO_CONSENT)
        if (!isOnline) return StartupSyncDecision(false, StartupSyncReason.OFFLINE)

        return when {
            !hasCompletedInitialRestoreForUid ->
                StartupSyncDecision(true, StartupSyncReason.NEEDS_INITIAL_RESTORE)
            hasPendingLocalDirtyData ->
                StartupSyncDecision(true, StartupSyncReason.HAS_PENDING_LOCAL_CHANGES)
            else ->
                StartupSyncDecision(false, StartupSyncReason.NO_PENDING_RECONNECT_WORK)
        }
    }

    fun evaluateCollectionRestorePlan(
        forceFullSync: Boolean,
        hasCompletedInitialRestore: Boolean,
        cloudSyncTime: Long,
        lastKnownCloudSyncTime: Long,
        otWatermark: Long,
        pieceWatermark: Long,
        monthlyWatermark: Long,
        deductionWatermark: Long,
        trashWatermark: Long,
        festivalBonusWatermark: Long = 0L,
        tombstoneWatermark: Long = 0L,
        safetyOverlapMs: Long = DEFAULT_WATERMARK_SAFETY_OVERLAP_MS
    ): CollectionRestorePlan {
        if (forceFullSync || !hasCompletedInitialRestore) {
            return CollectionRestorePlan(
                restoreMode = RestoreMode.FULL,
                otSince = null,
                pieceSince = null,
                monthlySince = null,
                deductionSince = null,
                trashSince = null,
                festivalBonusSince = null,
                tombstoneSince = null
            )
        }

        if (cloudSyncTime <= lastKnownCloudSyncTime) {
            return CollectionRestorePlan(restoreMode = RestoreMode.NONE)
        }

        fun deltaSince(watermark: Long): Long? {
            if (watermark <= 0L) return null
            return (watermark - safetyOverlapMs).coerceAtLeast(0L)
        }

        return CollectionRestorePlan(
            restoreMode = RestoreMode.DELTA,
            otSince = deltaSince(otWatermark),
            pieceSince = deltaSince(pieceWatermark),
            monthlySince = deltaSince(monthlyWatermark),
            deductionSince = deltaSince(deductionWatermark),
            trashSince = deltaSince(trashWatermark),
            festivalBonusSince = deltaSince(festivalBonusWatermark),
            tombstoneSince = deltaSince(tombstoneWatermark)
        )
    }

    /**
     * Generates a monotonically increasing timestamp even if another device's clock is slightly ahead.
     */
    fun computeMonotonicSyncTime(nowMillis: Long, vararg knownTimestamps: Long): Long {
        val maxKnown = knownTimestamps.maxOrNull() ?: 0L
        return if (maxKnown > 0L) maxOf(nowMillis, maxKnown + 1L) else nowMillis
    }

    /**
     * Enforces the user rule: "Auto Cloud Sync" time updates ONLY when an actual upload/delete
     * or actual cloud restore/merge occurred; pure check-only passes leave it untouched.
     */
    fun resolveDisplayedSyncTimestamp(
        previousSyncTime: Long,
        transferOccurred: Boolean,
        transferTimeMillis: Long
    ): Long {
        if (!transferOccurred) return previousSyncTime
        return if (transferTimeMillis > 0L) transferTimeMillis else previousSyncTime
    }

    /**
     * Prevents an already-synced existing user who updates the app from incurring an unnecessary
     * full collection re-download on their first launch after update.
     */
    fun shouldSeedLegacyUpgradeWatermark(
        hasInitialRestoreKeyRecorded: Boolean,
        localLastCloudSyncTime: Long
    ): Boolean {
        return !hasInitialRestoreKeyRecorded && localLastCloudSyncTime > 0L
    }

    /**
     * Legacy sequential Room IDs (< 1_000_000_000L) from pre-unique-ID installs or offline sessions
     * can collide with another device's sequential IDs when merging into the same Firestore account.
     */
    fun isLegacySequentialId(id: Long): Boolean = id in 1L..999_999_999L

    /**
     * Resolves first-login timestamp conflict when both pre-login local Room and existing Firestore
     * hold a record for the same natural key (`date` or `yearMonth`).
     * Returns true if the cloud record is newer (or equally recent) and should win over local.
     */
    fun shouldCloudWinPreLoginConflict(
        cloudUpdatedAt: Long,
        localTimestamp: Long
    ): Boolean {
        return cloudUpdatedAt >= localTimestamp && cloudUpdatedAt > 0L
    }

    /**
     * Guards against applying an older cloud delete tombstone over a newer local record or pending edit.
     */
    fun shouldApplyRemoteDeleteTombstone(
        tombstoneDeletedAt: Long,
        localRecordTimestamp: Long,
        isPendingLocalUpload: Boolean
    ): Boolean {
        if (isPendingLocalUpload) return false
        return localRecordTimestamp <= tombstoneDeletedAt
    }

    private const val LEGACY_DUMMY_NAME = "মোঃ শ্রমিক ভাই"

    /**
     * Merges a Firestore user root document into the local [com.example.data.model.UserProfile].
     * Supports clearing string fields (`""`), zeroing numeric allowances/rates (`0.0`), and switching
     * between Standard and Custom salary modes, while strictly preserving legacy records whose
     * older Firestore docs omit newer keys or contain `null` / dummy defaults.
     */
    fun mergeCloudProfile(
        currentProfile: com.example.data.model.UserProfile,
        rootData: Map<String, Any?>,
        hasCompletedInitial: Boolean,
        cloudSyncTime: Long,
        preSyncKnownCloudSyncTime: Long,
        forceFullSync: Boolean,
        hasPendingLocalProfileEdit: Boolean
    ): Pair<com.example.data.model.UserProfile, Boolean> {
        if (hasPendingLocalProfileEdit) return currentProfile to false

        val cloudBasic = CloudSyncDiagnostics.parseDoubleField(rootData["basicSalary"]) ?: 0.0
        val cloudHouseRent = CloudSyncDiagnostics.parseDoubleField(rootData["houseRent"]) ?: 0.0
        val cloudConveyance = CloudSyncDiagnostics.parseDoubleField(rootData["conveyanceAllowance"]) ?: 0.0
        val cloudFood = CloudSyncDiagnostics.parseDoubleField(rootData["foodAllowance"]) ?: 0.0
        val cloudAttendanceBonus = CloudSyncDiagnostics.parseDoubleField(rootData["attendanceBonus"]) ?: 0.0
        val cloudNightBill = CloudSyncDiagnostics.parseDoubleField(rootData["nightBillRate"]) ?: 0.0
        val cloudTiffinBill = CloudSyncDiagnostics.parseDoubleField(rootData["tiffinBillRate"]) ?: 0.0
        val cloudCustomOt = CloudSyncDiagnostics.parseDoubleField(rootData["customOtRate"]) ?: 0.0
        val cloudTargetHours = CloudSyncDiagnostics.parseDoubleField(rootData["monthlyOtTargetHours"]) ?: 0.0
        val cloudIsCustom = CloudSyncDiagnostics.parseBooleanField(rootData["isCustomSalary"])
        val cloudName = (rootData["userName"] as? String)?.trim() ?: ""
        val cloudCompany = (rootData["companyName"] as? String)?.trim() ?: ""
        val cloudDesignation = (rootData["designation"] as? String)?.trim() ?: ""
        val cloudWorkerId = (rootData["workerId"] as? String)?.trim() ?: ""
        val cloudGrade = (rootData["grade"] as? String)?.trim() ?: ""

        val cloudHasMeaningfulData = cloudBasic > 0.0 ||
            cloudCustomOt > 0.0 ||
            cloudHouseRent > 0.0 ||
            cloudConveyance > 0.0 ||
            cloudFood > 0.0 ||
            (cloudIsCustom == true) ||
            (cloudName.isNotBlank() && cloudName != LEGACY_DUMMY_NAME) ||
            cloudCompany.isNotBlank() ||
            cloudWorkerId.isNotBlank() ||
            cloudDesignation.isNotBlank() ||
            cloudGrade.isNotBlank() ||
            cloudNightBill > 0.0 ||
            cloudTiffinBill > 0.0 ||
            cloudAttendanceBonus > 0.0 ||
            cloudTargetHours > 0.0

        val hasAnyProfilePayloadKeys = rootData.containsKey("basicSalary") ||
            rootData.containsKey("isCustomSalary") ||
            rootData.containsKey("userName") ||
            rootData.containsKey("customOtRate") ||
            rootData.containsKey("attendanceBonus") ||
            rootData.containsKey("companyName")

        val isNewerCloudUpdateAfterSync = hasCompletedInitial &&
            (cloudSyncTime > preSyncKnownCloudSyncTime || forceFullSync) &&
            hasAnyProfilePayloadKeys

        val shouldRestore = isNewerCloudUpdateAfterSync ||
            (!hasCompletedInitial && cloudHasMeaningfulData)

        if (!shouldRestore) return currentProfile to false

        fun mergeStringField(
            key: String,
            currentVal: String,
            maxLen: Int,
            isUserName: Boolean = false
        ): String {
            if (!rootData.containsKey(key) || rootData[key] == null) return currentVal
            val raw = (rootData[key] as? String)?.trim() ?: return currentVal
            if (isUserName && raw == LEGACY_DUMMY_NAME) {
                return if (currentVal.isNotBlank() && currentVal != LEGACY_DUMMY_NAME) currentVal else currentVal
            }
            if (raw.isNotBlank()) {
                return CloudSyncDiagnostics.clampBoundedString(raw, maxLen)
            }
            // Empty string explicitly sent from cloud: clear on subsequent updates (or when local was blank)
            return if (isNewerCloudUpdateAfterSync || currentVal.isBlank()) "" else currentVal
        }

        fun mergeDoubleField(key: String, currentVal: Double): Double {
            if (!rootData.containsKey(key) || rootData[key] == null) return currentVal
            return CloudSyncDiagnostics.parseDoubleField(rootData[key]) ?: currentVal
        }

        val effectiveIsCustom = if (rootData.containsKey("isCustomSalary") && rootData["isCustomSalary"] != null) {
            cloudIsCustom ?: currentProfile.isCustomSalary
        } else {
            currentProfile.isCustomSalary
        }

        val cloudMaxAbsent = if (rootData.containsKey("maxAbsentForBonus") && rootData["maxAbsentForBonus"] != null) {
            CloudSyncDiagnostics.clampMaxAbsentForBonus((rootData["maxAbsentForBonus"] as? Number)?.toInt() ?: currentProfile.maxAbsentForBonus)
        } else {
            currentProfile.maxAbsentForBonus
        }

        val cloudMaxLeave = if (rootData.containsKey("maxLeaveForBonus")) {
            val num = (rootData["maxLeaveForBonus"] as? Number)?.toInt()
            if (num == null || num < 0) null else num.coerceIn(0, 31)
        } else {
            currentProfile.maxLeaveForBonus
        }

        val rawLang = (rootData["language"] as? String)?.trim().orEmpty()
        val effectiveLanguage = if (rawLang.isNotBlank()) {
            LanguageManager.normalizeProfileLanguage(rawLang)
        } else {
            currentProfile.language
        }

        val merged = currentProfile.copy(
            userName = mergeStringField("userName", currentProfile.userName, 120, isUserName = true),
            companyName = mergeStringField("companyName", currentProfile.companyName, 150),
            designation = mergeStringField("designation", currentProfile.designation, 120),
            workerId = mergeStringField("workerId", currentProfile.workerId, 80),
            grade = mergeStringField("grade", currentProfile.grade, 60),
            isCustomSalary = effectiveIsCustom,
            basicSalary = mergeDoubleField("basicSalary", currentProfile.basicSalary),
            houseRent = if (effectiveIsCustom) 0.0 else mergeDoubleField("houseRent", currentProfile.houseRent),
            medicalAllowance = if (effectiveIsCustom) 0.0 else mergeDoubleField("medicalAllowance", currentProfile.medicalAllowance),
            conveyanceAllowance = if (effectiveIsCustom) 0.0 else mergeDoubleField("conveyanceAllowance", currentProfile.conveyanceAllowance),
            foodAllowance = if (effectiveIsCustom) 0.0 else mergeDoubleField("foodAllowance", currentProfile.foodAllowance),
            attendanceBonus = mergeDoubleField("attendanceBonus", currentProfile.attendanceBonus),
            maxAbsentForBonus = cloudMaxAbsent,
            maxLeaveForBonus = cloudMaxLeave,
            nightBillRate = mergeDoubleField("nightBillRate", currentProfile.nightBillRate),
            tiffinBillRate = mergeDoubleField("tiffinBillRate", currentProfile.tiffinBillRate),
            customOtRate = mergeDoubleField("customOtRate", currentProfile.customOtRate),
            monthlyOtTargetHours = mergeDoubleField("monthlyOtTargetHours", currentProfile.monthlyOtTargetHours),
            language = effectiveLanguage
        )

        return merged to (merged != currentProfile)
    }
}
