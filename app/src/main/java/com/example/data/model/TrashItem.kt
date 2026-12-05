package com.example.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey
import org.json.JSONObject

@Entity(tableName = "trash_items")
data class TrashItem(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val itemType: String, // "OT" or "PIECE"
    val originalId: Long,
    val title: String,
    val subtitle: String,
    val date: String,
    val jsonData: String,
    val deletedAt: Long = System.currentTimeMillis()
) {
    fun toOvertimeRecord(): OvertimeRecord? {
        if (itemType != "OT") return null
        return try {
            val json = JSONObject(jsonData)
            OvertimeRecord(
                id = json.optLong("id", 0L),
                date = json.optString("date", ""),
                yearMonth = json.optString("yearMonth", ""),
                otHours = json.optDouble("otHours", 0.0),
                hasNightBill = json.optBoolean("hasNightBill", false),
                hasTiffinBill = json.optBoolean("hasTiffinBill", false),
                isHoliday = json.optBoolean("isHoliday", false),
                shiftType = json.optString("shiftType", "REGULAR"),
                note = json.optString("note", ""),
                hourlyRateSnapshot = json.optDouble("hourlyRateSnapshot", 0.0),
                calculatedAmount = json.optDouble("calculatedAmount", 0.0),
                createdAt = json.optLong("createdAt", System.currentTimeMillis())
            )
        } catch (_: Exception) {
            null
        }
    }

    fun toPieceRateRecord(): PieceRateRecord? {
        if (itemType != "PIECE") return null
        return try {
            val json = JSONObject(jsonData)
            PieceRateRecord(
                id = json.optLong("id", 0L),
                date = json.optString("date", ""),
                yearMonth = json.optString("yearMonth", ""),
                itemName = json.optString("itemName", ""),
                pieceCount = json.optInt("pieceCount", 0),
                ratePerPiece = json.optDouble("ratePerPiece", 0.0),
                totalAmount = json.optDouble("totalAmount", 0.0),
                note = json.optString("note", ""),
                createdAt = json.optLong("createdAt", System.currentTimeMillis())
            )
        } catch (_: Exception) {
            null
        }
    }

    fun toDeductionRecord(): DeductionRecord? {
        if (itemType != "ADVANCE" && itemType != "APON_BAZAR" && itemType != "DEDUCTION") return null
        return try {
            val json = JSONObject(jsonData)
            DeductionRecord(
                id = json.optLong("id", 0L),
                type = json.optString("type", if (itemType == "APON_BAZAR") "APON_BAZAR" else "ADVANCE"),
                date = json.optString("date", ""),
                yearMonth = json.optString("yearMonth", ""),
                amount = json.optDouble("amount", 0.0),
                description = json.optString("description", ""),
                createdAt = json.optLong("createdAt", System.currentTimeMillis())
            )
        } catch (_: Exception) {
            null
        }
    }

    companion object {
        fun fromOvertimeRecord(record: OvertimeRecord): TrashItem {
            val json = JSONObject().apply {
                put("id", record.id)
                put("date", record.date)
                put("yearMonth", record.yearMonth)
                put("otHours", record.otHours)
                put("hasNightBill", record.hasNightBill)
                put("hasTiffinBill", record.hasTiffinBill)
                put("isHoliday", record.isHoliday)
                put("shiftType", record.shiftType)
                put("note", record.note)
                put("hourlyRateSnapshot", record.hourlyRateSnapshot)
                put("calculatedAmount", record.calculatedAmount)
                put("createdAt", record.createdAt)
            }
            val title = com.example.util.CloudSyncDiagnostics.clampTrashTitleOrSubtitle("ওভারটাইম: ${record.date}")
            val subtitle = com.example.util.CloudSyncDiagnostics.clampTrashTitleOrSubtitle(
                "${record.otHours} ঘণ্টা • ৳${String.format(java.util.Locale.US, "%.2f", record.calculatedAmount)}"
            )
            return TrashItem(
                itemType = "OT",
                originalId = record.id,
                title = title,
                subtitle = subtitle,
                date = com.example.util.CloudSyncDiagnostics.clampBoundedString(record.date, 20),
                jsonData = com.example.util.CloudSyncDiagnostics.clampTrashJsonData(json.toString()),
                deletedAt = System.currentTimeMillis()
            )
        }

        fun fromPieceRateRecord(record: PieceRateRecord): TrashItem {
            val json = JSONObject().apply {
                put("id", record.id)
                put("date", record.date)
                put("yearMonth", record.yearMonth)
                put("itemName", record.itemName)
                put("pieceCount", record.pieceCount)
                put("ratePerPiece", record.ratePerPiece)
                put("totalAmount", record.totalAmount)
                put("note", record.note)
                put("createdAt", record.createdAt)
            }
            val title = com.example.util.CloudSyncDiagnostics.clampTrashTitleOrSubtitle("পিস রেট: ${record.itemName}")
            val subtitle = com.example.util.CloudSyncDiagnostics.clampTrashTitleOrSubtitle(
                "${record.pieceCount} পিস • ৳${String.format(java.util.Locale.US, "%.2f", record.totalAmount)}"
            )
            return TrashItem(
                itemType = "PIECE",
                originalId = record.id,
                title = title,
                subtitle = subtitle,
                date = com.example.util.CloudSyncDiagnostics.clampBoundedString(record.date, 20),
                jsonData = com.example.util.CloudSyncDiagnostics.clampTrashJsonData(json.toString()),
                deletedAt = System.currentTimeMillis()
            )
        }

        fun fromDeductionRecord(record: DeductionRecord): TrashItem {
            val json = JSONObject().apply {
                put("id", record.id)
                put("type", record.type)
                put("date", record.date)
                put("yearMonth", record.yearMonth)
                put("amount", record.amount)
                put("description", record.description)
                put("createdAt", record.createdAt)
            }
            val isApon = record.type == "APON_BAZAR"
            val title = com.example.util.CloudSyncDiagnostics.clampTrashTitleOrSubtitle(
                if (isApon) "আপন বাজার: ${record.date}" else "অগ্রিম কর্তন: ${record.date}"
            )
            val subtitle = com.example.util.CloudSyncDiagnostics.clampTrashTitleOrSubtitle(
                if (record.description.isNotBlank()) {
                    "৳${String.format(java.util.Locale.US, "%.2f", record.amount)} • ${record.description}"
                } else {
                    "৳${String.format(java.util.Locale.US, "%.2f", record.amount)}"
                }
            )
            return TrashItem(
                itemType = if (isApon) "APON_BAZAR" else "ADVANCE",
                originalId = record.id,
                title = title,
                subtitle = subtitle,
                date = com.example.util.CloudSyncDiagnostics.clampBoundedString(record.date, 20),
                jsonData = com.example.util.CloudSyncDiagnostics.clampTrashJsonData(json.toString()),
                deletedAt = System.currentTimeMillis()
            )
        }
    }
}
