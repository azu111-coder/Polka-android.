package com.polka.app.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "purchase_records")
data class PurchaseRecord(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val itemName: String,
    val quantity: Double,
    val unit: String,
    val totalPrice: Double,
    val unitPrice: Double,
    val zone: String,
    val purchasedAt: Long = System.currentTimeMillis()
)
