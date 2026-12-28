package com.polka.app.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "stock_movements")
data class StockMovement(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val itemId: Long?,
    val itemName: String,
    val type: String,
    val quantity: Double,
    val unit: String,
    val fromZone: String?,
    val toZone: String?,
    val createdAt: Long = System.currentTimeMillis()
)
