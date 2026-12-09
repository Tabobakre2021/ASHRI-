package com.example.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.data.entity.CustomerEntity
import com.example.data.entity.InvoiceStatus
import com.example.data.entity.PurchaseInvoiceEntity
import com.example.data.entity.PurchaseItemEntity
import com.example.data.entity.ReturnItemEntity
import com.example.data.entity.ReturnRecordEntity
import com.example.data.entity.SaleInvoiceEntity
import com.example.data.entity.SaleItemEntity
import com.example.data.entity.SupplierEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface TradeDao {
    // Suppliers
    @Query("SELECT * FROM suppliers ORDER BY name ASC")
    fun observeSuppliers(): Flow<List<SupplierEntity>>

    @Query("SELECT * FROM suppliers")
    suspend fun getAllSuppliersList(): List<SupplierEntity>

    @Query("SELECT * FROM suppliers WHERE id = :id LIMIT 1")
    suspend fun getSupplierById(id: Long): SupplierEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSupplier(supplier: SupplierEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSuppliers(suppliers: List<SupplierEntity>)

    @Update
    suspend fun updateSupplier(supplier: SupplierEntity)

    @Query("DELETE FROM suppliers WHERE isDemo = 1")
    suspend fun deleteDemoSuppliers()

    @Query("DELETE FROM suppliers")
    suspend fun clearAllSuppliers()

    // Customers
    @Query("SELECT * FROM customers ORDER BY name ASC")
    fun observeCustomers(): Flow<List<CustomerEntity>>

    @Query("SELECT * FROM customers")
    suspend fun getAllCustomersList(): List<CustomerEntity>

    @Query("SELECT * FROM customers WHERE id = :id LIMIT 1")
    suspend fun getCustomerById(id: Long): CustomerEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCustomer(customer: CustomerEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCustomers(customers: List<CustomerEntity>)

    @Update
    suspend fun updateCustomer(customer: CustomerEntity)

    @Query("DELETE FROM customers WHERE isDemo = 1")
    suspend fun deleteDemoCustomers()

    @Query("DELETE FROM customers")
    suspend fun clearAllCustomers()

    // Sales
    @Query("SELECT * FROM sale_invoices ORDER BY createdAt DESC")
    fun observeSaleInvoices(): Flow<List<SaleInvoiceEntity>>

    @Query("SELECT * FROM sale_invoices")
    suspend fun getAllSaleInvoicesList(): List<SaleInvoiceEntity>

    @Query("SELECT * FROM sale_invoices WHERE id = :id LIMIT 1")
    suspend fun getSaleInvoiceById(id: Long): SaleInvoiceEntity?

    @Query("SELECT * FROM sale_items ORDER BY id ASC")
    fun observeAllSaleItems(): Flow<List<SaleItemEntity>>

    @Query("SELECT * FROM sale_items")
    suspend fun getAllSaleItemsList(): List<SaleItemEntity>

    @Query("SELECT * FROM sale_items WHERE invoiceId = :invoiceId")
    suspend fun getSaleItemsByInvoiceId(invoiceId: Long): List<SaleItemEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSaleInvoice(invoice: SaleInvoiceEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSaleItems(items: List<SaleItemEntity>)

    @Query("UPDATE sale_invoices SET status = :status WHERE id = :invoiceId")
    suspend fun updateSaleInvoiceStatus(invoiceId: Long, status: InvoiceStatus)

    @Query("UPDATE sale_items SET returnedQuantity = :returnedQty WHERE id = :saleItemId")
    suspend fun updateSaleItemReturnedQty(saleItemId: Long, returnedQty: Int)

    @Query("DELETE FROM sale_items WHERE invoiceId IN (SELECT id FROM sale_invoices WHERE isDemo = 1)")
    suspend fun deleteDemoSaleItems()

    @Query("DELETE FROM sale_invoices WHERE isDemo = 1")
    suspend fun deleteDemoSaleInvoices()

    @Query("DELETE FROM sale_items")
    suspend fun clearAllSaleItems()

    @Query("DELETE FROM sale_invoices")
    suspend fun clearAllSaleInvoices()

    // Purchases
    @Query("SELECT * FROM purchase_invoices ORDER BY createdAt DESC")
    fun observePurchaseInvoices(): Flow<List<PurchaseInvoiceEntity>>

    @Query("SELECT * FROM purchase_invoices")
    suspend fun getAllPurchaseInvoicesList(): List<PurchaseInvoiceEntity>

    @Query("SELECT * FROM purchase_items")
    fun observeAllPurchaseItems(): Flow<List<PurchaseItemEntity>>

    @Query("SELECT * FROM purchase_items")
    suspend fun getAllPurchaseItemsList(): List<PurchaseItemEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPurchaseInvoice(invoice: PurchaseInvoiceEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPurchaseItems(items: List<PurchaseItemEntity>)

    @Query("DELETE FROM purchase_items WHERE purchaseId IN (SELECT id FROM purchase_invoices WHERE isDemo = 1)")
    suspend fun deleteDemoPurchaseItems()

    @Query("DELETE FROM purchase_invoices WHERE isDemo = 1")
    suspend fun deleteDemoPurchaseInvoices()

    @Query("DELETE FROM purchase_items")
    suspend fun clearAllPurchaseItems()

    @Query("DELETE FROM purchase_invoices")
    suspend fun clearAllPurchaseInvoices()

    // Returns
    @Query("SELECT * FROM return_records ORDER BY createdAt DESC")
    fun observeReturnRecords(): Flow<List<ReturnRecordEntity>>

    @Query("SELECT * FROM return_records")
    suspend fun getAllReturnRecordsList(): List<ReturnRecordEntity>

    @Query("SELECT * FROM return_items")
    fun observeAllReturnItems(): Flow<List<ReturnItemEntity>>

    @Query("SELECT * FROM return_items")
    suspend fun getAllReturnItemsList(): List<ReturnItemEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertReturnRecord(record: ReturnRecordEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertReturnItems(items: List<ReturnItemEntity>)

    @Query("DELETE FROM return_items WHERE returnId IN (SELECT id FROM return_records WHERE isDemo = 1)")
    suspend fun deleteDemoReturnItems()

    @Query("DELETE FROM return_records WHERE isDemo = 1")
    suspend fun deleteDemoReturnRecords()

    @Query("DELETE FROM return_items")
    suspend fun clearAllReturnItems()

    @Query("DELETE FROM return_records")
    suspend fun clearAllReturnRecords()
}
