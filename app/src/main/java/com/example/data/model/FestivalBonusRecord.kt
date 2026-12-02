package com.example.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.util.FestivalBonusBaseType
import com.example.util.FestivalBonusEntry
import com.example.util.FestivalBonusType

@Entity(tableName = "festival_bonus_records")
data class FestivalBonusRecord(
    @PrimaryKey
    val yearMonth: String, // e.g. "2026-04"
    val isEnabled: Boolean = true,
    val bonusType: String = FestivalBonusType.EID_UL_FITR.code,
    val baseType: String = FestivalBonusBaseType.BASIC.code,
    val percentage: Int = 100,
    val serviceMonths: Int = 12,
    val customAmount: Double = 0.0,
    val note: String = "",
    val updatedAt: Long = System.currentTimeMillis()
) {
    fun toFestivalBonusEntry(): FestivalBonusEntry {
        return FestivalBonusEntry(
            yearMonth = yearMonth,
            isEnabled = isEnabled,
            bonusType = FestivalBonusType.fromCode(bonusType),
            baseType = FestivalBonusBaseType.fromCode(baseType),
            percentage = percentage.coerceIn(0, 200),
            serviceMonths = serviceMonths.coerceIn(0, 12),
            customAmount = customAmount.coerceAtLeast(0.0),
            note = note
        )
    }

    companion object {
        fun fromFestivalBonusEntry(
            entry: FestivalBonusEntry,
            updatedAt: Long = System.currentTimeMillis()
        ): FestivalBonusRecord {
            return FestivalBonusRecord(
                yearMonth = entry.yearMonth,
                isEnabled = entry.isEnabled,
                bonusType = entry.bonusType.code,
                baseType = entry.baseType.code,
                percentage = entry.percentage.coerceIn(0, 200),
                serviceMonths = entry.serviceMonths.coerceIn(0, 12),
                customAmount = entry.customAmount.coerceAtLeast(0.0),
                note = entry.note,
                updatedAt = updatedAt
            )
        }
    }
}
