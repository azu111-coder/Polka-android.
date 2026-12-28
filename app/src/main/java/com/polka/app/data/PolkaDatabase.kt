package com.polka.app.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [InventoryItem::class],
    version = 1,
    exportSchema = false
)
abstract class PolkaDatabase : RoomDatabase() {
    abstract fun inventoryDao(): InventoryDao

    companion object {
        @Volatile
        private var INSTANCE: PolkaDatabase? = null

        fun getInstance(context: Context): PolkaDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    PolkaDatabase::class.java,
                    "polka_inventory.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
