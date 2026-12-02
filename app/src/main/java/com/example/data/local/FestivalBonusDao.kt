package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.data.model.FestivalBonusRecord
import kotlinx.coroutines.flow.Flow

@Dao
interface FestivalBonusDao {
    @Query("SELECT * FROM festival_bonus_records ORDER BY yearMonth DESC")
    fun getAllBonusesFlow(): Flow<List<FestivalBonusRecord>>

    @Query("SELECT * FROM festival_bonus_records ORDER BY yearMonth DESC")
    suspend fun getAllBonusesOnce(): List<FestivalBonusRecord>

    @Query("SELECT * FROM festival_bonus_records WHERE yearMonth = :yearMonth LIMIT 1")
    suspend fun getBonusForMonthOnce(yearMonth: String): FestivalBonusRecord?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrUpdate(record: FestivalBonusRecord)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(record: FestivalBonusRecord): Long

    @Query("DELETE FROM festival_bonus_records WHERE yearMonth = :yearMonth")
    suspend fun deleteByYearMonth(yearMonth: String)

    @Query("DELETE FROM festival_bonus_records")
    suspend fun deleteAll()
}
