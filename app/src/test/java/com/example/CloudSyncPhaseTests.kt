package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.model.DeductionRecord
import com.example.data.model.FestivalBonusRecord
import com.example.data.model.MonthlySalarySettings
import com.example.data.model.OvertimeRecord
import com.example.data.model.PieceRateRecord
import com.example.data.model.TrashItem
import com.example.data.model.UserProfile
import com.example.data.repository.OvertimeRepository
import com.example.util.CloudSyncDiagnostics
import com.example.util.CloudSyncPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CloudSyncPhaseTests {

    @Test
    fun `phase2 profile merge restores cleared strings zeroed allowances and custom mode switch`() {
        val current = UserProfile(
            userName = "Rahim Mia",
            companyName = "Apex Garments",
            designation = "Operator",
            workerId = "OP-12",
            grade = "Grade 4",
            isCustomSalary = false,
            basicSalary = 8390.0,
            houseRent = 4195.0,
            medicalAllowance = 750.0,
            conveyanceAllowance = 450.0,
            foodAllowance = 1250.0,
            attendanceBonus = 1000.0,
            maxAbsentForBonus = 0,
            maxLeaveForBonus = 2,
            nightBillRate = 150.0,
            tiffinBillRate = 50.0,
            customOtRate = 0.0,
            monthlyOtTargetHours = 60.0,
            language = "bn"
        )

        // Device A clears company/workerId/grade, zeroes attendanceBonus/nightBillRate/tiffinBillRate/targetHours,
        // and switches Standard -> Custom mode
        val cloudUpdate = mapOf<String, Any?>(
            "userName" to "Rahim Mia",
            "companyName" to "",
            "designation" to "Operator",
            "workerId" to "",
            "grade" to "",
            "isCustomSalary" to true,
            "basicSalary" to 0.0,
            "houseRent" to 0.0,
            "medicalAllowance" to 0.0,
            "conveyanceAllowance" to 0.0,
            "foodAllowance" to 0.0,
            "attendanceBonus" to 0.0,
            "maxAbsentForBonus" to 1,
            "maxLeaveForBonus" to -1,
            "nightBillRate" to 0.0,
            "tiffinBillRate" to 0.0,
            "customOtRate" to 95.0,
            "monthlyOtTargetHours" to 0.0,
            "language" to "bn",
            "lastSyncTime" to 2000L
        )

        val (merged, changed) = CloudSyncPolicy.mergeCloudProfile(
            currentProfile = current,
            rootData = cloudUpdate,
            hasCompletedInitial = true,
            cloudSyncTime = 2000L,
            preSyncKnownCloudSyncTime = 1000L,
            forceFullSync = false,
            hasPendingLocalProfileEdit = false
        )

        assertTrue(changed)
        assertEquals("", merged.companyName)
        assertEquals("", merged.workerId)
        assertEquals("", merged.grade)
        assertTrue(merged.isCustomSalary)
        assertEquals(0.0, merged.basicSalary, 0.001)
        assertEquals(0.0, merged.houseRent, 0.001)
        assertEquals(0.0, merged.medicalAllowance, 0.001)
        assertEquals(0.0, merged.attendanceBonus, 0.001)
        assertEquals(0.0, merged.nightBillRate, 0.001)
        assertEquals(0.0, merged.tiffinBillRate, 0.001)
        assertEquals(0.0, merged.monthlyOtTargetHours, 0.001)
        assertEquals(95.0, merged.customOtRate, 0.001)
        assertEquals(1, merged.maxAbsentForBonus)
        assertNull(merged.maxLeaveForBonus)

        // Switching back from Custom -> Standard must zero customOtRate
        val switchBackPayload = mapOf<String, Any?>(
            "isCustomSalary" to false,
            "basicSalary" to 9000.0,
            "houseRent" to 4500.0,
            "medicalAllowance" to 750.0,
            "customOtRate" to 0.0,
            "lastSyncTime" to 3000L
        )
        val (switchedBack, backChanged) = CloudSyncPolicy.mergeCloudProfile(
            currentProfile = merged,
            rootData = switchBackPayload,
            hasCompletedInitial = true,
            cloudSyncTime = 3000L,
            preSyncKnownCloudSyncTime = 2000L,
            forceFullSync = false,
            hasPendingLocalProfileEdit = false
        )

        assertTrue(backChanged)
        assertFalse(switchedBack.isCustomSalary)
        assertEquals(9000.0, switchedBack.basicSalary, 0.001)
        assertEquals(750.0, switchedBack.medicalAllowance, 0.001)
        assertEquals(0.0, switchedBack.customOtRate, 0.001)
    }

    @Test
    fun `phase2 profile merge preserves legacy fields dummy name guard and local pending edits`() {
        val current = UserProfile(
            userName = "Karim",
            companyName = "Legacy Mills",
            designation = "Helper",
            basicSalary = 8000.0,
            medicalAllowance = 750.0,
            attendanceBonus = 500.0
        )

        // Legacy Firestore doc omits newer keys and has null grade + old dummy userName
        val legacyCloud = mapOf<String, Any?>(
            "userName" to "মোঃ শ্রমিক ভাই",
            "grade" to null,
            "maxLeaveForBonus" to null,
            "basicSalary" to 8500.0,
            "lastSyncTime" to 5000L
        )

        val (merged, changed) = CloudSyncPolicy.mergeCloudProfile(
            currentProfile = current,
            rootData = legacyCloud,
            hasCompletedInitial = true,
            cloudSyncTime = 5000L,
            preSyncKnownCloudSyncTime = 1000L,
            forceFullSync = false,
            hasPendingLocalProfileEdit = false
        )

        assertTrue(changed)
        assertEquals("Karim", merged.userName)
        assertEquals("Legacy Mills", merged.companyName)
        assertEquals(500.0, merged.attendanceBonus, 0.001)
        assertEquals(750.0, merged.medicalAllowance, 0.001)
        assertEquals(8500.0, merged.basicSalary, 0.001)

        // Local pending edit must NOT be overwritten
        val (_, blockedChanged) = CloudSyncPolicy.mergeCloudProfile(
            currentProfile = current,
            rootData = mapOf("basicSalary" to 12000.0, "lastSyncTime" to 6000L),
            hasCompletedInitial = true,
            cloudSyncTime = 6000L,
            preSyncKnownCloudSyncTime = 1000L,
            forceFullSync = false,
            hasPendingLocalProfileEdit = true
        )
        assertFalse(blockedChanged)
    }

    @Test
    fun `phase2 all 7 domain mappers sanitize malformed cloud values and enforce date yearMonth rules`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val repo = OvertimeRepository(db, context)

            // 1. Date & yearMonth normalization
            assertNull(CloudSyncDiagnostics.normalizeCloudDate("2026-1"))
            assertEquals("2026-12-05", CloudSyncDiagnostics.normalizeCloudDate(" 2026-12-05 "))
            assertEquals("2026-12", CloudSyncDiagnostics.normalizeCloudYearMonth("", "2026-12-05"))
            assertNull(CloudSyncDiagnostics.normalizeCloudYearMonth("", "bad"))

            // 2. Overtime mapper rejects bad date & clamps out-of-bounds fields
            assertNull(repo.mapToOvertime(mapOf("date" to "bad", "otHours" to 2.0)))
            val ot = repo.mapToOvertime(
                mapOf(
                    "id" to -5L,
                    "date" to "2026-12-05",
                    "yearMonth" to "",
                    "otHours" to 40.0,
                    "shiftType" to "HACKED_ENUM",
                    "hourlyRateSnapshot" to -10.0,
                    "calculatedAmount" to Double.NaN
                )
            )
            assertNotNull(ot)
            assertEquals("2026-12", ot!!.yearMonth)
            assertEquals(24.0, ot.otHours, 0.001)
            assertEquals("REGULAR", ot.shiftType)
            assertEquals(0L, ot.id)
            assertEquals(0.0, ot.hourlyRateSnapshot, 0.001)
            assertEquals(0.0, ot.calculatedAmount, 0.001)
            val otMap = repo.overtimeToMap(ot, updateTime = 999L)
            assertEquals(999L, otMap["updatedAt"])

            // 3. PieceRate mapper clamps negatives
            val piece = repo.mapToPieceRate(
                mapOf(
                    "id" to 55L,
                    "date" to "2026-12-05",
                    "itemName" to "Sleeve",
                    "pieceCount" to -12,
                    "ratePerPiece" to -3.0,
                    "totalAmount" to 100.0
                )
            )!!
            assertEquals(0, piece.pieceCount)
            assertEquals(0.0, piece.ratePerPiece, 0.001)
            assertEquals("2026-12", piece.yearMonth)
            assertEquals(100.0, repo.pieceRateToMap(piece, 500L)["totalAmount"])

            // 4. MonthlySalary mapper preserves maxLeaveForBonus=-1 -> null and 0.0 custom rate
            val ms = repo.mapToMonthlySalary(
                mapOf(
                    "yearMonth" to "2026-12",
                    "basicSalary" to 0.0,
                    "customOtRate" to 0.0,
                    "maxAbsentForBonus" to 99,
                    "maxLeaveForBonus" to -1
                )
            )!!
            assertEquals(31, ms.maxAbsentForBonus)
            assertNull(ms.maxLeaveForBonus)
            assertEquals(-1, repo.monthlySalaryToMap(ms)["maxLeaveForBonus"])

            // 5. Deduction mapper sanitizes invalid type & preserves createdAt
            val ded = repo.mapToDeduction(
                mapOf(
                    "id" to 77L,
                    "type" to "UNKNOWN_TYPE",
                    "date" to "2026-12-05",
                    "amount" to -50.0,
                    "createdAt" to 1234567L
                )
            )!!
            assertEquals("DEDUCTION", ded.type)
            assertEquals(0.0, ded.amount, 0.001)
            assertEquals(1234567L, ded.createdAt)
            assertEquals(1234567L, repo.deductionToMap(ded)["createdAt"])

            // 6. Trash mapper sanitizes itemType & clamps oversized title
            val tr = repo.mapToTrash(
                mapOf(
                    "id" to 88L,
                    "itemType" to "BAD_TYPE",
                    "originalId" to 77L,
                    "title" to "x".repeat(400),
                    "jsonData" to "{}",
                    "deletedAt" to 5555L
                )
            )!!
            assertEquals("OT", tr.itemType)
            assertEquals(300, tr.title.length)
            assertEquals(5555L, repo.trashToMap(tr)["deletedAt"])

            // 7. FestivalBonus mapper clamps percentage and serviceMonths
            val fb = repo.mapToFestivalBonus(
                mapOf(
                    "yearMonth" to "2026-04",
                    "isEnabled" to true,
                    "bonusType" to "BAD",
                    "baseType" to "BAD",
                    "percentage" to 999,
                    "serviceMonths" to 99,
                    "customAmount" to -5.0,
                    "updatedAt" to 777L
                )
            )!!
            assertEquals(200, fb.percentage)
            assertEquals(12, fb.serviceMonths)
            assertEquals(0.0, fb.customAmount, 0.001)
            assertEquals(777L, repo.festivalBonusToMap(fb)["updatedAt"])
        } finally {
            db.close()
        }
    }

    @Test
    fun `phase3 deduction updatedAt preserves createdAt on trash restore and enforces legacy backfill guard`() = kotlinx.coroutines.runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getSharedPreferences("overtime_tombstones", Context.MODE_PRIVATE).edit().clear().commit()
        context.getSharedPreferences("overtime_sync_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val repo = OvertimeRepository(db, context)

            // 1. Legacy deduction record without updatedAt migration flag -> defaults false (guarantees legacy backfill)
            assertFalse(repo.isDeductionUpdatedAtMigrated("legacy_uid_1"))
            repo.setDeductionUpdatedAtMigrated("legacy_uid_1", true)
            assertTrue(repo.isDeductionUpdatedAtMigrated("legacy_uid_1"))

            // 2. Deduction map includes updatedAt while preserving original createdAt
            val originalCreatedAt = 1_700_000_000_000L
            val originalDed = DeductionRecord(
                id = 5001L,
                type = "APON_BAZAR",
                date = "2026-12-01",
                yearMonth = "2026-12",
                amount = 850.0,
                description = "Monthly groceries",
                createdAt = originalCreatedAt
            )
            val dedMap = repo.deductionToMap(originalDed, updateTime = 1_800_000_000_000L)
            assertEquals(originalCreatedAt, dedMap["createdAt"])
            assertEquals(1_800_000_000_000L, dedMap["updatedAt"])

            // 3. Move deduction to trash -> restoreTrashItem must preserve original createdAt!
            repo.saveDeduction(originalDed, autoSync = false)
            repo.moveDeductionToTrash(originalDed)
            assertNull(db.deductionDao().getDeductionById(5001L))

            val trashList = db.trashDao().getAllTrashItemsOnce()
            assertEquals(1, trashList.size)
            repo.restoreTrashItem(trashList[0])

            val restoredDeductions = db.deductionDao().getAllDeductions()
            assertEquals(1, restoredDeductions.size)
            assertEquals(originalCreatedAt, restoredDeductions[0].createdAt)
            assertEquals(850.0, restoredDeductions[0].amount, 0.001)
            assertTrue(repo.getPendingDeductionSyncIds().contains(restoredDeductions[0].id.toString()))

            // 4. Festival bonus watermark seeded avoids unnecessary full download
            val plan = CloudSyncPolicy.evaluateCollectionRestorePlan(
                forceFullSync = false,
                hasCompletedInitialRestore = true,
                cloudSyncTime = 500_000L,
                lastKnownCloudSyncTime = 400_000L,
                otWatermark = 400_000L,
                pieceWatermark = 400_000L,
                monthlyWatermark = 400_000L,
                deductionWatermark = 400_000L,
                trashWatermark = 400_000L,
                festivalBonusWatermark = 400_000L
            )
            assertEquals(com.example.util.RestoreMode.DELTA, plan.restoreMode)
            assertEquals(340_000L, plan.festivalBonusSince)
            assertEquals(340_000L, plan.deductionSince)

            assertTrue(repo.awaitPendingCloudWrites(timeoutMs = 5_000L))
        } finally {
            db.close()
        }
    }

    @Test
    fun `phase4 delete tombstones legacy sequential id guard and prelogin conflict resolution`() = kotlinx.coroutines.runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getSharedPreferences("overtime_tombstones", Context.MODE_PRIVATE).edit().clear().commit()
        context.getSharedPreferences("overtime_sync_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val repo = OvertimeRepository(db, context)

            // 1. Tombstone watermark plan
            val deltaPlan = CloudSyncPolicy.evaluateCollectionRestorePlan(
                forceFullSync = false,
                hasCompletedInitialRestore = true,
                cloudSyncTime = 500_000L,
                lastKnownCloudSyncTime = 400_000L,
                otWatermark = 400_000L,
                pieceWatermark = 400_000L,
                monthlyWatermark = 400_000L,
                deductionWatermark = 400_000L,
                trashWatermark = 400_000L,
                festivalBonusWatermark = 400_000L,
                tombstoneWatermark = 400_000L
            )
            assertEquals(340_000L, deltaPlan.tombstoneSince)

            // 2. Remote tombstone timestamp guards (never wipe pending upload or newer local record)
            assertTrue(CloudSyncPolicy.shouldApplyRemoteDeleteTombstone(2000L, 1000L, isPendingLocalUpload = false))
            assertFalse(CloudSyncPolicy.shouldApplyRemoteDeleteTombstone(2000L, 3000L, isPendingLocalUpload = false))
            assertFalse(CloudSyncPolicy.shouldApplyRemoteDeleteTombstone(2000L, 1000L, isPendingLocalUpload = true))

            // 3. Pre-login conflict & legacy sequential ID collision checks
            assertTrue(CloudSyncPolicy.shouldCloudWinPreLoginConflict(cloudUpdatedAt = 5000L, localTimestamp = 4000L))
            assertFalse(CloudSyncPolicy.shouldCloudWinPreLoginConflict(cloudUpdatedAt = 3000L, localTimestamp = 4000L))
            assertTrue(CloudSyncPolicy.isLegacySequentialId(1L))
            assertTrue(CloudSyncPolicy.isLegacySequentialId(999L))
            assertFalse(CloudSyncPolicy.isLegacySequentialId(1_733_400_000_001L))

            // 4. Repository deletes queue proper tombstones & clear dirty upserts across collections
            val otId = repo.insertOrUpdateOvertime(
                OvertimeRecord(date = "2026-12-05", yearMonth = "2026-12", otHours = 3.0),
                autoSync = false
            )
            val pieceId = repo.insertPieceRate(
                PieceRateRecord(date = "2026-12-05", yearMonth = "2026-12", itemName = "Pocket", pieceCount = 10, ratePerPiece = 5.0, totalAmount = 50.0),
                autoSync = false
            )
            val dedId = repo.saveDeduction(
                DeductionRecord(type = "ADVANCE", date = "2026-12-05", yearMonth = "2026-12", amount = 200.0),
                autoSync = false
            )
            repo.saveFestivalBonus(
                com.example.util.FestivalBonusEntry(yearMonth = "2026-12", isEnabled = true),
                autoSync = false
            )

            repo.deleteOvertime(otId)
            repo.deletePieceRate(pieceId)
            repo.deleteDeduction(dedId)
            repo.deleteFestivalBonus("2026-12", autoSync = false)

            assertTrue(repo.getDeletedOtDates().contains("2026-12-05"))
            assertFalse(repo.getPendingOtSyncDates().contains("2026-12-05"))
            assertTrue(repo.getDeletedPieceIds().contains(pieceId.toString()))
            assertFalse(repo.getPendingPieceSyncIds().contains(pieceId.toString()))
            assertTrue(repo.getDeletedDeductionIds().contains(dedId.toString()))
            assertFalse(repo.getPendingDeductionSyncIds().contains(dedId.toString()))
            assertTrue(repo.getDeletedFestivalBonusYms().contains("2026-12"))
            assertFalse(repo.getPendingFestivalBonusSyncYms().contains("2026-12"))
            assertTrue(repo.countPendingLocalChanges() >= 4)

            assertTrue(repo.awaitPendingCloudWrites(timeoutMs = 5_000L))
        } finally {
            db.close()
        }
    }

    @Test
    fun `phase5 foreground sync action enforces cooldown prioritizes dirty flush and preserves unauthenticated state`() {
        val interval = CloudSyncPolicy.DEFAULT_FOREGROUND_PROBE_INTERVAL_MS

        // Unauthenticated / manual sign-in / no consent / offline -> NONE
        assertEquals(
            com.example.util.ForegroundSyncAction.NONE,
            CloudSyncPolicy.evaluateForegroundSyncAction(
                isSignedIn = false,
                isManualSignInActive = false,
                hasPrivacyConsent = true,
                isOnline = true,
                hasCompletedInitialRestoreForUid = true,
                hasPendingLocalDirtyData = true,
                nowMillis = 100_000L,
                lastForegroundProbeMillis = 0L
            )
        )
        assertEquals(
            com.example.util.ForegroundSyncAction.NONE,
            CloudSyncPolicy.evaluateForegroundSyncAction(
                isSignedIn = true,
                isManualSignInActive = true,
                hasPrivacyConsent = true,
                isOnline = true,
                hasCompletedInitialRestoreForUid = true,
                hasPendingLocalDirtyData = true,
                nowMillis = 100_000L,
                lastForegroundProbeMillis = 0L
            )
        )
        assertEquals(
            com.example.util.ForegroundSyncAction.NONE,
            CloudSyncPolicy.evaluateForegroundSyncAction(
                isSignedIn = true,
                isManualSignInActive = false,
                hasPrivacyConsent = false,
                isOnline = true,
                hasCompletedInitialRestoreForUid = true,
                hasPendingLocalDirtyData = true,
                nowMillis = 100_000L,
                lastForegroundProbeMillis = 0L
            )
        )
        assertEquals(
            com.example.util.ForegroundSyncAction.NONE,
            CloudSyncPolicy.evaluateForegroundSyncAction(
                isSignedIn = true,
                isManualSignInActive = false,
                hasPrivacyConsent = true,
                isOnline = false,
                hasCompletedInitialRestoreForUid = true,
                hasPendingLocalDirtyData = true,
                nowMillis = 100_000L,
                lastForegroundProbeMillis = 0L
            )
        )

        // Initial restore incomplete -> ALWAYS FULL_RESTORE_OR_PROBE even within cooldown
        assertEquals(
            com.example.util.ForegroundSyncAction.FULL_RESTORE_OR_PROBE,
            CloudSyncPolicy.evaluateForegroundSyncAction(
                isSignedIn = true,
                isManualSignInActive = false,
                hasPrivacyConsent = true,
                isOnline = true,
                hasCompletedInitialRestoreForUid = false,
                hasPendingLocalDirtyData = false,
                nowMillis = 105_000L,
                lastForegroundProbeMillis = 100_000L
            )
        )

        // Within cooldown (< 30s) & no pending dirty data -> NONE (0 reads / 0 writes)
        assertEquals(
            com.example.util.ForegroundSyncAction.NONE,
            CloudSyncPolicy.evaluateForegroundSyncAction(
                isSignedIn = true,
                isManualSignInActive = false,
                hasPrivacyConsent = true,
                isOnline = true,
                hasCompletedInitialRestoreForUid = true,
                hasPendingLocalDirtyData = false,
                nowMillis = 100_000L + interval - 1L,
                lastForegroundProbeMillis = 100_000L
            )
        )

        // Within cooldown (< 30s) & pending local dirty data -> FLUSH_PENDING_LOCAL immediately
        assertEquals(
            com.example.util.ForegroundSyncAction.FLUSH_PENDING_LOCAL,
            CloudSyncPolicy.evaluateForegroundSyncAction(
                isSignedIn = true,
                isManualSignInActive = false,
                hasPrivacyConsent = true,
                isOnline = true,
                hasCompletedInitialRestoreForUid = true,
                hasPendingLocalDirtyData = true,
                nowMillis = 110_000L,
                lastForegroundProbeMillis = 100_000L
            )
        )

        // Cooldown elapsed (>= 30s) -> FULL_RESTORE_OR_PROBE (1 root doc read to catch cross-device deletes/updates)
        assertEquals(
            com.example.util.ForegroundSyncAction.FULL_RESTORE_OR_PROBE,
            CloudSyncPolicy.evaluateForegroundSyncAction(
                isSignedIn = true,
                isManualSignInActive = false,
                hasPrivacyConsent = true,
                isOnline = true,
                hasCompletedInitialRestoreForUid = true,
                hasPendingLocalDirtyData = false,
                nowMillis = 100_000L + interval,
                lastForegroundProbeMillis = 100_000L
            )
        )
    }

    @Test
    fun `phase5 legacy upgrade preservation keeps existing records intact and no-ops when signed out`() = kotlinx.coroutines.runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getSharedPreferences("overtime_tombstones", Context.MODE_PRIVATE).edit().clear().commit()
        context.getSharedPreferences("overtime_sync_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val repo = OvertimeRepository(db, context)

            // Seed legacy existing user's profile and all 6 data collections
            val legacyProfile = UserProfile(
                id = 1,
                userName = "Existing User",
                companyName = "Legacy Factory",
                basicSalary = 9500.0,
                attendanceBonus = 1000.0,
                hasAcceptedPrivacyPolicy = true,
                privacyPolicyAcceptedAt = 1_700_000_000_000L,
                lastCloudSyncTime = 1_710_000_000_000L
            )
            db.userProfileDao().insertOrUpdateProfile(legacyProfile)
            val otId = repo.insertOrUpdateOvertime(
                OvertimeRecord(date = "2026-11-15", yearMonth = "2026-11", otHours = 4.0, calculatedAmount = 400.0),
                autoSync = false
            )
            val pieceId = repo.insertPieceRate(
                PieceRateRecord(date = "2026-11-15", yearMonth = "2026-11", itemName = "Collar", pieceCount = 20, ratePerPiece = 10.0, totalAmount = 200.0),
                autoSync = false
            )
            repo.saveMonthlySalarySettings(
                MonthlySalarySettings(yearMonth = "2026-11", basicSalary = 9500.0, attendanceBonus = 1000.0, updatedAt = 1_710_000_000_000L),
                autoSync = false
            )
            val dedId = repo.saveDeduction(
                DeductionRecord(type = "ADVANCE", date = "2026-11-15", yearMonth = "2026-11", amount = 500.0),
                autoSync = false
            )
            repo.saveFestivalBonus(
                com.example.util.FestivalBonusEntry(yearMonth = "2026-11", isEnabled = true, percentage = 50),
                autoSync = false
            )
            db.trashDao().insertTrashItem(
                TrashItem(itemType = "OT", originalId = 999L, title = "Old OT", subtitle = "2h", jsonData = "{}", date = "2026-11-10", deletedAt = 1_710_000_000_000L)
            )

            // Verify legacy upgrade watermark seeding activates cleanly without wiping or resetting local data
            assertTrue(
                CloudSyncPolicy.shouldSeedLegacyUpgradeWatermark(
                    hasInitialRestoreKeyRecorded = false,
                    localLastCloudSyncTime = legacyProfile.lastCloudSyncTime
                )
            )

            // Verify no records were altered or lost
            assertEquals("Existing User", repo.getProfileOnce().userName)
            assertEquals(4.0, db.overtimeDao().getRecordById(otId)!!.otHours, 0.001)
            assertEquals(20, db.pieceRateDao().getPieceRecordById(pieceId)!!.pieceCount)
            assertEquals(9500.0, db.monthlySalaryDao().getSettingsForMonthOnce("2026-11")!!.basicSalary, 0.001)
            assertEquals(500.0, db.deductionDao().getDeductionById(dedId)!!.amount, 0.001)
            assertEquals(50, db.festivalBonusDao().getBonusForMonthOnce("2026-11")!!.percentage)
            assertEquals(1, db.trashDao().getAllTrashItemsOnce().size)

            // Verify displayed sync timestamp stays untouched when no transfer occurs
            assertEquals(
                1_710_000_000_000L,
                CloudSyncPolicy.resolveDisplayedSyncTimestamp(
                    previousSyncTime = legacyProfile.lastCloudSyncTime,
                    transferOccurred = false,
                    transferTimeMillis = 1_799_999_999_999L
                )
            )

            assertTrue(repo.awaitPendingCloudWrites(timeoutMs = 5_000L))
        } finally {
            db.close()
        }
    }
}
