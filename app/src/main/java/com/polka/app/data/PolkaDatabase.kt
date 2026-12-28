package com.polka.app.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(entities = [InventoryItem::class, PurchaseRecord::class], version = 2, exportSchema = false)
abstract class PolkaDatabase : RoomDatabase() {
    abstract fun inventoryDao(): InventoryDao

    companion object {
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE inventory_items ADD COLUMN unitCost REAL")
                database.execSQL("""
                    CREATE TABLE IF NOT EXISTS purchase_records (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        itemName TEXT NOT NULL,
                        quantity REAL NOT NULL,
                        unit TEXT NOT NULL,
                        totalPrice REAL NOT NULL,
                        unitPrice REAL NOT NULL,
                        zone TEXT NOT NULL,
                        purchasedAt INTEGER NOT NULL
                    )
                """.trimIndent())
            }
        }

        @Volatile private var INSTANCE: PolkaDatabase? = null

        fun getInstance(context: Context): PolkaDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext, PolkaDatabase::class.java, "polka_inventory.db"
                ).addMigrations(MIGRATION_1_2).build().also { INSTANCE = it }
            }
        }
    }
}
