package com.example.data.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.TypeConverter

enum class PaymentMethod {
    CASH,
    BANK_TRANSFER,
    MIXED,
    CREDIT
}

enum class InvoiceStatus {
    COMPLETED,
    PARTIAL_RETURN,
    RETURNED
}

enum class MovementType {
    INITIAL,
    SALE,
    PURCHASE,
    RETURN,
    ADJUSTMENT
}

enum class RefundMethod {
    CASH,
    STORE_CREDIT,
    EXCHANGE
}

enum class ExpenseCategory {
    RENT,
    ELECTRICITY,
    WATER,
    SALARIES,
    TRANSPORTATION,
    MAINTENANCE,
    OTHER
}

enum class ShiftStatus {
    OPEN,
    CLOSED
}

enum class CashMovementType {
    DEPOSIT,
    WITHDRAWAL
}

enum class UserRole {
    ADMIN,
    MANAGER,
    CASHIER,
    ACCOUNTANT,
    EMPLOYEE
}

enum class AppPermission {
    // Granular RBAC permissions
    VIEW_DASHBOARD,
    VIEW_SALES,
    CREATE_INVOICE,
    EDIT_INVOICE,
    CANCEL_INVOICE,
    VIEW_INVENTORY,
    ADD_PRODUCT,
    EDIT_PRODUCT,
    VIEW_REPORTS,
    VIEW_FINANCIALS,
    VIEW_PROFIT_LOSS,
    USER_MANAGEMENT,
    EMPLOYEE_MANAGEMENT,
    SETTINGS,
    BACKUP_MANAGEMENT,
    DATA_WIPE,
    // Legacy compatibility tokens (kept so existing DB rows deserialize cleanly)
    SALES,
    PRODUCTS,
    INVENTORY,
    PURCHASES,
    EXPENSES,
    REPORTS,
    PROFIT_VISIBILITY
}

enum class PrinterFormat {
    THERMAL_58MM,
    THERMAL_80MM,
    A4
}

class AshriTypeConverters {
    @TypeConverter fun fromPaymentMethod(v: PaymentMethod): String = v.name
    @TypeConverter fun toPaymentMethod(v: String): PaymentMethod = PaymentMethod.valueOf(v)

    @TypeConverter fun fromInvoiceStatus(v: InvoiceStatus): String = v.name
    @TypeConverter fun toInvoiceStatus(v: String): InvoiceStatus = InvoiceStatus.valueOf(v)

    @TypeConverter fun fromMovementType(v: MovementType): String = v.name
    @TypeConverter fun toMovementType(v: String): MovementType = MovementType.valueOf(v)

    @TypeConverter fun fromRefundMethod(v: RefundMethod): String = v.name
    @TypeConverter fun toRefundMethod(v: String): RefundMethod = RefundMethod.valueOf(v)

    @TypeConverter fun fromExpenseCategory(v: ExpenseCategory): String = v.name
    @TypeConverter fun toExpenseCategory(v: String): ExpenseCategory = ExpenseCategory.valueOf(v)

    @TypeConverter fun fromShiftStatus(v: ShiftStatus): String = v.name
    @TypeConverter fun toShiftStatus(v: String): ShiftStatus = ShiftStatus.valueOf(v)

    @TypeConverter fun fromCashMovementType(v: CashMovementType): String = v.name
    @TypeConverter fun toCashMovementType(v: String): CashMovementType = CashMovementType.valueOf(v)

    @TypeConverter fun fromUserRole(v: UserRole): String = v.name
    @TypeConverter fun toUserRole(v: String): UserRole = UserRole.valueOf(v)

    @TypeConverter fun fromPrinterFormat(v: PrinterFormat): String = v.name
    @TypeConverter fun toPrinterFormat(v: String): PrinterFormat = PrinterFormat.valueOf(v)
}

@Entity(tableName = "categories")
data class CategoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val nameAr: String,
    val nameEn: String,
    val iconKey: String = "spa",
    val isArchived: Boolean = false,
    val isDemo: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "products",
    indices = [
        Index(value = ["barcode"], unique = true),
        Index(value = ["sku"]),
        Index(value = ["categoryId"])
    ]
)
data class ProductEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val nameEn: String = "",
    val sku: String,
    val barcode: String,
    val categoryId: Long,
    val brand: String,
    val purchasePrice: Double,
    val sellingPrice: Double,
    val quantity: Int,
    val minStock: Int = 5,
    val expirationDate: Long? = null,
    val description: String = "",
    val imageUri: String = "",
    val isArchived: Boolean = false,
    val isDemo: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "suppliers")
data class SupplierEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val phone: String,
    val address: String = "",
    val notes: String = "",
    val totalSupplied: Double = 0.0,
    val balanceDue: Double = 0.0,
    val isDemo: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "customers")
data class CustomerEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val phone: String,
    val address: String = "",
    val totalPurchases: Double = 0.0,
    val outstandingBalance: Double = 0.0,
    val storeCredit: Double = 0.0,
    val isDemo: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "sale_invoices",
    indices = [Index(value = ["invoiceNumber"], unique = true)]
)
data class SaleInvoiceEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val invoiceNumber: String,
    val customerId: Long? = null,
    val customerName: String = "عميل نقدي",
    val cashierId: Long,
    val cashierName: String,
    val subtotal: Double,
    val discount: Double = 0.0,
    val totalAmount: Double,
    val paidAmount: Double,
    val remainingBalance: Double = 0.0,
    val cashAmount: Double = 0.0,
    val bankAmount: Double = 0.0,
    val changeGiven: Double = 0.0,
    val paymentMethod: PaymentMethod,
    val isCreditSale: Boolean = false,
    val status: InvoiceStatus = InvoiceStatus.COMPLETED,
    val notes: String = "",
    val isDemo: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "sale_items",
    indices = [Index(value = ["invoiceId"]), Index(value = ["productId"])]
)
data class SaleItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val invoiceId: Long,
    val productId: Long,
    val productName: String,
    val sku: String,
    val quantity: Int,
    val returnedQuantity: Int = 0,
    val unitPrice: Double,
    val historicalCost: Double,
    val discount: Double = 0.0,
    val lineTotal: Double
)

@Entity(
    tableName = "purchase_invoices",
    indices = [Index(value = ["invoiceNumber"], unique = true)]
)
data class PurchaseInvoiceEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val invoiceNumber: String,
    val supplierId: Long,
    val supplierName: String,
    val totalAmount: Double,
    val paidAmount: Double,
    val remainingBalance: Double,
    val notes: String = "",
    val userId: Long,
    val userName: String,
    val isDemo: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "purchase_items",
    indices = [Index(value = ["purchaseId"]), Index(value = ["productId"])]
)
data class PurchaseItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val purchaseId: Long,
    val productId: Long,
    val productName: String,
    val quantity: Int,
    val unitCost: Double,
    val lineTotal: Double
)

@Entity(
    tableName = "stock_movements",
    indices = [Index(value = ["productId"]), Index(value = ["createdAt"])]
)
data class StockMovementEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val productId: Long,
    val productName: String,
    val movementType: MovementType,
    val quantityDelta: Int,
    val previousQty: Int,
    val newQty: Int,
    val reason: String,
    val referenceId: String = "",
    val userId: Long,
    val userName: String,
    val isDemo: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "return_records",
    indices = [Index(value = ["originalInvoiceId"])]
)
data class ReturnRecordEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val returnNumber: String,
    val originalInvoiceId: Long,
    val originalInvoiceNumber: String,
    val customerId: Long? = null,
    val customerName: String = "",
    val refundMethod: RefundMethod,
    val totalRefund: Double,
    val reason: String,
    val restockAccepted: Boolean,
    val exchangeProductId: Long? = null,
    val exchangeProductName: String? = null,
    val exchangeDifference: Double = 0.0,
    val userId: Long,
    val userName: String,
    val isDemo: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "return_items",
    indices = [Index(value = ["returnId"])]
)
data class ReturnItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val returnId: Long,
    val saleItemId: Long,
    val productId: Long,
    val productName: String,
    val quantity: Int,
    val unitRefund: Double,
    val historicalCost: Double,
    val restocked: Boolean
)

@Entity(tableName = "expenses")
data class ExpenseEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val category: ExpenseCategory,
    val amount: Double,
    val description: String,
    val paidFromCashDrawer: Boolean = true,
    val expenseDate: Long = System.currentTimeMillis(),
    val userId: Long,
    val userName: String,
    val isDemo: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "cash_shifts")
data class CashShiftEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val openedByUserId: Long,
    val openedByName: String,
    val closedByUserId: Long? = null,
    val closedByName: String? = null,
    val openingBalance: Double,
    val cashSales: Double = 0.0,
    val bankTransfers: Double = 0.0,
    val cashExpenses: Double = 0.0,
    val cashDeposits: Double = 0.0,
    val cashWithdrawals: Double = 0.0,
    val cashRefunds: Double = 0.0,
    val expectedClosingBalance: Double = openingBalance,
    val actualClosingBalance: Double? = null,
    val difference: Double = 0.0,
    val status: ShiftStatus = ShiftStatus.OPEN,
    val notes: String = "",
    val isDemo: Boolean = false,
    val openedAt: Long = System.currentTimeMillis(),
    val closedAt: Long? = null
)

@Entity(
    tableName = "cash_movements",
    indices = [Index(value = ["shiftId"])]
)
data class CashMovementEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val shiftId: Long,
    val type: CashMovementType,
    val amount: Double,
    val reason: String,
    val userId: Long,
    val userName: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "users",
    indices = [Index(value = ["username"], unique = true)]
)
data class UserEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val username: String,
    val fullName: String,
    val passwordHash: String,
    val role: UserRole,
    val permissionsCsv: String,
    val isActive: Boolean = true,
    val createdAt: Long = System.currentTimeMillis(),
    @ColumnInfo(defaultValue = "") val employeeTitle: String = "",
    @ColumnInfo(defaultValue = "") val department: String = "",
    @ColumnInfo(defaultValue = "") val phone: String = "",
    @ColumnInfo(defaultValue = "") val hireDate: String = "",
    @ColumnInfo(defaultValue = "0.0") val salary: Double = 0.0,
    @ColumnInfo(defaultValue = "") val notes: String = "",
    @ColumnInfo(defaultValue = "1") val tokenVersion: Int = 1,
    @ColumnInfo(defaultValue = "0") val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "activity_logs")
data class ActivityLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val userId: Long,
    val userName: String,
    val action: String,
    val details: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "store_settings")
data class StoreSettingsEntity(
    @PrimaryKey val id: Int = 1,
    val storeNameAr: String = "أشري بوتيك",
    val storeNameEn: String = "ASHRI BOUTIQUE",
    val address: String = "الخرطوم - شارع المشتل، مجمع الياسمين التجاري",
    val phone: String = "+249 91 234 5678",
    val currencyCode: String = "SDG",
    val dateFormat: String = "dd/MM/yyyy",
    val language: String = "ar",
    val isDarkMode: Boolean = false,
    val printerFormat: PrinterFormat = PrinterFormat.THERMAL_80MM,
    val receiptFooter: String = "شكراً لتسوقكم من أشري بوتيك - جمالكم يستحق الأفضل",
    val barcodePrefix: String = "ASH",
    val allowNegativeStock: Boolean = false,
    val autoBackupEnabled: Boolean = true,
    val lastBackupAt: Long? = null,
    val demoModeEnabled: Boolean = true,
    @ColumnInfo(defaultValue = "") val rolePermissionsJson: String = ""
)
