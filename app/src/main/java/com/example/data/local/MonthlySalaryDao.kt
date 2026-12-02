package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.data.model.MonthlySalarySettings
import kotlinx.coroutines.flow.Flow

@Dao
interface MonthlySalaryDao {
    @Query("SELECT * FROM monthly_salary_settings WHERE yearMonth = :yearMonth LIMIT 1")
    fun getSettingsForMonth(yearMonth: String): Flow<MonthlySalarySettings?>

    @Query("SELECT * FROM monthly_salary_settings WHERE yearMonth = :yearMonth LIMIT 1")
    suspend fun getSettingsForMonthOnce(yearMonth: String): MonthlySalarySettings?

    @Query("SELECT * FROM monthly_salary_settings ORDER BY yearMonth DESC")
    suspend fun getAllSettings(): List<MonthlySalarySettings>

    @Query("SELECT * FROM monthly_salary_settings ORDER BY yearMonth DESC")
    fun getAllSettingsFlow(): Flow<List<MonthlySalarySettings>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrUpdate(settings: MonthlySalarySettings)

    @Query("UPDATE monthly_salary_settings SET isLocked = :isLocked, lockedAt = :lockedAt, updatedAt = :updatedAt WHERE yearMonth = :yearMonth")
    suspend fun updateLockStatus(yearMonth: String, isLocked: Boolean, lockedAt: Long, updatedAt: Long)

    @Query("DELETE FROM monthly_salary_settings")
    suspend fun deleteAll()
}
