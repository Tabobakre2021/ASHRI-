package com.example.data.repository

import androidx.room.withTransaction
import com.example.data.db.AshriDatabase
import com.example.data.entity.ActivityLogEntity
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

    suspend fun resetDemoData() {
        db.withTransaction {
            clearDemoRecordsOnly()
            DemoDataSeeder.seedDemoData(catalogDao, tradeDao, financeDao)
            val current = financeDao.getSettings() ?: StoreSettingsEntity()
            financeDao.saveSettings(current.copy(demoModeEnabled = true))
        }
    }

    suspend fun clearAllDemoAndStartFresh() {
        db.withTransaction {
            clearDemoRecordsOnly()
            val current = financeDao.getSettings() ?: StoreSettingsEntity()
            financeDao.saveSettings(current.copy(demoModeEnabled = false))
            DemoDataSeeder.ensureDefaultCategoriesAndAdmin(catalogDao, financeDao)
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
    suspend fun saveCategory(category: CategoryEntity): Result<Long> = runCatching {
        require(category.nameAr.isNotBlank()) { "اسم الفئة مطلوب" }
        catalogDao.insertCategory(category)
    }

    suspend fun toggleArchiveCategory(category: CategoryEntity) {
        catalogDao.updateCategory(category.copy(isArchived = !category.isArchived))
    }

    // Products
    suspend fun findProductByBarcode(barcode: String): ProductEntity? {
        return catalogDao.getActiveProductByBarcode(barcode.trim())
    }

    suspend fun saveProduct(product: ProductEntity, user: UserEntity): Result<Long> = runCatching {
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
                            userId = user.id,
                            userName = user.fullName
                        )
                    )
                }
                logActivity(user, "ADD_PRODUCT", "إضافة المنتج ${normalized.name} (${normalized.barcode})")
                newId
            } else {
                val old = catalogDao.getProductById(normalized.id)
                catalogDao.updateProduct(normalized)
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
                            userId = user.id,
                            userName = user.fullName
                        )
                    )
                }
                logActivity(user, "UPDATE_PRODUCT", "تحديث المنتج ${normalized.name}")
                normalized.id
            }
        }
    }

    suspend fun toggleArchiveProduct(product: ProductEntity, user: UserEntity) {
        catalogDao.updateProduct(product.copy(isArchived = !product.isArchived))
        logActivity(user, "ARCHIVE_PRODUCT", "${if (product.isArchived) "استعادة" else "أرشفة"} ${product.name}")
    }

    suspend fun adjustStock(
        productId: Long,
        newQuantity: Int,
        reason: String,
        user: UserEntity
    ): Result<Unit> = runCatching {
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
                    userId = user.id,
                    userName = user.fullName
                )
            )
            logActivity(user, "STOCK_ADJUSTMENT", "${prod.name}: ${prod.quantity} -> $newQuantity ($reason)")
        }
    }

    // POS Atomic Checkout
    suspend fun completeSale(request: CheckoutRequest): Result<SaleInvoiceEntity> = runCatching {
        require(request.lines.isNotEmpty()) { "السلة فارغة" }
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
                cashierId = request.cashier.id,
                cashierName = request.cashier.fullName,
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
                        userId = request.cashier.id,
                        userName = request.cashier.fullName
                    )
                )
                SaleItemEntity(
                    invoiceId = invoiceId,
                    productId = prod.id,
                    productName = prod.name,
                    sku = prod.sku,
                    quantity = line.quantity,
                    unitPrice = prod.sellingPrice,
                    historicalCost = prod.purchasePrice, // Preserves historical COGS!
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

            // Update active open cash shift (do NOT count bank transfer as physical cash!)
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

            logActivity(request.cashier, "SALE_CHECKOUT", "فاتورة $invoiceNumber بقيمة $totalAmount")
            savedInvoice
        }
    }

    // Purchases & Suppliers
    suspend fun saveSupplier(supplier: SupplierEntity): Result<Long> = runCatching {
        require(supplier.name.isNotBlank()) { "اسم المورد مطلوب" }
        tradeDao.insertSupplier(supplier)
    }

    suspend fun confirmPurchase(
        supplierId: Long,
        invoiceNumber: String,
        lines: List<PurchaseLineRequest>,
        paidAmount: Double,
        notes: String,
        user: UserEntity
    ): Result<Long> = runCatching {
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
                    userId = user.id,
                    userName = user.fullName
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
                        userId = user.id,
                        userName = user.fullName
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
            logActivity(user, "PURCHASE", "تأكيد شراء $invoiceNumber من ${supplier.name} بقيمة $total")
            purchaseId
        }
    }

    // Customers
    suspend fun saveCustomer(customer: CustomerEntity): Result<Long> = runCatching {
        require(customer.name.isNotBlank()) { "اسم العميل مطلوب" }
        tradeDao.insertCustomer(customer)
    }

    suspend fun settleCustomerBalance(customerId: Long, payment: Double, user: UserEntity): Result<Unit> = runCatching {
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
            logActivity(user, "CUSTOMER_PAYMENT", "تحصيل $payment من ${cust.name}")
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
                                userId = user.id,
                                userName = user.fullName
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

            // Update original invoice status without ever deleting it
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
                        userId = user.id,
                        userName = user.fullName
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
                userId = user.id,
                userName = user.fullName
            )
            val retId = tradeDao.insertReturnRecord(record)
            tradeDao.insertReturnItems(returnItems.map { it.copy(returnId = retId) })
            logActivity(user, "RETURN", "مرتجع $returnNumber للفاتورة ${invoice.invoiceNumber} بقيمة $totalRefund")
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
        require(amount > 0) { "قيمة المصروف يجب أن تكون أكبر من صفر" }
        require(description.isNotBlank()) { "وصف المصروف مطلوب" }
        db.withTransaction {
            val id = financeDao.insertExpense(
                ExpenseEntity(
                    category = category,
                    amount = amount,
                    description = description.trim(),
                    paidFromCashDrawer = paidFromCashDrawer,
                    userId = user.id,
                    userName = user.fullName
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
            logActivity(user, "ADD_EXPENSE", "مصروف $category بقيمة $amount: $description")
            id
        }
    }

    // Cash Register Shifts
    suspend fun openCashShift(openingBalance: Double, notes: String, user: UserEntity): Result<Long> = runCatching {
        require(openingBalance >= 0) { "الرصيد الافتتاحي غير صالح" }
        db.withTransaction {
            val currentOpen = financeDao.getOpenShift()
            if (currentOpen != null) throw IllegalStateException("توجد وردية مفتوحة بالفعل")
            val id = financeDao.insertCashShift(
                CashShiftEntity(
                    openedByUserId = user.id,
                    openedByName = user.fullName,
                    openingBalance = openingBalance,
                    expectedClosingBalance = openingBalance,
                    notes = notes
                )
            )
            logActivity(user, "OPEN_SHIFT", "فتح وردية برصيد افتتاحي $openingBalance")
            id
        }
    }

    suspend fun addCashMovement(
        type: CashMovementType,
        amount: Double,
        reason: String,
        user: UserEntity
    ): Result<Unit> = runCatching {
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
                    userId = user.id,
                    userName = user.fullName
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
            logActivity(user, "CASH_MOVEMENT", "${type.name}: $amount ($reason)")
        }
    }

    suspend fun closeCashShift(actualBalance: Double, notes: String, user: UserEntity): Result<CashShiftEntity> = runCatching {
        require(actualBalance >= 0) { "الرصيد الفعلي غير صالح" }
        db.withTransaction {
            val openShift = financeDao.getOpenShift() ?: throw IllegalStateException("لا توجد وردية مفتوحة")
            val expected = computeExpectedCash(
                openShift.openingBalance, openShift.cashSales,
                openShift.cashDeposits, openShift.cashExpenses,
                openShift.cashWithdrawals, openShift.cashRefunds
            )
            val closed = openShift.copy(
                closedByUserId = user.id,
                closedByName = user.fullName,
                expectedClosingBalance = expected,
                actualClosingBalance = actualBalance,
                difference = actualBalance - expected,
                status = ShiftStatus.CLOSED,
                notes = notes.ifBlank { openShift.notes },
                closedAt = System.currentTimeMillis()
            )
            financeDao.updateCashShift(closed)
            logActivity(user, "CLOSE_SHIFT", "إغلاق الوردية: المتوقع $expected، الفعلي $actualBalance")
            closed
        }
    }

    // Users & Settings
    suspend fun authenticateUser(username: String, password: String): UserEntity? {
        val user = financeDao.getUserByUsername(username.trim()) ?: return null
        if (!user.isActive) return null
        return if (SecurityUtils.verifyPassword(password, user.passwordHash)) user else null
    }

    suspend fun saveUser(
        existingId: Long,
        username: String,
        fullName: String,
        plainPassword: String?,
        role: UserRole,
        permissionsCsv: String,
        isActive: Boolean,
        actor: UserEntity
    ): Result<Long> = runCatching {
        require(username.isNotBlank() && fullName.isNotBlank()) { "اسم المستخدم والاسم الكامل مطلوبان" }
        val existing = financeDao.getUserById(existingId)
        val hash = when {
            !plainPassword.isNullOrBlank() -> SecurityUtils.hashPassword(plainPassword)
            existing != null -> existing.passwordHash
            else -> throw IllegalArgumentException("كلمة المرور مطلوبة للمستخدم الجديد")
        }
        val entity = UserEntity(
            id = existingId,
            username = username.trim(),
            fullName = fullName.trim(),
            passwordHash = hash,
            role = role,
            permissionsCsv = permissionsCsv,
            isActive = isActive
        )
        val id = financeDao.insertUser(entity)
        logActivity(actor, "USER_SAVE", "حفظ بيانات المستخدم ${entity.username} (${entity.role.name})")
        id
    }

    suspend fun updateSettings(settings: StoreSettingsEntity, actor: UserEntity) {
        financeDao.saveSettings(settings)
        logActivity(actor, "UPDATE_SETTINGS", "تحديث إعدادات المتجر")
    }

    // Backup & Restore
    suspend fun exportBackupJson(): String {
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
        return json
    }

    suspend fun restoreBackupJson(jsonText: String, actor: UserEntity): Result<Unit> = runCatching {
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
            logActivity(actor, "RESTORE_BACKUP", "استعادة نسخة احتياطية (${payload.products.size} منتج)")
        }
    }

    suspend fun importProductsCsv(csvText: String, actor: UserEntity): Result<Int> = runCatching {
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
            logActivity(actor, "IMPORT_CSV", "استيراد $imported منتج من ملف CSV")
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
