package com.example.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.data.entity.CategoryEntity
import com.example.data.entity.ProductEntity
import com.example.data.entity.StockMovementEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface CatalogDao {
    // Categories
    @Query("SELECT * FROM categories ORDER BY id ASC")
    fun observeAllCategories(): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM categories")
    suspend fun getAllCategoriesList(): List<CategoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCategory(category: CategoryEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCategories(categories: List<CategoryEntity>)

    @Update
    suspend fun updateCategory(category: CategoryEntity)

    @Query("DELETE FROM categories WHERE isDemo = 1")
    suspend fun deleteDemoCategories()

    @Query("DELETE FROM categories")
    suspend fun clearAllCategories()

    // Products
    @Query("SELECT * FROM products ORDER BY isArchived ASC, createdAt DESC")
    fun observeAllProducts(): Flow<List<ProductEntity>>

    @Query("SELECT * FROM products WHERE isArchived = 0 ORDER BY name ASC")
    fun observeActiveProducts(): Flow<List<ProductEntity>>

    @Query("SELECT * FROM products")
    suspend fun getAllProductsList(): List<ProductEntity>

    @Query("SELECT * FROM products WHERE id = :id LIMIT 1")
    suspend fun getProductById(id: Long): ProductEntity?

    @Query("SELECT * FROM products WHERE barcode = :barcode AND isArchived = 0 LIMIT 1")
    suspend fun getActiveProductByBarcode(barcode: String): ProductEntity?

    @Query("SELECT * FROM products WHERE barcode = :barcode LIMIT 1")
    suspend fun getProductByBarcodeAny(barcode: String): ProductEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertProduct(product: ProductEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProducts(products: List<ProductEntity>)

    @Update
    suspend fun updateProduct(product: ProductEntity)

    @Query("UPDATE products SET quantity = :newQty WHERE id = :productId")
    suspend fun updateProductQuantity(productId: Long, newQty: Int)

    @Query("DELETE FROM products WHERE isDemo = 1")
    suspend fun deleteDemoProducts()

    @Query("DELETE FROM products")
    suspend fun clearAllProducts()

    // Stock Movements (Immutable Ledger)
    @Query("SELECT * FROM stock_movements ORDER BY createdAt DESC LIMIT 500")
    fun observeStockMovements(): Flow<List<StockMovementEntity>>

    @Query("SELECT * FROM stock_movements")
    suspend fun getAllStockMovementsList(): List<StockMovementEntity>

    @Insert
    suspend fun insertStockMovement(movement: StockMovementEntity): Long

    @Insert
    suspend fun insertStockMovements(movements: List<StockMovementEntity>)

    @Query("DELETE FROM stock_movements WHERE isDemo = 1")
    suspend fun deleteDemoStockMovements()

    @Query("DELETE FROM stock_movements")
    suspend fun clearAllStockMovements()
}
