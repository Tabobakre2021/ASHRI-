package com.example

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.db.AshriDatabase
import com.example.data.entity.AppPermission
import com.example.data.entity.ExpenseCategory
import com.example.data.entity.MovementType
import com.example.data.entity.PaymentMethod
import com.example.data.entity.PrinterFormat
import com.example.data.entity.ProductEntity
import com.example.data.entity.RefundMethod
import com.example.data.entity.StoreSettingsEntity
import com.example.data.entity.UserEntity
import com.example.data.entity.UserRole
import com.example.data.repository.AshriRepository
import com.example.data.repository.AuthResult
import com.example.data.repository.BackupManager
import com.example.data.repository.CartLineRequest
import com.example.data.repository.CheckoutRequest
import com.example.data.repository.ExportPrintUtils
import com.example.data.repository.ReturnLineRequest
import com.example.data.repository.SecurityUtils
import com.example.data.repository.SecurityUtils.hasPermission
import com.example.data.repository.UserSaveRequest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AshriWorkflowTest {
    private lateinit var ctx: Context
    private lateinit var db: AshriDatabase
    private lateinit var repo: AshriRepository

    @Before
    fun setup() {
        ctx = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(ctx, AshriDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repo = AshriRepository(db)
    }

    @After
    fun tearDown() {
        db.close()
    }

    private suspend fun adminFromDb(): UserEntity {
        val res = repo.authenticateUserDetailed("admin", "admin123")
        return (res as AuthResult.Success).user
    }

    @Test
    fun fullSalesInventoryAccountingAndBackupWorkflow() = runTest {
        repo.initializeDatabaseIfEmpty()
        val adminUser = adminFromDb()
        repo.clearAllDemoAndStartFresh(adminUser, "admin123").getOrThrow()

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

        // Direct sale item query for receipt must immediately return saved items
        val directReceiptItems = repo.getSaleItemsByInvoiceId(invoice.id)
        assertEquals(1, directReceiptItems.size)
        assertEquals("سيروم أرغان", directReceiptItems.first().productName)

        // HTML Receipt & PDF Export checks (58mm/80mm/A4 + logo)
        val settings = repo.settings.first()
        val html = ExportPrintUtils.buildSaleInvoiceHtml(
            invoice = invoice,
            items = directReceiptItems,
            settings = settings,
            format = PrinterFormat.THERMAL_58MM,
            logoDataUri = "data:image/jpeg;base64,AAAA"
        )
        assertTrue(html.contains("58mm auto"))
        assertTrue(html.contains("سيروم أرغان"))
        assertTrue(html.contains("data:image/jpeg;base64,AAAA"))
        assertTrue(html.contains(invoice.invoiceNumber))

        val pdfBytes = ByteArrayOutputStream().use { out ->
            val pdfRes = ExportPrintUtils.generateSaleInvoicePdf(
                context = ctx,
                outputStream = out,
                invoice = invoice,
                items = directReceiptItems,
                settings = settings,
                format = PrinterFormat.THERMAL_80MM
            )
            assertTrue("PDF generation failed: ${pdfRes.exceptionOrNull()?.stackTraceToString()}", pdfRes.isSuccess)
            out.toByteArray()
        }
        assertTrue(pdfBytes.size > 200)
        assertTrue(String(pdfBytes.copyOfRange(0, 5), Charsets.US_ASCII) == "%PDF-")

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

        // Stock goes 8 -> 9, original invoice still exists without duplication on reprint
        assertEquals(9, db.catalogDao().getProductById(prodId)!!.quantity)
        assertNotNull(db.tradeDao().getSaleInvoiceById(invoice.id))
        assertEquals(1, repo.saleInvoices.first().size)

        // Accounting Check:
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

        // Backup & Restore Integrity Check (requires Admin password)
        val backupJson = repo.exportBackupJson()
        val parsed = BackupManager.parseAndVerifySnapshot(backupJson)
        assertTrue(parsed.isSuccess)
        val tampered = BackupManager.parseAndVerifySnapshot(backupJson.replace("سيروم أرغان", "تم العبث"))
        assertTrue(tampered.isFailure)
        assertTrue(repo.restoreBackupJson(backupJson, adminUser, "wrongpass").isFailure)
        assertTrue(repo.restoreBackupJson(backupJson, adminUser, "admin123").isSuccess)
    }

    @Test
    fun rbacAuthenticationWipeProtectionAndUserLifecycle() = runTest {
        repo.initializeDatabaseIfEmpty()
        val admin = adminFromDb()

        // 1. Seeded Cashier authenticates and cannot access expenses, purchases, or bulk wipe
        val cashierAuth = repo.authenticateUserDetailed("cashier", "cashier123")
        assertTrue(cashierAuth is AuthResult.Success)
        val cashier = (cashierAuth as AuthResult.Success).user
        assertFalse(cashier.hasPermission(AppPermission.VIEW_FINANCIALS))
        assertFalse(cashier.hasPermission(AppPermission.VIEW_PROFIT_LOSS))
        assertTrue(cashier.hasPermission(AppPermission.CREATE_INVOICE))

        // Cashier denied expense creation, demo wipe, clear demo, and backup restore
        assertTrue(repo.addExpense(ExpenseCategory.OTHER, 100.0, "Hack", true, cashier).isFailure)
        assertTrue(repo.resetDemoData(cashier, "cashier123").isFailure)
        assertTrue(repo.clearAllDemoAndStartFresh(cashier, "admin123").isFailure)
        assertTrue(repo.restoreBackupJson("{}", cashier, "admin123").isFailure)

        // Wrong Admin password must reject bulk wipe even when actor is Admin
        val prodCountBefore = repo.products.first().size
        assertTrue(prodCountBefore > 0)
        assertTrue(repo.clearAllDemoAndStartFresh(admin, "wrong-admin-pass").isFailure)
        assertEquals(prodCountBefore, repo.products.first().size)

        // Denied wipe attempt was audit-logged
        val logs = repo.activityLogs.first()
        assertTrue(logs.any { it.action.contains("DENIED") })

        // 2. Grant Cashier an extra independent permission without creating a new account, and bump tokenVersion
        repo.saveUser(
            UserSaveRequest(
                existingId = cashier.id,
                username = cashier.username,
                fullName = cashier.fullName,
                plainPassword = null,
                role = UserRole.CASHIER,
                permissionsCsv = SecurityUtils.encodePermissions(
                    SecurityUtils.defaultPermissionsForRole(UserRole.CASHIER) + AppPermission.EDIT_PRODUCT
                ),
                isActive = true,
                employeeTitle = "كاشير أول",
                department = "المبيعات",
                phone = "0912345678",
                hireDate = "2026-01-01",
                salary = 150000.0,
                notes = "Updated"
            ),
            admin
        ).getOrThrow()

        // Old stale tokenVersion on cashier entity must be rejected
        assertTrue(repo.adjustStock(repo.products.first().first().id, 25, "Stale token check", cashier).isFailure)
        // Freshly loaded cashier has updated permission and tokenVersion
        val refreshedCashier = (repo.authenticateUserDetailed("cashier", "cashier123") as AuthResult.Success).user
        assertEquals("كاشير أول", refreshedCashier.employeeTitle)
        assertEquals(150000.0, refreshedCashier.salary, 0.01)
        assertTrue(refreshedCashier.hasPermission(AppPermission.EDIT_PRODUCT))

        // 3. Disable account blocks authentication immediately
        repo.toggleUserActiveStatus(refreshedCashier.id, false, admin).getOrThrow()
        assertTrue(repo.authenticateUserDetailed("cashier", "cashier123") is AuthResult.AccountDisabled)

        // 4. Last-Admin & Self-Disable protections
        assertTrue(repo.toggleUserActiveStatus(admin.id, false, admin).isFailure)
        assertTrue(
            repo.saveUser(
                UserSaveRequest(
                    existingId = admin.id,
                    username = admin.username,
                    fullName = admin.fullName,
                    plainPassword = null,
                    role = UserRole.CASHIER,
                    permissionsCsv = SecurityUtils.encodePermissions(setOf(AppPermission.VIEW_DASHBOARD)),
                    isActive = true
                ),
                admin
            ).isFailure
        )

        // 5. Customizable Role Templates persist and load properly
        val customTemplates = mapOf(
            UserRole.EMPLOYEE to setOf(AppPermission.VIEW_INVENTORY, AppPermission.ADD_PRODUCT)
        )
        repo.saveRolePermissionTemplates(SecurityUtils.serializeRolePermissionsTemplates(customTemplates), admin).getOrThrow()
        val updatedSettings = repo.settings.first()
        val resolvedEmpPerms = SecurityUtils.permissionsForRole(UserRole.EMPLOYEE, updatedSettings.rolePermissionsJson)
        assertEquals(setOf(AppPermission.VIEW_INVENTORY, AppPermission.ADD_PRODUCT), resolvedEmpPerms)
    }

    @Test
    fun roomMigration1To2PreservesPreExistingUserAndSettingsData() = runTest {
        val dbName = "ashri_migration_test_${System.currentTimeMillis()}.db"
        val factory = FrameworkSQLiteOpenHelperFactory()
        val v1Helper = factory.create(
            SupportSQLiteOpenHelper.Configuration.builder(ctx)
                .name(dbName)
                .callback(object : SupportSQLiteOpenHelper.Callback(1) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS users (
                                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                                username TEXT NOT NULL,
                                fullName TEXT NOT NULL,
                                passwordHash TEXT NOT NULL,
                                role TEXT NOT NULL,
                                permissionsCsv TEXT NOT NULL,
                                isActive INTEGER NOT NULL,
                                createdAt INTEGER NOT NULL
                            )
                            """.trimIndent()
                        )
                        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_users_username ON users(username)")
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS store_settings (
                                id INTEGER NOT NULL PRIMARY KEY,
                                storeNameAr TEXT NOT NULL,
                                storeNameEn TEXT NOT NULL,
                                address TEXT NOT NULL,
                                phone TEXT NOT NULL,
                                currencyCode TEXT NOT NULL,
                                barcodePrefix TEXT NOT NULL,
                                receiptFooter TEXT NOT NULL,
                                printerFormat TEXT NOT NULL,
                                allowNegativeStock INTEGER NOT NULL,
                                isDarkMode INTEGER NOT NULL,
                                language TEXT NOT NULL,
                                demoModeEnabled INTEGER NOT NULL,
                                lastBackupAt INTEGER
                            )
                            """.trimIndent()
                        )
                        db.execSQL(
                            """
                            INSERT INTO users (id, username, fullName, passwordHash, role, permissionsCsv, isActive, createdAt)
                            VALUES (1, 'legacy_admin', 'Legacy Owner', '${SecurityUtils.hashPassword("legacy123")}', 'ADMIN', 'SALES,PROFIT_VISIBILITY', 1, 1000)
                            """.trimIndent()
                        )
                        db.execSQL(
                            """
                            INSERT INTO store_settings (id, storeNameAr, storeNameEn, address, phone, currencyCode, barcodePrefix, receiptFooter, printerFormat, allowNegativeStock, isDarkMode, language, demoModeEnabled, lastBackupAt)
                            VALUES (1, 'أشري', 'ASHRI', 'Khartoum', '123', 'SDG', 'ASH', 'Thanks', 'THERMAL_80MM', 0, 0, 'ar', 0, NULL)
                            """.trimIndent()
                        )
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )
        val writableDb = v1Helper.writableDatabase
        AshriDatabase.MIGRATION_1_2.migrate(writableDb)

        try {
            writableDb.query("SELECT username, role, permissionsCsv, isActive, tokenVersion, employeeTitle, salary FROM users WHERE id = 1").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals("legacy_admin", c.getString(0))
                assertEquals("ADMIN", c.getString(1))
                assertEquals(1, c.getInt(3))
                assertEquals(1, c.getInt(4))
                assertEquals("", c.getString(5))
                assertEquals(0.0, c.getDouble(6), 0.01)
            }
            writableDb.query("SELECT storeNameAr, address, rolePermissionsJson FROM store_settings WHERE id = 1").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals("أشري", c.getString(0))
                assertEquals("Khartoum", c.getString(1))
                assertEquals("", c.getString(2))
            }
        } finally {
            writableDb.close()
            v1Helper.close()
            ctx.deleteDatabase(dbName)
        }
    }
}
