package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.data.model.DeductionRecord
import com.example.data.model.FestivalBonusRecord
import com.example.data.model.MonthlySalarySettings
import com.example.data.model.OvertimeRecord
import com.example.data.model.PieceRateRecord
import com.example.data.model.TrashItem
import com.example.data.model.UserProfile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@Database(
    entities = [
        OvertimeRecord::class,
        PieceRateRecord::class,
        UserProfile::class,
        MonthlySalarySettings::class,
        TrashItem::class,
        DeductionRecord::class,
        FestivalBonusRecord::class
    ],
    version = 12,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun overtimeDao(): OvertimeDao
    abstract fun pieceRateDao(): PieceRateDao
    abstract fun userProfileDao(): UserProfileDao
    abstract fun monthlySalaryDao(): MonthlySalaryDao
    abstract fun trashDao(): TrashDao
    abstract fun deductionDao(): DeductionDao
    abstract fun festivalBonusDao(): FestivalBonusDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        private fun getExistingColumns(db: SupportSQLiteDatabase, tableName: String): Set<String> {
            val columns = HashSet<String>()
            db.query("PRAGMA table_info(`$tableName`)").use { cursor ->
                val nameIndex = cursor.getColumnIndex("name")
                while (cursor.moveToNext()) {
                    if (nameIndex >= 0) {
                        columns.add(cursor.getString(nameIndex))
                    }
                }
            }
            return columns
        }

        private fun ensureColumn(
            db: SupportSQLiteDatabase,
            tableName: String,
            columnName: String,
            alterStatement: String,
            cachedColumns: MutableSet<String>
        ) {
            if (columnName !in cachedColumns) {
                db.execSQL(alterStatement)
                cachedColumns.add(columnName)
            }
        }

        val MIGRATION_1_2 = object : androidx.room.migration.Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `piece_rate_records` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `date` TEXT NOT NULL,
                        `yearMonth` TEXT NOT NULL,
                        `itemName` TEXT NOT NULL,
                        `pieceCount` INTEGER NOT NULL,
                        `ratePerPiece` REAL NOT NULL,
                        `totalAmount` REAL NOT NULL,
                        `note` TEXT NOT NULL DEFAULT '',
                        `createdAt` INTEGER NOT NULL DEFAULT 0
                    )
                    """.trimIndent()
                )

                val otCols = getExistingColumns(db, "overtime_records").toMutableSet()
                if (otCols.isNotEmpty()) {
                    ensureColumn(db, "overtime_records", "hasNightBill", "ALTER TABLE overtime_records ADD COLUMN hasNightBill INTEGER NOT NULL DEFAULT 0", otCols)
                    ensureColumn(db, "overtime_records", "hasTiffinBill", "ALTER TABLE overtime_records ADD COLUMN hasTiffinBill INTEGER NOT NULL DEFAULT 0", otCols)
                    ensureColumn(db, "overtime_records", "isHoliday", "ALTER TABLE overtime_records ADD COLUMN isHoliday INTEGER NOT NULL DEFAULT 0", otCols)
                    ensureColumn(db, "overtime_records", "shiftType", "ALTER TABLE overtime_records ADD COLUMN shiftType TEXT NOT NULL DEFAULT 'REGULAR'", otCols)
                    ensureColumn(db, "overtime_records", "note", "ALTER TABLE overtime_records ADD COLUMN note TEXT NOT NULL DEFAULT ''", otCols)
                    ensureColumn(db, "overtime_records", "hourlyRateSnapshot", "ALTER TABLE overtime_records ADD COLUMN hourlyRateSnapshot REAL NOT NULL DEFAULT 0.0", otCols)
                    ensureColumn(db, "overtime_records", "calculatedAmount", "ALTER TABLE overtime_records ADD COLUMN calculatedAmount REAL NOT NULL DEFAULT 0.0", otCols)
                    ensureColumn(db, "overtime_records", "createdAt", "ALTER TABLE overtime_records ADD COLUMN createdAt INTEGER NOT NULL DEFAULT 0", otCols)
                }

                val pieceCols = getExistingColumns(db, "piece_rate_records").toMutableSet()
                if (pieceCols.isNotEmpty()) {
                    ensureColumn(db, "piece_rate_records", "note", "ALTER TABLE piece_rate_records ADD COLUMN note TEXT NOT NULL DEFAULT ''", pieceCols)
                    ensureColumn(db, "piece_rate_records", "createdAt", "ALTER TABLE piece_rate_records ADD COLUMN createdAt INTEGER NOT NULL DEFAULT 0", pieceCols)
                }

                val profileCols = getExistingColumns(db, "user_profile").toMutableSet()
                if (profileCols.isNotEmpty()) {
                    ensureColumn(db, "user_profile", "userName", "ALTER TABLE user_profile ADD COLUMN userName TEXT NOT NULL DEFAULT ''", profileCols)
                    ensureColumn(db, "user_profile", "companyName", "ALTER TABLE user_profile ADD COLUMN companyName TEXT NOT NULL DEFAULT ''", profileCols)
                    ensureColumn(db, "user_profile", "designation", "ALTER TABLE user_profile ADD COLUMN designation TEXT NOT NULL DEFAULT ''", profileCols)
                    ensureColumn(db, "user_profile", "workerId", "ALTER TABLE user_profile ADD COLUMN workerId TEXT NOT NULL DEFAULT ''", profileCols)
                    ensureColumn(db, "user_profile", "grade", "ALTER TABLE user_profile ADD COLUMN grade TEXT NOT NULL DEFAULT ''", profileCols)
                    ensureColumn(db, "user_profile", "isCustomSalary", "ALTER TABLE user_profile ADD COLUMN isCustomSalary INTEGER NOT NULL DEFAULT 0", profileCols)
                    ensureColumn(db, "user_profile", "basicSalary", "ALTER TABLE user_profile ADD COLUMN basicSalary REAL NOT NULL DEFAULT 0.0", profileCols)
                    ensureColumn(db, "user_profile", "houseRent", "ALTER TABLE user_profile ADD COLUMN houseRent REAL NOT NULL DEFAULT 0.0", profileCols)
                    ensureColumn(db, "user_profile", "medicalAllowance", "ALTER TABLE user_profile ADD COLUMN medicalAllowance REAL NOT NULL DEFAULT 750.0", profileCols)
                    ensureColumn(db, "user_profile", "conveyanceAllowance", "ALTER TABLE user_profile ADD COLUMN conveyanceAllowance REAL NOT NULL DEFAULT 0.0", profileCols)
                    ensureColumn(db, "user_profile", "foodAllowance", "ALTER TABLE user_profile ADD COLUMN foodAllowance REAL NOT NULL DEFAULT 0.0", profileCols)
                    ensureColumn(db, "user_profile", "attendanceBonus", "ALTER TABLE user_profile ADD COLUMN attendanceBonus REAL NOT NULL DEFAULT 0.0", profileCols)
                    ensureColumn(db, "user_profile", "nightBillRate", "ALTER TABLE user_profile ADD COLUMN nightBillRate REAL NOT NULL DEFAULT 0.0", profileCols)
                    ensureColumn(db, "user_profile", "tiffinBillRate", "ALTER TABLE user_profile ADD COLUMN tiffinBillRate REAL NOT NULL DEFAULT 0.0", profileCols)
                    ensureColumn(db, "user_profile", "customOtRate", "ALTER TABLE user_profile ADD COLUMN customOtRate REAL NOT NULL DEFAULT 0.0", profileCols)
                    ensureColumn(db, "user_profile", "monthlyOtTargetHours", "ALTER TABLE user_profile ADD COLUMN monthlyOtTargetHours REAL NOT NULL DEFAULT 0.0", profileCols)
                    ensureColumn(db, "user_profile", "language", "ALTER TABLE user_profile ADD COLUMN language TEXT NOT NULL DEFAULT 'bn'", profileCols)
                    ensureColumn(db, "user_profile", "lastCloudSyncTime", "ALTER TABLE user_profile ADD COLUMN lastCloudSyncTime INTEGER NOT NULL DEFAULT 0", profileCols)
                    ensureColumn(db, "user_profile", "cloudSyncStatus", "ALTER TABLE user_profile ADD COLUMN cloudSyncStatus TEXT NOT NULL DEFAULT ''", profileCols)
                }
            }
        }

        val MIGRATION_2_3 = object : androidx.room.migration.Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE user_profile ADD COLUMN maxAbsentForBonus INTEGER NOT NULL DEFAULT 1")
            }
        }

        val MIGRATION_3_4 = object : androidx.room.migration.Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS monthly_salary_settings (
                        yearMonth TEXT NOT NULL PRIMARY KEY,
                        basicSalary REAL NOT NULL DEFAULT 0.0,
                        houseRent REAL NOT NULL DEFAULT 0.0,
                        medicalAllowance REAL NOT NULL DEFAULT 750.0,
                        conveyanceAllowance REAL NOT NULL DEFAULT 0.0,
                        foodAllowance REAL NOT NULL DEFAULT 0.0,
                        grossSalary REAL NOT NULL DEFAULT 0.0,
                        hourlyOtRate REAL NOT NULL DEFAULT 0.0,
                        attendanceBonus REAL NOT NULL DEFAULT 0.0,
                        maxAbsentForBonus INTEGER NOT NULL DEFAULT 1,
                        nightBillRate REAL NOT NULL DEFAULT 0.0,
                        tiffinBillRate REAL NOT NULL DEFAULT 0.0,
                        isCustomSalary INTEGER NOT NULL DEFAULT 0,
                        updatedAt INTEGER NOT NULL DEFAULT 0
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_4_5 = object : androidx.room.migration.Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE user_profile ADD COLUMN hasAcceptedPrivacyPolicy INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE user_profile ADD COLUMN privacyPolicyAcceptedAt INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_5_6 = object : androidx.room.migration.Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS trash_items (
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
            }
        }

        val MIGRATION_6_7 = object : androidx.room.migration.Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS deduction_records (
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
            }
        }

        val MIGRATION_7_8 = object : androidx.room.migration.Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE user_profile ADD COLUMN maxLeaveForBonus INTEGER DEFAULT NULL")
                db.execSQL("ALTER TABLE monthly_salary_settings ADD COLUMN maxLeaveForBonus INTEGER DEFAULT NULL")
            }
        }

        val MIGRATION_8_9 = object : androidx.room.migration.Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE monthly_salary_settings ADD COLUMN userName TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE monthly_salary_settings ADD COLUMN companyName TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE monthly_salary_settings ADD COLUMN designation TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE monthly_salary_settings ADD COLUMN workerId TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE monthly_salary_settings ADD COLUMN grade TEXT NOT NULL DEFAULT ''")
            }
        }

        val MIGRATION_9_10 = object : androidx.room.migration.Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE monthly_salary_settings ADD COLUMN customOtRate REAL NOT NULL DEFAULT 0.0")
                db.execSQL("ALTER TABLE monthly_salary_settings ADD COLUMN monthlyOtTargetHours REAL NOT NULL DEFAULT 0.0")
                db.execSQL("ALTER TABLE monthly_salary_settings ADD COLUMN isLocked INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE monthly_salary_settings ADD COLUMN lockedAt INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_10_11 = object : androidx.room.migration.Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `user_profile_new` (
                        `id` INTEGER NOT NULL,
                        `userName` TEXT NOT NULL,
                        `companyName` TEXT NOT NULL,
                        `designation` TEXT NOT NULL,
                        `workerId` TEXT NOT NULL,
                        `grade` TEXT NOT NULL,
                        `isCustomSalary` INTEGER NOT NULL,
                        `basicSalary` REAL NOT NULL,
                        `houseRent` REAL NOT NULL,
                        `medicalAllowance` REAL NOT NULL,
                        `conveyanceAllowance` REAL NOT NULL,
                        `foodAllowance` REAL NOT NULL,
                        `attendanceBonus` REAL NOT NULL,
                        `maxAbsentForBonus` INTEGER NOT NULL,
                        `maxLeaveForBonus` INTEGER,
                        `nightBillRate` REAL NOT NULL,
                        `tiffinBillRate` REAL NOT NULL,
                        `customOtRate` REAL NOT NULL,
                        `monthlyOtTargetHours` REAL NOT NULL,
                        `language` TEXT NOT NULL,
                        `hasAcceptedPrivacyPolicy` INTEGER NOT NULL,
                        `privacyPolicyAcceptedAt` INTEGER NOT NULL,
                        `lastCloudSyncTime` INTEGER NOT NULL,
                        `cloudSyncStatus` TEXT NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO `user_profile_new` (
                        `id`, `userName`, `companyName`, `designation`, `workerId`, `grade`,
                        `isCustomSalary`, `basicSalary`, `houseRent`, `medicalAllowance`,
                        `conveyanceAllowance`, `foodAllowance`, `attendanceBonus`,
                        `maxAbsentForBonus`, `maxLeaveForBonus`, `nightBillRate`,
                        `tiffinBillRate`, `customOtRate`, `monthlyOtTargetHours`,
                        `language`, `hasAcceptedPrivacyPolicy`, `privacyPolicyAcceptedAt`,
                        `lastCloudSyncTime`, `cloudSyncStatus`
                    )
                    SELECT
                        `id`, `userName`, `companyName`, `designation`, `workerId`, `grade`,
                        `isCustomSalary`, `basicSalary`, `houseRent`, `medicalAllowance`,
                        `conveyanceAllowance`, `foodAllowance`, `attendanceBonus`,
                        `maxAbsentForBonus`, `maxLeaveForBonus`, `nightBillRate`,
                        `tiffinBillRate`, `customOtRate`, `monthlyOtTargetHours`,
                        `language`, `hasAcceptedPrivacyPolicy`, `privacyPolicyAcceptedAt`,
                        `lastCloudSyncTime`, `cloudSyncStatus`
                    FROM `user_profile`
                    """.trimIndent()
                )
                db.execSQL("DROP TABLE `user_profile`")
                db.execSQL("ALTER TABLE `user_profile_new` RENAME TO `user_profile`")
            }
        }

        val MIGRATION_11_12 = object : androidx.room.migration.Migration(11, 12) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `festival_bonus_records` (
                        `yearMonth` TEXT NOT NULL,
                        `isEnabled` INTEGER NOT NULL DEFAULT 1,
                        `bonusType` TEXT NOT NULL DEFAULT 'EID_UL_FITR',
                        `baseType` TEXT NOT NULL DEFAULT 'BASIC',
                        `percentage` INTEGER NOT NULL DEFAULT 100,
                        `serviceMonths` INTEGER NOT NULL DEFAULT 12,
                        `customAmount` REAL NOT NULL DEFAULT 0.0,
                        `note` TEXT NOT NULL DEFAULT '',
                        `updatedAt` INTEGER NOT NULL DEFAULT 0,
                        PRIMARY KEY(`yearMonth`)
                    )
                    """.trimIndent()
                )
            }
        }

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "overtime_bd_database"
                )
                    .addMigrations(
                        MIGRATION_1_2,
                        MIGRATION_2_3,
                        MIGRATION_3_4,
                        MIGRATION_4_5,
                        MIGRATION_5_6,
                        MIGRATION_6_7,
                        MIGRATION_7_8,
                        MIGRATION_8_9,
                        MIGRATION_9_10,
                        MIGRATION_10_11,
                        MIGRATION_11_12
                    )
                    .addCallback(object : Callback() {
                        override fun onCreate(db: SupportSQLiteDatabase) {
                            super.onCreate(db)
                            // Populate initial user profile
                            CoroutineScope(Dispatchers.IO).launch {
                                try {
                                    INSTANCE?.userProfileDao()?.insertOrUpdateProfile(UserProfile())
                                } catch (e: Exception) {
                                    android.util.Log.e("AppDatabase", "Failed to create initial user profile", e)
                                }
                            }
                        }
                    })
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
