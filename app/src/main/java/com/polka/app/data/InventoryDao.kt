package com.polka.app.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface InventoryDao {
    @Query("SELECT * FROM inventory_items WHERE zone = :zone ORDER BY name COLLATE NOCASE")
    fun observeByZone(zone: String): Flow<List<InventoryItem>>

    @Query("SELECT * FROM inventory_items ORDER BY zone, name COLLATE NOCASE")
    fun observeAll(): Flow<List<InventoryItem>>

    @Query("SELECT * FROM inventory_items WHERE name LIKE '%' || :query || '%' ORDER BY name COLLATE NOCASE")
    fun search(query: String): Flow<List<InventoryItem>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: InventoryItem): Long

    @Update
    suspend fun update(item: InventoryItem)

    @Delete
    suspend fun delete(item: InventoryItem)

    @Query("UPDATE inventory_items SET quantity = :quantity, updatedAt = :updatedAt WHERE id = :id")
    suspend fun updateQuantity(id: Long, quantity: Double, updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE inventory_items SET quantity = quantity + :addedQuantity, unitCost = :newUnitCost, updatedAt = :updatedAt WHERE id = :id")
    suspend fun addPurchasedQuantity(id: Long, addedQuantity: Double, newUnitCost: Double?, updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE inventory_items SET zone = :zone, updatedAt = :updatedAt WHERE id = :id")
    suspend fun moveItem(id: Long, zone: String, updatedAt: Long = System.currentTimeMillis())

    @Query("SELECT * FROM inventory_items WHERE name = :name COLLATE NOCASE AND zone = :zone AND unit = :unit LIMIT 1")
    suspend fun findMatching(name: String, zone: String, unit: String): InventoryItem?

    @Query("SELECT * FROM inventory_items WHERE name = :name COLLATE NOCASE AND zone = :zone LIMIT 1")
    suspend fun findByNameAndZone(name: String, zone: String): InventoryItem?

    @Query("SELECT * FROM inventory_items WHERE zone = :zone ORDER BY name COLLATE NOCASE")
    suspend fun getItemsInZone(zone: String): List<InventoryItem>

    @Query("SELECT COUNT(*) FROM inventory_items")
    fun observeCount(): Flow<Int>

    @Insert
    suspend fun insertPurchase(record: PurchaseRecord): Long

    @Query("SELECT * FROM purchase_records ORDER BY purchasedAt DESC")
    fun observePurchases(): Flow<List<PurchaseRecord>>

    @Query("SELECT * FROM purchase_records WHERE itemName = :name COLLATE NOCASE ORDER BY purchasedAt ASC")
    fun observePriceHistory(name: String): Flow<List<PurchaseRecord>>

    @Query("SELECT COALESCE(SUM(totalPrice), 0) FROM purchase_records WHERE purchasedAt >= :from AND purchasedAt < :to")
    fun observeSpending(from: Long, to: Long): Flow<Double>

    @Insert
    suspend fun insertMovement(movement: StockMovement): Long

    @Query("SELECT * FROM stock_movements ORDER BY createdAt DESC LIMIT 100")
    fun observeMovements(): Flow<List<StockMovement>>

    @Insert
    suspend fun insertShoppingItem(item: ShoppingListItem): Long

    @Delete
    suspend fun deleteShoppingItem(item: ShoppingListItem)

    @Query("SELECT * FROM shopping_list ORDER BY createdAt DESC")
    fun observeShoppingList(): Flow<List<ShoppingListItem>>

    @Query("DELETE FROM shopping_list WHERE id = :id")
    suspend fun deleteShoppingItemById(id: Long)
}
