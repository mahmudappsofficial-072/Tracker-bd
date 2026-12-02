package com.example

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.model.FestivalBonusRecord
import com.example.data.model.OvertimeRecord
import com.example.data.model.PieceRateRecord
import com.example.data.model.TrashItem
import com.example.data.repository.OvertimeRepository
import com.example.util.CloudSyncPolicy
import com.example.util.FestivalBonusBaseType
import com.example.util.FestivalBonusEntry
import com.example.util.FestivalBonusStore
import com.example.util.FestivalBonusType
import com.example.util.RestoreMode
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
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
class DatabaseMigrationAndBackupTest {

    private fun openMigratedRoomDb(context: Context, dbName: String): AppDatabase {
        return Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .addMigrations(
                AppDatabase.MIGRATION_1_2,
                AppDatabase.MIGRATION_2_3,
                AppDatabase.MIGRATION_3_4,
                AppDatabase.MIGRATION_4_5,
                AppDatabase.MIGRATION_5_6,
                AppDatabase.MIGRATION_6_7,
                AppDatabase.MIGRATION_7_8,
                AppDatabase.MIGRATION_8_9,
                AppDatabase.MIGRATION_9_10,
                AppDatabase.MIGRATION_10_11,
                AppDatabase.MIGRATION_11_12
            )
            .allowMainThreadQueries()
            .build()
    }

    private fun createRawSqliteDb(
        context: Context,
        dbName: String,
        version: Int,
        onCreateSql: (SQLiteDatabase) -> Unit
    ) {
        context.deleteDatabase(dbName)
        val helper = object : SQLiteOpenHelper(context, dbName, null, version) {
            override fun onCreate(db: SQLiteDatabase) {
                onCreateSql(db)
            }

            override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
        }
        helper.writableDatabase.close()
    }

    @Test
    fun migrateFromVersion1To12_preservesLegacyRowsAndProfile(): Unit = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "test_migrate_v1_to_v12.db"
        createRawSqliteDb(context, dbName, 1) { db ->
            db.execSQL(
                """
                CREATE TABLE overtime_records (
                    id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    date TEXT NOT NULL,
                    yearMonth TEXT NOT NULL,
                    otHours REAL NOT NULL
                )
                """.trimIndent()
            )
            db.execSQL(
                """
                CREATE TABLE user_profile (
                    id INTEGER PRIMARY KEY NOT NULL,
                    userName TEXT NOT NULL,
                    basicSalary REAL NOT NULL
                )
                """.trimIndent()
            )
            db.execSQL("INSERT INTO overtime_records (id, date, yearMonth, otHours) VALUES (7, '2025-05-10', '2025-05', 3.5)")
            db.execSQL("INSERT INTO user_profile (id, userName, basicSalary) VALUES (1, 'Karim Mia', 12500.0)")
        }

        val migrated = openMigratedRoomDb(context, dbName)
        try {
            val ot = migrated.overtimeDao().getRecordByDate("2025-05-10")
            assertNotNull(ot)
            assertEquals(7L, ot!!.id)
            assertEquals(3.5, ot.otHours, 0.001)
            assertEquals("REGULAR", ot.shiftType)

            val profile = migrated.userProfileDao().getUserProfileOnce()
            assertNotNull(profile)
            assertEquals("Karim Mia", profile!!.userName)
            assertEquals(12500.0, profile.basicSalary, 0.01)

            // Verify new v12 table is operational
            migrated.festivalBonusDao().insertOrUpdate(
                FestivalBonusRecord(yearMonth = "2025-06", percentage = 100, serviceMonths = 12)
            )
            assertEquals(1, migrated.festivalBonusDao().getAllBonusesOnce().size)
        } finally {
            migrated.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun migrateFromVersion2To12_preservesOtPieceAndProfile(): Unit = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "test_migrate_v2_to_v12.db"
        createRawSqliteDb(context, dbName, 2) { db ->
            db.execSQL(
                """
                CREATE TABLE overtime_records (
                    id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    date TEXT NOT NULL,
                    yearMonth TEXT NOT NULL,
                    otHours REAL NOT NULL,
                    hasNightBill INTEGER NOT NULL,
                    hasTiffinBill INTEGER NOT NULL,
                    isHoliday INTEGER NOT NULL,
                    shiftType TEXT NOT NULL,
                    note TEXT NOT NULL,
                    hourlyRateSnapshot REAL NOT NULL,
                    calculatedAmount REAL NOT NULL,
                    createdAt INTEGER NOT NULL
                )
                """.trimIndent()
            )
            db.execSQL(
                """
                CREATE TABLE piece_rate_records (
                    id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    date TEXT NOT NULL,
                    yearMonth TEXT NOT NULL,
                    itemName TEXT NOT NULL,
                    pieceCount INTEGER NOT NULL,
                    ratePerPiece REAL NOT NULL,
                    totalAmount REAL NOT NULL,
                    note TEXT NOT NULL,
                    createdAt INTEGER NOT NULL
                )
                """.trimIndent()
            )
            db.execSQL(
                """
                CREATE TABLE user_profile (
                    id INTEGER PRIMARY KEY NOT NULL,
                    userName TEXT NOT NULL,
                    companyName TEXT NOT NULL,
                    designation TEXT NOT NULL,
                    workerId TEXT NOT NULL,
                    grade TEXT NOT NULL,
                    isCustomSalary INTEGER NOT NULL,
                    basicSalary REAL NOT NULL,
                    houseRent REAL NOT NULL,
                    medicalAllowance REAL NOT NULL,
                    conveyanceAllowance REAL NOT NULL,
                    foodAllowance REAL NOT NULL,
                    attendanceBonus REAL NOT NULL,
                    nightBillRate REAL NOT NULL,
                    tiffinBillRate REAL NOT NULL,
                    customOtRate REAL NOT NULL,
                    monthlyOtTargetHours REAL NOT NULL,
                    language TEXT NOT NULL,
                    lastCloudSyncTime INTEGER NOT NULL,
                    cloudSyncStatus TEXT NOT NULL
                )
                """.trimIndent()
            )
            db.execSQL(
                """
                INSERT INTO overtime_records VALUES
                (11, '2026-01-14', '2026-01', 4.0, 1, 1, 0, 'NIGHT', 'Urgent shipment', 95.0, 380.0, 1700000000000)
                """.trimIndent()
            )
            db.execSQL(
                """
                INSERT INTO piece_rate_records VALUES
                (22, '2026-01-15', '2026-01', 'Sleeve Hem', 120, 3.0, 360.0, 'Line A', 1700000001000)
                """.trimIndent()
            )
            db.execSQL(
                """
                INSERT INTO user_profile VALUES
                (1, 'Rahima Khatun', 'Green Knit', 'Operator', 'EMP-102', 'Grade 4', 0, 9880.0, 4940.0, 750.0, 450.0, 1250.0, 1000.0, 150.0, 50.0, 0.0, 60.0, 'bn', 1700000002000, 'Synced')
                """.trimIndent()
            )
        }

        val migrated = openMigratedRoomDb(context, dbName)
        try {
            val ot = migrated.overtimeDao().getRecordByDate("2026-01-14")!!
            assertEquals(4.0, ot.otHours, 0.001)
            assertTrue(ot.hasNightBill)
            assertEquals(380.0, ot.calculatedAmount, 0.01)

            val pr = migrated.pieceRateDao().getPieceRecordById(22L)!!
            assertEquals("Sleeve Hem", pr.itemName)
            assertEquals(360.0, pr.totalAmount, 0.01)

            val prof = migrated.userProfileDao().getUserProfileOnce()!!
            assertEquals("Rahima Khatun", prof.userName)
            assertEquals(9880.0, prof.basicSalary, 0.01)
            assertEquals(1, prof.maxAbsentForBonus)
        } finally {
            migrated.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun migrateFromVersion11To12_preservesAllSixTablesLosslessly(): Unit = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "test_migrate_v11_to_v12.db"
        createRawSqliteDb(context, dbName, 11) { db ->
            db.execSQL(
                """
                CREATE TABLE overtime_records (
                    id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    date TEXT NOT NULL,
                    yearMonth TEXT NOT NULL,
                    otHours REAL NOT NULL,
                    hasNightBill INTEGER NOT NULL,
                    hasTiffinBill INTEGER NOT NULL,
                    isHoliday INTEGER NOT NULL,
                    shiftType TEXT NOT NULL,
                    note TEXT NOT NULL,
                    hourlyRateSnapshot REAL NOT NULL,
                    calculatedAmount REAL NOT NULL,
                    createdAt INTEGER NOT NULL
                )
                """.trimIndent()
            )
            db.execSQL(
                """
                CREATE TABLE piece_rate_records (
                    id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    date TEXT NOT NULL,
                    yearMonth TEXT NOT NULL,
                    itemName TEXT NOT NULL,
                    pieceCount INTEGER NOT NULL,
                    ratePerPiece REAL NOT NULL,
                    totalAmount REAL NOT NULL,
                    note TEXT NOT NULL,
                    createdAt INTEGER NOT NULL
                )
                """.trimIndent()
            )
            db.execSQL(
                """
                CREATE TABLE user_profile (
                    id INTEGER NOT NULL,
                    userName TEXT NOT NULL,
                    companyName TEXT NOT NULL,
                    designation TEXT NOT NULL,
                    workerId TEXT NOT NULL,
                    grade TEXT NOT NULL,
                    isCustomSalary INTEGER NOT NULL,
                    basicSalary REAL NOT NULL,
                    houseRent REAL NOT NULL,
                    medicalAllowance REAL NOT NULL,
                    conveyanceAllowance REAL NOT NULL,
                    foodAllowance REAL NOT NULL,
                    attendanceBonus REAL NOT NULL,
                    maxAbsentForBonus INTEGER NOT NULL,
                    maxLeaveForBonus INTEGER,
                    nightBillRate REAL NOT NULL,
                    tiffinBillRate REAL NOT NULL,
                    customOtRate REAL NOT NULL,
                    monthlyOtTargetHours REAL NOT NULL,
                    language TEXT NOT NULL,
                    hasAcceptedPrivacyPolicy INTEGER NOT NULL,
                    privacyPolicyAcceptedAt INTEGER NOT NULL,
                    lastCloudSyncTime INTEGER NOT NULL,
                    cloudSyncStatus TEXT NOT NULL,
                    PRIMARY KEY(id)
                )
                """.trimIndent()
            )
            db.execSQL(
                """
                CREATE TABLE monthly_salary_settings (
                    yearMonth TEXT NOT NULL PRIMARY KEY,
                    basicSalary REAL NOT NULL,
                    houseRent REAL NOT NULL,
                    medicalAllowance REAL NOT NULL,
                    conveyanceAllowance REAL NOT NULL,
                    foodAllowance REAL NOT NULL,
                    grossSalary REAL NOT NULL,
                    hourlyOtRate REAL NOT NULL,
                    attendanceBonus REAL NOT NULL,
                    maxAbsentForBonus INTEGER NOT NULL,
                    maxLeaveForBonus INTEGER,
                    nightBillRate REAL NOT NULL,
                    tiffinBillRate REAL NOT NULL,
                    isCustomSalary INTEGER NOT NULL,
                    userName TEXT NOT NULL,
                    companyName TEXT NOT NULL,
                    designation TEXT NOT NULL,
                    workerId TEXT NOT NULL,
                    grade TEXT NOT NULL,
                    customOtRate REAL NOT NULL,
                    monthlyOtTargetHours REAL NOT NULL,
                    isLocked INTEGER NOT NULL,
                    lockedAt INTEGER NOT NULL,
                    updatedAt INTEGER NOT NULL
                )
                """.trimIndent()
            )
            db.execSQL(
                """
                CREATE TABLE trash_items (
                    id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    itemType TEXT NOT NULL,
                    originalId INTEGER NOT NULL,
                    title TEXT NOT NULL,
                    subtitle TEXT NOT NULL,
                    date TEXT NOT NULL,
                    jsonData TEXT NOT NULL,
                    deletedAt INTEGER NOT NULL
                )
                """.trimIndent()
            )
            db.execSQL(
                """
                CREATE TABLE deduction_records (
                    id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    type TEXT NOT NULL,
                    date TEXT NOT NULL,
                    yearMonth TEXT NOT NULL,
                    amount REAL NOT NULL,
                    description TEXT NOT NULL,
                    createdAt INTEGER NOT NULL
                )
                """.trimIndent()
            )

            db.execSQL("INSERT INTO overtime_records VALUES (101, '2026-10-05', '2026-10', 2.5, 0, 1, 0, 'REGULAR', 'Sample OT', 100.0, 250.0, 1760000000000)")
            db.execSQL("INSERT INTO piece_rate_records VALUES (201, '2026-10-06', '2026-10', 'Collar Stitch', 80, 4.0, 320.0, 'Batch 2', 1760000001000)")
            db.execSQL("INSERT INTO user_profile VALUES (1, 'Tariqul Islam', 'BD Apparels', 'Sr. Operator', 'W-909', 'G-3', 0, 10400.0, 5200.0, 750.0, 450.0, 1250.0, 1200.0, 1, 2, 200.0, 60.0, 0.0, 50.0, 'bn', 1, 1760000002000, 1760000003000, 'Synced')")
            db.execSQL("INSERT INTO monthly_salary_settings VALUES ('2026-10', 10400.0, 5200.0, 750.0, 450.0, 1250.0, 18050.0, 100.0, 1200.0, 1, 2, 200.0, 60.0, 0, 'Tariqul Islam', 'BD Apparels', 'Sr. Operator', 'W-909', 'G-3', 0.0, 50.0, 1, 1760000004000, 1760000005000)")
            db.execSQL("INSERT INTO trash_items VALUES (301, 'OT', 99, 'OT 2.0h', '2026-10-01', '2026-10-01', '{}', 1760000006000)")
            db.execSQL("INSERT INTO deduction_records VALUES (401, 'ADVANCE', '2026-10-12', '2026-10', 1500.0, 'Emergency advance', 1760000007000)")
        }

        val migrated = openMigratedRoomDb(context, dbName)
        try {
            val otList = migrated.overtimeDao().getRecordsByMonthOnce("2026-10")
            assertEquals(1, otList.size)
            assertEquals(101L, otList[0].id)
            assertEquals(250.0, otList[0].calculatedAmount, 0.01)

            val piece = migrated.pieceRateDao().getPieceRecordById(201L)!!
            assertEquals("Collar Stitch", piece.itemName)
            assertEquals(320.0, piece.totalAmount, 0.01)

            val profile = migrated.userProfileDao().getUserProfileOnce()!!
            assertEquals("Tariqul Islam", profile.userName)
            assertEquals(10400.0, profile.basicSalary, 0.01)
            assertTrue(profile.hasAcceptedPrivacyPolicy)

            val monthSettings = migrated.monthlySalaryDao().getSettingsForMonthOnce("2026-10")!!
            assertTrue(monthSettings.isLocked)
            assertEquals(18050.0, monthSettings.grossSalary, 0.01)

            val trashList = migrated.trashDao().getAllTrashItemsOnce()
            assertEquals(1, trashList.size)
            assertEquals(301L, trashList[0].id)

            val ded = migrated.deductionDao().getDeductionById(401L)!!
            assertEquals("ADVANCE", ded.type)
            assertEquals(1500.0, ded.amount, 0.01)
        } finally {
            migrated.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun nonDestructiveFallbackGuard_rejectsDowngradeWithoutDroppingUserData(): Unit = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "test_downgrade_guard.db"
        createRawSqliteDb(context, dbName, 99) { db ->
            db.execSQL("CREATE TABLE user_profile (id INTEGER PRIMARY KEY NOT NULL, userName TEXT NOT NULL)")
            db.execSQL("INSERT INTO user_profile VALUES (1, 'Protected User')")
        }

        val db = openMigratedRoomDb(context, dbName)
        var threwMigrationFailure = false
        try {
            db.userProfileDao().getUserProfileOnce()
        } catch (_: IllegalStateException) {
            threwMigrationFailure = true
        } finally {
            db.close()
        }
        assertTrue("Destructive migration must remain disabled (throws instead of wiping data)", threwMigrationFailure)

        // Verify original SQLite file still retains user row intact
        val raw = SQLiteDatabase.openDatabase(
            context.getDatabasePath(dbName).absolutePath,
            null,
            SQLiteDatabase.OPEN_READONLY
        )
        raw.use { sqlite ->
            sqlite.rawQuery("SELECT userName FROM user_profile WHERE id = 1", null).use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals("Protected User", cursor.getString(0))
            }
        }
        context.deleteDatabase(dbName)
    }

    @Test
    fun legacyFestivalBonusStore_backfillsLosslesslyIntoRoomV12_withoutOverwritingExistingRoomRow(): Unit = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getSharedPreferences("overtime_sync_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        context.getSharedPreferences("overtime_tombstones", Context.MODE_PRIVATE).edit().clear().commit()
        FestivalBonusStore.clearAll(context)

        // Seed 2 legacy entries in SharedPreferences
        FestivalBonusStore.saveForMonth(
            context,
            FestivalBonusEntry(
                yearMonth = "2026-03",
                isEnabled = true,
                bonusType = FestivalBonusType.EID_UL_FITR,
                baseType = FestivalBonusBaseType.BASIC,
                percentage = 100,
                serviceMonths = 12,
                note = "Legacy Fitr"
            )
        )
        FestivalBonusStore.saveForMonth(
            context,
            FestivalBonusEntry(
                yearMonth = "2026-06",
                isEnabled = true,
                bonusType = FestivalBonusType.EID_UL_ADHA,
                baseType = FestivalBonusBaseType.GROSS,
                percentage = 50,
                serviceMonths = 6,
                note = "Legacy Adha"
            )
        )

        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            // Pre-seed a newer Room record for 2026-06 to prove INSERT OR IGNORE preserves Room precedence
            db.festivalBonusDao().insertOrUpdate(
                FestivalBonusRecord(
                    yearMonth = "2026-06",
                    bonusType = FestivalBonusType.EID_UL_ADHA.code,
                    baseType = FestivalBonusBaseType.CUSTOM.code,
                    customAmount = 9500.0,
                    note = "Room Priority"
                )
            )

            val repo = OvertimeRepository(db, context)
            repo.backfillLegacyFestivalBonusesIfNeeded()

            val fitr = repo.getFestivalBonusForMonthOnce("2026-03")
            assertNotNull(fitr)
            assertEquals("Legacy Fitr", fitr!!.note)
            assertEquals(100, fitr.percentage)

            val adha = repo.getFestivalBonusForMonthOnce("2026-06")!!
            assertEquals("Room Priority", adha.note)
            assertEquals(9500.0, adha.customAmount, 0.01)

            // Migrated entry queued for Cloud Sync
            assertTrue(repo.getPendingFestivalBonusSyncYms().contains("2026-03"))
        } finally {
            db.close()
        }
    }

    @Test
    fun festivalBonusCrud_trashJson_andCloudSyncPolicyParity(): Unit = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getSharedPreferences("overtime_sync_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        context.getSharedPreferences("overtime_tombstones", Context.MODE_PRIVATE).edit().clear().commit()

        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val repo = OvertimeRepository(db, context)
            val entry = FestivalBonusEntry(
                yearMonth = "2026-04",
                isEnabled = true,
                bonusType = FestivalBonusType.OTHER_FESTIVAL,
                baseType = FestivalBonusBaseType.CUSTOM,
                percentage = 100,
                serviceMonths = 12,
                customAmount = 7500.0,
                note = "Pohela Boishakh"
            )
            repo.saveFestivalBonus(entry, autoSync = false)
            val stored = repo.getFestivalBonusForMonthOnce("2026-04")!!
            assertEquals(1, repo.getAllFestivalBonuses().first().size)
            assertTrue(repo.getPendingFestivalBonusSyncYms().contains("2026-04"))
            assertFalse(repo.getDeletedFestivalBonusYms().contains("2026-04"))

            // Firestore map round-trip parity
            val mapped = repo.festivalBonusToMap(stored)
            val restored = repo.mapToFestivalBonus(mapped)!!
            assertEquals(stored, restored)

            // Delete creates tombstone & clears pending queue
            repo.deleteFestivalBonus("2026-04", autoSync = false)
            assertNull(repo.getFestivalBonusForMonthOnce("2026-04"))
            assertTrue(repo.getDeletedFestivalBonusYms().contains("2026-04"))
            assertFalse(repo.getPendingFestivalBonusSyncYms().contains("2026-04"))

            // TrashItem JSON round-trip parity
            val ot = OvertimeRecord(
                id = 55L,
                date = "2026-08-19",
                yearMonth = "2026-08",
                otHours = 3.0,
                hasNightBill = true,
                shiftType = "NIGHT",
                note = "Night Shift",
                hourlyRateSnapshot = 110.0,
                calculatedAmount = 330.0
            )
            val otBack = TrashItem.fromOvertimeRecord(ot).toOvertimeRecord()!!
            assertEquals(ot.date, otBack.date)
            assertEquals(ot.calculatedAmount, otBack.calculatedAmount, 0.01)

            val pr = PieceRateRecord(
                id = 66L,
                date = "2026-08-20",
                yearMonth = "2026-08",
                itemName = "Button",
                pieceCount = 200,
                ratePerPiece = 1.5,
                totalAmount = 300.0
            )
            val prBack = TrashItem.fromPieceRateRecord(pr).toPieceRateRecord()!!
            assertEquals(pr.itemName, prBack.itemName)
            assertEquals(pr.totalAmount, prBack.totalAmount, 0.01)

            // CloudSyncPolicy delta watermark for festivalBonusSince
            val deltaPlan = CloudSyncPolicy.evaluateCollectionRestorePlan(
                forceFullSync = false,
                hasCompletedInitialRestore = true,
                cloudSyncTime = 200_000L,
                lastKnownCloudSyncTime = 100_000L,
                otWatermark = 100_000L,
                pieceWatermark = 100_000L,
                monthlyWatermark = 100_000L,
                deductionWatermark = 100_000L,
                trashWatermark = 100_000L,
                festivalBonusWatermark = 150_000L
            )
            assertEquals(RestoreMode.DELTA, deltaPlan.restoreMode)
            assertEquals(90_000L, deltaPlan.festivalBonusSince)

            assertTrue(repo.awaitPendingCloudWrites(timeoutMs = 5_000L))
        } finally {
            db.close()
        }
    }
}
