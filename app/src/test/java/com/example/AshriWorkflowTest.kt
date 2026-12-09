package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.db.AshriDatabase
import com.example.data.entity.ExpenseCategory
import com.example.data.entity.MovementType
import com.example.data.entity.PaymentMethod
import com.example.data.entity.ProductEntity
import com.example.data.entity.RefundMethod
import com.example.data.entity.UserEntity
import com.example.data.entity.UserRole
import com.example.data.repository.AshriRepository
import com.example.data.repository.BackupManager
import com.example.data.repository.CartLineRequest
import com.example.data.repository.CheckoutRequest
import com.example.data.repository.ReturnLineRequest
import com.example.data.repository.SecurityUtils
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AshriWorkflowTest {
    private lateinit var db: AshriDatabase
    private lateinit var repo: AshriRepository
    private val adminUser = UserEntity(
        id = 1L,
        username = "admin",
        fullName = "Amal Admin",
        passwordHash = SecurityUtils.hashPassword("admin123"),
        role = UserRole.ADMIN,
        permissionsCsv = SecurityUtils.encodePermissions(SecurityUtils.defaultPermissionsForRole(UserRole.ADMIN))
    )

    @Before
    fun setup() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(ctx, AshriDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repo = AshriRepository(db)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun fullSalesInventoryAccountingAndBackupWorkflow() = runTest {
        repo.initializeDatabaseIfEmpty()
        repo.clearAllDemoAndStartFresh()

        val categories = repo.categories.first()
        assertEquals(9, categories.size)

        // Open Cash Shift with 10,000 opening
        val shiftRes = repo.openCashShift(10000.0, "Morning shift", adminUser)
        assertTrue(shiftRes.isSuccess)

        // Create Product & Register Barcode
        val prodId = repo.saveProduct(
            ProductEntity(
                name = "سيروم أرغان",
                sku = "TST-001",
                barcode = "6229990001112",
                categoryId = categories.first().id,
                brand = "Ashri",
                purchasePrice = 5000.0,
                sellingPrice = 8000.0,
                quantity = 10,
                minStock = 2
            ),
            adminUser
        ).getOrThrow()

        // Duplicate barcode must be rejected
        val dupResult = repo.saveProduct(
            ProductEntity(
                name = "مكرر",
                sku = "TST-002",
                barcode = "6229990001112",
                categoryId = categories.first().id,
                brand = "Ashri",
                purchasePrice = 1000.0,
                sellingPrice = 2000.0,
                quantity = 5
            ),
            adminUser
        )
        assertTrue(dupResult.isFailure)

        // Scan barcode -> find product
        val scanned = repo.findProductByBarcode("6229990001112")
        assertNotNull(scanned)
        assertEquals(prodId, scanned!!.id)

        // Complete Mixed Sale (2 units @ 8000 = 16000; 10000 cash + 6000 bank transfer)
        val invoice = repo.completeSale(
            CheckoutRequest(
                lines = listOf(CartLineRequest(productId = prodId, quantity = 2)),
                customerId = null,
                invoiceDiscount = 0.0,
                paymentMethod = PaymentMethod.MIXED,
                cashAmount = 10000.0,
                bankAmount = 6000.0,
                isCreditSale = false,
                notes = "",
                cashier = adminUser
            )
        ).getOrThrow()

        // Verify stock updated (10 -> 8) & movement logged
        val updatedProd = db.catalogDao().getProductById(prodId)!!
        assertEquals(8, updatedProd.quantity)
        val movements = repo.stockMovements.first()
        assertTrue(movements.any { it.productId == prodId && it.movementType == MovementType.SALE && it.quantityDelta == -2 })

        // Verify cash shift separated cash vs bank transfer
        val activeShift = repo.openShift.first()!!
        assertEquals(10000.0, activeShift.cashSales, 0.01)
        assertEquals(6000.0, activeShift.bankTransfers, 0.01)
        assertEquals(20000.0, activeShift.expectedClosingBalance, 0.01)

        // Update product purchasePrice AFTER sale and verify historical cost was preserved!
        repo.saveProduct(updatedProd.copy(purchasePrice = 9000.0), adminUser).getOrThrow()
        val saleItems = db.tradeDao().getSaleItemsByInvoiceId(invoice.id)
        assertEquals(5000.0, saleItems.first().historicalCost, 0.01)

        // Add Expense 1500 from cash drawer
        repo.addExpense(ExpenseCategory.MAINTENANCE, 1500.0, "Cleaning", true, adminUser).getOrThrow()
        val shiftAfterExp = repo.openShift.first()!!
        assertEquals(18500.0, shiftAfterExp.expectedClosingBalance, 0.01)

        // Process Return of 1 unit with restock accepted
        repo.processReturn(
            invoiceId = invoice.id,
            lines = listOf(ReturnLineRequest(saleItems.first().id, 1)),
            reason = "Customer changed shade",
            refundMethod = RefundMethod.CASH,
            restockAccepted = true,
            user = adminUser
        ).getOrThrow()

        // Stock goes 8 -> 9, original invoice still exists
        assertEquals(9, db.catalogDao().getProductById(prodId)!!.quantity)
        assertNotNull(db.tradeDao().getSaleInvoiceById(invoice.id))

        // Accounting Check:
        // Gross Sales = 16000, Returns = 8000 -> Net Sales = 8000
        // COGS = (2 - 1) * 5000 = 5000 -> Gross Profit = 3000
        // Expenses = 1500 -> Net Profit = 1500
        val acct = AshriRepository.calculateAccounting(
            invoices = repo.saleInvoices.first(),
            saleItems = repo.saleItems.first(),
            returns = repo.returnRecords.first(),
            expenses = repo.expenses.first(),
            customers = repo.customers.first(),
            products = repo.products.first()
        )
        assertEquals(8000.0, acct.netSales, 0.01)
        assertEquals(5000.0, acct.cogs, 0.01)
        assertEquals(3000.0, acct.grossProfit, 0.01)
        assertEquals(1500.0, acct.netProfit, 0.01)

        // Backup & Restore Integrity Check
        val backupJson = repo.exportBackupJson()
        val parsed = BackupManager.parseAndVerifySnapshot(backupJson)
        assertTrue(parsed.isSuccess)
        val tampered = BackupManager.parseAndVerifySnapshot(backupJson.replace("سيروم أرغان", "تم العبث"))
        assertTrue(tampered.isFailure)
    }
}
