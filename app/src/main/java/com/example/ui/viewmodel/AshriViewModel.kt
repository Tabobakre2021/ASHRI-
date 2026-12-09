package com.example.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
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
import com.example.data.entity.PaymentMethod
import com.example.data.entity.ProductEntity
import com.example.data.entity.PurchaseInvoiceEntity
import com.example.data.entity.PurchaseItemEntity
import com.example.data.entity.RefundMethod
import com.example.data.entity.ReturnRecordEntity
import com.example.data.entity.SaleInvoiceEntity
import com.example.data.entity.SaleItemEntity
import com.example.data.entity.StockMovementEntity
import com.example.data.entity.StoreSettingsEntity
import com.example.data.entity.SupplierEntity
import com.example.data.entity.UserEntity
import com.example.data.entity.UserRole
import com.example.data.repository.AshriRepository
import com.example.data.repository.CartLineRequest
import com.example.data.repository.CheckoutRequest
import com.example.data.repository.PurchaseLineRequest
import com.example.data.repository.ReturnLineRequest
import com.example.data.repository.SecurityUtils.hasPermission
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class AppDestination {
    DASHBOARD,
    POS,
    PRODUCTS,
    INVENTORY,
    CATEGORIES,
    PURCHASES,
    SUPPLIERS,
    CUSTOMERS,
    RETURNS,
    EXPENSES,
    CASH_REGISTER,
    REPORTS,
    USERS,
    SETTINGS
}

data class CartItemUi(
    val product: ProductEntity,
    val quantity: Int,
    val lineDiscount: Double = 0.0
) {
    val lineTotal: Double get() = ((product.sellingPrice * quantity) - lineDiscount).coerceAtLeast(0.0)
}

data class NotificationItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val isWarning: Boolean = true
)

data class ToastMessage(
    val text: String,
    val isError: Boolean = false
)

class AshriViewModel(application: Application) : AndroidViewModel(application) {
    private val db = AshriDatabase.getInstance(application)
    val repository = AshriRepository(db)

    val categories: StateFlow<List<CategoryEntity>> = repository.categories
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val products: StateFlow<List<ProductEntity>> = repository.products
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val stockMovements: StateFlow<List<StockMovementEntity>> = repository.stockMovements
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val suppliers: StateFlow<List<SupplierEntity>> = repository.suppliers
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val customers: StateFlow<List<CustomerEntity>> = repository.customers
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val saleInvoices: StateFlow<List<SaleInvoiceEntity>> = repository.saleInvoices
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val saleItems: StateFlow<List<SaleItemEntity>> = repository.saleItems
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val purchaseInvoices: StateFlow<List<PurchaseInvoiceEntity>> = repository.purchaseInvoices
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val purchaseItems: StateFlow<List<PurchaseItemEntity>> = repository.purchaseItems
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val returnRecords: StateFlow<List<ReturnRecordEntity>> = repository.returnRecords
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val expenses: StateFlow<List<ExpenseEntity>> = repository.expenses
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val cashShifts: StateFlow<List<CashShiftEntity>> = repository.cashShifts
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val openShift: StateFlow<CashShiftEntity?> = repository.openShift
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
    val cashMovements: StateFlow<List<CashMovementEntity>> = repository.cashMovements
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val users: StateFlow<List<UserEntity>> = repository.users
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val activityLogs: StateFlow<List<ActivityLogEntity>> = repository.activityLogs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val settings: StateFlow<StoreSettingsEntity> = repository.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), StoreSettingsEntity())

    private val _currentDestination = MutableStateFlow(AppDestination.DASHBOARD)
    val currentDestination: StateFlow<AppDestination> = _currentDestination.asStateFlow()

    private val _globalSearchQuery = MutableStateFlow("")
    val globalSearchQuery: StateFlow<String> = _globalSearchQuery.asStateFlow()

    private val _activeUser = MutableStateFlow<UserEntity?>(null)
    val activeUser: StateFlow<UserEntity?> = _activeUser.asStateFlow()

    private val _cart = MutableStateFlow<List<CartItemUi>>(emptyList())
    val cart: StateFlow<List<CartItemUi>> = _cart.asStateFlow()

    private val _unknownBarcodePrompt = MutableStateFlow<String?>(null)
    val unknownBarcodePrompt: StateFlow<String?> = _unknownBarcodePrompt.asStateFlow()

    private val _completedInvoiceDialog = MutableStateFlow<Pair<SaleInvoiceEntity, List<SaleItemEntity>>?>(null)
    val completedInvoiceDialog: StateFlow<Pair<SaleInvoiceEntity, List<SaleItemEntity>>?> = _completedInvoiceDialog.asStateFlow()

    private val _toast = MutableStateFlow<ToastMessage?>(null)
    val toast: StateFlow<ToastMessage?> = _toast.asStateFlow()

    val notifications: StateFlow<List<NotificationItem>> = combine(products, openShift) { prodList, shift ->
        val alerts = mutableListOf<NotificationItem>()
        val now = System.currentTimeMillis()
        val thirtyDays = 30L * 86_400_000L
        prodList.filter { !it.isArchived }.forEach { p ->
            when {
                p.quantity <= 0 -> alerts += NotificationItem("oos_${p.id}", p.name, "نفد من المخزون (0)", isWarning = true)
                p.quantity <= p.minStock -> alerts += NotificationItem("low_${p.id}", p.name, "مخزون منخفض (${p.quantity}/${p.minStock})", isWarning = true)
            }
            val exp = p.expirationDate
            if (exp != null && exp - now <= thirtyDays) {
                alerts += NotificationItem("exp_${p.id}", p.name, "قارب على الانتهاء", isWarning = true)
            }
        }
        if (shift == null) {
            alerts += NotificationItem("no_shift", "الخزينة", "لا توجد وردية مفتوحة حالياً", isWarning = false)
        }
        alerts
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        viewModelScope.launch {
            repository.initializeDatabaseIfEmpty()
            users.collect { list ->
                if (_activeUser.value == null && list.isNotEmpty()) {
                    _activeUser.value = list.first()
                } else if (_activeUser.value != null) {
                    _activeUser.value = list.firstOrNull { it.id == _activeUser.value?.id } ?: list.firstOrNull()
                }
            }
        }
    }

    fun navigate(destination: AppDestination) {
        _currentDestination.value = destination
    }

    fun updateGlobalSearch(query: String) {
        _globalSearchQuery.value = query
    }

    fun hasPermission(permission: AppPermission): Boolean {
        return _activeUser.value?.hasPermission(permission) ?: true
    }

    fun showToast(message: String, isError: Boolean = false) {
        viewModelScope.launch {
            _toast.value = ToastMessage(message, isError)
            delay(2800)
            if (_toast.value?.text == message) _toast.value = null
        }
    }

    fun toggleDarkMode() {
        val current = settings.value
        val actor = _activeUser.value ?: return
        viewModelScope.launch {
            repository.updateSettings(current.copy(isDarkMode = !current.isDarkMode), actor)
        }
    }

    fun toggleLanguage() {
        val current = settings.value
        val actor = _activeUser.value ?: return
        val nextLang = if (current.language == "ar") "en" else "ar"
        viewModelScope.launch {
            repository.updateSettings(current.copy(language = nextLang), actor)
        }
    }

    // Barcode & POS Cart
    fun handleBarcodeScan(rawCode: String) {
        val code = rawCode.trim().replace("\r", "").replace("\n", "")
        if (code.isBlank()) return
        viewModelScope.launch {
            val product = repository.findProductByBarcode(code)
            if (product != null) {
                addToCart(product)
                showToast("✓ ${product.name}")
            } else {
                _unknownBarcodePrompt.value = code
                showToast("الباركود غير مسجل: $code", isError = true)
            }
        }
    }

    fun dismissUnknownBarcode() {
        _unknownBarcodePrompt.value = null
    }

    fun addToCart(product: ProductEntity) {
        val allowNegative = settings.value.allowNegativeStock
        val current = _cart.value.toMutableList()
        val idx = current.indexOfFirst { it.product.id == product.id }
        if (idx >= 0) {
            val existing = current[idx]
            if (!allowNegative && existing.quantity + 1 > product.quantity) {
                showToast("الكمية المطلوبة تتجاوز المخزون المتاح (${product.quantity})", isError = true)
                return
            }
            current[idx] = existing.copy(quantity = existing.quantity + 1)
        } else {
            if (!allowNegative && product.quantity <= 0) {
                showToast("المنتج غير متوفر بالمخزون حالياً", isError = true)
                return
            }
            current += CartItemUi(product = product, quantity = 1)
        }
        _cart.value = current
    }

    fun updateCartQty(productId: Long, newQty: Int) {
        if (newQty <= 0) {
            removeFromCart(productId)
            return
        }
        val allowNegative = settings.value.allowNegativeStock
        _cart.value = _cart.value.map { item ->
            if (item.product.id == productId) {
                if (!allowNegative && newQty > item.product.quantity) {
                    showToast("الحد الأقصى المتاح: ${item.product.quantity}", isError = true)
                    item
                } else {
                    item.copy(quantity = newQty)
                }
            } else item
        }
    }

    fun updateCartLineDiscount(productId: Long, discount: Double) {
        _cart.value = _cart.value.map {
            if (it.product.id == productId) it.copy(lineDiscount = discount.coerceAtLeast(0.0)) else it
        }
    }

    fun removeFromCart(productId: Long) {
        _cart.value = _cart.value.filterNot { it.product.id == productId }
    }

    fun clearCart() {
        _cart.value = emptyList()
    }

    fun checkout(
        customerId: Long?,
        invoiceDiscount: Double,
        paymentMethod: PaymentMethod,
        cashAmount: Double,
        bankAmount: Double,
        isCreditSale: Boolean,
        notes: String
    ) {
        val cashier = _activeUser.value ?: return
        val lines = _cart.value.map { CartLineRequest(it.product.id, it.quantity, it.lineDiscount) }
        viewModelScope.launch {
            val res = repository.completeSale(
                CheckoutRequest(
                    lines = lines,
                    customerId = customerId,
                    invoiceDiscount = invoiceDiscount,
                    paymentMethod = paymentMethod,
                    cashAmount = cashAmount,
                    bankAmount = bankAmount,
                    isCreditSale = isCreditSale,
                    notes = notes,
                    cashier = cashier
                )
            )
            res.onSuccess { inv ->
                _cart.value = emptyList()
                val savedItems = saleItems.value.filter { it.invoiceId == inv.id }
                _completedInvoiceDialog.value = inv to savedItems
                showToast("تم إصدار الفاتورة ${inv.invoiceNumber}")
            }.onFailure { err ->
                showToast(err.message ?: "خطأ في إتمام البيع", isError = true)
            }
        }
    }

    fun dismissCompletedInvoice() {
        _completedInvoiceDialog.value = null
    }

    fun openInvoicePreview(invoice: SaleInvoiceEntity) {
        val items = saleItems.value.filter { it.invoiceId == invoice.id }
        _completedInvoiceDialog.value = invoice to items
    }

    // CRUD & Ops Actions
    fun saveProduct(product: ProductEntity, onSuccess: () -> Unit = {}) {
        val actor = _activeUser.value ?: return
        viewModelScope.launch {
            repository.saveProduct(product, actor)
                .onSuccess {
                    showToast("تم حفظ المنتج بنجاح")
                    onSuccess()
                }
                .onFailure { showToast(it.message ?: "تعذر حفظ المنتج", isError = true) }
        }
    }

    fun toggleArchiveProduct(product: ProductEntity) {
        val actor = _activeUser.value ?: return
        viewModelScope.launch {
            repository.toggleArchiveProduct(product, actor)
            showToast(if (product.isArchived) "تمت الاستعادة" else "تمت الأرشفة")
        }
    }

    fun adjustStock(productId: Long, newQty: Int, reason: String, onSuccess: () -> Unit = {}) {
        val actor = _activeUser.value ?: return
        viewModelScope.launch {
            repository.adjustStock(productId, newQty, reason, actor)
                .onSuccess {
                    showToast("تم تحديث المخزون وتسجيل الحركة")
                    onSuccess()
                }
                .onFailure { showToast(it.message ?: "خطأ", isError = true) }
        }
    }

    fun saveCategory(category: CategoryEntity, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            repository.saveCategory(category)
                .onSuccess {
                    showToast("تم حفظ الفئة")
                    onSuccess()
                }
                .onFailure { showToast(it.message ?: "خطأ", isError = true) }
        }
    }

    fun toggleArchiveCategory(category: CategoryEntity) {
        viewModelScope.launch { repository.toggleArchiveCategory(category) }
    }

    fun saveSupplier(supplier: SupplierEntity, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            repository.saveSupplier(supplier)
                .onSuccess { showToast("تم حفظ المورد"); onSuccess() }
                .onFailure { showToast(it.message ?: "خطأ", isError = true) }
        }
    }

    fun confirmPurchase(
        supplierId: Long,
        invoiceNumber: String,
        lines: List<PurchaseLineRequest>,
        paidAmount: Double,
        notes: String,
        onSuccess: () -> Unit = {}
    ) {
        val actor = _activeUser.value ?: return
        viewModelScope.launch {
            repository.confirmPurchase(supplierId, invoiceNumber, lines, paidAmount, notes, actor)
                .onSuccess { showToast("تم تأكيد الشراء وتحديث المخزون"); onSuccess() }
                .onFailure { showToast(it.message ?: "خطأ", isError = true) }
        }
    }

    fun saveCustomer(customer: CustomerEntity, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            repository.saveCustomer(customer)
                .onSuccess { showToast("تم حفظ العميل"); onSuccess() }
                .onFailure { showToast(it.message ?: "خطأ", isError = true) }
        }
    }

    fun settleCustomerBalance(customerId: Long, amount: Double, onSuccess: () -> Unit = {}) {
        val actor = _activeUser.value ?: return
        viewModelScope.launch {
            repository.settleCustomerBalance(customerId, amount, actor)
                .onSuccess { showToast("تم تحصيل الدفعة"); onSuccess() }
                .onFailure { showToast(it.message ?: "خطأ", isError = true) }
        }
    }

    fun processReturn(
        invoiceId: Long,
        lines: List<ReturnLineRequest>,
        reason: String,
        refundMethod: RefundMethod,
        restockAccepted: Boolean,
        exchangeProductId: Long? = null,
        onSuccess: (ReturnRecordEntity) -> Unit = {}
    ) {
        val actor = _activeUser.value ?: return
        viewModelScope.launch {
            repository.processReturn(invoiceId, lines, reason, refundMethod, restockAccepted, exchangeProductId, actor)
                .onSuccess { rec ->
                    showToast("تم تسجيل المرتجع ${rec.returnNumber}")
                    onSuccess(rec)
                }
                .onFailure { showToast(it.message ?: "خطأ في المرتجع", isError = true) }
        }
    }

    fun addExpense(
        category: ExpenseCategory,
        amount: Double,
        description: String,
        paidFromCashDrawer: Boolean,
        onSuccess: () -> Unit = {}
    ) {
        val actor = _activeUser.value ?: return
        viewModelScope.launch {
            repository.addExpense(category, amount, description, paidFromCashDrawer, actor)
                .onSuccess { showToast("تم تسجيل المصروف"); onSuccess() }
                .onFailure { showToast(it.message ?: "خطأ", isError = true) }
        }
    }

    fun openCashShift(openingBalance: Double, notes: String, onSuccess: () -> Unit = {}) {
        val actor = _activeUser.value ?: return
        viewModelScope.launch {
            repository.openCashShift(openingBalance, notes, actor)
                .onSuccess { showToast("تم فتح الوردية"); onSuccess() }
                .onFailure { showToast(it.message ?: "خطأ", isError = true) }
        }
    }

    fun addCashMovement(type: CashMovementType, amount: Double, reason: String, onSuccess: () -> Unit = {}) {
        val actor = _activeUser.value ?: return
        viewModelScope.launch {
            repository.addCashMovement(type, amount, reason, actor)
                .onSuccess { showToast("تم تسجيل حركة الصندوق"); onSuccess() }
                .onFailure { showToast(it.message ?: "خطأ", isError = true) }
        }
    }

    fun closeCashShift(actualBalance: Double, notes: String, onSuccess: (CashShiftEntity) -> Unit = {}) {
        val actor = _activeUser.value ?: return
        viewModelScope.launch {
            repository.closeCashShift(actualBalance, notes, actor)
                .onSuccess { closed -> showToast("تم إغلاق الوردية"); onSuccess(closed) }
                .onFailure { showToast(it.message ?: "خطأ", isError = true) }
        }
    }

    fun switchUser(username: String, password: String, onResult: (Boolean) -> Unit) {
        viewModelScope.launch {
            val found = repository.authenticateUser(username, password)
            if (found != null) {
                _activeUser.value = found
                showToast("مرحباً ${found.fullName}")
                onResult(true)
            } else {
                showToast("بيانات الدخول غير صحيحة", isError = true)
                onResult(false)
            }
        }
    }

    fun saveUser(
        id: Long,
        username: String,
        fullName: String,
        plainPassword: String?,
        role: UserRole,
        permissionsCsv: String,
        isActive: Boolean,
        onSuccess: () -> Unit = {}
    ) {
        val actor = _activeUser.value ?: return
        viewModelScope.launch {
            repository.saveUser(id, username, fullName, plainPassword, role, permissionsCsv, isActive, actor)
                .onSuccess { showToast("تم حفظ المستخدم"); onSuccess() }
                .onFailure { showToast(it.message ?: "خطأ", isError = true) }
        }
    }

    fun updateSettings(newSettings: StoreSettingsEntity) {
        val actor = _activeUser.value ?: return
        viewModelScope.launch {
            repository.updateSettings(newSettings, actor)
            showToast("تم حفظ الإعدادات")
        }
    }

    fun resetDemoData() {
        viewModelScope.launch {
            repository.resetDemoData()
            showToast("تمت إعادة ضبط البيانات التجريبية")
        }
    }

    fun clearDemoAndStartFresh() {
        viewModelScope.launch {
            repository.clearAllDemoAndStartFresh()
            showToast("تم مسح البيانات التجريبية والبدء بقاعدة بيانات نظيفة")
        }
    }
}
