package com.example.data.repository

import android.util.Log
import androidx.annotation.StringRes
import androidx.room.withTransaction
import com.example.BuildConfig
import com.example.R
import com.example.data.local.AppDatabase
import com.example.data.model.DeductionRecord
import com.example.data.model.FestivalBonusRecord
import com.example.data.model.OvertimeRecord
import com.example.data.model.PieceRateRecord
import com.example.data.model.TrashItem
import com.example.data.model.UserProfile
import com.example.util.CloudSyncDiagnosticState
import com.example.util.CloudSyncDiagnostics
import com.example.util.CloudSyncPolicy
import com.example.util.LaborLawCalculator
import com.example.util.LanguageManager
import com.example.util.NetworkMonitor
import com.example.util.RestoreMode
import com.example.util.SyncFailureCategory
import com.google.android.gms.tasks.Task
import com.google.firebase.Timestamp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.Source
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.ConcurrentHashMap

data class CloudConsentStatus(
    val hasConsent: Boolean,
    val consentTimestamp: Long = 0L,
    val rootExists: Boolean = false,
    val rootData: Map<String, Any?>? = null,
    val errorCategory: SyncFailureCategory = SyncFailureCategory.NONE,
    val errorMessage: String = ""
)

private suspend fun <T> Task<T>.awaitResult(): T =
    suspendCancellableCoroutine { cont ->
        addOnSuccessListener { result -> cont.resumeWith(Result.success(result)) }
        addOnFailureListener { exception -> cont.resumeWith(Result.failure(exception)) }
        addOnCanceledListener { cont.cancel() }
    }

class OvertimeRepository(private val database: AppDatabase, private val context: android.content.Context? = null) {

    private val overtimeDao = database.overtimeDao()
    private val pieceRateDao = database.pieceRateDao()
    private val userProfileDao = database.userProfileDao()
    private val monthlySalaryDao = database.monthlySalaryDao()
    private val trashDao = database.trashDao()
    private val deductionDao = database.deductionDao()
    private val festivalBonusDao = database.festivalBonusDao()
    private val festivalBackfillMutex = Mutex()

    private fun localizedString(@StringRes resId: Int, fallback: String, vararg args: Any): String {
        val ctx = resolveContext() ?: return if (args.isEmpty()) fallback else String.format(Locale.US, fallback, *args)
        return try {
            val lctx = LanguageManager.getLocalizedContext(ctx)
            if (args.isEmpty()) lctx.getString(resId) else lctx.getString(resId, *args)
        } catch (_: Exception) {
            if (args.isEmpty()) fallback else String.format(Locale.US, fallback, *args)
        }
    }

    val allTrashItems: Flow<List<TrashItem>> = trashDao.getAllTrashItems()

    private val auth: FirebaseAuth get() = FirebaseAuth.getInstance()
    private val firestore: FirebaseFirestore get() = FirebaseFirestore.getInstance()

    private val syncScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val activeSyncJobs = ConcurrentHashMap.newKeySet<Job>()
    private val syncMutex = Mutex()
    private val tombstoneLock = Any()
    private val inMemoryTombstoneSets = mutableMapOf<String, MutableSet<String>>()
    @Volatile
    private var inMemoryClearTrashBefore: Long = 0L
    private val inMemoryLongPrefs = mutableMapOf<String, Long>()
    private val inMemoryBoolPrefs = mutableMapOf<String, Boolean>()
    private val idCounter = java.util.concurrent.atomic.AtomicLong(System.currentTimeMillis() * 1000L)

    private val _syncDiagnostics = MutableStateFlow(CloudSyncDiagnosticState())
    val syncDiagnostics: StateFlow<CloudSyncDiagnosticState> = _syncDiagnostics.asStateFlow()

    private fun launchTrackedSync(block: suspend () -> Unit): Job {
        val job = syncScope.launch(start = CoroutineStart.LAZY) {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("OvertimeRepository", "Tracked background sync job failed: ${e.message}")
            }
        }
        activeSyncJobs.add(job)
        job.invokeOnCompletion { activeSyncJobs.remove(job) }
        job.start()
        return job
    }

    suspend fun awaitPendingCloudWrites(timeoutMs: Long = 10_000L): Boolean {
        return withTimeoutOrNull(timeoutMs) {
            while (true) {
                val snapshot = activeSyncJobs.toList()
                if (snapshot.isEmpty()) break
                snapshot.joinAll()
            }
            true
        } ?: false
    }

    private fun generateUniqueLocalId(): Long {
        while (true) {
            val prev = idCounter.get()
            val nowBase = System.currentTimeMillis() * 1000L
            val next = if (nowBase > prev) nowBase else prev + 1L
            if (idCounter.compareAndSet(prev, next)) return next
        }
    }

    private fun resolveContext(): android.content.Context? =
        context ?: try { com.example.OvertimeApp.instance } catch (_: Exception) { null }

    private fun tombstonePrefs(): android.content.SharedPreferences? =
        resolveContext()?.getSharedPreferences("overtime_tombstones", android.content.Context.MODE_PRIVATE)

    private fun getTombstoneSet(key: String): Set<String> = synchronized(tombstoneLock) {
        val prefs = tombstonePrefs()
        if (prefs != null) {
            prefs.getStringSet(key, emptySet())?.toSet() ?: emptySet()
        } else {
            inMemoryTombstoneSets[key]?.toSet() ?: emptySet()
        }
    }

    private fun addToTombstoneSet(key: String, value: String) {
        synchronized(tombstoneLock) {
            if (value.isBlank()) return
            val prefs = tombstonePrefs()
            if (prefs != null) {
                val updated = HashSet(prefs.getStringSet(key, emptySet()) ?: emptySet())
                updated.add(value)
                prefs.edit().putStringSet(key, updated).apply()
            } else {
                inMemoryTombstoneSets.getOrPut(key) { mutableSetOf() }.add(value)
            }
        }
        refreshPendingDiagnosticsCount()
    }

    private fun removeFromTombstoneSet(key: String, value: String) {
        synchronized(tombstoneLock) {
            if (value.isBlank()) return
            val prefs = tombstonePrefs()
            if (prefs != null) {
                val existing = prefs.getStringSet(key, null) ?: return
                if (value in existing) {
                    val updated = HashSet(existing)
                    updated.remove(value)
                    prefs.edit().putStringSet(key, updated).apply()
                }
            } else {
                inMemoryTombstoneSets[key]?.remove(value)
            }
        }
        refreshPendingDiagnosticsCount()
    }

    private fun removeAllFromTombstoneSet(key: String, values: Collection<String>) {
        synchronized(tombstoneLock) {
            if (values.isEmpty()) return
            val prefs = tombstonePrefs()
            if (prefs != null) {
                val existing = prefs.getStringSet(key, null) ?: return
                val updated = HashSet(existing)
                if (updated.removeAll(values.toSet())) {
                    prefs.edit().putStringSet(key, updated).apply()
                }
            } else {
                inMemoryTombstoneSets[key]?.removeAll(values.toSet())
            }
        }
        refreshPendingDiagnosticsCount()
    }

    private fun getClearAllTrashBefore(): Long = synchronized(tombstoneLock) {
        tombstonePrefs()?.getLong("clear_all_trash_before", inMemoryClearTrashBefore) ?: inMemoryClearTrashBefore
    }

    private fun setClearAllTrashBefore(timestamp: Long) {
        synchronized(tombstoneLock) {
            inMemoryClearTrashBefore = timestamp
            tombstonePrefs()?.edit()?.putLong("clear_all_trash_before", timestamp)?.apply()
        }
        refreshPendingDiagnosticsCount()
    }

    private fun clearAllTombstones() {
        synchronized(tombstoneLock) {
            inMemoryTombstoneSets.clear()
            inMemoryClearTrashBefore = 0L
            tombstonePrefs()?.edit()?.clear()?.apply()
        }
        refreshPendingDiagnosticsCount()
    }

    private fun isStrictlyOnlineNow(): Boolean {
        val ctx = resolveContext() ?: return false
        return NetworkMonitor.isStrictlyOnline(ctx)
    }

    private fun hasAnyInternetNow(): Boolean {
        val ctx = resolveContext() ?: return false
        return NetworkMonitor.hasAnyInternetConnection(ctx)
    }

    private fun syncPrefs(): android.content.SharedPreferences? =
        resolveContext()?.getSharedPreferences("overtime_sync_prefs", android.content.Context.MODE_PRIVATE)

    private fun getBoolSyncPref(key: String, default: Boolean = false): Boolean = synchronized(tombstoneLock) {
        val prefs = syncPrefs()
        prefs?.getBoolean(key, default) ?: (inMemoryBoolPrefs[key] ?: default)
    }

    private fun hasSyncPrefKey(key: String): Boolean = synchronized(tombstoneLock) {
        val prefs = syncPrefs()
        prefs?.contains(key) ?: inMemoryBoolPrefs.containsKey(key)
    }

    private fun setBoolSyncPref(key: String, value: Boolean) = synchronized(tombstoneLock) {
        inMemoryBoolPrefs[key] = value
        syncPrefs()?.edit()?.putBoolean(key, value)?.apply()
    }

    private fun getLongSyncPref(key: String, default: Long = 0L): Long = synchronized(tombstoneLock) {
        val prefs = syncPrefs()
        prefs?.getLong(key, default) ?: (inMemoryLongPrefs[key] ?: default)
    }

    private fun setLongSyncPref(key: String, value: Long) = synchronized(tombstoneLock) {
        inMemoryLongPrefs[key] = value
        syncPrefs()?.edit()?.putLong(key, value)?.apply()
    }

    private fun clearAllSyncPrefs() = synchronized(tombstoneLock) {
        inMemoryLongPrefs.clear()
        inMemoryBoolPrefs.clear()
        syncPrefs()?.edit()?.clear()?.apply()
    }

    private fun hasCompletedInitialRestore(uid: String): Boolean =
        getBoolSyncPref("initial_restore_done_$uid", false)

    private fun hasInitialRestoreKeyRecorded(uid: String): Boolean =
        hasSyncPrefKey("initial_restore_done_$uid")

    private fun setInitialRestoreCompleted(uid: String, done: Boolean) =
        setBoolSyncPref("initial_restore_done_$uid", done)

    private fun getLastKnownCloudSyncTime(uid: String): Long =
        getLongSyncPref("last_known_cloud_sync_time_$uid", 0L)

    private fun setLastKnownCloudSyncTime(uid: String, timestamp: Long) =
        setLongSyncPref("last_known_cloud_sync_time_$uid", timestamp)

    private fun getCollectionWatermark(uid: String, collectionKey: String): Long =
        getLongSyncPref("watermark_${collectionKey}_$uid", 0L)

    private fun setCollectionWatermark(uid: String, collectionKey: String, timestamp: Long) =
        setLongSyncPref("watermark_${collectionKey}_$uid", timestamp)

    internal fun isDeductionUpdatedAtMigrated(uid: String): Boolean =
        getBoolSyncPref("deduction_updated_at_migrated_$uid", false)

    internal fun setDeductionUpdatedAtMigrated(uid: String, migrated: Boolean) =
        setBoolSyncPref("deduction_updated_at_migrated_$uid", migrated)

    private fun isPendingProfileSync(): Boolean = getBoolSyncPref("pending_profile_sync", false)

    private fun setPendingProfileSync(pending: Boolean) {
        setBoolSyncPref("pending_profile_sync", pending)
        refreshPendingDiagnosticsCount()
    }

    fun isSalaryOnboardingCompletedPref(): Boolean =
        getBoolSyncPref("salary_onboarding_completed_v1", false)

    fun setSalaryOnboardingCompletedPref(completed: Boolean) =
        setBoolSyncPref("salary_onboarding_completed_v1", completed)

    fun hasDismissedModeGuidePref(): Boolean =
        getBoolSyncPref("salary_mode_guide_dismissed_v1", false)

    fun setHasDismissedModeGuidePref(dismissed: Boolean) =
        setBoolSyncPref("salary_mode_guide_dismissed_v1", dismissed)

    internal fun getDeletedOtDates(): Set<String> = getTombstoneSet("deleted_ot_dates")
    internal fun getDeletedPieceIds(): Set<String> = getTombstoneSet("deleted_piece_ids")
    internal fun getDeletedDeductionIds(): Set<String> = getTombstoneSet("deleted_deduction_ids")
    internal fun getDeletedTrashIds(): Set<String> = getTombstoneSet("deleted_trash_ids")
    internal fun getDeletedFestivalBonusYms(): Set<String> = getTombstoneSet("deleted_festival_bonus_yms")
    internal fun getPendingOtSyncDates(): Set<String> = getTombstoneSet("pending_ot_sync_dates")
    internal fun getPendingPieceSyncIds(): Set<String> = getTombstoneSet("pending_piece_sync_ids")
    internal fun getPendingDeductionSyncIds(): Set<String> = getTombstoneSet("pending_deduction_sync_ids")
    internal fun getPendingMonthlySyncYms(): Set<String> = getTombstoneSet("pending_monthly_sync_yms")
    internal fun getPendingTrashSyncIds(): Set<String> = getTombstoneSet("pending_trash_sync_ids")
    internal fun getPendingFestivalBonusSyncYms(): Set<String> = getTombstoneSet("pending_festival_bonus_sync_yms")

    fun countPendingLocalChanges(): Int {
        return (if (isPendingProfileSync()) 1 else 0) +
            getPendingOtSyncDates().size +
            getPendingPieceSyncIds().size +
            getPendingDeductionSyncIds().size +
            getPendingMonthlySyncYms().size +
            getPendingTrashSyncIds().size +
            getPendingFestivalBonusSyncYms().size +
            getDeletedOtDates().size +
            getDeletedPieceIds().size +
            getDeletedDeductionIds().size +
            getDeletedTrashIds().size +
            getDeletedFestivalBonusYms().size +
            (if (getClearAllTrashBefore() > 0L) 1 else 0)
    }

    private fun refreshPendingDiagnosticsCount() {
        val pending = countPendingLocalChanges()
        _syncDiagnostics.update { it.copy(pendingCount = pending) }
    }

    fun hasPendingLocalChanges(): Boolean {
        return isPendingProfileSync() ||
            getPendingOtSyncDates().isNotEmpty() ||
            getPendingPieceSyncIds().isNotEmpty() ||
            getPendingDeductionSyncIds().isNotEmpty() ||
            getPendingMonthlySyncYms().isNotEmpty() ||
            getPendingTrashSyncIds().isNotEmpty() ||
            getPendingFestivalBonusSyncYms().isNotEmpty() ||
            getDeletedOtDates().isNotEmpty() ||
            getDeletedPieceIds().isNotEmpty() ||
            getDeletedDeductionIds().isNotEmpty() ||
            getDeletedTrashIds().isNotEmpty() ||
            getDeletedFestivalBonusYms().isNotEmpty() ||
            getClearAllTrashBefore() > 0L
    }

    fun hasCompletedInitialRestoreForCurrentUser(): Boolean {
        val uid = getDocId() ?: return false
        return hasCompletedInitialRestore(uid)
    }

    private fun getLocalProfileModifiedAt(): Long = getLongSyncPref("local_profile_modified_at", 0L)

    private fun setLocalProfileModifiedAt(timestamp: Long) = setLongSyncPref("local_profile_modified_at", timestamp)

    private suspend fun probeAppCheckFailureOrNull(): String? {
        return try {
            val tokenRes = withTimeoutOrNull(3_000L) {
                FirebaseAppCheck.getInstance().getAppCheckToken(false).awaitResult()
            }
            when {
                tokenRes == null -> "App Check token request timed out"
                tokenRes.token.isBlank() -> "App Check returned an empty token"
                else -> null
            }
        } catch (e: Exception) {
            if (e is CancellationException && e !is TimeoutCancellationException) throw e
            if (e is IllegalStateException && e.message?.contains("FirebaseApp", ignoreCase = true) == true) {
                null
            } else {
                e.localizedMessage ?: e.message ?: "App Check token verification failed"
            }
        }
    }

    private suspend fun recordAndFormatSyncError(
        throwable: Throwable,
        forSignOut: Boolean = false,
        quarantinedCount: Int = 0
    ): Triple<SyncFailureCategory, String, String> {
        val needsAppCheckProbe = generateSequence(throwable) { it.cause }.take(6).any { c ->
            val fs = c as? FirebaseFirestoreException
            val msg = (c.message ?: "").lowercase(Locale.US)
            fs?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED ||
                fs?.code == FirebaseFirestoreException.Code.FAILED_PRECONDITION ||
                fs?.code == FirebaseFirestoreException.Code.UNAUTHENTICATED ||
                msg.contains("app check") ||
                msg.contains("integrity") ||
                msg.contains("permission")
        }
        val appCheckFailure = if (needsAppCheckProbe) probeAppCheckFailureOrNull() else null
        val (category, detail) = CloudSyncDiagnostics.classifyThrowable(
            throwable = throwable,
            isDeviceOnline = hasAnyInternetNow(),
            appCheckFailureDetail = appCheckFailure
        )
        val userMsg = when (category) {
            SyncFailureCategory.APP_CHECK_OR_INTEGRITY -> localizedString(
                R.string.sync_err_app_check_fmt,
                "App Check / Play Integrity blocked sync (%1\$s). Ensure Play App Signing SHA-256 & Play Integrity are configured in Firebase Console.",
                detail
            )
            SyncFailureCategory.RULES_PERMISSION_DENIED -> localizedString(
                R.string.sync_err_rules_fmt,
                "Firestore Rules denied access (%1\$s). Ensure latest Firestore Rules are published.",
                detail
            )
            SyncFailureCategory.DATA_VALIDATION -> localizedString(
                R.string.sync_err_validation_fmt,
                "Cloud data validation failed (%1\$s).",
                detail
            )
            SyncFailureCategory.UNAUTHENTICATED -> localizedString(
                R.string.sync_err_unauthenticated,
                "Google authentication session expired. Please sign in again."
            )
            SyncFailureCategory.OFFLINE -> localizedString(
                R.string.signout_offline_blocked,
                "Cannot sign out while offline. Please connect to the internet first to keep your data safe."
            )
            SyncFailureCategory.NETWORK_OR_TIMEOUT -> if (forSignOut) {
                localizedString(
                    R.string.signout_server_unreachable,
                    "Unable to verify Firebase server connection. Sign-out cancelled to protect your data."
                )
            } else {
                localizedString(
                    R.string.sync_connection_error_fmt,
                    "Cloud connection error: %1\$s",
                    detail
                )
            }
            SyncFailureCategory.UNKNOWN, SyncFailureCategory.NONE -> if (forSignOut) {
                localizedString(
                    R.string.signout_failed_fmt,
                    "Sign-out failed: %1\$s",
                    detail
                )
            } else {
                localizedString(
                    R.string.sync_connection_error_fmt,
                    "Cloud connection error: %1\$s",
                    detail
                )
            }
        }
        _syncDiagnostics.update {
            it.copy(
                pendingCount = countPendingLocalChanges(),
                lastFailureCategory = category,
                lastErrorDetail = userMsg,
                lastFailureTimestamp = System.currentTimeMillis(),
                quarantinedItemCount = quarantinedCount
            )
        }
        return Triple(category, detail, userMsg)
    }

    private fun clearSyncErrorDiagnostics(syncTimeMillis: Long = 0L, quarantinedCount: Int = 0) {
        _syncDiagnostics.update { prev ->
            prev.copy(
                pendingCount = countPendingLocalChanges(),
                lastFailureCategory = if (quarantinedCount > 0) prev.lastFailureCategory else SyncFailureCategory.NONE,
                lastErrorDetail = if (quarantinedCount > 0) prev.lastErrorDetail else "",
                quarantinedItemCount = quarantinedCount,
                lastSuccessfulSyncTime = if (syncTimeMillis > 0L) syncTimeMillis else prev.lastSuccessfulSyncTime
            )
        }
    }

    init {
        launchTrackedSync {
            try {
                overtimeDao.cleanupDuplicateDates()
                purgeExpiredTrash()
                val current = userProfileDao.getUserProfileOnce()
                if (current != null) {
                    val isDummyProfile = current.userName == "মোঃ শ্রমিক ভাই" ||
                                          current.companyName == "আমান টেক্সটাইল লিমিটেড" ||
                                          current.workerId == "EMP-8492"

                    if (isDummyProfile) {
                        val cleaned = current.copy(
                            userName = "",
                            companyName = "",
                            designation = "",
                            workerId = "",
                            grade = "",
                            basicSalary = 0.0,
                            houseRent = 0.0,
                            medicalAllowance = 750.0,
                            conveyanceAllowance = 0.0,
                            foodAllowance = 0.0,
                            attendanceBonus = 0.0,
                            nightBillRate = 0.0,
                            tiffinBillRate = 0.0,
                            monthlyOtTargetHours = 0.0
                        )
                        userProfileDao.insertOrUpdateProfile(cleaned)
                    } else if (!current.isCustomSalary && current.medicalAllowance == 1250.0) {
                        userProfileDao.insertOrUpdateProfile(current.copy(medicalAllowance = 750.0))
                    }
                }
                val currentCalendarYm = java.text.SimpleDateFormat("yyyy-MM", java.util.Locale.US).format(java.util.Date())
                autoFinalizePastMonthSnapshots(currentCalendarYm)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                Log.w("OvertimeRepository", "Repository init housekeeping failed: ${e.message}")
            }
        }
    }

    val userProfile: Flow<UserProfile?> = userProfileDao.getUserProfile()

    suspend fun getProfileOnce(): UserProfile {
        return userProfileDao.getUserProfileOnce() ?: UserProfile()
    }

    fun triggerPendingSync() {
        refreshPendingDiagnosticsCount()
        if (!hasPendingLocalChanges()) return
        if (!hasAnyInternetNow()) return
        if (getDocId() == null) return
        launchTrackedSync {
            syncPendingMutationsIfOnline()
        }
    }

    suspend fun saveProfile(profile: UserProfile, autoSync: Boolean = true) {
        setLocalProfileModifiedAt(System.currentTimeMillis())
        setPendingProfileSync(true)
        userProfileDao.insertOrUpdateProfile(profile)
        if (autoSync) {
            triggerPendingSync()
        }
    }

    fun getMonthlySalarySettings(yearMonth: String): Flow<com.example.data.model.MonthlySalarySettings?> {
        return monthlySalaryDao.getSettingsForMonth(yearMonth)
    }

    fun getAllMonthlySalarySettings(): Flow<List<com.example.data.model.MonthlySalarySettings>> {
        return monthlySalaryDao.getAllSettingsFlow()
    }

    suspend fun getMonthlySalarySettingsOnce(yearMonth: String): com.example.data.model.MonthlySalarySettings? {
        return monthlySalaryDao.getSettingsForMonthOnce(yearMonth)
    }

    suspend fun saveMonthlySalarySettings(settings: com.example.data.model.MonthlySalarySettings, autoSync: Boolean = true) {
        monthlySalaryDao.insertOrUpdate(settings)
        addToTombstoneSet("pending_monthly_sync_yms", settings.yearMonth)
        if (autoSync) {
            triggerPendingSync()
        }
    }

    fun hasSnapshotWorthyProfile(profile: UserProfile): Boolean {
        return profile.basicSalary > 0.0 ||
            profile.customOtRate > 0.0 ||
            profile.nightBillRate > 0.0 ||
            profile.tiffinBillRate > 0.0 ||
            profile.attendanceBonus > 0.0 ||
            profile.monthlyOtTargetHours > 0.0 ||
            profile.userName.isNotBlank() ||
            profile.companyName.isNotBlank() ||
            profile.designation.isNotBlank() ||
            profile.workerId.isNotBlank() ||
            profile.grade.isNotBlank()
    }

    fun buildSnapshotFromProfile(
        ym: String,
        profile: UserProfile,
        isLocked: Boolean,
        lockedAt: Long,
        updatedAt: Long
    ): com.example.data.model.MonthlySalarySettings {
        val otRate = LaborLawCalculator.getHourlyOtRate(profile)
        val autoResult = if (!profile.isCustomSalary && profile.basicSalary > 0.0) {
            LaborLawCalculator.calculateAutoAllowances(profile.basicSalary)
        } else null
        val allowances = if (autoResult != null) {
            autoResult.houseRent + autoResult.medicalAllowance + autoResult.conveyanceAllowance + autoResult.foodAllowance
        } else {
            0.0
        }
        val gross = if (profile.basicSalary > 0.0) profile.basicSalary + allowances else 0.0

        return com.example.data.model.MonthlySalarySettings(
            yearMonth = ym,
            basicSalary = profile.basicSalary,
            houseRent = if (profile.isCustomSalary || profile.basicSalary <= 0.0) 0.0 else (autoResult?.houseRent ?: 0.0),
            medicalAllowance = if (profile.isCustomSalary || profile.basicSalary <= 0.0) 0.0 else (autoResult?.medicalAllowance ?: 0.0),
            conveyanceAllowance = if (profile.isCustomSalary || profile.basicSalary <= 0.0) 0.0 else (autoResult?.conveyanceAllowance ?: 0.0),
            foodAllowance = if (profile.isCustomSalary || profile.basicSalary <= 0.0) 0.0 else (autoResult?.foodAllowance ?: 0.0),
            grossSalary = gross,
            hourlyOtRate = otRate,
            customOtRate = profile.customOtRate,
            monthlyOtTargetHours = profile.monthlyOtTargetHours,
            attendanceBonus = profile.attendanceBonus,
            maxAbsentForBonus = profile.maxAbsentForBonus,
            maxLeaveForBonus = profile.maxLeaveForBonus,
            nightBillRate = profile.nightBillRate,
            tiffinBillRate = profile.tiffinBillRate,
            isCustomSalary = profile.isCustomSalary,
            userName = profile.userName,
            companyName = profile.companyName,
            designation = profile.designation,
            workerId = profile.workerId,
            grade = profile.grade,
            isLocked = isLocked,
            lockedAt = lockedAt,
            updatedAt = updatedAt
        )
    }

    suspend fun ensureMonthSnapshotExists(
        ym: String,
        profile: UserProfile,
        currentCalendarYm: String = java.text.SimpleDateFormat("yyyy-MM", java.util.Locale.US).format(java.util.Date())
    ): com.example.data.model.MonthlySalarySettings? {
        val existing = monthlySalaryDao.getSettingsForMonthOnce(ym)
        if (existing != null) return existing
        if (!hasSnapshotWorthyProfile(profile)) return null

        val now = System.currentTimeMillis()
        val isLocked = com.example.util.MonthLockPolicy.resolveIsMonthLocked(ym, null)
        val snapshot = buildSnapshotFromProfile(
            ym = ym,
            profile = profile,
            isLocked = isLocked && ym < currentCalendarYm,
            lockedAt = if (isLocked && ym < currentCalendarYm) now else 0L,
            updatedAt = now
        )
        saveMonthlySalarySettings(snapshot)
        return snapshot
    }

    suspend fun setMonthLockStatus(yearMonth: String, isLocked: Boolean, autoSync: Boolean = true) {
        val now = System.currentTimeMillis()
        val lockedAt = if (isLocked) now else 0L
        val existing = monthlySalaryDao.getSettingsForMonthOnce(yearMonth)
        if (existing != null) {
            monthlySalaryDao.updateLockStatus(yearMonth, isLocked, lockedAt, now)
            addToTombstoneSet("pending_monthly_sync_yms", yearMonth)
            if (autoSync) {
                triggerPendingSync()
            }
        } else {
            val profile = getProfileOnce()
            val snapshot = buildSnapshotFromProfile(
                ym = yearMonth,
                profile = profile,
                isLocked = isLocked,
                lockedAt = lockedAt,
                updatedAt = now
            )
            saveMonthlySalarySettings(snapshot, autoSync = autoSync)
        }
    }

    suspend fun freezeMonthSnapshotIfMissing(
        ym: String,
        profile: UserProfile,
        isLocked: Boolean,
        now: Long = System.currentTimeMillis(),
        autoSync: Boolean = true
    ): com.example.data.model.MonthlySalarySettings? {
        val existing = monthlySalaryDao.getSettingsForMonthOnce(ym)
        if (existing != null) return existing
        if (!hasSnapshotWorthyProfile(profile)) return null

        val snapshot = buildSnapshotFromProfile(
            ym = ym,
            profile = profile,
            isLocked = isLocked,
            lockedAt = if (isLocked) now else 0L,
            updatedAt = now
        )
        saveMonthlySalarySettings(snapshot, autoSync = autoSync)
        return snapshot
    }

    suspend fun autoFinalizePastMonthSnapshots(currentCalendarYm: String, autoSync: Boolean = true) {
        withContext(Dispatchers.IO) {
            try {
                val profile = getProfileOnce()
                val otMonths = overtimeDao.getAllYearMonths()
                val pieceMonths = pieceRateDao.getAllYearMonths()
                val deductionMonths = deductionDao.getAllYearMonths()
                val snapshotMonths = monthlySalaryDao.getAllSettings().map { it.yearMonth }
                val prevYm = com.example.util.MonthLockPolicy.getPreviousCalendarYearMonth()
                val baseMonths = otMonths + pieceMonths + deductionMonths + snapshotMonths
                val allMonths = (if (prevYm < currentCalendarYm && hasSnapshotWorthyProfile(profile)) {
                    baseMonths + prevYm
                } else {
                    baseMonths
                })
                    .filter { it < currentCalendarYm }
                    .distinct()

                val isPrevInGrace = com.example.util.MonthLockPolicy.isWithinPreviousMonthGracePeriod(prevYm)
                var anyChanged = false

                for (ym in allMonths) {
                    val existing = monthlySalaryDao.getSettingsForMonthOnce(ym)
                    val isGraceMonth = isPrevInGrace && ym == prevYm
                    val now = System.currentTimeMillis()
                    if (existing == null) {
                        val shouldLock = !isGraceMonth
                        val snapshot = buildSnapshotFromProfile(
                            ym = ym,
                            profile = profile,
                            isLocked = shouldLock,
                            lockedAt = if (shouldLock) now else 0L,
                            updatedAt = now
                        )
                        saveMonthlySalarySettings(snapshot, autoSync = false)
                        anyChanged = true
                    } else if (!existing.isLocked && !isGraceMonth) {
                        setMonthLockStatus(ym, true, autoSync = false)
                        anyChanged = true
                    }
                }
                if (anyChanged && autoSync) {
                    triggerPendingSync()
                }
            } catch (e: Exception) {
                Log.w("OvertimeRepository", "autoFinalizePastMonthSnapshots failed: ${e.message}")
            }
        }
    }

    // Deductions (Advance & Apon Bazar)
    fun getDeductionsForMonth(yearMonth: String): Flow<List<com.example.data.model.DeductionRecord>> {
        return deductionDao.getDeductionsForMonth(yearMonth)
    }

    fun getAllDeductions(): Flow<List<com.example.data.model.DeductionRecord>> {
        return deductionDao.getAllDeductionsFlow()
    }

    suspend fun saveDeduction(record: com.example.data.model.DeductionRecord, autoSync: Boolean = true): Long {
        val recordWithId = if (record.id == 0L) record.copy(id = generateUniqueLocalId()) else record
        val idStr = recordWithId.id.toString()
        removeFromTombstoneSet("deleted_deduction_ids", idStr)
        val id = deductionDao.insertOrUpdate(recordWithId)
        addToTombstoneSet("pending_deduction_sync_ids", id.toString())
        if (autoSync) {
            triggerPendingSync()
        }
        return id
    }

    suspend fun getDeductionById(id: Long): com.example.data.model.DeductionRecord? {
        return deductionDao.getDeductionById(id)
    }

    suspend fun deleteDeduction(id: Long) {
        val idStr = id.toString()
        removeFromTombstoneSet("pending_deduction_sync_ids", idStr)
        addToTombstoneSet("deleted_deduction_ids", idStr)
        deductionDao.deleteById(id)
        triggerPendingSync()
    }

    // Festival Bonuses (Room v12 + Cloud Sync + Lossless SharedPreferences Backfill)
    suspend fun backfillLegacyFestivalBonusesIfNeeded() = withContext(Dispatchers.IO) {
        festivalBackfillMutex.withLock {
            if (getBoolSyncPref("festival_bonus_room_migrated_v12", false)) return@withLock
            val ctx = resolveContext() ?: return@withLock
            try {
                val legacyMap = com.example.util.FestivalBonusStore.readAllRawFromPrefs(ctx)
                if (legacyMap.isNotEmpty()) {
                    val now = System.currentTimeMillis()
                    for ((ym, entry) in legacyMap) {
                        if (ym.isBlank()) continue
                        val record = FestivalBonusRecord.fromFestivalBonusEntry(entry.copy(yearMonth = ym), now)
                        val rowId = festivalBonusDao.insertIgnore(record)
                        if (rowId != -1L) {
                            removeFromTombstoneSet("deleted_festival_bonus_yms", ym)
                            addToTombstoneSet("pending_festival_bonus_sync_yms", ym)
                        }
                    }
                }
                setBoolSyncPref("festival_bonus_room_migrated_v12", true)
            } catch (e: Exception) {
                Log.w("OvertimeRepository", "Legacy festival bonus backfill failed: ${e.message}")
            }
        }
    }

    fun getAllFestivalBonuses(): Flow<List<FestivalBonusRecord>> {
        return festivalBonusDao.getAllBonusesFlow()
    }

    suspend fun getFestivalBonusForMonthOnce(yearMonth: String): FestivalBonusRecord? {
        return festivalBonusDao.getBonusForMonthOnce(yearMonth)
    }

    suspend fun saveFestivalBonus(entry: com.example.util.FestivalBonusEntry, autoSync: Boolean = true) {
        val now = System.currentTimeMillis()
        val record = FestivalBonusRecord.fromFestivalBonusEntry(entry, now)
        removeFromTombstoneSet("deleted_festival_bonus_yms", entry.yearMonth)
        festivalBonusDao.insertOrUpdate(record)
        addToTombstoneSet("pending_festival_bonus_sync_yms", entry.yearMonth)
        if (autoSync) {
            triggerPendingSync()
        }
    }

    suspend fun deleteFestivalBonus(yearMonth: String, autoSync: Boolean = true) {
        removeFromTombstoneSet("pending_festival_bonus_sync_yms", yearMonth)
        addToTombstoneSet("deleted_festival_bonus_yms", yearMonth)
        festivalBonusDao.deleteByYearMonth(yearMonth)
        if (autoSync) {
            triggerPendingSync()
        }
    }

    // Overtime
    fun getOvertimeRecords(yearMonth: String): Flow<List<OvertimeRecord>> {
        return overtimeDao.getRecordsByMonth(yearMonth)
    }

    suspend fun getOvertimeRecordsOnce(yearMonth: String): List<OvertimeRecord> {
        return overtimeDao.getRecordsByMonthOnce(yearMonth)
    }

    suspend fun updateRunningMonthOvertimeRates(yearMonth: String, newRate: Double, autoSync: Boolean = true) {
        try {
            val records = overtimeDao.getRecordsByMonthOnce(yearMonth)
            if (records.isEmpty()) return
            var anyUpdated = false
            database.withTransaction {
                for (rec in records) {
                    val newCalc = rec.otHours * newRate
                    if (rec.hourlyRateSnapshot != newRate || rec.calculatedAmount != newCalc) {
                        val updated = rec.copy(
                            hourlyRateSnapshot = newRate,
                            calculatedAmount = newCalc
                        )
                        overtimeDao.insertRecord(updated)
                        removeFromTombstoneSet("deleted_ot_dates", updated.date)
                        addToTombstoneSet("pending_ot_sync_dates", updated.date)
                        anyUpdated = true
                    }
                }
            }
            if (anyUpdated && autoSync) {
                triggerPendingSync()
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Log.e("OvertimeRepository", "Error updating running month overtime rates: ${e.message}")
        }
    }

    fun getAllOvertimeRecords(): Flow<List<OvertimeRecord>> {
        return overtimeDao.getAllRecords()
    }

    suspend fun insertOrUpdateOvertime(record: OvertimeRecord, autoSync: Boolean = true): Long {
        val existing = overtimeDao.getRecordByDate(record.date)
        val targetId = if (record.id != 0L) {
            record.id
        } else if (existing != null) {
            existing.id
        } else {
            0L
        }
        val recordToSave = record.copy(id = targetId)
        removeFromTombstoneSet("deleted_ot_dates", recordToSave.date)
        val savedId = overtimeDao.insertRecord(recordToSave)
        addToTombstoneSet("pending_ot_sync_dates", recordToSave.date)
        refreshSmartReminders()
        if (autoSync) {
            triggerPendingSync()
        }
        return savedId
    }

    suspend fun getOvertimeById(id: Long): OvertimeRecord? {
        return overtimeDao.getRecordById(id)
    }

    suspend fun getOvertimeByDate(date: String): OvertimeRecord? {
        return overtimeDao.getRecordByDate(date)
    }

    suspend fun deleteOvertime(id: Long) {
        val existing = overtimeDao.getRecordById(id) ?: return
        removeFromTombstoneSet("pending_ot_sync_dates", existing.date)
        addToTombstoneSet("deleted_ot_dates", existing.date)
        overtimeDao.deleteRecordById(id)
        refreshSmartReminders()
        triggerPendingSync()
    }

    // Piece Rate
    fun getPieceRateRecords(yearMonth: String): Flow<List<PieceRateRecord>> {
        return pieceRateDao.getPieceRecordsByMonth(yearMonth)
    }

    fun getAllPieceRecords(): Flow<List<PieceRateRecord>> {
        return pieceRateDao.getAllPieceRecords()
    }

    suspend fun getPieceRateById(id: Long): PieceRateRecord? {
        return pieceRateDao.getPieceRecordById(id)
    }

    suspend fun insertPieceRate(record: PieceRateRecord, autoSync: Boolean = true): Long {
        val recordWithId = if (record.id == 0L) record.copy(id = generateUniqueLocalId()) else record
        removeFromTombstoneSet("deleted_piece_ids", recordWithId.id.toString())
        val savedId = pieceRateDao.insertPieceRecord(recordWithId)
        addToTombstoneSet("pending_piece_sync_ids", savedId.toString())
        refreshSmartReminders()
        if (autoSync) {
            triggerPendingSync()
        }
        return savedId
    }

    suspend fun deletePieceRate(id: Long) {
        val idStr = id.toString()
        removeFromTombstoneSet("pending_piece_sync_ids", idStr)
        addToTombstoneSet("deleted_piece_ids", idStr)
        pieceRateDao.deletePieceRecordById(id)
        refreshSmartReminders()
        triggerPendingSync()
    }

    suspend fun cleanupDuplicateDates() {
        try {
            overtimeDao.cleanupDuplicateDates()
        } catch (e: Exception) {
            Log.w("OvertimeRepository", "Error cleaning duplicate dates: ${e.message}")
        }
    }

    suspend fun clearAllLocalData(): Boolean {
        return try {
            overtimeDao.deleteAllRecords()
            pieceRateDao.deleteAllPieceRecords()
            monthlySalaryDao.deleteAll()
            deductionDao.deleteAll()
            festivalBonusDao.deleteAll()
            trashDao.clearAllTrash()
            clearAllTombstones()
            clearAllSyncPrefs()
            resolveContext()?.let { ctx ->
                com.example.util.FestivalBonusStore.clearAll(ctx)
                com.example.util.AppCustomizeManager.resetToDefault(ctx)
            }
            scheduleTrashAutoDelete()
            refreshSmartReminders()

            val current = userProfileDao.getUserProfileOnce()
            val cleanProfile = UserProfile(
                id = 1,
                userName = "",
                companyName = "",
                designation = "",
                workerId = "",
                grade = "",
                isCustomSalary = false,
                basicSalary = 0.0,
                houseRent = 0.0,
                medicalAllowance = 0.0,
                conveyanceAllowance = 0.0,
                foodAllowance = 0.0,
                attendanceBonus = 0.0,
                maxAbsentForBonus = 0,
                maxLeaveForBonus = null,
                nightBillRate = 0.0,
                tiffinBillRate = 0.0,
                customOtRate = 0.0,
                monthlyOtTargetHours = 0.0,
                language = if (current != null) LanguageManager.normalizeProfileLanguage(current.language) else LanguageManager.DEFAULT_INSTALL_TAG,
                hasAcceptedPrivacyPolicy = false,
                privacyPolicyAcceptedAt = 0L,
                lastCloudSyncTime = 0L,
                cloudSyncStatus = localizedString(R.string.sync_status_local_unauthenticated, "Not logged in (Local)")
            )
            userProfileDao.insertOrUpdateProfile(cleanProfile)
            true
        } catch (e: Exception) {
            Log.e("OvertimeRepository", "Error clearing local data", e)
            false
        }
    }

    companion object {
        const val PRIVACY_POLICY_VERSION = "2026-10-30"
        private const val CONSENT_DECLARATION =
            "User agreed to Terms and Privacy Policy before storing salary and overtime data in Firestore."

        fun formatConsentDateTimeBD(millis: Long): String {
            val sdf = SimpleDateFormat("yyyy-MM-dd hh:mm:ss a", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("Asia/Dhaka")
            }
            return "${sdf.format(Date(millis))} (Asia/Dhaka, UTC+06:00)"
        }

        fun formatConsentDateTimeIso(millis: Long): String {
            val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }
            return sdf.format(Date(millis))
        }

        fun buildConsentAuditMap(
            isGiven: Boolean,
            consentMillis: Long,
            includeServerTimestamp: Boolean,
            existingServerTimestamp: Any? = null
        ): HashMap<String, Any> {
            val audit = hashMapOf<String, Any>(
                "isConsentGiven" to isGiven,
                "policyVersion" to PRIVACY_POLICY_VERSION,
                "appVersion" to BuildConfig.VERSION_NAME,
                "consentDeclaration" to CONSENT_DECLARATION
            )
            if (consentMillis > 0L) {
                audit["consentTimestamp"] = consentMillis
                audit["consentDateTimeBD"] = formatConsentDateTimeBD(consentMillis)
                audit["consentDateTimeIso"] = formatConsentDateTimeIso(consentMillis)
            }
            if (includeServerTimestamp) {
                audit["consentServerTimestamp"] = FieldValue.serverTimestamp()
            } else if (existingServerTimestamp != null) {
                audit["consentServerTimestamp"] = existingServerTimestamp
            }
            return audit
        }
    }

    private fun extractConsentTimestampMillis(data: Map<String, Any?>?): Long {
        if (data == null) return 0L
        val directMillis = (data["privacyPolicyAcceptedAt"] as? Number)?.toLong() ?: 0L
        if (directMillis > 0L) return directMillis
        val consentAudit = data["consentAudit"] as? Map<*, *>
        val auditMillis = (consentAudit?.get("consentTimestamp") as? Number)?.toLong() ?: 0L
        if (auditMillis > 0L) return auditMillis
        val serverTs = consentAudit?.get("consentServerTimestamp") as? Timestamp
        val serverMillis = serverTs?.toDate()?.time ?: 0L
        return if (serverMillis > 0L) serverMillis else 0L
    }

    suspend fun checkUserConsentInCloud(uid: String): Boolean =
        checkUserConsentDetailsInCloud(uid).hasConsent

    suspend fun checkUserConsentDetailsInCloud(uid: String): CloudConsentStatus = withContext(Dispatchers.IO) {
        if (!hasAnyInternetNow()) {
            return@withContext CloudConsentStatus(
                hasConsent = false,
                consentTimestamp = 0L,
                errorCategory = SyncFailureCategory.OFFLINE
            )
        }
        try {
            val snap = firestore.collection("users").document(uid).get().awaitResult()
            if (snap.exists()) {
                val data = snap.data
                val hasConsent = data?.get("hasAcceptedPrivacyPolicy") as? Boolean ?: false
                val consentAudit = data?.get("consentAudit") as? Map<*, *>
                val auditConsent = consentAudit?.get("isConsentGiven") as? Boolean ?: false
                val consented = hasConsent || auditConsent

                var resolvedTimestamp = extractConsentTimestampMillis(data)

                if (consented) {
                    val missingDirectTimestamp = ((data?.get("privacyPolicyAcceptedAt") as? Number)?.toLong() ?: 0L) <= 0L
                    val missingAuditTimestamp = ((consentAudit?.get("consentTimestamp") as? Number)?.toLong() ?: 0L) <= 0L
                    val missingServerTimestamp = consentAudit?.get("consentServerTimestamp") == null
                    val missingDateTimeBD = (consentAudit?.get("consentDateTimeBD") as? String).isNullOrBlank()
                    val missingDateTimeIso = (consentAudit?.get("consentDateTimeIso") as? String).isNullOrBlank()
                    val missingAppVersion = (consentAudit?.get("appVersion") as? String).isNullOrBlank()
                    val missingPolicyVersion = (consentAudit?.get("policyVersion") as? String).isNullOrBlank()
                    val missingDeclaration = (consentAudit?.get("consentDeclaration") as? String).isNullOrBlank()

                    if (missingDirectTimestamp || missingAuditTimestamp || missingServerTimestamp ||
                        missingDateTimeBD || missingDateTimeIso || missingAppVersion ||
                        missingPolicyVersion || missingDeclaration || !hasConsent || !auditConsent
                    ) {
                        val effectiveTime = if (resolvedTimestamp > 0L) resolvedTimestamp else System.currentTimeMillis()
                        if (resolvedTimestamp <= 0L) {
                            resolvedTimestamp = effectiveTime
                        }

                        val backfillAudit = hashMapOf<String, Any>()
                        if (!auditConsent) backfillAudit["isConsentGiven"] = true
                        if (missingAuditTimestamp) backfillAudit["consentTimestamp"] = effectiveTime
                        if (missingServerTimestamp) backfillAudit["consentServerTimestamp"] = FieldValue.serverTimestamp()
                        if (missingDateTimeBD) backfillAudit["consentDateTimeBD"] = formatConsentDateTimeBD(effectiveTime)
                        if (missingDateTimeIso) backfillAudit["consentDateTimeIso"] = formatConsentDateTimeIso(effectiveTime)
                        if (missingPolicyVersion) backfillAudit["policyVersion"] = PRIVACY_POLICY_VERSION
                        if (missingAppVersion) backfillAudit["appVersion"] = BuildConfig.VERSION_NAME
                        if (missingDeclaration) backfillAudit["consentDeclaration"] = CONSENT_DECLARATION

                        val backfillMap = hashMapOf<String, Any>()
                        if (!hasConsent) backfillMap["hasAcceptedPrivacyPolicy"] = true
                        if (missingDirectTimestamp) backfillMap["privacyPolicyAcceptedAt"] = effectiveTime
                        if (backfillAudit.isNotEmpty()) backfillMap["consentAudit"] = backfillAudit

                        if (backfillMap.isNotEmpty()) {
                            try {
                                snap.reference.set(backfillMap, SetOptions.merge()).awaitResult()
                            } catch (backfillErr: Exception) {
                                Log.w("OvertimeRepository", "Consent backfill failed: ${backfillErr.message}")
                            }
                        }
                    }
                }

                CloudConsentStatus(
                    hasConsent = consented,
                    consentTimestamp = resolvedTimestamp,
                    rootExists = true,
                    rootData = data
                )
            } else {
                CloudConsentStatus(
                    hasConsent = false,
                    consentTimestamp = 0L,
                    rootExists = false,
                    rootData = null
                )
            }
        } catch (e: Exception) {
            if (e is CancellationException && e !is TimeoutCancellationException) throw e
            val (category, _, userMsg) = recordAndFormatSyncError(e)
            Log.w("OvertimeRepository", "Error checking user consent in cloud ($category): ${e.message}")
            CloudConsentStatus(
                hasConsent = false,
                consentTimestamp = 0L,
                errorCategory = category,
                errorMessage = userMsg
            )
        }
    }

    suspend fun saveConsentToCloud(uid: String): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        try {
            val consentMap = hashMapOf<String, Any>(
                "hasAcceptedPrivacyPolicy" to true,
                "privacyPolicyAcceptedAt" to now,
                "consentAudit" to buildConsentAuditMap(
                    isGiven = true,
                    consentMillis = now,
                    includeServerTimestamp = true
                )
            )
            firestore.collection("users").document(uid).set(consentMap, SetOptions.merge()).awaitResult()
            markConsentGivenLocally(now)
            clearSyncErrorDiagnostics()
            Log.d("OvertimeRepository", "Privacy consent recorded successfully in Firestore for uid: $uid")
            Pair(true, "")
        } catch (e: Exception) {
            if (e is CancellationException && e !is TimeoutCancellationException) throw e
            val (category, _, userMsg) = recordAndFormatSyncError(e)
            Log.w("OvertimeRepository", "Error saving consent to cloud ($category): ${e.message}")
            Pair(false, userMsg)
        }
    }

    suspend fun markConsentGivenLocally(timestamp: Long = System.currentTimeMillis()) {
        val current = userProfileDao.getUserProfileOnce() ?: UserProfile()
        userProfileDao.insertOrUpdateProfile(
            current.copy(
                hasAcceptedPrivacyPolicy = true,
                privacyPolicyAcceptedAt = timestamp
            )
        )
    }

    private suspend fun deleteCollectionInBatches(query: Query) {
        val snap = query.get().awaitResult()
        if (!snap.isEmpty) {
            for (chunk in snap.documents.chunked(400)) {
                val batch = firestore.batch()
                for (doc in chunk) {
                    batch.delete(doc.reference)
                }
                batch.commit().awaitResult()
            }
        }
    }

    suspend fun deleteAllUserData(isCloudSignedIn: Boolean): Boolean = withContext(Dispatchers.IO) {
        var cloudSuccess = true

        if (isCloudSignedIn) {
            val uid = auth.currentUser?.uid
            if (!uid.isNullOrBlank()) {
                val userDocRef = firestore.collection("users").document(uid)

                // STEP 1 (PROFILE WIPE WITH CONSENT PRESERVED IN CLOUD):
                // Reset and wipe all personal records (factory name, title, id, grade, salary, bonus, bills, etc.)
                // BUT preserve the Privacy Policy Consent record in Firestore so the user is never asked again.
                try {
                    val existingCloudData = try {
                        userDocRef.get().awaitResult().data
                    } catch (_: Exception) {
                        null
                    }
                    val existingCloudAudit = existingCloudData?.get("consentAudit") as? Map<*, *>
                    val existingServerTimestamp = existingCloudAudit?.get("consentServerTimestamp")
                    val existingCloudTime = extractConsentTimestampMillis(existingCloudData)

                    val currentLocal = userProfileDao.getUserProfileOnce()
                    val localConsentTime = currentLocal?.privacyPolicyAcceptedAt?.takeIf { it > 0L } ?: 0L
                    val consentTime = when {
                        existingCloudTime > 0L && localConsentTime > 0L -> minOf(existingCloudTime, localConsentTime)
                        existingCloudTime > 0L -> existingCloudTime
                        else -> localConsentTime
                    }

                    val preservedLanguage = currentLocal?.language?.takeIf { it.isNotBlank() }
                        ?.let { LanguageManager.normalizeProfileLanguage(it) }
                        ?: LanguageManager.DEFAULT_INSTALL_TAG

                    val emptyProfileWithConsent = hashMapOf<String, Any>(
                        "userName" to "",
                        "companyName" to "",
                        "designation" to "",
                        "workerId" to "",
                        "grade" to "",
                        "isCustomSalary" to false,
                        "basicSalary" to 0.0,
                        "houseRent" to 0.0,
                        "medicalAllowance" to 0.0,
                        "conveyanceAllowance" to 0.0,
                        "foodAllowance" to 0.0,
                        "attendanceBonus" to 0.0,
                        "maxAbsentForBonus" to 0,
                        "maxLeaveForBonus" to -1,
                        "nightBillRate" to 0.0,
                        "tiffinBillRate" to 0.0,
                        "customOtRate" to 0.0,
                        "monthlyOtTargetHours" to 0.0,
                        "language" to preservedLanguage,
                        "lastSyncTime" to 0L,
                        // CONSENT IS PERMANENTLY PRESERVED IN FIRESTORE PER USER REQUIREMENT:
                        "hasAcceptedPrivacyPolicy" to true,
                        "consentAudit" to buildConsentAuditMap(
                            isGiven = true,
                            consentMillis = consentTime,
                            includeServerTimestamp = (existingServerTimestamp == null),
                            existingServerTimestamp = existingServerTimestamp
                        )
                    )
                    if (consentTime > 0L) {
                        emptyProfileWithConsent["privacyPolicyAcceptedAt"] = consentTime
                    }
                    userDocRef.set(emptyProfileWithConsent).awaitResult()
                    Log.d("OvertimeRepository", "Root profile wiped while preserving consent in Firestore")
                } catch (e: Exception) {
                    cloudSuccess = false
                    Log.e("OvertimeRepository", "Failed wiping profile fields in root user doc: ${e.message}", e)
                }

                // STEP 2: Delete subcollections using safe batched writes (400 items per batch)
                try {
                    deleteCollectionInBatches(userDocRef.collection("overtime_records"))
                    deleteCollectionInBatches(userDocRef.collection("piece_rate_records"))
                    deleteCollectionInBatches(userDocRef.collection("monthly_salary_settings"))
                    deleteCollectionInBatches(userDocRef.collection("deduction_records"))
                    deleteCollectionInBatches(userDocRef.collection("trash_records"))
                    try {
                        deleteCollectionInBatches(userDocRef.collection("festival_bonuses"))
                    } catch (e: FirebaseFirestoreException) {
                        if (e.code != FirebaseFirestoreException.Code.PERMISSION_DENIED) throw e
                    }
                } catch (e: Exception) {
                    cloudSuccess = false
                    Log.e("OvertimeRepository", "Failed deleting cloud subcollections: ${e.message}", e)
                }
            } else {
                cloudSuccess = false
            }
        }

        if (isCloudSignedIn && !cloudSuccess) {
            // Cloud wipe failed (e.g. no internet). Do NOT wipe local data to prevent silent desync!
            return@withContext false
        }

        // Clear all local data in Room database
        val localSuccess = clearAllLocalData()

        localSuccess
    }

    // --- Automatic Firebase Sync Engine ---

    private fun getDocId(profile: UserProfile? = null): String? {
        val uid = auth.currentUser?.uid
        if (!uid.isNullOrBlank()) return uid
        return null
    }

    private sealed class PendingBatchOp {
        abstract val label: String
        abstract val docRef: DocumentReference
        abstract val onCommitted: suspend () -> Unit

        data class SetMerge(
            override val label: String,
            override val docRef: DocumentReference,
            val data: Map<String, Any>,
            override val onCommitted: suspend () -> Unit
        ) : PendingBatchOp()

        data class DeleteDoc(
            override val label: String,
            override val docRef: DocumentReference,
            override val onCommitted: suspend () -> Unit
        ) : PendingBatchOp()
    }

    private data class ChunkCommitOutcome(
        val succeededCount: Int,
        val failedCount: Int,
        val firstError: Throwable?
    )

    private data class FlushBatchResult(
        val wroteAny: Boolean,
        val failedCount: Int = 0,
        val firstError: Throwable? = null
    )

    private fun shouldAbortIsolationOnGlobalError(e: Throwable): Boolean {
        return generateSequence(e) { it.cause }.take(6).any { c ->
            val fs = c as? FirebaseFirestoreException
            fs?.code == FirebaseFirestoreException.Code.UNAUTHENTICATED ||
                fs?.code == FirebaseFirestoreException.Code.UNAVAILABLE ||
                fs?.code == FirebaseFirestoreException.Code.DEADLINE_EXCEEDED
        }
    }

    private suspend fun commitOpsWithFaultIsolation(ops: List<PendingBatchOp>): ChunkCommitOutcome {
        var succeededCount = 0
        var failedCount = 0
        var firstError: Throwable? = null

        for (chunk in ops.chunked(400)) {
            try {
                val batch = firestore.batch()
                for (op in chunk) {
                    when (op) {
                        is PendingBatchOp.SetMerge -> batch.set(op.docRef, op.data, SetOptions.merge())
                        is PendingBatchOp.DeleteDoc -> batch.delete(op.docRef)
                    }
                }
                batch.commit().awaitResult()
                for (op in chunk) {
                    op.onCommitted()
                }
                succeededCount += chunk.size
            } catch (chunkErr: Exception) {
                if (chunkErr is CancellationException && chunkErr !is TimeoutCancellationException) throw chunkErr
                val fsErr = chunkErr as? FirebaseFirestoreException
                val maybeGlobalAuthOrAppCheck = fsErr?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED ||
                    fsErr?.code == FirebaseFirestoreException.Code.FAILED_PRECONDITION ||
                    fsErr?.code == FirebaseFirestoreException.Code.UNAUTHENTICATED
                if (maybeGlobalAuthOrAppCheck && probeAppCheckFailureOrNull() != null) {
                    throw chunkErr
                }
                if (shouldAbortIsolationOnGlobalError(chunkErr)) {
                    throw chunkErr
                }
                if (chunk.size == 1) {
                    failedCount++
                    if (firstError == null) firstError = chunkErr
                    Log.w("OvertimeRepository", "Single op failed (${chunk[0].label}): ${chunkErr.message}")
                    continue
                }
                for (op in chunk) {
                    try {
                        when (op) {
                            is PendingBatchOp.SetMerge -> op.docRef.set(op.data, SetOptions.merge()).awaitResult()
                            is PendingBatchOp.DeleteDoc -> op.docRef.delete().awaitResult()
                        }
                        op.onCommitted()
                        succeededCount++
                    } catch (singleErr: Exception) {
                        if (singleErr is CancellationException && singleErr !is TimeoutCancellationException) throw singleErr
                        if (shouldAbortIsolationOnGlobalError(singleErr)) {
                            throw singleErr
                        }
                        failedCount++
                        if (firstError == null) firstError = singleErr
                        Log.w("OvertimeRepository", "Quarantined failing cloud op (${op.label}): ${singleErr.message}")
                    }
                }
            }
        }
        return ChunkCommitOutcome(
            succeededCount = succeededCount,
            failedCount = failedCount,
            firstError = firstError
        )
    }

    private fun isBlankDefaultProfile(profile: UserProfile): Boolean {
        return profile.lastCloudSyncTime == 0L &&
            profile.basicSalary == 0.0 &&
            profile.customOtRate == 0.0 &&
            profile.userName.isBlank() &&
            profile.workerId.isBlank() &&
            profile.companyName.isBlank() &&
            profile.nightBillRate == 0.0 &&
            profile.tiffinBillRate == 0.0 &&
            profile.attendanceBonus == 0.0 &&
            profile.monthlyOtTargetHours == 0.0
    }

    /**
     * Flushes ONLY queued dirty upserts & tombstones to Firestore in atomic 400-op WriteBatches,
     * falling back to single-op fault isolation if a chunk hits a per-document error.
     * Clears each committed op's dirty flag ONLY after its write succeeds.
     */
    private suspend fun flushPendingDirtyToCloudLocked(
        docId: String,
        userDocRef: DocumentReference,
        writeSyncTime: Long,
        allowDefaultProfilePush: Boolean = false
    ): FlushBatchResult {
        val ops = mutableListOf<PendingBatchOp>()

        val tombstoneTtlMs = 30L * 24L * 60L * 60L * 1000L
        fun tombstoneDocId(collectionType: String, targetId: String): String {
            return "${collectionType}_${targetId}".take(128)
        }
        fun addTombstoneWrite(collectionType: String, targetId: String, labelPrefix: String) {
            val safeTarget = targetId.trim().take(128)
            if (safeTarget.isBlank()) return
            val tombId = tombstoneDocId(collectionType, safeTarget)
            ops.add(
                PendingBatchOp.SetMerge(
                    label = "${labelPrefix}_tomb:$safeTarget",
                    docRef = userDocRef.collection("deleted_records").document(tombId),
                    data = hashMapOf(
                        "collectionType" to collectionType,
                        "targetId" to safeTarget,
                        "deletedAt" to writeSyncTime,
                        "updatedAt" to writeSyncTime,
                        "expireAt" to (writeSyncTime + tombstoneTtlMs)
                    ),
                    onCommitted = {}
                )
            )
        }

        // 1. Queued Deletes (always flush deletes first + publish deleted_records tombstones)
        for (date in getDeletedOtDates()) {
            ops.add(
                PendingBatchOp.DeleteDoc(
                    label = "del_ot:$date",
                    docRef = userDocRef.collection("overtime_records").document(date),
                    onCommitted = { removeFromTombstoneSet("deleted_ot_dates", date) }
                )
            )
            addTombstoneWrite("OT", date, "ot")
        }
        for (pieceId in getDeletedPieceIds()) {
            ops.add(
                PendingBatchOp.DeleteDoc(
                    label = "del_piece:$pieceId",
                    docRef = userDocRef.collection("piece_rate_records").document(pieceId),
                    onCommitted = { removeFromTombstoneSet("deleted_piece_ids", pieceId) }
                )
            )
            addTombstoneWrite("PIECE", pieceId, "piece")
        }
        for (dedId in getDeletedDeductionIds()) {
            ops.add(
                PendingBatchOp.DeleteDoc(
                    label = "del_deduction:$dedId",
                    docRef = userDocRef.collection("deduction_records").document(dedId),
                    onCommitted = { removeFromTombstoneSet("deleted_deduction_ids", dedId) }
                )
            )
            addTombstoneWrite("DEDUCTION", dedId, "deduction")
        }
        for (trId in getDeletedTrashIds()) {
            ops.add(
                PendingBatchOp.DeleteDoc(
                    label = "del_trash:$trId",
                    docRef = userDocRef.collection("trash_records").document(trId),
                    onCommitted = { removeFromTombstoneSet("deleted_trash_ids", trId) }
                )
            )
            addTombstoneWrite("TRASH", trId, "trash")
        }

        // Handle explicit "Clear All Trash" request once cleanly (only when clearAllTrashBefore > 0L)
        val clearTrashBefore = getClearAllTrashBefore()
        var resetClearAllFlagPending = false
        if (clearTrashBefore > 0L) {
            val expiredOrClearedSnap = userDocRef.collection("trash_records")
                .whereLessThanOrEqualTo("deletedAt", clearTrashBefore)
                .get()
                .awaitResult()
            if (expiredOrClearedSnap.isEmpty) {
                setClearAllTrashBefore(0L)
            } else {
                resetClearAllFlagPending = true
                for (doc in expiredOrClearedSnap.documents) {
                    ops.add(
                        PendingBatchOp.DeleteDoc(
                            label = "del_expired_trash:${doc.id}",
                            docRef = doc.reference,
                            onCommitted = {}
                        )
                    )
                    addTombstoneWrite("TRASH", doc.id, "trash_clear")
                }
            }
        }

        // 2. Queued Dirty Upserts (also clear any matching deleted_records tombstone if natural key is recreated)
        val pendingOtDates = getPendingOtSyncDates()
        for (date in pendingOtDates) {
            val rec = overtimeDao.getRecordByDate(date)
            if (rec != null) {
                val safeDate = CloudSyncDiagnostics.normalizeCloudDate(rec.date)
                val safeYm = CloudSyncDiagnostics.normalizeCloudYearMonth(rec.yearMonth, safeDate)
                if (safeDate != null && safeYm != null) {
                    ops.add(
                        PendingBatchOp.SetMerge(
                            label = "ot:$safeDate",
                            docRef = userDocRef.collection("overtime_records").document(safeDate),
                            data = overtimeToMap(rec.copy(date = safeDate, yearMonth = safeYm), updateTime = writeSyncTime),
                            onCommitted = { removeFromTombstoneSet("pending_ot_sync_dates", date) }
                        )
                    )
                    ops.add(
                        PendingBatchOp.DeleteDoc(
                            label = "clear_ot_tomb:$safeDate",
                            docRef = userDocRef.collection("deleted_records").document(tombstoneDocId("OT", safeDate)),
                            onCommitted = {}
                        )
                    )
                } else {
                    Log.w("OvertimeRepository", "Quarantining malformed OT date/yearMonth from pending sync: date=${rec.date}, ym=${rec.yearMonth}")
                    removeFromTombstoneSet("pending_ot_sync_dates", date)
                }
            } else {
                removeFromTombstoneSet("pending_ot_sync_dates", date)
            }
        }

        val pendingPieceIds = getPendingPieceSyncIds()
        for (idStr in pendingPieceIds) {
            val id = idStr.toLongOrNull()
            val rec = if (id != null) pieceRateDao.getPieceRecordById(id) else null
            if (rec != null) {
                val safeDate = CloudSyncDiagnostics.normalizeCloudDate(rec.date)
                val safeYm = CloudSyncDiagnostics.normalizeCloudYearMonth(rec.yearMonth, safeDate)
                if (safeDate != null && safeYm != null) {
                    ops.add(
                        PendingBatchOp.SetMerge(
                            label = "piece:${rec.id}",
                            docRef = userDocRef.collection("piece_rate_records").document(rec.id.toString()),
                            data = pieceRateToMap(rec.copy(date = safeDate, yearMonth = safeYm), updateTime = writeSyncTime),
                            onCommitted = { removeFromTombstoneSet("pending_piece_sync_ids", idStr) }
                        )
                    )
                } else {
                    Log.w("OvertimeRepository", "Quarantining malformed Piece date/yearMonth: id=${rec.id}, date=${rec.date}")
                    removeFromTombstoneSet("pending_piece_sync_ids", idStr)
                }
            } else {
                removeFromTombstoneSet("pending_piece_sync_ids", idStr)
            }
        }

        val pendingDeductionIds = getPendingDeductionSyncIds()
        for (idStr in pendingDeductionIds) {
            val id = idStr.toLongOrNull()
            val rec = if (id != null) deductionDao.getDeductionById(id) else null
            if (rec != null) {
                val safeDate = CloudSyncDiagnostics.normalizeCloudDate(rec.date)
                val safeYm = CloudSyncDiagnostics.normalizeCloudYearMonth(rec.yearMonth, safeDate)
                if (safeDate != null && safeYm != null) {
                    ops.add(
                        PendingBatchOp.SetMerge(
                            label = "deduction:${rec.id}",
                            docRef = userDocRef.collection("deduction_records").document(rec.id.toString()),
                            data = deductionToMap(rec.copy(date = safeDate, yearMonth = safeYm), updateTime = writeSyncTime),
                            onCommitted = { removeFromTombstoneSet("pending_deduction_sync_ids", idStr) }
                        )
                    )
                } else {
                    Log.w("OvertimeRepository", "Quarantining malformed Deduction date/yearMonth: id=${rec.id}, date=${rec.date}")
                    removeFromTombstoneSet("pending_deduction_sync_ids", idStr)
                }
            } else {
                removeFromTombstoneSet("pending_deduction_sync_ids", idStr)
            }
        }

        val pendingMonthlyYms = getPendingMonthlySyncYms()
        for (ym in pendingMonthlyYms) {
            val ms = monthlySalaryDao.getSettingsForMonthOnce(ym)
            if (ms != null) {
                val safeYm = CloudSyncDiagnostics.normalizeCloudYearMonth(ms.yearMonth)
                if (safeYm != null) {
                    val effectiveMs = if (ms.updatedAt < writeSyncTime) ms.copy(yearMonth = safeYm, updatedAt = writeSyncTime) else ms.copy(yearMonth = safeYm)
                    ops.add(
                        PendingBatchOp.SetMerge(
                            label = "monthly:$safeYm",
                            docRef = userDocRef.collection("monthly_salary_settings").document(safeYm),
                            data = monthlySalaryToMap(effectiveMs),
                            onCommitted = {
                                if (effectiveMs != ms) {
                                    monthlySalaryDao.insertOrUpdate(effectiveMs)
                                }
                                removeFromTombstoneSet("pending_monthly_sync_yms", ym)
                            }
                        )
                    )
                } else {
                    removeFromTombstoneSet("pending_monthly_sync_yms", ym)
                }
            } else {
                removeFromTombstoneSet("pending_monthly_sync_yms", ym)
            }
        }

        val pendingTrashIds = getPendingTrashSyncIds()
        if (pendingTrashIds.isNotEmpty()) {
            val localTrashMap = trashDao.getAllTrashItemsOnce().associateBy { it.id.toString() }
            for (idStr in pendingTrashIds) {
                val tr = localTrashMap[idStr]
                if (tr != null) {
                    ops.add(
                        PendingBatchOp.SetMerge(
                            label = "trash:${tr.id}",
                            docRef = userDocRef.collection("trash_records").document(tr.id.toString()),
                            data = trashToMap(tr),
                            onCommitted = { removeFromTombstoneSet("pending_trash_sync_ids", idStr) }
                        )
                    )
                } else {
                    removeFromTombstoneSet("pending_trash_sync_ids", idStr)
                }
            }
        }

        // 3. Profile (Piggybacks lastSyncTime inside users/{uid})
        var profileWritten = false
        if (isPendingProfileSync()) {
            val latestProfile = getProfileOnce()
            if (!allowDefaultProfilePush && isBlankDefaultProfile(latestProfile)) {
                setPendingProfileSync(false)
                setLocalProfileModifiedAt(0L)
            } else {
                val profileForMap = latestProfile.copy(lastCloudSyncTime = writeSyncTime)
                ops.add(
                    PendingBatchOp.SetMerge(
                        label = "profile",
                        docRef = userDocRef,
                        data = profileToMap(profileForMap),
                        onCommitted = {
                            setPendingProfileSync(false)
                            setLocalProfileModifiedAt(0L)
                        }
                    )
                )
                profileWritten = true
            }
        }

        val festivalOps = mutableListOf<PendingBatchOp>()
        for (ym in getDeletedFestivalBonusYms()) {
            festivalOps.add(
                PendingBatchOp.DeleteDoc(
                    label = "del_festival:$ym",
                    docRef = userDocRef.collection("festival_bonuses").document(ym),
                    onCommitted = { removeFromTombstoneSet("deleted_festival_bonus_yms", ym) }
                )
            )
            festivalOps.add(
                PendingBatchOp.SetMerge(
                    label = "festival_tomb:$ym",
                    docRef = userDocRef.collection("deleted_records").document(tombstoneDocId("FESTIVAL_BONUS", ym)),
                    data = hashMapOf(
                        "collectionType" to "FESTIVAL_BONUS",
                        "targetId" to ym.trim().take(128),
                        "deletedAt" to writeSyncTime,
                        "updatedAt" to writeSyncTime,
                        "expireAt" to (writeSyncTime + tombstoneTtlMs)
                    ),
                    onCommitted = {}
                )
            )
        }
        for (ym in getPendingFestivalBonusSyncYms()) {
            val fb = festivalBonusDao.getBonusForMonthOnce(ym)
            if (fb != null) {
                val safeYm = CloudSyncDiagnostics.normalizeCloudYearMonth(fb.yearMonth)
                if (safeYm != null) {
                    val effectiveFb = if (fb.updatedAt < writeSyncTime) fb.copy(yearMonth = safeYm, updatedAt = writeSyncTime) else fb.copy(yearMonth = safeYm)
                    festivalOps.add(
                        PendingBatchOp.SetMerge(
                            label = "festival:$safeYm",
                            docRef = userDocRef.collection("festival_bonuses").document(safeYm),
                            data = festivalBonusToMap(effectiveFb),
                            onCommitted = {
                                if (effectiveFb != fb) {
                                    festivalBonusDao.insertOrUpdate(effectiveFb)
                                }
                                removeFromTombstoneSet("pending_festival_bonus_sync_yms", ym)
                            }
                        )
                    )
                    festivalOps.add(
                        PendingBatchOp.DeleteDoc(
                            label = "clear_festival_tomb:$safeYm",
                            docRef = userDocRef.collection("deleted_records").document(tombstoneDocId("FESTIVAL_BONUS", safeYm)),
                            onCommitted = {}
                        )
                    )
                } else {
                    removeFromTombstoneSet("pending_festival_bonus_sync_yms", ym)
                }
            } else {
                removeFromTombstoneSet("pending_festival_bonus_sync_yms", ym)
            }
        }

        var coreOutcome = ChunkCommitOutcome(0, 0, null)
        if (ops.isNotEmpty()) {
            coreOutcome = commitOpsWithFaultIsolation(ops)
            if (coreOutcome.succeededCount > 0 && resetClearAllFlagPending && coreOutcome.failedCount == 0) {
                setClearAllTrashBefore(0L)
            }
            if (coreOutcome.succeededCount > 0 && !profileWritten) {
                userDocRef.set(mapOf("lastSyncTime" to writeSyncTime), SetOptions.merge()).awaitResult()
            }
        }

        var festivalOutcome = ChunkCommitOutcome(0, 0, null)
        if (festivalOps.isNotEmpty()) {
            festivalOutcome = commitOpsWithFaultIsolation(festivalOps)
            if (festivalOutcome.succeededCount > 0 && coreOutcome.succeededCount == 0) {
                userDocRef.set(mapOf("lastSyncTime" to writeSyncTime), SetOptions.merge()).awaitResult()
            }
        }

        val totalAttempted = ops.size + festivalOps.size
        val totalSucceeded = coreOutcome.succeededCount + festivalOutcome.succeededCount
        val totalFailed = coreOutcome.failedCount + festivalOutcome.failedCount
        val firstErr = coreOutcome.firstError ?: festivalOutcome.firstError

        if (totalSucceeded == 0 && totalAttempted > 0 && firstErr != null) {
            throw firstErr
        }

        return FlushBatchResult(
            wroteAny = totalSucceeded > 0,
            failedCount = totalFailed,
            firstError = firstErr
        )
    }

    /**
     * Immediate batch sync for online user actions & automatic flush on reconnect.
     * Performs 0 Firestore reads when initial restore has already completed for this account.
     */
    suspend fun syncPendingMutationsIfOnline(): Boolean = withContext(Dispatchers.IO) {
        refreshPendingDiagnosticsCount()
        if (!hasPendingLocalChanges()) return@withContext false
        if (!hasAnyInternetNow()) {
            _syncDiagnostics.update {
                it.copy(
                    pendingCount = countPendingLocalChanges(),
                    lastFailureCategory = SyncFailureCategory.OFFLINE
                )
            }
            return@withContext false
        }
        val docId = getDocId() ?: return@withContext false

        syncMutex.withLock {
            if (!hasPendingLocalChanges()) return@withLock false
            if (!hasAnyInternetNow()) {
                _syncDiagnostics.update {
                    it.copy(
                        pendingCount = countPendingLocalChanges(),
                        lastFailureCategory = SyncFailureCategory.OFFLINE
                    )
                }
                return@withLock false
            }

            var currentProfile = getProfileOnce()
            if (!currentProfile.hasAcceptedPrivacyPolicy) {
                val consentCheck = checkUserConsentDetailsInCloud(docId)
                if (consentCheck.hasConsent) {
                    val consentTs = if (consentCheck.consentTimestamp > 0L) consentCheck.consentTimestamp else System.currentTimeMillis()
                    markConsentGivenLocally(consentTs)
                    currentProfile = getProfileOnce()
                } else {
                    return@withLock false
                }
            }

            // Ensure initial cloud restore runs before advancing sync watermarks on a fresh install
            if (!hasCompletedInitialRestore(docId) && !CloudSyncPolicy.shouldSeedLegacyUpgradeWatermark(hasInitialRestoreKeyRecorded(docId), currentProfile.lastCloudSyncTime)) {
                val res = fullAutoSyncAndRestoreLocked(forceFullSync = false)
                return@withLock res.first
            }

            _syncDiagnostics.update {
                it.copy(
                    isSyncing = true,
                    pendingCount = countPendingLocalChanges()
                )
            }

            try {
                val userDocRef = firestore.collection("users").document(docId)
                val now = System.currentTimeMillis()
                val knownCloudTime = maxOf(getLastKnownCloudSyncTime(docId), currentProfile.lastCloudSyncTime)
                val writeSyncTime = CloudSyncPolicy.computeMonotonicSyncTime(now, knownCloudTime)

                val flushResult = flushPendingDirtyToCloudLocked(
                    docId = docId,
                    userDocRef = userDocRef,
                    writeSyncTime = writeSyncTime,
                    allowDefaultProfilePush = false
                )
                if (flushResult.wroteAny) {
                    setLastKnownCloudSyncTime(docId, writeSyncTime)
                    val refreshedProfile = getProfileOnce()
                    userProfileDao.insertOrUpdateProfile(
                        refreshedProfile.copy(
                            lastCloudSyncTime = CloudSyncPolicy.resolveDisplayedSyncTimestamp(
                                previousSyncTime = refreshedProfile.lastCloudSyncTime,
                                transferOccurred = true,
                                transferTimeMillis = now
                            ),
                            cloudSyncStatus = localizedString(R.string.sync_status_active, "Auto Backup Active (Synced)")
                        )
                    )
                }
                if (flushResult.firstError != null) {
                    recordAndFormatSyncError(
                        throwable = flushResult.firstError,
                        forSignOut = false,
                        quarantinedCount = flushResult.failedCount
                    )
                } else {
                    clearSyncErrorDiagnostics(
                        syncTimeMillis = if (flushResult.wroteAny) now else 0L,
                        quarantinedCount = 0
                    )
                }
                flushResult.wroteAny && flushResult.firstError == null
            } catch (e: Exception) {
                if (e is CancellationException && e !is TimeoutCancellationException) throw e
                val (cat, _, _) = recordAndFormatSyncError(e, forSignOut = false)
                Log.w("OvertimeRepository", "Pending batch sync failed ($cat): ${e.message}", e)
                false
            } finally {
                _syncDiagnostics.update {
                    it.copy(
                        isSyncing = false,
                        pendingCount = countPendingLocalChanges()
                    )
                }
            }
        }
    }

    private fun getDoubleFromField(value: Any?): Double {
        return when (value) {
            is Number -> value.toDouble()
            is String -> value.toDoubleOrNull() ?: 0.0
            else -> 0.0
        }
    }

    private fun getBooleanFromField(value: Any?): Boolean {
        return when (value) {
            is Boolean -> value
            is String -> value.toBoolean()
            else -> false
        }
    }

    // Full 2-Way Sync & Delta Restore Engine:
    // Checks ONLY 1 root doc (`users/{uid}`) on launch -> 0 collection reads & 0 writes when up-to-date.
    suspend fun fullAutoSyncAndRestore(
        forceFullSync: Boolean = false,
        prefetchedRootExists: Boolean? = null,
        prefetchedRootData: Map<String, Any?>? = null
    ): Pair<Boolean, String> = syncMutex.withLock {
        fullAutoSyncAndRestoreLocked(
            forceFullSync = forceFullSync,
            prefetchedRootExists = prefetchedRootExists,
            prefetchedRootData = prefetchedRootData
        )
    }

    private suspend fun fullAutoSyncAndRestoreLocked(
        forceFullSync: Boolean = false,
        prefetchedRootExists: Boolean? = null,
        prefetchedRootData: Map<String, Any?>? = null
    ): Pair<Boolean, String> {
        var currentProfile = getProfileOnce()
        val docId = getDocId(currentProfile)
            ?: return Pair(false, localizedString(R.string.sync_not_logged_in, "Not logged in"))

        if (!hasAnyInternetNow()) {
            val offlineMsg = localizedString(R.string.sync_connection_error_fmt, "Cloud connection error: %1\$s", "Offline")
            _syncDiagnostics.update {
                it.copy(
                    pendingCount = countPendingLocalChanges(),
                    lastFailureCategory = SyncFailureCategory.OFFLINE,
                    lastErrorDetail = offlineMsg
                )
            }
            return Pair(false, offlineMsg)
        }

        val now = System.currentTimeMillis()
        val userDocRef = firestore.collection("users").document(docId)
        _syncDiagnostics.update {
            it.copy(
                isSyncing = true,
                pendingCount = countPendingLocalChanges()
            )
        }

        return try {
            // 1. Read ONLY 1 root user document (unless already prefetched during sign-in consent check)
            val rootExists: Boolean
            val rootData: Map<String, Any?>?
            if (prefetchedRootExists != null) {
                rootExists = prefetchedRootExists
                rootData = prefetchedRootData
            } else {
                val cloudProfileSnap = try {
                    userDocRef.get(Source.SERVER).awaitResult()
                } catch (e: Exception) {
                    if (e is CancellationException && e !is TimeoutCancellationException) throw e
                    val fs = e as? FirebaseFirestoreException
                    if (fs?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED ||
                        fs?.code == FirebaseFirestoreException.Code.FAILED_PRECONDITION ||
                        fs?.code == FirebaseFirestoreException.Code.UNAUTHENTICATED
                    ) {
                        throw e
                    }
                    userDocRef.get().awaitResult()
                }
                rootExists = cloudProfileSnap.exists()
                rootData = cloudProfileSnap.data
            }

            var cloudSyncTime = 0L
            var profileRestored = false
            var consentLocallyUpdated = false

            // Legacy app-upgrade seeding: existing signed-in users keep their existing watermarks
            // without triggering a redundant full re-download on first run after this update.
            if (CloudSyncPolicy.shouldSeedLegacyUpgradeWatermark(
                    hasInitialRestoreKeyRecorded = hasInitialRestoreKeyRecorded(docId),
                    localLastCloudSyncTime = currentProfile.lastCloudSyncTime
                )
            ) {
                val seedTime = currentProfile.lastCloudSyncTime
                setInitialRestoreCompleted(docId, true)
                setLastKnownCloudSyncTime(docId, seedTime)
                setCollectionWatermark(docId, "ot", seedTime)
                setCollectionWatermark(docId, "piece", seedTime)
                setCollectionWatermark(docId, "monthly", seedTime)
                setCollectionWatermark(docId, "deduction", seedTime)
                setCollectionWatermark(docId, "trash", seedTime)
                setCollectionWatermark(docId, "festival_bonus", seedTime)
                setCollectionWatermark(docId, "tombstone", seedTime)
            }

            val hasCompletedInitial = hasCompletedInitialRestore(docId)
            val preSyncKnownCloudSyncTime = getLastKnownCloudSyncTime(docId)
            val localModifiedAt = getLocalProfileModifiedAt()

            if (rootExists && rootData != null) {
                cloudSyncTime = (rootData["lastSyncTime"] as? Number)?.toLong() ?: 0L

                val cloudConsentAudit = rootData["consentAudit"] as? Map<*, *>
                val cloudHasConsent = getBooleanFromField(rootData["hasAcceptedPrivacyPolicy"]) ||
                    (cloudConsentAudit?.get("isConsentGiven") as? Boolean == true)
                val cloudConsentTime = extractConsentTimestampMillis(rootData)
                val mergedConsent = currentProfile.hasAcceptedPrivacyPolicy || cloudHasConsent
                val mergedConsentTime = when {
                    currentProfile.privacyPolicyAcceptedAt > 0L && cloudConsentTime > 0L ->
                        minOf(currentProfile.privacyPolicyAcceptedAt, cloudConsentTime)
                    cloudConsentTime > 0L -> cloudConsentTime
                    else -> currentProfile.privacyPolicyAcceptedAt
                }

                if (mergedConsent != currentProfile.hasAcceptedPrivacyPolicy || mergedConsentTime != currentProfile.privacyPolicyAcceptedAt) {
                    currentProfile = currentProfile.copy(
                        hasAcceptedPrivacyPolicy = mergedConsent,
                        privacyPolicyAcceptedAt = mergedConsentTime
                    )
                    userProfileDao.insertOrUpdateProfile(currentProfile)
                    consentLocallyUpdated = true
                }

                if (!mergedConsent) {
                    clearSyncErrorDiagnostics()
                    return Pair(true, localizedString(R.string.sync_success_toast, "Auto cloud sync completed!"))
                }

                val hasPendingLocalProfileEdit = isPendingProfileSync() ||
                    (localModifiedAt > preSyncKnownCloudSyncTime && cloudSyncTime <= localModifiedAt)

                val (mergedProfile, didChange) = CloudSyncPolicy.mergeCloudProfile(
                    currentProfile = currentProfile,
                    rootData = rootData,
                    hasCompletedInitial = hasCompletedInitial,
                    cloudSyncTime = cloudSyncTime,
                    preSyncKnownCloudSyncTime = preSyncKnownCloudSyncTime,
                    forceFullSync = forceFullSync,
                    hasPendingLocalProfileEdit = hasPendingLocalProfileEdit
                )

                if (didChange) {
                    currentProfile = mergedProfile
                    userProfileDao.insertOrUpdateProfile(currentProfile)
                    setLocalProfileModifiedAt(0L)
                    setPendingProfileSync(false)
                    profileRestored = true
                } else if (!hasCompletedInitial && !hasPendingLocalProfileEdit && !isBlankDefaultProfile(currentProfile)) {
                    // Fresh sign-in carrying un-synced local profile while cloud had no overriding profile data
                    setPendingProfileSync(true)
                }
            } else {
                if (!currentProfile.hasAcceptedPrivacyPolicy) {
                    clearSyncErrorDiagnostics()
                    return Pair(true, localizedString(R.string.sync_success_toast, "Auto cloud sync completed!"))
                }
                if (!isBlankDefaultProfile(currentProfile)) {
                    setPendingProfileSync(true)
                }
            }

            // If first-time sign-in/install has un-tracked local Room data, mark it dirty AND protect
            // existing cloud records / legacy small IDs by checking cloud timestamps before flushing.
            if (!hasCompletedInitial) {
                val localOtsInit = overtimeDao.getAllRecordsList()
                val localPieceInit = pieceRateDao.getAllPieceRecordsList()
                val localMsInit = monthlySalaryDao.getAllSettings()
                val localDedInit = deductionDao.getAllDeductions()
                val localTrInit = trashDao.getAllTrashItemsOnce()
                val localFbInit = festivalBonusDao.getAllBonusesOnce()
                val hasPreLoginLocalData = localOtsInit.isNotEmpty() ||
                    localPieceInit.isNotEmpty() ||
                    localMsInit.isNotEmpty() ||
                    localDedInit.isNotEmpty() ||
                    localTrInit.isNotEmpty() ||
                    localFbInit.isNotEmpty()

                if (hasPreLoginLocalData && rootExists) {
                    reconcilePreLoginLocalDataWithCloudLocked(
                        userDocRef = userDocRef,
                        localOts = localOtsInit,
                        localPieces = localPieceInit,
                        localMonths = localMsInit,
                        localDeductions = localDedInit,
                        localTrash = localTrInit,
                        localBonuses = localFbInit
                    )
                } else {
                    for (ot in localOtsInit) addToTombstoneSet("pending_ot_sync_dates", ot.date)
                    for (pr in localPieceInit) addToTombstoneSet("pending_piece_sync_ids", pr.id.toString())
                    for (ms in localMsInit) addToTombstoneSet("pending_monthly_sync_yms", ms.yearMonth)
                    for (ded in localDedInit) addToTombstoneSet("pending_deduction_sync_ids", ded.id.toString())
                    for (tr in localTrInit) addToTombstoneSet("pending_trash_sync_ids", tr.id.toString())
                    for (fb in localFbInit) addToTombstoneSet("pending_festival_bonus_sync_yms", fb.yearMonth)
                }
            }

            val hasPendingLocal = hasPendingLocalChanges()
            val restorePlan = CloudSyncPolicy.evaluateCollectionRestorePlan(
                forceFullSync = forceFullSync,
                hasCompletedInitialRestore = hasCompletedInitial,
                cloudSyncTime = cloudSyncTime,
                lastKnownCloudSyncTime = preSyncKnownCloudSyncTime,
                otWatermark = getCollectionWatermark(docId, "ot"),
                pieceWatermark = getCollectionWatermark(docId, "piece"),
                monthlyWatermark = getCollectionWatermark(docId, "monthly"),
                deductionWatermark = getCollectionWatermark(docId, "deduction"),
                trashWatermark = getCollectionWatermark(docId, "trash"),
                festivalBonusWatermark = getCollectionWatermark(docId, "festival_bonus"),
                tombstoneWatermark = getCollectionWatermark(docId, "tombstone")
            )

            // Fast exit when nothing changed anywhere: 1 root doc read total, 0 writes, timestamp UNTOUCHED
            if (!hasPendingLocal && !restorePlan.shouldDownloadAny && !profileRestored) {
                if (cloudSyncTime > preSyncKnownCloudSyncTime) {
                    setLastKnownCloudSyncTime(docId, cloudSyncTime)
                }
                if (consentLocallyUpdated && currentProfile.cloudSyncStatus.isBlank()) {
                    userProfileDao.insertOrUpdateProfile(
                        currentProfile.copy(cloudSyncStatus = localizedString(R.string.sync_status_active, "Auto Backup Active (Synced)"))
                    )
                }
                clearSyncErrorDiagnostics()
                return Pair(true, localizedString(R.string.sync_success_toast, "Auto cloud sync completed!"))
            }

            // 2. Flush dirty local deletes & edits in atomic WriteBatches FIRST
            val writeSyncTime = CloudSyncPolicy.computeMonotonicSyncTime(now, cloudSyncTime, preSyncKnownCloudSyncTime)
            val flushResult = if (hasPendingLocal) {
                flushPendingDirtyToCloudLocked(
                    docId = docId,
                    userDocRef = userDocRef,
                    writeSyncTime = writeSyncTime,
                    allowDefaultProfilePush = false
                )
            } else {
                FlushBatchResult(wroteAny = false)
            }
            val wroteToCloud = flushResult.wroteAny

            if (wroteToCloud) {
                if (writeSyncTime > preSyncKnownCloudSyncTime) {
                    setLastKnownCloudSyncTime(docId, writeSyncTime)
                }
                val midProfile = getProfileOnce()
                val activeMidStatus = localizedString(R.string.sync_status_active, "Auto Backup Active (Synced)")
                userProfileDao.insertOrUpdateProfile(
                    midProfile.copy(
                        lastCloudSyncTime = CloudSyncPolicy.resolveDisplayedSyncTimestamp(
                            previousSyncTime = midProfile.lastCloudSyncTime,
                            transferOccurred = true,
                            transferTimeMillis = now
                        ),
                        cloudSyncStatus = activeMidStatus
                    )
                )
            }

            // 3. Download FULL (initial/legacy safety) or DELTA (only records changed since watermark)
            var anyRecordRestored = false
            if (restorePlan.shouldDownloadAny) {
                // 3a. Overtime records
                val activeOtTombstones = getDeletedOtDates()
                val pendingOtDates = getPendingOtSyncDates()
                val otColRef = userDocRef.collection("overtime_records")
                val otQuerySnap = if (restorePlan.otSince == null) {
                    otColRef.get().awaitResult()
                } else {
                    otColRef.whereGreaterThan("updatedAt", restorePlan.otSince).get().awaitResult()
                }
                var maxOtAt = getCollectionWatermark(docId, "ot")
                var otInserted = false
                for (doc in otQuerySnap.documents) {
                    val data = doc.data ?: continue
                    val docUpdated = (data["updatedAt"] as? Number)?.toLong()
                        ?: (data["createdAt"] as? Number)?.toLong() ?: 0L
                    if (docUpdated > maxOtAt) maxOtAt = docUpdated
                    val remoteOt = mapToOvertime(data) ?: continue
                    if (remoteOt.date in activeOtTombstones || remoteOt.date in pendingOtDates) continue
                    val existingLocal = overtimeDao.getRecordByDate(remoteOt.date)
                    if (existingLocal == null) {
                        overtimeDao.insertRecord(remoteOt.copy(id = 0L))
                        anyRecordRestored = true
                        otInserted = true
                    } else {
                        val target = remoteOt.copy(id = existingLocal.id)
                        if (target != existingLocal) {
                            overtimeDao.insertRecord(target)
                            anyRecordRestored = true
                        }
                    }
                }
                if (otInserted) overtimeDao.cleanupDuplicateDates()
                setCollectionWatermark(docId, "ot", maxOf(maxOtAt, cloudSyncTime))

                // 3b. Piece Rate records
                val activePieceTombstones = getDeletedPieceIds()
                val pendingPieceIds = getPendingPieceSyncIds()
                val prColRef = userDocRef.collection("piece_rate_records")
                val prQuerySnap = if (restorePlan.pieceSince == null) {
                    prColRef.get().awaitResult()
                } else {
                    prColRef.whereGreaterThan("updatedAt", restorePlan.pieceSince).get().awaitResult()
                }
                var maxPieceAt = getCollectionWatermark(docId, "piece")
                for (doc in prQuerySnap.documents) {
                    val data = doc.data ?: continue
                    val docUpdated = (data["updatedAt"] as? Number)?.toLong()
                        ?: (data["createdAt"] as? Number)?.toLong() ?: 0L
                    if (docUpdated > maxPieceAt) maxPieceAt = docUpdated
                    val remotePr = mapToPieceRate(data) ?: continue
                    val targetId = if (remotePr.id > 0L) remotePr.id else (doc.id.toLongOrNull() ?: generateUniqueLocalId())
                    val idStr = targetId.toString()
                    if (idStr in activePieceTombstones || doc.id in activePieceTombstones || idStr in pendingPieceIds) continue
                    val candidate = remotePr.copy(id = targetId)
                    val existingLocal = pieceRateDao.getPieceRecordById(targetId)
                    if (existingLocal == null || candidate != existingLocal) {
                        pieceRateDao.insertPieceRecord(candidate)
                        anyRecordRestored = true
                    }
                }
                setCollectionWatermark(docId, "piece", maxOf(maxPieceAt, cloudSyncTime))

                // 3c. Monthly Salary Settings
                val pendingMonthlyYms = getPendingMonthlySyncYms()
                val msColRef = userDocRef.collection("monthly_salary_settings")
                val msQuerySnap = if (restorePlan.monthlySince == null) {
                    msColRef.get().awaitResult()
                } else {
                    msColRef.whereGreaterThan("updatedAt", restorePlan.monthlySince).get().awaitResult()
                }
                var maxMonthlyAt = getCollectionWatermark(docId, "monthly")
                for (doc in msQuerySnap.documents) {
                    val data = doc.data ?: continue
                    val remoteMs = mapToMonthlySalary(data) ?: continue
                    if (remoteMs.updatedAt > maxMonthlyAt) maxMonthlyAt = remoteMs.updatedAt
                    if (remoteMs.yearMonth in pendingMonthlyYms) continue
                    val existingLocal = monthlySalaryDao.getSettingsForMonthOnce(remoteMs.yearMonth)
                    if (existingLocal == null || (remoteMs.updatedAt >= existingLocal.updatedAt && remoteMs != existingLocal)) {
                        monthlySalaryDao.insertOrUpdate(remoteMs)
                        anyRecordRestored = true
                    }
                }
                setCollectionWatermark(docId, "monthly", maxOf(maxMonthlyAt, cloudSyncTime))

                // 3d. Deductions (delta by updatedAt + 1-time safe legacy backfill so pre-updatedAt records are never missed)
                val activeDedTombstones = getDeletedDeductionIds()
                val pendingDedIds = getPendingDeductionSyncIds()
                val dedColRef = userDocRef.collection("deduction_records")
                val dedMigratedToUpdatedAt = isDeductionUpdatedAtMigrated(docId)
                val dedQuerySnap = if (restorePlan.deductionSince == null || !dedMigratedToUpdatedAt) {
                    dedColRef.get().awaitResult()
                } else {
                    dedColRef.whereGreaterThan("updatedAt", restorePlan.deductionSince).get().awaitResult()
                }
                var maxDedAt = getCollectionWatermark(docId, "deduction")
                for (doc in dedQuerySnap.documents) {
                    val data = doc.data ?: continue
                    val remoteDed = mapToDeduction(data) ?: continue
                    val docUpdated = (data["updatedAt"] as? Number)?.toLong() ?: remoteDed.createdAt
                    if (docUpdated > maxDedAt) maxDedAt = docUpdated
                    val targetId = if (remoteDed.id > 0L) remoteDed.id else (doc.id.toLongOrNull() ?: generateUniqueLocalId())
                    val idStr = targetId.toString()
                    if (idStr in activeDedTombstones || doc.id in activeDedTombstones || idStr in pendingDedIds) continue
                    val candidate = remoteDed.copy(id = targetId)
                    val existingLocal = deductionDao.getDeductionById(targetId)
                    if (existingLocal == null || candidate != existingLocal) {
                        deductionDao.insertOrUpdate(candidate)
                        anyRecordRestored = true
                    }
                }
                setDeductionUpdatedAtMigrated(docId, true)
                setCollectionWatermark(docId, "deduction", maxOf(maxDedAt, cloudSyncTime))

                // 3e. Trash records + mirror remote deletes locally
                val activeTrashTombstones = getDeletedTrashIds()
                val pendingTrashIds = getPendingTrashSyncIds()
                val clearTrashBefore = getClearAllTrashBefore()
                val trColRef = userDocRef.collection("trash_records")
                val trashQuerySnap = if (restorePlan.trashSince == null) {
                    trColRef.get().awaitResult()
                } else {
                    trColRef.whereGreaterThan("deletedAt", restorePlan.trashSince).get().awaitResult()
                }
                val cutoff = now - com.example.receiver.TrashAutoDeleteScheduler.TWENTY_FOUR_HOURS_MILLIS
                val localTrashById = trashDao.getAllTrashItemsOnce().associateBy { it.id }
                val trashPurgeBatch = firestore.batch()
                var anyTrashToPurgeInCloud = false
                var maxTrashAt = getCollectionWatermark(docId, "trash")

                for (doc in trashQuerySnap.documents) {
                    val data = doc.data ?: continue
                    val remoteTrash = mapToTrash(data) ?: continue
                    if (remoteTrash.deletedAt > maxTrashAt) maxTrashAt = remoteTrash.deletedAt
                    val targetId = if (remoteTrash.id > 0L) remoteTrash.id else (doc.id.toLongOrNull() ?: generateUniqueLocalId())
                    val idStr = targetId.toString()
                    val isTombstoned = (idStr in activeTrashTombstones) ||
                        (doc.id in activeTrashTombstones) ||
                        (clearTrashBefore > 0L && remoteTrash.deletedAt <= clearTrashBefore)
                    if (remoteTrash.deletedAt <= cutoff || isTombstoned) {
                        trashPurgeBatch.delete(doc.reference)
                        anyTrashToPurgeInCloud = true
                    } else if (idStr !in pendingTrashIds) {
                        val candidate = remoteTrash.copy(id = targetId)
                        val existingTrash = localTrashById[targetId]
                        if (existingTrash == null || candidate != existingTrash) {
                            trashDao.insertTrashItem(candidate)
                            anyRecordRestored = true
                        }
                        // Mirror remote Trash move onto local active tables so another device's deletion applies here too
                        when (remoteTrash.itemType) {
                            "OT" -> if (remoteTrash.date.isNotBlank() && remoteTrash.date !in pendingOtDates) {
                                val existingOt = overtimeDao.getRecordByDate(remoteTrash.date)
                                if (existingOt != null && existingOt.createdAt <= remoteTrash.deletedAt) {
                                    overtimeDao.deleteRecordById(existingOt.id)
                                    anyRecordRestored = true
                                }
                            }
                            "PIECE" -> if (remoteTrash.originalId > 0L && remoteTrash.originalId.toString() !in pendingPieceIds) {
                                val existingPiece = pieceRateDao.getPieceRecordById(remoteTrash.originalId)
                                if (existingPiece != null && existingPiece.createdAt <= remoteTrash.deletedAt) {
                                    pieceRateDao.deletePieceRecordById(existingPiece.id)
                                    anyRecordRestored = true
                                }
                            }
                            "ADVANCE", "APON_BAZAR", "DEDUCTION" -> if (remoteTrash.originalId > 0L && remoteTrash.originalId.toString() !in pendingDedIds) {
                                val existingDed = deductionDao.getDeductionById(remoteTrash.originalId)
                                if (existingDed != null && existingDed.createdAt <= remoteTrash.deletedAt) {
                                    deductionDao.deleteById(existingDed.id)
                                    anyRecordRestored = true
                                }
                            }
                        }
                    }
                }
                if (anyTrashToPurgeInCloud) {
                    try {
                        trashPurgeBatch.commit().awaitResult()
                    } catch (e: Exception) {
                        Log.w("OvertimeRepository", "Purge expired/deleted trash batch failed: ${e.message}")
                    }
                }
                setCollectionWatermark(docId, "trash", maxOf(maxTrashAt, cloudSyncTime))

                // 3f. Festival Bonus records (surfaces genuine errors cleanly via diagnostics)
                val activeBonusTombstones = getDeletedFestivalBonusYms()
                val pendingBonusYms = getPendingFestivalBonusSyncYms()
                val fbColRef = userDocRef.collection("festival_bonuses")
                val fbQuerySnap = if (restorePlan.festivalBonusSince == null) {
                    fbColRef.get().awaitResult()
                } else {
                    fbColRef.whereGreaterThan("updatedAt", restorePlan.festivalBonusSince).get().awaitResult()
                }
                var maxBonusAt = getCollectionWatermark(docId, "festival_bonus")
                for (doc in fbQuerySnap.documents) {
                    val data = doc.data ?: continue
                    val remoteFb = mapToFestivalBonus(data) ?: continue
                    if (remoteFb.updatedAt > maxBonusAt) maxBonusAt = remoteFb.updatedAt
                    if (remoteFb.yearMonth in activeBonusTombstones || remoteFb.yearMonth in pendingBonusYms) continue
                    val existingLocal = festivalBonusDao.getBonusForMonthOnce(remoteFb.yearMonth)
                    if (existingLocal == null || (remoteFb.updatedAt >= existingLocal.updatedAt && remoteFb != existingLocal)) {
                        festivalBonusDao.insertOrUpdate(remoteFb)
                        anyRecordRestored = true
                    }
                }
                setCollectionWatermark(docId, "festival_bonus", maxOf(maxBonusAt, cloudSyncTime))

                // 3g. Cross-device deleted_records tombstones (applies remote permanent deletes & expired trash purges)
                val tombColRef = userDocRef.collection("deleted_records")
                val tombQuerySnap = if (restorePlan.tombstoneSince == null) {
                    tombColRef.get().awaitResult()
                } else {
                    tombColRef.whereGreaterThan("updatedAt", restorePlan.tombstoneSince).get().awaitResult()
                }
                var maxTombAt = getCollectionWatermark(docId, "tombstone")
                val tombstoneExpiryCleanup = firestore.batch()
                var anyExpiredTombToCleanup = false
                for (doc in tombQuerySnap.documents) {
                    val data = doc.data ?: continue
                    val colType = (data["collectionType"] as? String)?.trim() ?: continue
                    val targetId = (data["targetId"] as? String)?.trim() ?: continue
                    val deletedAt = (data["deletedAt"] as? Number)?.toLong() ?: 0L
                    val docUpdatedAt = (data["updatedAt"] as? Number)?.toLong() ?: deletedAt
                    if (docUpdatedAt > maxTombAt) maxTombAt = docUpdatedAt
                    val expireAt = (data["expireAt"] as? Number)?.toLong()
                    if (expireAt != null && expireAt in 1L..now) {
                        tombstoneExpiryCleanup.delete(doc.reference)
                        anyExpiredTombToCleanup = true
                    }
                    when (colType) {
                        "OT" -> {
                            val existingOt = overtimeDao.getRecordByDate(targetId)
                            if (existingOt != null && CloudSyncPolicy.shouldApplyRemoteDeleteTombstone(
                                    tombstoneDeletedAt = deletedAt,
                                    localRecordTimestamp = existingOt.createdAt,
                                    isPendingLocalUpload = targetId in pendingOtDates
                                )
                            ) {
                                overtimeDao.deleteRecordById(existingOt.id)
                                anyRecordRestored = true
                            }
                        }
                        "PIECE" -> {
                            val idLong = targetId.toLongOrNull()
                            val existingPiece = if (idLong != null) pieceRateDao.getPieceRecordById(idLong) else null
                            if (existingPiece != null && CloudSyncPolicy.shouldApplyRemoteDeleteTombstone(
                                    tombstoneDeletedAt = deletedAt,
                                    localRecordTimestamp = existingPiece.createdAt,
                                    isPendingLocalUpload = targetId in pendingPieceIds
                                )
                            ) {
                                pieceRateDao.deletePieceRecordById(existingPiece.id)
                                anyRecordRestored = true
                            }
                        }
                        "DEDUCTION" -> {
                            val idLong = targetId.toLongOrNull()
                            val existingDed = if (idLong != null) deductionDao.getDeductionById(idLong) else null
                            if (existingDed != null && CloudSyncPolicy.shouldApplyRemoteDeleteTombstone(
                                    tombstoneDeletedAt = deletedAt,
                                    localRecordTimestamp = existingDed.createdAt,
                                    isPendingLocalUpload = targetId in pendingDedIds
                                )
                            ) {
                                deductionDao.deleteById(existingDed.id)
                                anyRecordRestored = true
                            }
                        }
                        "FESTIVAL_BONUS" -> {
                            val existingFb = festivalBonusDao.getBonusForMonthOnce(targetId)
                            if (existingFb != null && CloudSyncPolicy.shouldApplyRemoteDeleteTombstone(
                                    tombstoneDeletedAt = deletedAt,
                                    localRecordTimestamp = existingFb.updatedAt,
                                    isPendingLocalUpload = targetId in pendingBonusYms
                                )
                            ) {
                                festivalBonusDao.deleteByYearMonth(targetId)
                                anyRecordRestored = true
                            }
                        }
                        "TRASH" -> {
                            val idLong = targetId.toLongOrNull()
                            val existingTrash = if (idLong != null) trashDao.getAllTrashItemsOnce().firstOrNull { it.id == idLong } else null
                            if (existingTrash != null && CloudSyncPolicy.shouldApplyRemoteDeleteTombstone(
                                    tombstoneDeletedAt = deletedAt,
                                    localRecordTimestamp = existingTrash.deletedAt,
                                    isPendingLocalUpload = targetId in pendingTrashIds
                                )
                            ) {
                                trashDao.deleteTrashItem(existingTrash)
                                anyRecordRestored = true
                            }
                        }
                    }
                }
                if (anyExpiredTombToCleanup) {
                    try {
                        tombstoneExpiryCleanup.commit().awaitResult()
                    } catch (e: Exception) {
                        Log.w("OvertimeRepository", "Cleanup expired tombstones failed: ${e.message}")
                    }
                }
                setCollectionWatermark(docId, "tombstone", maxOf(maxTombAt, cloudSyncTime))

                setInitialRestoreCompleted(docId, true)
                scheduleTrashAutoDelete()
            }

            // 4. Advance known server watermark
            val latestServerSyncTime = maxOf(
                if (wroteToCloud) writeSyncTime else 0L,
                cloudSyncTime,
                preSyncKnownCloudSyncTime
            )
            if (latestServerSyncTime > preSyncKnownCloudSyncTime) {
                setLastKnownCloudSyncTime(docId, latestServerSyncTime)
            }

            // 5. Conditional Auto Cloud Sync display timestamp:
            // Updates ONLY if data was genuinely written or genuinely restored/merged!
            val didRealCloudTransfer = wroteToCloud || profileRestored || anyRecordRestored
            val refreshedProfile = getProfileOnce()
            val nextDisplayedSyncTime = CloudSyncPolicy.resolveDisplayedSyncTimestamp(
                previousSyncTime = refreshedProfile.lastCloudSyncTime,
                transferOccurred = didRealCloudTransfer,
                transferTimeMillis = now
            )

            val activeStatus = localizedString(R.string.sync_status_active, "Auto Backup Active (Synced)")
            if (nextDisplayedSyncTime != refreshedProfile.lastCloudSyncTime ||
                refreshedProfile.cloudSyncStatus != activeStatus
            ) {
                userProfileDao.insertOrUpdateProfile(
                    refreshedProfile.copy(
                        lastCloudSyncTime = nextDisplayedSyncTime,
                        cloudSyncStatus = activeStatus
                    )
                )
            }

            if (anyRecordRestored) {
                refreshSmartReminders()
            }

            if (flushResult.firstError != null) {
                val (_, _, partialMsg) = recordAndFormatSyncError(
                    throwable = flushResult.firstError,
                    forSignOut = false,
                    quarantinedCount = flushResult.failedCount
                )
                Pair(false, partialMsg)
            } else {
                clearSyncErrorDiagnostics(
                    syncTimeMillis = if (didRealCloudTransfer) now else 0L,
                    quarantinedCount = 0
                )
                Pair(true, localizedString(R.string.sync_success_toast, "Auto cloud sync completed!"))
            }
        } catch (e: Exception) {
            if (e is CancellationException && e !is TimeoutCancellationException) throw e
            val (cat, _, userMsg) = recordAndFormatSyncError(e, forSignOut = false)
            Log.e("OvertimeRepository", "Full sync error ($cat): ${e.message}", e)
            Pair(false, userMsg)
        } finally {
            _syncDiagnostics.update {
                it.copy(
                    isSyncing = false,
                    pendingCount = countPendingLocalChanges()
                )
            }
        }
    }

    /**
     * Reconciles un-synced pre-login Room records with an existing cloud account BEFORE the first flush,
     * preserving newer cloud records for the same date/yearMonth and remapping colliding legacy sequential IDs.
     */
    private suspend fun reconcilePreLoginLocalDataWithCloudLocked(
        userDocRef: DocumentReference,
        localOts: List<OvertimeRecord>,
        localPieces: List<PieceRateRecord>,
        localMonths: List<com.example.data.model.MonthlySalarySettings>,
        localDeductions: List<com.example.data.model.DeductionRecord>,
        localTrash: List<TrashItem>,
        localBonuses: List<FestivalBonusRecord>
    ) {
        if (localOts.isNotEmpty()) {
            val cloudOtsByDate = userDocRef.collection("overtime_records").get().awaitResult()
                .documents.associate { doc ->
                    val data = doc.data.orEmpty()
                    val date = CloudSyncDiagnostics.normalizeCloudDate(data["date"] as? String) ?: doc.id
                    val ts = (data["updatedAt"] as? Number)?.toLong()
                        ?: (data["createdAt"] as? Number)?.toLong() ?: 0L
                    date to ts
                }
            for (ot in localOts) {
                val cloudTs = cloudOtsByDate[ot.date]
                if (cloudTs == null || !CloudSyncPolicy.shouldCloudWinPreLoginConflict(cloudTs, ot.createdAt)) {
                    addToTombstoneSet("pending_ot_sync_dates", ot.date)
                }
            }
        }

        if (localMonths.isNotEmpty()) {
            val cloudMsByYm = userDocRef.collection("monthly_salary_settings").get().awaitResult()
                .documents.associate { doc ->
                    val data = doc.data.orEmpty()
                    val ym = CloudSyncDiagnostics.normalizeCloudYearMonth(data["yearMonth"] as? String) ?: doc.id
                    val ts = (data["updatedAt"] as? Number)?.toLong() ?: 0L
                    ym to ts
                }
            for (ms in localMonths) {
                val cloudTs = cloudMsByYm[ms.yearMonth]
                if (cloudTs == null || !CloudSyncPolicy.shouldCloudWinPreLoginConflict(cloudTs, ms.updatedAt)) {
                    addToTombstoneSet("pending_monthly_sync_yms", ms.yearMonth)
                }
            }
        }

        if (localBonuses.isNotEmpty()) {
            val cloudFbByYm = userDocRef.collection("festival_bonuses").get().awaitResult()
                .documents.associate { doc ->
                    val data = doc.data.orEmpty()
                    val ym = CloudSyncDiagnostics.normalizeCloudYearMonth(data["yearMonth"] as? String) ?: doc.id
                    val ts = (data["updatedAt"] as? Number)?.toLong() ?: 0L
                    ym to ts
                }
            for (fb in localBonuses) {
                val cloudTs = cloudFbByYm[fb.yearMonth]
                if (cloudTs == null || !CloudSyncPolicy.shouldCloudWinPreLoginConflict(cloudTs, fb.updatedAt)) {
                    addToTombstoneSet("pending_festival_bonus_sync_yms", fb.yearMonth)
                }
            }
        }

        if (localPieces.isNotEmpty()) {
            val cloudPieceIds = userDocRef.collection("piece_rate_records").get().awaitResult()
                .documents.associateBy({ it.id }, { it.data.orEmpty() })
            for (pr in localPieces) {
                val existingCloud = cloudPieceIds[pr.id.toString()]
                if (existingCloud != null && CloudSyncPolicy.isLegacySequentialId(pr.id)) {
                    val cloudMapped = mapToPieceRate(existingCloud)?.copy(id = pr.id)
                    if (cloudMapped != null && cloudMapped != pr) {
                        val freshId = generateUniqueLocalId()
                        val remapped = pr.copy(id = freshId)
                        database.withTransaction {
                            pieceRateDao.deletePieceRecordById(pr.id)
                            pieceRateDao.insertPieceRecord(remapped)
                        }
                        addToTombstoneSet("pending_piece_sync_ids", freshId.toString())
                        continue
                    }
                }
                addToTombstoneSet("pending_piece_sync_ids", pr.id.toString())
            }
        }

        if (localDeductions.isNotEmpty()) {
            val cloudDedIds = userDocRef.collection("deduction_records").get().awaitResult()
                .documents.associateBy({ it.id }, { it.data.orEmpty() })
            for (ded in localDeductions) {
                val existingCloud = cloudDedIds[ded.id.toString()]
                if (existingCloud != null && CloudSyncPolicy.isLegacySequentialId(ded.id)) {
                    val cloudMapped = mapToDeduction(existingCloud)?.copy(id = ded.id)
                    if (cloudMapped != null && cloudMapped != ded) {
                        val freshId = generateUniqueLocalId()
                        val remapped = ded.copy(id = freshId)
                        database.withTransaction {
                            deductionDao.deleteById(ded.id)
                            deductionDao.insertOrUpdate(remapped)
                        }
                        addToTombstoneSet("pending_deduction_sync_ids", freshId.toString())
                        continue
                    }
                }
                addToTombstoneSet("pending_deduction_sync_ids", ded.id.toString())
            }
        }

        if (localTrash.isNotEmpty()) {
            val cloudTrashIds = userDocRef.collection("trash_records").get().awaitResult()
                .documents.associateBy({ it.id }, { it.data.orEmpty() })
            for (tr in localTrash) {
                val existingCloud = cloudTrashIds[tr.id.toString()]
                if (existingCloud != null && CloudSyncPolicy.isLegacySequentialId(tr.id)) {
                    val cloudMapped = mapToTrash(existingCloud)?.copy(id = tr.id)
                    if (cloudMapped != null && cloudMapped != tr) {
                        val freshId = generateUniqueLocalId()
                        val remapped = tr.copy(id = freshId)
                        database.withTransaction {
                            trashDao.deleteTrashItem(tr)
                            trashDao.insertTrashItem(remapped)
                        }
                        addToTombstoneSet("pending_trash_sync_ids", freshId.toString())
                        continue
                    }
                }
                addToTombstoneSet("pending_trash_sync_ids", tr.id.toString())
            }
        }
    }

    /**
     * Strictly verifies active internet + server reachability, waits for in-flight background writes,
     * flushes pending dirty local changes/deletes,
     * and confirms server connectivity (Source.SERVER) before allowing sign-out.
     * Surfaces exact App Check / Rules / Validation / Auth / Network errors instead of masking them.
     */
    suspend fun prepareAndVerifyCloudBeforeSignOut(): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        val offlineMsg = localizedString(
            R.string.signout_offline_blocked,
            "Cannot sign out while offline. Please connect to the internet first to keep your data safe."
        )

        if (!hasAnyInternetNow()) {
            _syncDiagnostics.update {
                it.copy(
                    pendingCount = countPendingLocalChanges(),
                    lastFailureCategory = SyncFailureCategory.OFFLINE,
                    lastErrorDetail = offlineMsg
                )
            }
            return@withContext Pair(false, offlineMsg)
        }

        val docId = getDocId()
            ?: return@withContext Pair(
                false,
                localizedString(R.string.signout_no_account, "No signed-in account found")
            )

        // Barrier: Wait for any in-flight tracked background writes to enqueue/finish before acquiring syncMutex
        awaitPendingCloudWrites(10_000L)

        syncMutex.withLock {
            _syncDiagnostics.update {
                it.copy(
                    isSyncing = true,
                    pendingCount = countPendingLocalChanges()
                )
            }
            try {
                if (!hasAnyInternetNow()) {
                    _syncDiagnostics.update {
                        it.copy(
                            pendingCount = countPendingLocalChanges(),
                            lastFailureCategory = SyncFailureCategory.OFFLINE,
                            lastErrorDetail = offlineMsg
                        )
                    }
                    return@withLock Pair(false, offlineMsg)
                }

                // Wait again inside mutex for any tail sync tasks spawned right before lock acquisition
                awaitPendingCloudWrites(5_000L)

                // Step A: Flush any queued dirty local changes/deletes directly in atomic WriteBatch
                if (hasPendingLocalChanges()) {
                    val userDocRef = firestore.collection("users").document(docId)
                    val currentProfile = getProfileOnce()
                    val knownCloudTime = maxOf(getLastKnownCloudSyncTime(docId), currentProfile.lastCloudSyncTime)
                    val writeSyncTime = CloudSyncPolicy.computeMonotonicSyncTime(System.currentTimeMillis(), knownCloudTime)
                    val flushResult = withTimeout(18_000L) {
                        flushPendingDirtyToCloudLocked(
                            docId = docId,
                            userDocRef = userDocRef,
                            writeSyncTime = writeSyncTime,
                            allowDefaultProfilePush = false
                        )
                    }
                    if (flushResult.firstError != null) {
                        throw flushResult.firstError
                    }
                    if (hasPendingLocalChanges()) {
                        val (_, _, incompleteMsg) = recordAndFormatSyncError(
                            throwable = IllegalStateException("Pending local changes remained after cloud flush"),
                            forSignOut = true,
                            quarantinedCount = countPendingLocalChanges()
                        )
                        return@withLock Pair(false, incompleteMsg)
                    }
                    setLastKnownCloudSyncTime(docId, writeSyncTime)
                }

                // Step B: Wait for Firestore SDK pending writes buffer to drain
                withTimeout(12_000L) {
                    firestore.waitForPendingWrites().awaitResult()
                }

                // Step C: Strict server-only verification (never fallback to local cache)
                withTimeout(10_000L) {
                    firestore.collection("users").document(docId).get(Source.SERVER).awaitResult()
                }

                if (!hasAnyInternetNow()) {
                    return@withLock Pair(false, offlineMsg)
                }

                clearSyncErrorDiagnostics(syncTimeMillis = System.currentTimeMillis())
                Pair(
                    true,
                    localizedString(R.string.signout_backup_verified, "Cloud backup verified")
                )
            } catch (e: CancellationException) {
                if (e is TimeoutCancellationException) {
                    val (_, _, timeoutMsg) = recordAndFormatSyncError(e, forSignOut = true)
                    Pair(false, timeoutMsg)
                } else {
                    throw e
                }
            } catch (e: Exception) {
                val (cat, _, userMsg) = recordAndFormatSyncError(e, forSignOut = true)
                Log.w("OvertimeRepository", "Pre-sign-out cloud verification failed ($cat): ${e.message}", e)
                Pair(false, userMsg)
            } finally {
                _syncDiagnostics.update {
                    it.copy(
                        isSyncing = false,
                        pendingCount = countPendingLocalChanges()
                    )
                }
            }
        }
    }

    internal fun profileToMap(profile: UserProfile): Map<String, Any> {
        val map = hashMapOf<String, Any>(
            "userName" to CloudSyncDiagnostics.clampBoundedString(profile.userName, 120),
            "companyName" to CloudSyncDiagnostics.clampBoundedString(profile.companyName, 150),
            "designation" to CloudSyncDiagnostics.clampBoundedString(profile.designation, 120),
            "workerId" to CloudSyncDiagnostics.clampBoundedString(profile.workerId, 80),
            "grade" to CloudSyncDiagnostics.clampBoundedString(profile.grade, 60),
            "isCustomSalary" to profile.isCustomSalary,
            "basicSalary" to CloudSyncDiagnostics.clampNonNegDouble(profile.basicSalary),
            "houseRent" to CloudSyncDiagnostics.clampNonNegDouble(profile.houseRent),
            "medicalAllowance" to CloudSyncDiagnostics.clampNonNegDouble(profile.medicalAllowance),
            "conveyanceAllowance" to CloudSyncDiagnostics.clampNonNegDouble(profile.conveyanceAllowance),
            "foodAllowance" to CloudSyncDiagnostics.clampNonNegDouble(profile.foodAllowance),
            "attendanceBonus" to CloudSyncDiagnostics.clampNonNegDouble(profile.attendanceBonus),
            "maxAbsentForBonus" to CloudSyncDiagnostics.clampMaxAbsentForBonus(profile.maxAbsentForBonus),
            "maxLeaveForBonus" to CloudSyncDiagnostics.clampMaxLeaveForBonus(profile.maxLeaveForBonus),
            "nightBillRate" to CloudSyncDiagnostics.clampNonNegDouble(profile.nightBillRate),
            "tiffinBillRate" to CloudSyncDiagnostics.clampNonNegDouble(profile.tiffinBillRate),
            "customOtRate" to CloudSyncDiagnostics.clampNonNegDouble(profile.customOtRate),
            "monthlyOtTargetHours" to CloudSyncDiagnostics.clampNonNegDouble(profile.monthlyOtTargetHours),
            "language" to CloudSyncDiagnostics.clampBoundedString(
                profile.language.ifBlank { LanguageManager.DEFAULT_INSTALL_TAG },
                16
            ),
            "lastSyncTime" to (if (profile.lastCloudSyncTime > 0) profile.lastCloudSyncTime else System.currentTimeMillis())
        )
        if (profile.hasAcceptedPrivacyPolicy) {
            map["hasAcceptedPrivacyPolicy"] = true
            if (profile.privacyPolicyAcceptedAt > 0L) {
                map["privacyPolicyAcceptedAt"] = profile.privacyPolicyAcceptedAt
                map["consentAudit"] = buildConsentAuditMap(
                    isGiven = true,
                    consentMillis = profile.privacyPolicyAcceptedAt,
                    includeServerTimestamp = false
                )
            }
        }
        return map
    }

    internal fun overtimeToMap(record: OvertimeRecord, updateTime: Long = System.currentTimeMillis()): Map<String, Any> {
        val safeDate = CloudSyncDiagnostics.normalizeCloudDate(record.date) ?: record.date.trim().take(20)
        val safeYm = CloudSyncDiagnostics.normalizeCloudYearMonth(record.yearMonth, safeDate)
            ?: record.yearMonth.trim().take(10)
        return hashMapOf(
            "id" to record.id.coerceAtLeast(0L),
            "date" to safeDate,
            "yearMonth" to safeYm,
            "otHours" to CloudSyncDiagnostics.clampOtHours(record.otHours),
            "hasNightBill" to record.hasNightBill,
            "hasTiffinBill" to record.hasTiffinBill,
            "isHoliday" to record.isHoliday,
            "shiftType" to CloudSyncDiagnostics.sanitizeShiftType(record.shiftType),
            "note" to CloudSyncDiagnostics.clampBoundedString(record.note, 500),
            "hourlyRateSnapshot" to CloudSyncDiagnostics.clampNonNegDouble(record.hourlyRateSnapshot),
            "calculatedAmount" to CloudSyncDiagnostics.clampNonNegDouble(record.calculatedAmount),
            "createdAt" to record.createdAt.coerceAtLeast(0L),
            "updatedAt" to updateTime.coerceAtLeast(0L)
        )
    }

    internal fun mapToOvertime(map: Map<String, Any?>): OvertimeRecord? {
        val date = CloudSyncDiagnostics.normalizeCloudDate(map["date"] as? String) ?: return null
        val yearMonth = CloudSyncDiagnostics.normalizeCloudYearMonth(map["yearMonth"] as? String, date)
            ?: return null
        return OvertimeRecord(
            id = ((map["id"] as? Number)?.toLong() ?: 0L).coerceAtLeast(0L),
            date = date,
            yearMonth = yearMonth,
            otHours = CloudSyncDiagnostics.clampOtHours(getDoubleFromField(map["otHours"])),
            hasNightBill = getBooleanFromField(map["hasNightBill"]),
            hasTiffinBill = getBooleanFromField(map["hasTiffinBill"]),
            isHoliday = getBooleanFromField(map["isHoliday"]),
            shiftType = CloudSyncDiagnostics.sanitizeShiftType(map["shiftType"] as? String ?: "REGULAR"),
            note = CloudSyncDiagnostics.clampBoundedString(map["note"] as? String ?: "", 500),
            hourlyRateSnapshot = CloudSyncDiagnostics.clampNonNegDouble(getDoubleFromField(map["hourlyRateSnapshot"])),
            calculatedAmount = CloudSyncDiagnostics.clampNonNegDouble(getDoubleFromField(map["calculatedAmount"])),
            createdAt = ((map["createdAt"] as? Number)?.toLong() ?: System.currentTimeMillis()).coerceAtLeast(0L)
        )
    }

    internal fun pieceRateToMap(record: PieceRateRecord, updateTime: Long = System.currentTimeMillis()): Map<String, Any> {
        val safeDate = CloudSyncDiagnostics.normalizeCloudDate(record.date) ?: record.date.trim().take(20)
        val safeYm = CloudSyncDiagnostics.normalizeCloudYearMonth(record.yearMonth, safeDate)
            ?: record.yearMonth.trim().take(10)
        return hashMapOf(
            "id" to record.id.coerceAtLeast(0L),
            "date" to safeDate,
            "yearMonth" to safeYm,
            "itemName" to CloudSyncDiagnostics.clampBoundedString(record.itemName, 200),
            "pieceCount" to record.pieceCount.coerceAtLeast(0),
            "ratePerPiece" to CloudSyncDiagnostics.clampNonNegDouble(record.ratePerPiece),
            "totalAmount" to CloudSyncDiagnostics.clampNonNegDouble(record.totalAmount),
            "note" to CloudSyncDiagnostics.clampBoundedString(record.note, 500),
            "createdAt" to record.createdAt.coerceAtLeast(0L),
            "updatedAt" to updateTime.coerceAtLeast(0L)
        )
    }

    internal fun mapToPieceRate(map: Map<String, Any?>): PieceRateRecord? {
        val date = CloudSyncDiagnostics.normalizeCloudDate(map["date"] as? String) ?: return null
        val yearMonth = CloudSyncDiagnostics.normalizeCloudYearMonth(map["yearMonth"] as? String, date)
            ?: return null
        val itemName = CloudSyncDiagnostics.clampBoundedString(map["itemName"] as? String ?: "", 200)
        return PieceRateRecord(
            id = ((map["id"] as? Number)?.toLong() ?: 0L).coerceAtLeast(0L),
            date = date,
            yearMonth = yearMonth,
            itemName = itemName,
            pieceCount = ((map["pieceCount"] as? Number)?.toInt() ?: 0).coerceAtLeast(0),
            ratePerPiece = CloudSyncDiagnostics.clampNonNegDouble(getDoubleFromField(map["ratePerPiece"])),
            totalAmount = CloudSyncDiagnostics.clampNonNegDouble(getDoubleFromField(map["totalAmount"])),
            note = CloudSyncDiagnostics.clampBoundedString(map["note"] as? String ?: "", 500),
            createdAt = ((map["createdAt"] as? Number)?.toLong() ?: System.currentTimeMillis()).coerceAtLeast(0L)
        )
    }

    internal fun monthlySalaryToMap(settings: com.example.data.model.MonthlySalarySettings): Map<String, Any> {
        val safeYm = CloudSyncDiagnostics.normalizeCloudYearMonth(settings.yearMonth)
            ?: CloudSyncDiagnostics.clampBoundedString(settings.yearMonth, 10)
        return hashMapOf(
            "yearMonth" to safeYm,
            "basicSalary" to CloudSyncDiagnostics.clampNonNegDouble(settings.basicSalary),
            "houseRent" to CloudSyncDiagnostics.clampNonNegDouble(settings.houseRent),
            "medicalAllowance" to CloudSyncDiagnostics.clampNonNegDouble(settings.medicalAllowance),
            "conveyanceAllowance" to CloudSyncDiagnostics.clampNonNegDouble(settings.conveyanceAllowance),
            "foodAllowance" to CloudSyncDiagnostics.clampNonNegDouble(settings.foodAllowance),
            "grossSalary" to CloudSyncDiagnostics.clampNonNegDouble(settings.grossSalary),
            "hourlyOtRate" to CloudSyncDiagnostics.clampNonNegDouble(settings.hourlyOtRate),
            "attendanceBonus" to CloudSyncDiagnostics.clampNonNegDouble(settings.attendanceBonus),
            "maxAbsentForBonus" to CloudSyncDiagnostics.clampMaxAbsentForBonus(settings.maxAbsentForBonus),
            "maxLeaveForBonus" to CloudSyncDiagnostics.clampMaxLeaveForBonus(settings.maxLeaveForBonus),
            "nightBillRate" to CloudSyncDiagnostics.clampNonNegDouble(settings.nightBillRate),
            "tiffinBillRate" to CloudSyncDiagnostics.clampNonNegDouble(settings.tiffinBillRate),
            "isCustomSalary" to settings.isCustomSalary,
            "userName" to CloudSyncDiagnostics.clampBoundedString(settings.userName, 120),
            "companyName" to CloudSyncDiagnostics.clampBoundedString(settings.companyName, 150),
            "designation" to CloudSyncDiagnostics.clampBoundedString(settings.designation, 120),
            "workerId" to CloudSyncDiagnostics.clampBoundedString(settings.workerId, 80),
            "grade" to CloudSyncDiagnostics.clampBoundedString(settings.grade, 60),
            "customOtRate" to CloudSyncDiagnostics.clampNonNegDouble(settings.customOtRate),
            "monthlyOtTargetHours" to CloudSyncDiagnostics.clampNonNegDouble(settings.monthlyOtTargetHours),
            "isLocked" to settings.isLocked,
            "lockedAt" to settings.lockedAt.coerceAtLeast(0L),
            "updatedAt" to settings.updatedAt.coerceAtLeast(0L)
        )
    }

    internal fun mapToMonthlySalary(map: Map<String, Any?>): com.example.data.model.MonthlySalarySettings? {
        val yearMonth = CloudSyncDiagnostics.normalizeCloudYearMonth(map["yearMonth"] as? String) ?: return null
        return com.example.data.model.MonthlySalarySettings(
            yearMonth = yearMonth,
            basicSalary = CloudSyncDiagnostics.clampNonNegDouble(getDoubleFromField(map["basicSalary"])),
            houseRent = CloudSyncDiagnostics.clampNonNegDouble(getDoubleFromField(map["houseRent"])),
            medicalAllowance = CloudSyncDiagnostics.clampNonNegDouble(getDoubleFromField(map["medicalAllowance"])),
            conveyanceAllowance = CloudSyncDiagnostics.clampNonNegDouble(getDoubleFromField(map["conveyanceAllowance"])),
            foodAllowance = CloudSyncDiagnostics.clampNonNegDouble(getDoubleFromField(map["foodAllowance"])),
            grossSalary = CloudSyncDiagnostics.clampNonNegDouble(getDoubleFromField(map["grossSalary"])),
            hourlyOtRate = CloudSyncDiagnostics.clampNonNegDouble(getDoubleFromField(map["hourlyOtRate"])),
            attendanceBonus = CloudSyncDiagnostics.clampNonNegDouble(getDoubleFromField(map["attendanceBonus"])),
            maxAbsentForBonus = CloudSyncDiagnostics.clampMaxAbsentForBonus((map["maxAbsentForBonus"] as? Number)?.toInt() ?: 0),
            maxLeaveForBonus = if (map.containsKey("maxLeaveForBonus")) {
                val num = (map["maxLeaveForBonus"] as? Number)?.toInt()
                if (num == null || num < 0) null else num.coerceIn(0, 31)
            } else null,
            nightBillRate = CloudSyncDiagnostics.clampNonNegDouble(getDoubleFromField(map["nightBillRate"])),
            tiffinBillRate = CloudSyncDiagnostics.clampNonNegDouble(getDoubleFromField(map["tiffinBillRate"])),
            isCustomSalary = getBooleanFromField(map["isCustomSalary"]),
            userName = CloudSyncDiagnostics.clampBoundedString(map["userName"] as? String ?: "", 120),
            companyName = CloudSyncDiagnostics.clampBoundedString(map["companyName"] as? String ?: "", 150),
            designation = CloudSyncDiagnostics.clampBoundedString(map["designation"] as? String ?: "", 120),
            workerId = CloudSyncDiagnostics.clampBoundedString(map["workerId"] as? String ?: "", 80),
            grade = CloudSyncDiagnostics.clampBoundedString(map["grade"] as? String ?: "", 60),
            customOtRate = CloudSyncDiagnostics.clampNonNegDouble(getDoubleFromField(map["customOtRate"])),
            monthlyOtTargetHours = CloudSyncDiagnostics.clampNonNegDouble(getDoubleFromField(map["monthlyOtTargetHours"])),
            isLocked = getBooleanFromField(map["isLocked"]),
            lockedAt = ((map["lockedAt"] as? Number)?.toLong() ?: 0L).coerceAtLeast(0L),
            updatedAt = ((map["updatedAt"] as? Number)?.toLong() ?: System.currentTimeMillis()).coerceAtLeast(0L)
        )
    }

    internal fun deductionToMap(
        record: com.example.data.model.DeductionRecord,
        updateTime: Long = record.createdAt
    ): Map<String, Any> {
        val safeDate = CloudSyncDiagnostics.normalizeCloudDate(record.date) ?: record.date.trim().take(20)
        val safeYm = CloudSyncDiagnostics.normalizeCloudYearMonth(record.yearMonth, safeDate)
            ?: record.yearMonth.trim().take(10)
        val safeCreatedAt = record.createdAt.coerceAtLeast(0L)
        val safeUpdatedAt = maxOf(updateTime, safeCreatedAt).coerceAtLeast(0L)
        return hashMapOf(
            "id" to record.id.coerceAtLeast(0L),
            "type" to CloudSyncDiagnostics.sanitizeDeductionType(record.type),
            "date" to safeDate,
            "yearMonth" to safeYm,
            "amount" to CloudSyncDiagnostics.clampNonNegDouble(record.amount),
            "description" to CloudSyncDiagnostics.clampBoundedString(record.description, 500),
            "createdAt" to safeCreatedAt,
            "updatedAt" to safeUpdatedAt
        )
    }

    internal fun mapToDeduction(map: Map<String, Any?>): com.example.data.model.DeductionRecord? {
        val rawType = map["type"] as? String ?: return null
        val type = CloudSyncDiagnostics.sanitizeDeductionType(rawType)
        val date = CloudSyncDiagnostics.normalizeCloudDate(map["date"] as? String) ?: return null
        val ym = CloudSyncDiagnostics.normalizeCloudYearMonth(map["yearMonth"] as? String, date) ?: return null
        val amount = CloudSyncDiagnostics.clampNonNegDouble(getDoubleFromField(map["amount"]))
        val desc = CloudSyncDiagnostics.clampBoundedString(map["description"] as? String ?: "", 500)
        val id = ((map["id"] as? Number)?.toLong() ?: 0L).coerceAtLeast(0L)
        val createdAt = ((map["createdAt"] as? Number)?.toLong() ?: System.currentTimeMillis()).coerceAtLeast(0L)
        return com.example.data.model.DeductionRecord(
            id = id,
            type = type,
            date = date,
            yearMonth = ym,
            amount = amount,
            description = desc,
            createdAt = createdAt
        )
    }

    internal fun trashToMap(item: TrashItem): Map<String, Any> {
        val safeDeletedAt = item.deletedAt.coerceAtLeast(0L)
        val expireAt = (safeDeletedAt + com.example.receiver.TrashAutoDeleteScheduler.TWENTY_FOUR_HOURS_MILLIS).coerceAtLeast(0L)
        return hashMapOf(
            "id" to item.id.coerceAtLeast(0L),
            "itemType" to CloudSyncDiagnostics.sanitizeTrashItemType(item.itemType),
            "originalId" to item.originalId.coerceAtLeast(0L),
            "title" to CloudSyncDiagnostics.clampTrashTitleOrSubtitle(item.title),
            "subtitle" to CloudSyncDiagnostics.clampTrashTitleOrSubtitle(item.subtitle),
            "date" to CloudSyncDiagnostics.clampBoundedString(item.date, 20),
            "jsonData" to CloudSyncDiagnostics.clampTrashJsonData(item.jsonData),
            "deletedAt" to safeDeletedAt,
            "expireAt" to expireAt
        )
    }

    internal fun mapToTrash(map: Map<String, Any?>): TrashItem? {
        val rawItemType = map["itemType"] as? String ?: return null
        val itemType = CloudSyncDiagnostics.sanitizeTrashItemType(rawItemType)
        val title = CloudSyncDiagnostics.clampTrashTitleOrSubtitle(map["title"] as? String ?: "")
        val subtitle = CloudSyncDiagnostics.clampTrashTitleOrSubtitle(map["subtitle"] as? String ?: "")
        val date = CloudSyncDiagnostics.clampBoundedString(map["date"] as? String ?: "", 20)
        val jsonData = map["jsonData"] as? String ?: return null
        val id = ((map["id"] as? Number)?.toLong() ?: 0L).coerceAtLeast(0L)
        val originalId = ((map["originalId"] as? Number)?.toLong() ?: 0L).coerceAtLeast(0L)
        val deletedAt = ((map["deletedAt"] as? Number)?.toLong() ?: System.currentTimeMillis()).coerceAtLeast(0L)
        return TrashItem(
            id = id,
            itemType = itemType,
            originalId = originalId,
            title = title,
            subtitle = subtitle,
            date = date,
            jsonData = CloudSyncDiagnostics.clampTrashJsonData(jsonData),
            deletedAt = deletedAt
        )
    }

    internal fun festivalBonusToMap(record: FestivalBonusRecord): Map<String, Any> {
        val safeYm = CloudSyncDiagnostics.normalizeCloudYearMonth(record.yearMonth)
            ?: CloudSyncDiagnostics.clampBoundedString(record.yearMonth, 10)
        return hashMapOf(
            "yearMonth" to safeYm,
            "isEnabled" to record.isEnabled,
            "bonusType" to com.example.util.FestivalBonusType.fromCode(record.bonusType).code,
            "baseType" to com.example.util.FestivalBonusBaseType.fromCode(record.baseType).code,
            "percentage" to record.percentage.coerceIn(0, 200),
            "serviceMonths" to record.serviceMonths.coerceIn(0, 12),
            "customAmount" to CloudSyncDiagnostics.clampNonNegDouble(record.customAmount),
            "note" to CloudSyncDiagnostics.clampBoundedString(record.note, 500),
            "updatedAt" to record.updatedAt.coerceAtLeast(0L)
        )
    }

    internal fun mapToFestivalBonus(map: Map<String, Any?>): FestivalBonusRecord? {
        val yearMonth = CloudSyncDiagnostics.normalizeCloudYearMonth(map["yearMonth"] as? String) ?: return null
        return FestivalBonusRecord(
            yearMonth = yearMonth,
            isEnabled = getBooleanFromField(map["isEnabled"]),
            bonusType = com.example.util.FestivalBonusType.fromCode(map["bonusType"] as? String).code,
            baseType = com.example.util.FestivalBonusBaseType.fromCode(map["baseType"] as? String).code,
            percentage = ((map["percentage"] as? Number)?.toInt() ?: 100).coerceIn(0, 200),
            serviceMonths = ((map["serviceMonths"] as? Number)?.toInt() ?: 12).coerceIn(0, 12),
            customAmount = getDoubleFromField(map["customAmount"]).coerceAtLeast(0.0),
            note = (map["note"] as? String) ?: "",
            updatedAt = (map["updatedAt"] as? Number)?.toLong() ?: System.currentTimeMillis()
        )
    }

    private fun scheduleTrashAutoDelete() {
        try {
            resolveContext()?.let {
                com.example.receiver.TrashAutoDeleteScheduler.scheduleNextAutoDelete(it)
            }
        } catch (e: Exception) {
            Log.w("OvertimeRepository", "Failed scheduling trash auto-delete: ${e.message}")
        }
    }

    private fun refreshSmartReminders() {
        try {
            resolveContext()?.let {
                com.example.receiver.ReminderScheduler.scheduleDailyReminders(it)
            }
        } catch (e: Exception) {
            Log.w("OvertimeRepository", "Failed refreshing smart daily reminders: ${e.message}")
        }
    }

    suspend fun moveOvertimeToTrash(record: OvertimeRecord) = withContext(Dispatchers.IO) {
        var savedTrash: TrashItem? = null
        database.withTransaction {
            val rawTrash = TrashItem.fromOvertimeRecord(record)
            val trash = if (rawTrash.id == 0L) rawTrash.copy(id = generateUniqueLocalId()) else rawTrash
            val id = trashDao.insertTrashItem(trash)
            savedTrash = trash.copy(id = id)
            overtimeDao.deleteRecordById(record.id)
        }
        removeFromTombstoneSet("pending_ot_sync_dates", record.date)
        addToTombstoneSet("deleted_ot_dates", record.date)
        savedTrash?.let { trash ->
            val trIdStr = trash.id.toString()
            removeFromTombstoneSet("deleted_trash_ids", trIdStr)
            addToTombstoneSet("pending_trash_sync_ids", trIdStr)
        }
        refreshSmartReminders()
        triggerPendingSync()
        scheduleTrashAutoDelete()
    }

    suspend fun movePieceRateToTrash(record: PieceRateRecord) = withContext(Dispatchers.IO) {
        var savedTrash: TrashItem? = null
        database.withTransaction {
            val rawTrash = TrashItem.fromPieceRateRecord(record)
            val trash = if (rawTrash.id == 0L) rawTrash.copy(id = generateUniqueLocalId()) else rawTrash
            val id = trashDao.insertTrashItem(trash)
            savedTrash = trash.copy(id = id)
            pieceRateDao.deletePieceRecordById(record.id)
        }
        val pieceIdStr = record.id.toString()
        removeFromTombstoneSet("pending_piece_sync_ids", pieceIdStr)
        addToTombstoneSet("deleted_piece_ids", pieceIdStr)
        savedTrash?.let { trash ->
            val trIdStr = trash.id.toString()
            removeFromTombstoneSet("deleted_trash_ids", trIdStr)
            addToTombstoneSet("pending_trash_sync_ids", trIdStr)
        }
        refreshSmartReminders()
        triggerPendingSync()
        scheduleTrashAutoDelete()
    }

    suspend fun moveDeductionToTrash(record: com.example.data.model.DeductionRecord) = withContext(Dispatchers.IO) {
        var savedTrash: TrashItem? = null
        database.withTransaction {
            val rawTrash = TrashItem.fromDeductionRecord(record)
            val trash = if (rawTrash.id == 0L) rawTrash.copy(id = generateUniqueLocalId()) else rawTrash
            val id = trashDao.insertTrashItem(trash)
            savedTrash = trash.copy(id = id)
            deductionDao.deleteById(record.id)
        }
        val dedIdStr = record.id.toString()
        removeFromTombstoneSet("pending_deduction_sync_ids", dedIdStr)
        addToTombstoneSet("deleted_deduction_ids", dedIdStr)
        savedTrash?.let { trash ->
            val trIdStr = trash.id.toString()
            removeFromTombstoneSet("deleted_trash_ids", trIdStr)
            addToTombstoneSet("pending_trash_sync_ids", trIdStr)
        }
        triggerPendingSync()
        scheduleTrashAutoDelete()
    }

    suspend fun restoreTrashItem(item: TrashItem) = withContext(Dispatchers.IO) {
        when (item.itemType) {
            "OT" -> {
                val record = item.toOvertimeRecord()
                if (record != null) {
                    insertOrUpdateOvertime(record.copy(id = 0L), autoSync = false)
                }
            }
            "PIECE" -> {
                val record = item.toPieceRateRecord()
                if (record != null) {
                    insertPieceRate(record.copy(id = 0L), autoSync = false)
                }
            }
            "ADVANCE", "APON_BAZAR", "DEDUCTION" -> {
                val record = item.toDeductionRecord()
                if (record != null) {
                    val preservedCreatedAt = if (record.createdAt > 0L) record.createdAt else System.currentTimeMillis()
                    saveDeduction(record.copy(id = 0L, createdAt = preservedCreatedAt), autoSync = false)
                }
            }
        }
        val trIdStr = item.id.toString()
        removeFromTombstoneSet("pending_trash_sync_ids", trIdStr)
        addToTombstoneSet("deleted_trash_ids", trIdStr)
        trashDao.deleteTrashItem(item)
        triggerPendingSync()
        scheduleTrashAutoDelete()
    }

    suspend fun deleteTrashItemPermanently(item: TrashItem) = withContext(Dispatchers.IO) {
        val trIdStr = item.id.toString()
        removeFromTombstoneSet("pending_trash_sync_ids", trIdStr)
        addToTombstoneSet("deleted_trash_ids", trIdStr)
        trashDao.deleteTrashItem(item)
        triggerPendingSync()
        scheduleTrashAutoDelete()
    }

    suspend fun clearAllTrash() = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val existingIds = trashDao.getAllTrashItemsOnce().map { it.id.toString() }
        for (idStr in existingIds) {
            removeFromTombstoneSet("pending_trash_sync_ids", idStr)
            addToTombstoneSet("deleted_trash_ids", idStr)
        }
        setClearAllTrashBefore(now)
        trashDao.clearAllTrash()
        triggerPendingSync()
        scheduleTrashAutoDelete()
    }

    /**
     * Zero-read expired trash purge: queries only expired local trash IDs and deletes
     * those exact IDs from Firestore in batch (no full collection read on startup).
     */
    suspend fun purgeExpiredTrash(): Int = withContext(Dispatchers.IO) {
        val cutoff = System.currentTimeMillis() - com.example.receiver.TrashAutoDeleteScheduler.TWENTY_FOUR_HOURS_MILLIS
        val expiredIds = trashDao.getExpiredTrashIds(cutoff)
        val purgedCount = if (expiredIds.isNotEmpty()) {
            for (id in expiredIds) {
                val idStr = id.toString()
                removeFromTombstoneSet("pending_trash_sync_ids", idStr)
                addToTombstoneSet("deleted_trash_ids", idStr)
            }
            trashDao.purgeExpiredTrash(cutoff)
        } else {
            0
        }
        if (expiredIds.isNotEmpty()) {
            triggerPendingSync()
        }
        scheduleTrashAutoDelete()
        purgedCount
    }
}
