package com.example.data.repository

import androidx.room.withTransaction
import com.example.data.db.AshriDatabase
import com.example.data.entity.ActivityLogEntity
import com.example.data.entity.AppPermission
import com.example.data.entity.CashMovementEntity
import com.example.data.entity.CashMovementType
import com.example.data.entity.CashShiftEntity
import com.example.data.entity.CategoryEntity
import com.example.data.entity.CustomerEntity
import com.example.data.entity.ExpenseCategory
import com.example.data.entity.ExpenseEntity
import com.example.data.entity.InvoiceStatus
import com.example.data.entity.MovementType
import com.example.data.entity.PaymentMethod
import com.example.data.entity.ProductEntity
import com.example.data.entity.PurchaseInvoiceEntity
import com.example.data.entity.PurchaseItemEntity
import com.example.data.entity.RefundMethod
import com.example.data.entity.ReturnItemEntity
import com.example.data.entity.ReturnRecordEntity
import com.example.data.entity.SaleInvoiceEntity
import com.example.data.entity.SaleItemEntity
import com.example.data.entity.ShiftStatus
import com.example.data.entity.StockMovementEntity
import com.example.data.entity.StoreSettingsEntity
import com.example.data.entity.SupplierEntity
import com.example.data.entity.UserEntity
import com.example.data.entity.UserRole
import com.example.data.repository.SecurityUtils.hasPermission
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

data class CartLineRequest(
    val productId: Long,
    val quantity: Int,
    val lineDiscount: Double = 0.0
)

data class CheckoutRequest(
    val lines: List<CartLineRequest>,
    val customerId: Long?,
    val invoiceDiscount: Double,
    val paymentMethod: PaymentMethod,
    val cashAmount: Double,
    val bankAmount: Double,
    val isCreditSale: Boolean,
    val notes: String,
    val cashier: UserEntity
)

data class PurchaseLineRequest(
    val productId: Long,
    val quantity: Int,
    val unitCost: Double
)

data class ReturnLineRequest(
    val saleItemId: Long,
    val quantity: Int
)

data class UserSaveRequest(
    val existingId: Long = 0L,
    val username: String,
    val fullName: String,
    val plainPassword: String? = null,
    val role: UserRole,
    val permissionsCsv: String,
    val isActive: Boolean = true,
    val employeeTitle: String = "",
    val department: String = "",
    val phone: String = "",
    val hireDate: String = "",
    val salary: Double = 0.0,
    val notes: String = ""
)

sealed interface AuthResult {
    data class Success(val user: UserEntity) : AuthResult
    data object InvalidCredentials : AuthResult
    data object AccountDisabled : AuthResult
}

data class AccountingSummary(
    val grossSales: Double,
    val totalDiscounts: Double,
    val totalReturns: Double,
    val netSales: Double,
    val cogs: Double,
    val grossProfit: Double,
    val operatingExpenses: Double,
    val netProfit: Double,
    val totalReceivables: Double,
    val totalCashSales: Double,
    val totalBankTransfers: Double,
    val inventoryValuation: Double
)

class AshriRepository(private val db: AshriDatabase) {
    private val catalogDao = db.catalogDao()
    private val tradeDao = db.tradeDao()
    private val financeDao = db.financeDao()

    val categories: Flow<List<CategoryEntity>> = catalogDao.observeAllCategories()
    val products: Flow<List<ProductEntity>> = catalogDao.observeAllProducts()
    val activeProducts: Flow<List<ProductEntity>> = catalogDao.observeActiveProducts()
    val stockMovements: Flow<List<StockMovementEntity>> = catalogDao.observeStockMovements()
    val suppliers: Flow<List<SupplierEntity>> = tradeDao.observeSuppliers()
    val customers: Flow<List<CustomerEntity>> = tradeDao.observeCustomers()
    val saleInvoices: Flow<List<SaleInvoiceEntity>> = tradeDao.observeSaleInvoices()
    val saleItems: Flow<List<SaleItemEntity>> = tradeDao.observeAllSaleItems()
    val purchaseInvoices: Flow<List<PurchaseInvoiceEntity>> = tradeDao.observePurchaseInvoices()
    val purchaseItems: Flow<List<PurchaseItemEntity>> = tradeDao.observeAllPurchaseItems()
    val returnRecords: Flow<List<ReturnRecordEntity>> = tradeDao.observeReturnRecords()
    val returnItems: Flow<List<ReturnItemEntity>> = tradeDao.observeAllReturnItems()
    val expenses: Flow<List<ExpenseEntity>> = financeDao.observeExpenses()
    val cashShifts: Flow<List<CashShiftEntity>> = financeDao.observeCashShifts()
    val openShift: Flow<CashShiftEntity?> = financeDao.observeOpenShift()
    val cashMovements: Flow<List<CashMovementEntity>> = financeDao.observeCashMovements()
    val users: Flow<List<UserEntity>> = financeDao.observeUsers()
    val activityLogs: Flow<List<ActivityLogEntity>> = financeDao.observeActivityLogs()
    val settings: Flow<StoreSettingsEntity> = financeDao.observeSettings().map { it ?: StoreSettingsEntity() }

    suspend fun initializeDatabaseIfEmpty() {
        db.withTransaction {
            DemoDataSeeder.ensureDefaultCategoriesAndAdmin(catalogDao, financeDao)
            val hasProducts = catalogDao.getAllProductsList().isNotEmpty()
            val hasSales = tradeDao.getAllSaleInvoicesList().isNotEmpty()
            val settings = financeDao.getSettings() ?: StoreSettingsEntity()
            if (!hasProducts && !hasSales && settings.demoModeEnabled) {
                DemoDataSeeder.seedDemoData(catalogDao, tradeDao, financeDao)
            }
        }
    }

    suspend fun getSaleItemsByInvoiceId(invoiceId: Long): List<SaleItemEntity> {
        return tradeDao.getSaleItemsByInvoiceId(invoiceId)
    }

    private suspend fun verifyActiveActor(
        actor: UserEntity,
        vararg anyRequiredPermissions: AppPermission
    ): UserEntity {
        val dbUsers = financeDao.getAllUsersList()
        val resolved = if (dbUsers.isNotEmpty()) {
            financeDao.getUserById(actor.id)
                ?: throw SecurityException("جلسة المستخدم غير صالحة أو تم حذف الحساب")
        } else {
            actor
        }
        if (!resolved.isActive) {
            throw SecurityException("تم تعطيل هذا الحساب ولا يملك صلاحية تنفيذ العملية")
        }
        if (dbUsers.isNotEmpty() && resolved.tokenVersion != actor.tokenVersion) {
            throw SecurityException("انتهت صلاحية الجلسة بسبب تحديث بيانات الحساب، يرجى تسجيل الدخول مجدداً")
        }
        if (anyRequiredPermissions.isNotEmpty() && anyRequiredPermissions.none { resolved.hasPermission(it) }) {
            throw SecurityException("ليس لديك الصلاحية اللازمة لتنفيذ هذا الإجراء")
        }
        return resolved
    }

    suspend fun resetDemoData(actor: UserEntity, adminPassword: String): Result<Unit> = runCatching {
        val verifiedActor = verifyActiveActor(actor, AppPermission.DATA_WIPE)
        require(verifiedActor.role == UserRole.ADMIN) {
            logActivity(verifiedActor, "DATA_WIPE_DENIED", "محاولة إعادة ضبط البيانات التجريبية بدون رتبة Admin")
            "هذه العملية محصورة بمدير النظام (Admin) فقط"
        }
        if (!SecurityUtils.verifyPassword(adminPassword, verifiedActor.passwordHash)) {
            logActivity(verifiedActor, "DATA_WIPE_DENIED", "كلمة مرور غير صحيحة أثناء محاولة إعادة ضبط التجربة")
            throw SecurityException("كلمة مرور المدير غير صحيحة")
        }
        db.withTransaction {
            clearDemoRecordsOnly()
            DemoDataSeeder.seedDemoData(catalogDao, tradeDao, financeDao)
            val current = financeDao.getSettings() ?: StoreSettingsEntity()
            financeDao.saveSettings(current.copy(demoModeEnabled = true))
            logActivity(verifiedActor, "DATA_WIPE_RESET_DEMO", "إعادة ضبط البيانات التجريبية بعد التحقق من كلمة مرور المدير")
        }
    }

    suspend fun clearAllDemoAndStartFresh(actor: UserEntity, adminPassword: String): Result<Unit> = runCatching {
        val verifiedActor = verifyActiveActor(actor, AppPermission.DATA_WIPE)
        require(verifiedActor.role == UserRole.ADMIN) {
            logActivity(verifiedActor, "DATA_WIPE_DENIED", "محاولة مسح البيانات بدون رتبة Admin")
            "هذه العملية محصورة بمدير النظام (Admin) فقط"
        }
        if (!SecurityUtils.verifyPassword(adminPassword, verifiedActor.passwordHash)) {
            logActivity(verifiedActor, "DATA_WIPE_DENIED", "كلمة مرور غير صحيحة أثناء محاولة مسح البيانات التجريبية")
            throw SecurityException("كلمة مرور المدير غير صحيحة")
        }
        db.withTransaction {
            clearDemoRecordsOnly()
            val current = financeDao.getSettings() ?: StoreSettingsEntity()
            financeDao.saveSettings(current.copy(demoModeEnabled = false))
            DemoDataSeeder.ensureDefaultCategoriesAndAdmin(catalogDao, financeDao)
            logActivity(verifiedActor, "DATA_WIPE_CLEAR_DEMO", "مسح البيانات التجريبية والبدء بقاعدة بيانات تشغيلية نظيفة")
        }
    }

    private suspend fun clearDemoRecordsOnly() {
        tradeDao.deleteDemoReturnItems()
        tradeDao.deleteDemoReturnRecords()
        tradeDao.deleteDemoSaleItems()
        tradeDao.deleteDemoSaleInvoices()
        tradeDao.deleteDemoPurchaseItems()
        tradeDao.deleteDemoPurchaseInvoices()
        catalogDao.deleteDemoStockMovements()
        catalogDao.deleteDemoProducts()
        tradeDao.deleteDemoSuppliers()
        tradeDao.deleteDemoCustomers()
        financeDao.deleteDemoExpenses()
        financeDao.deleteDemoCashMovements()
        financeDao.deleteDemoCashShifts()
        catalogDao.deleteDemoCategories()
    }

    // Categories
    suspend fun saveCategory(category: CategoryEntity, actor: UserEntity): Result<Long> = runCatching {
        val perm = if (category.id == 0L) AppPermission.ADD_PRODUCT else AppPermission.EDIT_PRODUCT
        val verified = verifyActiveActor(actor, perm)
        require(category.nameAr.isNotBlank()) { "اسم الفئة مطلوب" }
        val id = catalogDao.insertCategory(category)
        logActivity(verified, "SAVE_CATEGORY", "حفظ الفئة ${category.nameAr}")
        id
    }

    suspend fun toggleArchiveCategory(category: CategoryEntity, actor: UserEntity): Result<Unit> = runCatching {
        val verified = verifyActiveActor(actor, AppPermission.EDIT_PRODUCT)
        catalogDao.updateCategory(category.copy(isArchived = !category.isArchived))
        logActivity(verified, "ARCHIVE_CATEGORY", "${if (category.isArchived) "استعادة" else "أرشفة"} الفئة ${category.nameAr}")
    }

    // Products
    suspend fun findProductByBarcode(barcode: String): ProductEntity? {
        return catalogDao.getActiveProductByBarcode(barcode.trim())
    }

    suspend fun saveProduct(product: ProductEntity, user: UserEntity): Result<Long> = runCatching {
        val requiredPerm = if (product.id == 0L) AppPermission.ADD_PRODUCT else AppPermission.EDIT_PRODUCT
        val verifiedUser = verifyActiveActor(user, requiredPerm)
        val cleanBarcode = product.barcode.trim()
        require(product.name.isNotBlank()) { "اسم المنتج مطلوب" }
        require(cleanBarcode.isNotBlank()) { "الباركود مطلوب" }
        require(product.sellingPrice >= 0.0 && product.purchasePrice >= 0.0) { "الأسعار يجب أن تكون موجبة" }

        val existingBarcode = catalogDao.getProductByBarcodeAny(cleanBarcode)
        if (existingBarcode != null && existingBarcode.id != product.id) {
            throw IllegalArgumentException("الباركود مسجل مسبقاً لمنتج آخر: ${existingBarcode.name}")
        }

        val normalized = product.copy(barcode = cleanBarcode, sku = product.sku.trim().ifBlank { "SKU-${System.currentTimeMillis() % 100000}" })
        db.withTransaction {
            if (normalized.id == 0L) {
                val newId = catalogDao.insertProduct(normalized)
                if (normalized.quantity != 0) {
                    catalogDao.insertStockMovement(
                        StockMovementEntity(
                            productId = newId,
                            productName = normalized.name,
                            movementType = MovementType.INITIAL,
                            quantityDelta = normalized.quantity,
                            previousQty = 0,
                            newQty = normalized.quantity,
                            reason = "إضافة منتج جديد",
                            referenceId = "PROD-$newId",
                            userId = verifiedUser.id,
                            userName = verifiedUser.fullName
                        )
                    )
                }
                logActivity(verifiedUser, "ADD_PRODUCT", "إضافة المنتج ${normalized.name} (${normalized.barcode})")
                newId
            } else {
                val old = catalogDao.getProductById(normalized.id)
                val safePurchasePrice = if (verifiedUser.hasPermission(AppPermission.VIEW_FINANCIALS) || verifiedUser.hasPermission(AppPermission.VIEW_PROFIT_LOSS)) {
                    normalized.purchasePrice
                } else {
                    old?.purchasePrice ?: 0.0
                }
                catalogDao.updateProduct(normalized.copy(purchasePrice = safePurchasePrice))
                if (old != null && old.quantity != normalized.quantity) {
                    catalogDao.insertStockMovement(
                        StockMovementEntity(
                            productId = normalized.id,
                            productName = normalized.name,
                            movementType = MovementType.ADJUSTMENT,
                            quantityDelta = normalized.quantity - old.quantity,
                            previousQty = old.quantity,
                            newQty = normalized.quantity,
                            reason = "تعديل كمية من بطاقة المنتج",
                            referenceId = "EDIT-${normalized.id}",
                            userId = verifiedUser.id,
                            userName = verifiedUser.fullName
                        )
                    )
                }
                logActivity(verifiedUser, "UPDATE_PRODUCT", "تحديث المنتج ${normalized.name}")
                normalized.id
            }
        }
    }

    suspend fun toggleArchiveProduct(product: ProductEntity, user: UserEntity): Result<Unit> = runCatching {
        val verified = verifyActiveActor(user, AppPermission.EDIT_PRODUCT)
        catalogDao.updateProduct(product.copy(isArchived = !product.isArchived))
        logActivity(verified, "ARCHIVE_PRODUCT", "${if (product.isArchived) "استعادة" else "أرشفة"} ${product.name}")
    }

    suspend fun adjustStock(
        productId: Long,
        newQuantity: Int,
        reason: String,
        user: UserEntity
    ): Result<Unit> = runCatching {
        val verified = verifyActiveActor(user, AppPermission.EDIT_PRODUCT)
        require(newQuantity >= 0) { "الكمية لا يمكن أن تكون سالبة" }
        require(reason.isNotBlank()) { "سبب تعديل المخزون مطلوب" }
        db.withTransaction {
            val prod = catalogDao.getProductById(productId) ?: throw IllegalStateException("المنتج غير موجود")
            val delta = newQuantity - prod.quantity
            catalogDao.updateProductQuantity(productId, newQuantity)
            catalogDao.insertStockMovement(
                StockMovementEntity(
                    productId = prod.id,
                    productName = prod.name,
                    movementType = MovementType.ADJUSTMENT,
                    quantityDelta = delta,
                    previousQty = prod.quantity,
                    newQty = newQuantity,
                    reason = reason.trim(),
                    referenceId = "ADJ-${System.currentTimeMillis() % 100000}",
                    userId = verified.id,
                    userName = verified.fullName
                )
            )
            logActivity(verified, "STOCK_ADJUSTMENT", "${prod.name}: ${prod.quantity} -> $newQuantity ($reason)")
        }
    }

    // POS Atomic Checkout
    suspend fun completeSale(request: CheckoutRequest): Result<SaleInvoiceEntity> = runCatching {
        val verifiedCashier = verifyActiveActor(request.cashier, AppPermission.CREATE_INVOICE)
        require(request.lines.isNotEmpty()) { "السلة فارغة" }
        val hasLineOrInvoiceDiscount = request.invoiceDiscount > 0.0 || request.lines.any { it.lineDiscount > 0.0 }
        if (hasLineOrInvoiceDiscount && !verifiedCashier.hasPermission(AppPermission.EDIT_INVOICE)) {
            throw SecurityException("تطبيق الخصومات يتطلب صلاحية تعديل الفواتير")
        }
        db.withTransaction {
            val settings = financeDao.getSettings() ?: StoreSettingsEntity()
            val resolvedLines = request.lines.map { line ->
                val prod = catalogDao.getProductById(line.productId)
                    ?: throw IllegalStateException("المنتج غير موجود")
                require(line.quantity > 0) { "الكمية غير صالحة" }
                if (!settings.allowNegativeStock && prod.quantity < line.quantity) {
                    throw IllegalStateException("المخزون غير كافٍ للمنتج: ${prod.name} (المتوفر: ${prod.quantity})")
                }
                prod to line
            }

            val subtotal = resolvedLines.sumOf { (prod, line) ->
                ((prod.sellingPrice * line.quantity) - line.lineDiscount).coerceAtLeast(0.0)
            }
            val totalAmount = (subtotal - request.invoiceDiscount).coerceAtLeast(0.0)

            val rawCash = if (request.paymentMethod == PaymentMethod.CASH || request.paymentMethod == PaymentMethod.MIXED) request.cashAmount.coerceAtLeast(0.0) else 0.0
            val rawBank = if (request.paymentMethod == PaymentMethod.BANK_TRANSFER || request.paymentMethod == PaymentMethod.MIXED) request.bankAmount.coerceAtLeast(0.0) else 0.0
            val totalTendered = rawCash + rawBank

            if (!request.isCreditSale && totalTendered < totalAmount - 0.01) {
                throw IllegalStateException("المبلغ المدفوع أقل من إجمالي الفاتورة")
            }

            val changeGiven = if (rawCash > 0 && totalTendered > totalAmount) {
                (totalTendered - totalAmount).coerceAtMost(rawCash)
            } else 0.0

            val netCashCollected = (rawCash - changeGiven).coerceAtLeast(0.0)
            val paidAmount = (netCashCollected + rawBank).coerceAtMost(totalAmount)
            val remainingBalance = (totalAmount - paidAmount).coerceAtLeast(0.0)

            if (remainingBalance > 0.01 && request.customerId == null) {
                throw IllegalStateException("البيع الآجل أو الدفع الجزئي يتطلب اختيار عميل")
            }

            val customer = request.customerId?.let { tradeDao.getCustomerById(it) }
            val invoiceNumber = "INV-${System.currentTimeMillis().toString().takeLast(8)}"

            val invoice = SaleInvoiceEntity(
                invoiceNumber = invoiceNumber,
                customerId = customer?.id,
                customerName = customer?.name ?: "عميل نقدي",
                cashierId = verifiedCashier.id,
                cashierName = verifiedCashier.fullName,
                subtotal = subtotal,
                discount = request.invoiceDiscount,
                totalAmount = totalAmount,
                paidAmount = paidAmount,
                remainingBalance = remainingBalance,
                cashAmount = netCashCollected,
                bankAmount = rawBank,
                changeGiven = changeGiven,
                paymentMethod = if (request.isCreditSale && paidAmount == 0.0) PaymentMethod.CREDIT else request.paymentMethod,
                isCreditSale = request.isCreditSale || remainingBalance > 0.0,
                notes = request.notes
            )

            val invoiceId = tradeDao.insertSaleInvoice(invoice)
            val savedInvoice = invoice.copy(id = invoiceId)

            val saleItems = resolvedLines.map { (prod, line) ->
                val lineTotal = ((prod.sellingPrice * line.quantity) - line.lineDiscount).coerceAtLeast(0.0)
                val newQty = prod.quantity - line.quantity
                catalogDao.updateProductQuantity(prod.id, newQty)
                catalogDao.insertStockMovement(
                    StockMovementEntity(
                        productId = prod.id,
                        productName = prod.name,
                        movementType = MovementType.SALE,
                        quantityDelta = -line.quantity,
                        previousQty = prod.quantity,
                        newQty = newQty,
                        reason = "فاتورة مبيعات $invoiceNumber",
                        referenceId = invoiceNumber,
                        userId = verifiedCashier.id,
                        userName = verifiedCashier.fullName
                    )
                )
                SaleItemEntity(
                    invoiceId = invoiceId,
                    productId = prod.id,
                    productName = prod.name,
                    sku = prod.sku,
                    quantity = line.quantity,
                    unitPrice = prod.sellingPrice,
                    historicalCost = prod.purchasePrice,
                    discount = line.lineDiscount,
                    lineTotal = lineTotal
                )
            }
            tradeDao.insertSaleItems(saleItems)

            if (customer != null) {
                tradeDao.updateCustomer(
                    customer.copy(
                        totalPurchases = customer.totalPurchases + totalAmount,
                        outstandingBalance = customer.outstandingBalance + remainingBalance
                    )
                )
            }

            val openShift = financeDao.getOpenShift()
            if (openShift != null) {
                val updatedShift = openShift.copy(
                    cashSales = openShift.cashSales + netCashCollected,
                    bankTransfers = openShift.bankTransfers + rawBank,
                    expectedClosingBalance = computeExpectedCash(
                        opening = openShift.openingBalance,
                        cashSales = openShift.cashSales + netCashCollected,
                        deposits = openShift.cashDeposits,
                        expenses = openShift.cashExpenses,
                        withdrawals = openShift.cashWithdrawals,
                        refunds = openShift.cashRefunds
                    )
                )
                financeDao.updateCashShift(updatedShift)
            }

            logActivity(verifiedCashier, "SALE_CHECKOUT", "فاتورة $invoiceNumber بقيمة $totalAmount")
            savedInvoice
        }
    }

    // Purchases & Suppliers
    suspend fun saveSupplier(supplier: SupplierEntity, actor: UserEntity): Result<Long> = runCatching {
        val verified = verifyActiveActor(actor, AppPermission.VIEW_FINANCIALS)
        require(supplier.name.isNotBlank()) { "اسم المورد مطلوب" }
        val id = tradeDao.insertSupplier(supplier)
        logActivity(verified, "SAVE_SUPPLIER", "حفظ المورد ${supplier.name}")
        id
    }

    suspend fun confirmPurchase(
        supplierId: Long,
        invoiceNumber: String,
        lines: List<PurchaseLineRequest>,
        paidAmount: Double,
        notes: String,
        user: UserEntity
    ): Result<Long> = runCatching {
        val verified = verifyActiveActor(user, AppPermission.VIEW_FINANCIALS)
        require(lines.isNotEmpty()) { "أضف منتجاً واحداً على الأقل" }
        require(invoiceNumber.isNotBlank()) { "رقم فاتورة الشراء مطلوب" }
        db.withTransaction {
            val supplier = tradeDao.getSupplierById(supplierId) ?: throw IllegalStateException("المورد غير موجود")
            val total = lines.sumOf { it.quantity * it.unitCost }
            val remaining = (total - paidAmount).coerceAtLeast(0.0)
            val purchaseId = tradeDao.insertPurchaseInvoice(
                PurchaseInvoiceEntity(
                    invoiceNumber = invoiceNumber.trim(),
                    supplierId = supplier.id,
                    supplierName = supplier.name,
                    totalAmount = total,
                    paidAmount = paidAmount,
                    remainingBalance = remaining,
                    notes = notes,
                    userId = verified.id,
                    userName = verified.fullName
                )
            )
            val items = lines.map { line ->
                val prod = catalogDao.getProductById(line.productId) ?: throw IllegalStateException("منتج غير موجود")
                val newQty = prod.quantity + line.quantity
                catalogDao.updateProduct(prod.copy(quantity = newQty, purchasePrice = line.unitCost))
                catalogDao.insertStockMovement(
                    StockMovementEntity(
                        productId = prod.id,
                        productName = prod.name,
                        movementType = MovementType.PURCHASE,
                        quantityDelta = line.quantity,
                        previousQty = prod.quantity,
                        newQty = newQty,
                        reason = "فاتورة مشتريات $invoiceNumber",
                        referenceId = invoiceNumber,
                        userId = verified.id,
                        userName = verified.fullName
                    )
                )
                PurchaseItemEntity(
                    purchaseId = purchaseId,
                    productId = prod.id,
                    productName = prod.name,
                    quantity = line.quantity,
                    unitCost = line.unitCost,
                    lineTotal = line.quantity * line.unitCost
                )
            }
            tradeDao.insertPurchaseItems(items)
            tradeDao.updateSupplier(
                supplier.copy(
                    totalSupplied = supplier.totalSupplied + total,
                    balanceDue = supplier.balanceDue + remaining
                )
            )
            logActivity(verified, "PURCHASE", "تأكيد شراء $invoiceNumber من ${supplier.name} بقيمة $total")
            purchaseId
        }
    }

    // Customers
    suspend fun saveCustomer(customer: CustomerEntity, actor: UserEntity): Result<Long> = runCatching {
        val verified = verifyActiveActor(actor, AppPermission.VIEW_SALES, AppPermission.CREATE_INVOICE)
        require(customer.name.isNotBlank()) { "اسم العميل مطلوب" }
        val id = tradeDao.insertCustomer(customer)
        logActivity(verified, "SAVE_CUSTOMER", "حفظ العميل ${customer.name}")
        id
    }

    suspend fun settleCustomerBalance(customerId: Long, payment: Double, user: UserEntity): Result<Unit> = runCatching {
        val verified = verifyActiveActor(user, AppPermission.VIEW_FINANCIALS, AppPermission.EDIT_INVOICE)
        require(payment > 0) { "المبلغ غير صالح" }
        db.withTransaction {
            val cust = tradeDao.getCustomerById(customerId) ?: throw IllegalStateException("العميل غير موجود")
            val newBal = (cust.outstandingBalance - payment).coerceAtLeast(0.0)
            tradeDao.updateCustomer(cust.copy(outstandingBalance = newBal))
            val openShift = financeDao.getOpenShift()
            if (openShift != null) {
                financeDao.updateCashShift(
                    openShift.copy(
                        cashDeposits = openShift.cashDeposits + payment,
                        expectedClosingBalance = computeExpectedCash(
                            openShift.openingBalance, openShift.cashSales,
                            openShift.cashDeposits + payment, openShift.cashExpenses,
                            openShift.cashWithdrawals, openShift.cashRefunds
                        )
                    )
                )
            }
            logActivity(verified, "CUSTOMER_PAYMENT", "تحصيل $payment من ${cust.name}")
        }
    }

    // Returns & Exchanges
    suspend fun processReturn(
        invoiceId: Long,
        lines: List<ReturnLineRequest>,
        reason: String,
        refundMethod: RefundMethod,
        restockAccepted: Boolean,
        exchangeProductId: Long? = null,
        user: UserEntity
    ): Result<ReturnRecordEntity> = runCatching {
        val verified = verifyActiveActor(user, AppPermission.CANCEL_INVOICE)
        require(lines.any { it.quantity > 0 }) { "اختر كمية مرتجعة صالحة" }
        require(reason.isNotBlank()) { "سبب الإرجاع مطلوب" }

        db.withTransaction {
            val invoice = tradeDao.getSaleInvoiceById(invoiceId) ?: throw IllegalStateException("الفاتورة غير موجودة")
            val invoiceItems = tradeDao.getSaleItemsByInvoiceId(invoiceId)
            val itemsById = invoiceItems.associateBy { it.id }

            var totalRefund = 0.0
            val returnItems = mutableListOf<ReturnItemEntity>()

            lines.filter { it.quantity > 0 }.forEach { req ->
                val saleItem = itemsById[req.saleItemId] ?: throw IllegalStateException("صنف الفاتورة غير موجود")
                val remainingQty = saleItem.quantity - saleItem.returnedQuantity
                require(req.quantity <= remainingQty) { "الكمية المرتجعة تتجاوز المتاح للصنف: ${saleItem.productName}" }
                val effectiveUnitPrice = if (saleItem.quantity > 0) saleItem.lineTotal / saleItem.quantity else saleItem.unitPrice
                val refundForItem = effectiveUnitPrice * req.quantity
                totalRefund += refundForItem

                tradeDao.updateSaleItemReturnedQty(saleItem.id, saleItem.returnedQuantity + req.quantity)

                if (restockAccepted) {
                    val prod = catalogDao.getProductById(saleItem.productId)
                    if (prod != null) {
                        val newQty = prod.quantity + req.quantity
                        catalogDao.updateProductQuantity(prod.id, newQty)
                        catalogDao.insertStockMovement(
                            StockMovementEntity(
                                productId = prod.id,
                                productName = prod.name,
                                movementType = MovementType.RETURN,
                                quantityDelta = req.quantity,
                                previousQty = prod.quantity,
                                newQty = newQty,
                                reason = "مرتجع فاتورة ${invoice.invoiceNumber}: $reason",
                                referenceId = invoice.invoiceNumber,
                                userId = verified.id,
                                userName = verified.fullName
                            )
                        )
                    }
                }
                returnItems += ReturnItemEntity(
                    returnId = 0,
                    saleItemId = saleItem.id,
                    productId = saleItem.productId,
                    productName = saleItem.productName,
                    quantity = req.quantity,
                    unitRefund = effectiveUnitPrice,
                    historicalCost = saleItem.historicalCost,
                    restocked = restockAccepted
                )
            }

            val refreshedItems = tradeDao.getSaleItemsByInvoiceId(invoiceId)
            val allReturned = refreshedItems.all { it.returnedQuantity >= it.quantity }
            tradeDao.updateSaleInvoiceStatus(invoiceId, if (allReturned) InvoiceStatus.RETURNED else InvoiceStatus.PARTIAL_RETURN)

            var exchangeName: String? = null
            var exchangeDiff = 0.0
            if (refundMethod == RefundMethod.EXCHANGE && exchangeProductId != null) {
                val exProd = catalogDao.getProductById(exchangeProductId)
                    ?: throw IllegalStateException("منتج الاستبدال غير موجود")
                require(exProd.quantity >= 1) { "منتج الاستبدال غير متوفر بالمخزون" }
                exchangeName = exProd.name
                exchangeDiff = exProd.sellingPrice - totalRefund
                catalogDao.updateProductQuantity(exProd.id, exProd.quantity - 1)
                catalogDao.insertStockMovement(
                    StockMovementEntity(
                        productId = exProd.id,
                        productName = exProd.name,
                        movementType = MovementType.SALE,
                        quantityDelta = -1,
                        previousQty = exProd.quantity,
                        newQty = exProd.quantity - 1,
                        reason = "استبدال لمرتجع ${invoice.invoiceNumber}",
                        referenceId = invoice.invoiceNumber,
                        userId = verified.id,
                        userName = verified.fullName
                    )
                )
            }

            if (refundMethod == RefundMethod.STORE_CREDIT && invoice.customerId != null) {
                val cust = tradeDao.getCustomerById(invoice.customerId)
                if (cust != null) {
                    tradeDao.updateCustomer(cust.copy(storeCredit = cust.storeCredit + totalRefund))
                }
            } else if (refundMethod == RefundMethod.CASH) {
                val openShift = financeDao.getOpenShift()
                if (openShift != null) {
                    financeDao.updateCashShift(
                        openShift.copy(
                            cashRefunds = openShift.cashRefunds + totalRefund,
                            expectedClosingBalance = computeExpectedCash(
                                openShift.openingBalance, openShift.cashSales,
                                openShift.cashDeposits, openShift.cashExpenses,
                                openShift.cashWithdrawals, openShift.cashRefunds + totalRefund
                            )
                        )
                    )
                }
            }

            val returnNumber = "RET-${System.currentTimeMillis().toString().takeLast(7)}"
            val record = ReturnRecordEntity(
                returnNumber = returnNumber,
                originalInvoiceId = invoice.id,
                originalInvoiceNumber = invoice.invoiceNumber,
                customerId = invoice.customerId,
                customerName = invoice.customerName,
                refundMethod = refundMethod,
                totalRefund = totalRefund,
                reason = reason.trim(),
                restockAccepted = restockAccepted,
                exchangeProductId = exchangeProductId,
                exchangeProductName = exchangeName,
                exchangeDifference = exchangeDiff,
                userId = verified.id,
                userName = verified.fullName
            )
            val retId = tradeDao.insertReturnRecord(record)
            tradeDao.insertReturnItems(returnItems.map { it.copy(returnId = retId) })
            logActivity(verified, "RETURN", "مرتجع $returnNumber للفاتورة ${invoice.invoiceNumber} بقيمة $totalRefund")
            record.copy(id = retId)
        }
    }

    // Expenses
    suspend fun addExpense(
        category: ExpenseCategory,
        amount: Double,
        description: String,
        paidFromCashDrawer: Boolean,
        user: UserEntity
    ): Result<Long> = runCatching {
        val verified = verifyActiveActor(user, AppPermission.VIEW_FINANCIALS)
        require(amount > 0) { "قيمة المصروف يجب أن تكون أكبر من صفر" }
        require(description.isNotBlank()) { "وصف المصروف مطلوب" }
        db.withTransaction {
            val id = financeDao.insertExpense(
                ExpenseEntity(
                    category = category,
                    amount = amount,
                    description = description.trim(),
                    paidFromCashDrawer = paidFromCashDrawer,
                    userId = verified.id,
                    userName = verified.fullName
                )
            )
            if (paidFromCashDrawer) {
                val openShift = financeDao.getOpenShift()
                if (openShift != null) {
                    financeDao.updateCashShift(
                        openShift.copy(
                            cashExpenses = openShift.cashExpenses + amount,
                            expectedClosingBalance = computeExpectedCash(
                                openShift.openingBalance, openShift.cashSales,
                                openShift.cashDeposits, openShift.cashExpenses + amount,
                                openShift.cashWithdrawals, openShift.cashRefunds
                            )
                        )
                    )
                }
            }
            logActivity(verified, "ADD_EXPENSE", "مصروف $category بقيمة $amount: $description")
            id
        }
    }

    // Cash Register Shifts
    suspend fun openCashShift(openingBalance: Double, notes: String, user: UserEntity): Result<Long> = runCatching {
        val verified = verifyActiveActor(user, AppPermission.VIEW_FINANCIALS)
        require(openingBalance >= 0) { "الرصيد الافتتاحي غير صالح" }
        db.withTransaction {
            val currentOpen = financeDao.getOpenShift()
            if (currentOpen != null) throw IllegalStateException("توجد وردية مفتوحة بالفعل")
            val id = financeDao.insertCashShift(
                CashShiftEntity(
                    openedByUserId = verified.id,
                    openedByName = verified.fullName,
                    openingBalance = openingBalance,
                    expectedClosingBalance = openingBalance,
                    notes = notes
                )
            )
            logActivity(verified, "OPEN_SHIFT", "فتح وردية برصيد افتتاحي $openingBalance")
            id
        }
    }

    suspend fun addCashMovement(
        type: CashMovementType,
        amount: Double,
        reason: String,
        user: UserEntity
    ): Result<Unit> = runCatching {
        val verified = verifyActiveActor(user, AppPermission.VIEW_FINANCIALS)
        require(amount > 0) { "المبلغ غير صالح" }
        require(reason.isNotBlank()) { "السبب مطلوب" }
        db.withTransaction {
            val openShift = financeDao.getOpenShift() ?: throw IllegalStateException("لا توجد وردية مفتوحة")
            financeDao.insertCashMovement(
                CashMovementEntity(
                    shiftId = openShift.id,
                    type = type,
                    amount = amount,
                    reason = reason.trim(),
                    userId = verified.id,
                    userName = verified.fullName
                )
            )
            val newDeposits = if (type == CashMovementType.DEPOSIT) openShift.cashDeposits + amount else openShift.cashDeposits
            val newWithdrawals = if (type == CashMovementType.WITHDRAWAL) openShift.cashWithdrawals + amount else openShift.cashWithdrawals
            financeDao.updateCashShift(
                openShift.copy(
                    cashDeposits = newDeposits,
                    cashWithdrawals = newWithdrawals,
                    expectedClosingBalance = computeExpectedCash(
                        openShift.openingBalance, openShift.cashSales,
                        newDeposits, openShift.cashExpenses,
                        newWithdrawals, openShift.cashRefunds
                    )
                )
            )
            logActivity(verified, "CASH_MOVEMENT", "${type.name}: $amount ($reason)")
        }
    }

    suspend fun closeCashShift(actualBalance: Double, notes: String, user: UserEntity): Result<CashShiftEntity> = runCatching {
        val verified = verifyActiveActor(user, AppPermission.VIEW_FINANCIALS)
        require(actualBalance >= 0) { "الرصيد الفعلي غير صالح" }
        db.withTransaction {
            val openShift = financeDao.getOpenShift() ?: throw IllegalStateException("لا توجد وردية مفتوحة")
            val expected = computeExpectedCash(
                openShift.openingBalance, openShift.cashSales,
                openShift.cashDeposits, openShift.cashExpenses,
                openShift.cashWithdrawals, openShift.cashRefunds
            )
            val closed = openShift.copy(
                closedByUserId = verified.id,
                closedByName = verified.fullName,
                expectedClosingBalance = expected,
                actualClosingBalance = actualBalance,
                difference = actualBalance - expected,
                status = ShiftStatus.CLOSED,
                notes = notes.ifBlank { openShift.notes },
                closedAt = System.currentTimeMillis()
            )
            financeDao.updateCashShift(closed)
            logActivity(verified, "CLOSE_SHIFT", "إغلاق الوردية: المتوقع $expected، الفعلي $actualBalance")
            closed
        }
    }

    // Users & Auth & Employee Management
    suspend fun authenticateUserDetailed(username: String, password: String): AuthResult {
        val clean = username.trim()
        val user = financeDao.getUserByUsername(clean) ?: return AuthResult.InvalidCredentials
        if (!SecurityUtils.verifyPassword(password, user.passwordHash)) {
            logActivity(user, "LOGIN_FAILED", "محاولة دخول بكلمة مرور غير صحيحة")
            return AuthResult.InvalidCredentials
        }
        if (!user.isActive) {
            logActivity(user, "LOGIN_BLOCKED_DISABLED", "رفض تسجيل الدخول لحساب معطّل")
            return AuthResult.AccountDisabled
        }
        logActivity(user, "LOGIN_SUCCESS", "تسجيل دخول ناجح (${user.role.name})")
        return AuthResult.Success(user)
    }

    suspend fun authenticateUser(username: String, password: String): UserEntity? {
        return when (val res = authenticateUserDetailed(username, password)) {
            is AuthResult.Success -> res.user
            else -> null
        }
    }

    suspend fun recordLogout(user: UserEntity) {
        runCatching {
            val current = financeDao.getUserById(user.id) ?: user
            logActivity(current, "LOGOUT", "تسجيل خروج المستخدم ${current.username}")
        }
    }

    suspend fun saveUser(
        request: UserSaveRequest,
        actor: UserEntity
    ): Result<Long> = runCatching {
        val verifiedActor = verifyActiveActor(actor, AppPermission.USER_MANAGEMENT, AppPermission.EMPLOYEE_MANAGEMENT)
        val canManageUsers = verifiedActor.hasPermission(AppPermission.USER_MANAGEMENT)
        val existing = if (request.existingId > 0L) financeDao.getUserById(request.existingId) else null

        if (request.existingId > 0L && existing == null) {
            throw IllegalArgumentException("الحساب المطلوب تعديله غير موجود")
        }

        val cleanUsername = request.username.trim()
        val cleanFullName = request.fullName.trim()
        require(cleanFullName.isNotBlank()) { "الاسم الكامل مطلوب" }
        SecurityUtils.validateUsername(cleanUsername)?.let { throw IllegalArgumentException(it) }

        val duplicateUser = financeDao.getUserByUsername(cleanUsername)
        if (duplicateUser != null && duplicateUser.id != request.existingId) {
            throw IllegalArgumentException("اسم المستخدم مسجل مسبقاً")
        }

        val normalizedPermCsv = SecurityUtils.encodePermissions(
            if (request.role == UserRole.ADMIN) {
                SecurityUtils.ASSIGNABLE_PERMISSIONS.toSet()
            } else {
                SecurityUtils.decodePermissions(request.permissionsCsv)
            }
        )

        if (existing == null) {
            require(canManageUsers) { "إنشاء مستخدم جديد يتطلب صلاحية إدارة المستخدمين" }
        } else {
            val securityChanged = existing.username != cleanUsername ||
                existing.role != request.role ||
                SecurityUtils.decodePermissions(existing.permissionsCsv) != SecurityUtils.decodePermissions(normalizedPermCsv) ||
                existing.isActive != request.isActive ||
                !request.plainPassword.isNullOrBlank()
            if (securityChanged) {
                require(canManageUsers) { "تعديل بيانات الدخول أو الدور أو الصلاحيات يتطلب صلاحية إدارة المستخدمين" }
            }
            if (verifiedActor.id == existing.id) {
                if (!request.isActive) {
                    throw SecurityException("لا يمكنك تعطيل حسابك الشخصي أثناء تسجيل الدخول")
                }
                if (request.role != existing.role) {
                    throw SecurityException("لا يمكنك تغيير دورك الشخصي لمنع التصعيد أو فقدان الإدارة")
                }
                if (SecurityUtils.decodePermissions(existing.permissionsCsv) != SecurityUtils.decodePermissions(normalizedPermCsv)) {
                    throw SecurityException("لا يمكنك تعديل صلاحياتك الشخصية")
                }
            }
            val wasActiveAdmin = existing.role == UserRole.ADMIN && existing.isActive
            val willRemainActiveAdmin = request.role == UserRole.ADMIN && request.isActive
            if (wasActiveAdmin && !willRemainActiveAdmin && financeDao.countActiveAdmins() <= 1) {
                throw SecurityException("لا يمكن تعطيل أو تخفيض آخر حساب مدير نشط في النظام")
            }
        }

        val passwordInput = request.plainPassword?.trim().orEmpty()
        val hash = when {
            passwordInput.isNotEmpty() -> {
                SecurityUtils.validatePasswordStrength(passwordInput)?.let { throw IllegalArgumentException(it) }
                SecurityUtils.hashPassword(passwordInput)
            }
            existing != null -> existing.passwordHash
            else -> throw IllegalArgumentException("كلمة المرور مطلوبة للمستخدم الجديد")
        }

        val safeSalary = if (verifiedActor.hasPermission(AppPermission.VIEW_FINANCIALS) || verifiedActor.role == UserRole.ADMIN) {
            request.salary.coerceAtLeast(0.0)
        } else {
            existing?.salary ?: 0.0
        }

        val shouldBumpToken = existing != null && (
            passwordInput.isNotEmpty() ||
                existing.role != request.role ||
                SecurityUtils.decodePermissions(existing.permissionsCsv) != SecurityUtils.decodePermissions(normalizedPermCsv) ||
                existing.isActive != request.isActive ||
                existing.username != cleanUsername
            )

        val entity = UserEntity(
            id = existing?.id ?: 0L,
            username = cleanUsername,
            fullName = cleanFullName,
            passwordHash = hash,
            role = request.role,
            permissionsCsv = normalizedPermCsv,
            isActive = request.isActive,
            createdAt = existing?.createdAt ?: System.currentTimeMillis(),
            employeeTitle = request.employeeTitle.trim(),
            department = request.department.trim(),
            phone = request.phone.trim(),
            hireDate = request.hireDate.trim(),
            salary = safeSalary,
            notes = request.notes.trim(),
            tokenVersion = if (shouldBumpToken) (existing!!.tokenVersion + 1) else (existing?.tokenVersion ?: 1),
            updatedAt = System.currentTimeMillis()
        )

        val savedId = financeDao.insertUser(entity)
        val actionCode = when {
            existing == null -> "CREATE_USER"
            existing.isActive && !entity.isActive -> "DISABLE_USER"
            !existing.isActive && entity.isActive -> "ENABLE_USER"
            passwordInput.isNotEmpty() -> "PASSWORD_RESET"
            SecurityUtils.decodePermissions(existing.permissionsCsv) != SecurityUtils.decodePermissions(entity.permissionsCsv) || existing.role != entity.role -> "CHANGE_PERMISSIONS"
            else -> "UPDATE_USER"
        }
        logActivity(
            verifiedActor,
            actionCode,
            "حفظ المستخدم ${entity.username} | الدور: ${entity.role.name} | الوظيفة: ${entity.employeeTitle} | نشط: ${entity.isActive}"
        )
        savedId
    }

    // Legacy signature kept compatible
    suspend fun saveUser(
        existingId: Long,
        username: String,
        fullName: String,
        plainPassword: String?,
        role: UserRole,
        permissionsCsv: String,
        isActive: Boolean,
        actor: UserEntity
    ): Result<Long> {
        val existing = if (existingId > 0L) financeDao.getUserById(existingId) else null
        return saveUser(
            UserSaveRequest(
                existingId = existingId,
                username = username,
                fullName = fullName,
                plainPassword = plainPassword,
                role = role,
                permissionsCsv = permissionsCsv,
                isActive = isActive,
                employeeTitle = existing?.employeeTitle.orEmpty(),
                department = existing?.department.orEmpty(),
                phone = existing?.phone.orEmpty(),
                hireDate = existing?.hireDate.orEmpty(),
                salary = existing?.salary ?: 0.0,
                notes = existing?.notes.orEmpty()
            ),
            actor = actor
        )
    }

    suspend fun toggleUserActiveStatus(targetUserId: Long, isActive: Boolean, actor: UserEntity): Result<Unit> = runCatching {
        val verifiedActor = verifyActiveActor(actor, AppPermission.USER_MANAGEMENT)
        val target = financeDao.getUserById(targetUserId) ?: throw IllegalArgumentException("المستخدم غير موجود")
        if (verifiedActor.id == target.id && !isActive) {
            throw SecurityException("لا يمكنك تعطيل حسابك الشخصي")
        }
        if (target.role == UserRole.ADMIN && target.isActive && !isActive && financeDao.countActiveAdmins() <= 1) {
            throw SecurityException("لا يمكن تعطيل آخر حساب مدير نشط في النظام")
        }
        financeDao.insertUser(
            target.copy(
                isActive = isActive,
                tokenVersion = target.tokenVersion + 1,
                updatedAt = System.currentTimeMillis()
            )
        )
        logActivity(verifiedActor, if (isActive) "ENABLE_USER" else "DISABLE_USER", "${if (isActive) "تفعيل" else "تعطيل"} حساب ${target.username}")
    }

    suspend fun saveRolePermissionTemplates(rolePermissionsJson: String, actor: UserEntity): Result<Unit> = runCatching {
        val verified = verifyActiveActor(actor, AppPermission.USER_MANAGEMENT)
        require(verified.role == UserRole.ADMIN) { "تعديل صلاحيات الأدوار محصور بمدير النظام" }
        val current = financeDao.getSettings() ?: StoreSettingsEntity()
        financeDao.saveSettings(current.copy(rolePermissionsJson = rolePermissionsJson))
        logActivity(verified, "UPDATE_ROLE_TEMPLATES", "تحديث مصفوفة الصلاحيات الافتراضية للأدوار")
    }

    suspend fun updateSettings(settings: StoreSettingsEntity, actor: UserEntity): Result<Unit> = runCatching {
        val verified = verifyActiveActor(actor, AppPermission.SETTINGS)
        val current = financeDao.getSettings() ?: StoreSettingsEntity()
        financeDao.saveSettings(settings.copy(rolePermissionsJson = current.rolePermissionsJson))
        logActivity(verified, "UPDATE_SETTINGS", "تحديث إعدادات المتجر")
    }

    suspend fun updateAppearancePreferences(isDarkMode: Boolean, language: String, actor: UserEntity) {
        val verified = verifyActiveActor(actor)
        val current = financeDao.getSettings() ?: StoreSettingsEntity()
        financeDao.saveSettings(current.copy(isDarkMode = isDarkMode, language = language))
        logActivity(verified, "UPDATE_UI_PREFS", "تغيير اللغة/المظهر ($language / dark=$isDarkMode)")
    }

    // Backup & Restore
    suspend fun exportBackupJson(actor: UserEntity? = null): String {
        if (actor != null) {
            verifyActiveActor(actor, AppPermission.BACKUP_MANAGEMENT)
        }
        val payload = BackupPayload(
            categories = catalogDao.getAllCategoriesList(),
            products = catalogDao.getAllProductsList(),
            suppliers = tradeDao.getAllSuppliersList(),
            customers = tradeDao.getAllCustomersList(),
            expenses = financeDao.getAllExpensesList(),
            settings = financeDao.getSettings() ?: StoreSettingsEntity()
        )
        val json = BackupManager.serializeSnapshot(payload)
        val currentSettings = payload.settings.copy(lastBackupAt = System.currentTimeMillis())
        financeDao.saveSettings(currentSettings)
        if (actor != null) {
            logActivity(actor, "EXPORT_BACKUP", "تصدير نسخة احتياطية (${payload.products.size} منتج)")
        }
        return json
    }

    suspend fun restoreBackupJson(jsonText: String, actor: UserEntity, adminPassword: String): Result<Unit> = runCatching {
        val verified = verifyActiveActor(actor, AppPermission.BACKUP_MANAGEMENT)
        require(verified.role == UserRole.ADMIN) { "استعادة النسخة الاحتياطية محصورة بمدير النظام" }
        if (!SecurityUtils.verifyPassword(adminPassword, verified.passwordHash)) {
            logActivity(verified, "RESTORE_BACKUP_DENIED", "كلمة مرور غير صحيحة أثناء محاولة استعادة النسخة الاحتياطية")
            throw SecurityException("كلمة مرور المدير غير صحيحة")
        }
        val payload = BackupManager.parseAndVerifySnapshot(jsonText).getOrThrow()
        db.withTransaction {
            catalogDao.clearAllProducts()
            catalogDao.clearAllCategories()
            tradeDao.clearAllSuppliers()
            tradeDao.clearAllCustomers()
            financeDao.clearAllExpenses()

            catalogDao.insertCategories(payload.categories)
            catalogDao.insertProducts(payload.products)
            tradeDao.insertSuppliers(payload.suppliers)
            tradeDao.insertCustomers(payload.customers)
            financeDao.insertExpenses(payload.expenses)
            financeDao.saveSettings(payload.settings.copy(lastBackupAt = System.currentTimeMillis()))
            logActivity(verified, "RESTORE_BACKUP", "استعادة نسخة احتياطية (${payload.products.size} منتج)")
        }
    }

    suspend fun importProductsCsv(csvText: String, actor: UserEntity): Result<Int> = runCatching {
        val verified = verifyActiveActor(actor, AppPermission.ADD_PRODUCT)
        val lines = csvText.lines().filter { it.isNotBlank() }
        if (lines.size <= 1) return@runCatching 0
        val categories = catalogDao.getAllCategoriesList()
        val defaultCatId = categories.firstOrNull()?.id ?: 1L
        var imported = 0
        db.withTransaction {
            lines.drop(1).forEach { row ->
                val cols = row.split(",").map { it.trim().trim('"') }
                if (cols.size >= 10) {
                    val name = cols[1]
                    val barcode = cols[4]
                    val existing = catalogDao.getProductByBarcodeAny(barcode)
                    if (name.isNotBlank() && barcode.isNotBlank() && existing == null) {
                        val catId = categories.firstOrNull { it.nameAr == cols[5] || it.nameEn == cols[5] }?.id ?: defaultCatId
                        catalogDao.insertProduct(
                            ProductEntity(
                                name = name,
                                nameEn = cols[2],
                                sku = cols[3].ifBlank { "IMP-$imported" },
                                barcode = barcode,
                                categoryId = catId,
                                brand = cols[6],
                                purchasePrice = cols[7].toDoubleOrNull() ?: 0.0,
                                sellingPrice = cols[8].toDoubleOrNull() ?: 0.0,
                                quantity = cols[9].toIntOrNull() ?: 0,
                                minStock = cols.getOrNull(10)?.toIntOrNull() ?: 5
                            )
                        )
                        imported++
                    }
                }
            }
            logActivity(verified, "IMPORT_CSV", "استيراد $imported منتج من ملف CSV")
        }
        imported
    }

    private suspend fun logActivity(user: UserEntity, action: String, details: String) {
        financeDao.insertActivityLog(
            ActivityLogEntity(
                userId = user.id,
                userName = user.fullName,
                action = action,
                details = details
            )
        )
    }

    companion object {
        fun computeExpectedCash(
            opening: Double,
            cashSales: Double,
            deposits: Double,
            expenses: Double,
            withdrawals: Double,
            refunds: Double
        ): Double = opening + cashSales + deposits - expenses - withdrawals - refunds

        fun calculateAccounting(
            invoices: List<SaleInvoiceEntity>,
            saleItems: List<SaleItemEntity>,
            returns: List<ReturnRecordEntity>,
            expenses: List<ExpenseEntity>,
            customers: List<CustomerEntity>,
            products: List<ProductEntity>,
            fromEpochMs: Long? = null,
            toEpochMs: Long? = null
        ): AccountingSummary {
            val filteredInvoices = invoices.filter {
                (fromEpochMs == null || it.createdAt >= fromEpochMs) &&
                    (toEpochMs == null || it.createdAt <= toEpochMs)
            }
            val invoiceIds = filteredInvoices.map { it.id }.toSet()
            val filteredItems = saleItems.filter { it.invoiceId in invoiceIds }
            val filteredReturns = returns.filter {
                (fromEpochMs == null || it.createdAt >= fromEpochMs) &&
                    (toEpochMs == null || it.createdAt <= toEpochMs)
            }
            val filteredExpenses = expenses.filter {
                (fromEpochMs == null || it.expenseDate >= fromEpochMs) &&
                    (toEpochMs == null || it.expenseDate <= toEpochMs)
            }

            val grossSales = filteredInvoices.sumOf { it.subtotal }
            val totalDiscounts = filteredInvoices.sumOf { it.discount }
            val totalReturns = filteredReturns.sumOf { it.totalRefund }
            val netSales = grossSales - totalDiscounts - totalReturns
            val cogs = filteredItems.sumOf { (it.quantity - it.returnedQuantity).coerceAtLeast(0) * it.historicalCost }
            val grossProfit = netSales - cogs
            val operatingExpenses = filteredExpenses.sumOf { it.amount }
            val netProfit = grossProfit - operatingExpenses

            return AccountingSummary(
                grossSales = grossSales,
                totalDiscounts = totalDiscounts,
                totalReturns = totalReturns,
                netSales = netSales,
                cogs = cogs,
                grossProfit = grossProfit,
                operatingExpenses = operatingExpenses,
                netProfit = netProfit,
                totalReceivables = customers.sumOf { it.outstandingBalance },
                totalCashSales = filteredInvoices.sumOf { it.cashAmount },
                totalBankTransfers = filteredInvoices.sumOf { it.bankAmount },
                inventoryValuation = products.filter { !it.isArchived }.sumOf { it.quantity * it.purchasePrice }
            )
        }
    }
}
