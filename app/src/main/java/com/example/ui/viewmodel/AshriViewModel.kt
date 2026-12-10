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
import com.example.data.repository.AuthResult
import com.example.data.repository.CartLineRequest
import com.example.data.repository.CheckoutRequest
import com.example.data.repository.PurchaseLineRequest
import com.example.data.repository.ReturnLineRequest
import com.example.data.repository.SecurityUtils
import com.example.data.repository.SecurityUtils.hasPermission
import com.example.data.repository.UserSaveRequest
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

    private val _activeUser = MutableStateFlow<UserEntity?>(null)
    val activeUser: StateFlow<UserEntity?> = _activeUser.asStateFlow()

    private val _isAuthReady = MutableStateFlow(false)
    val isAuthReady: StateFlow<Boolean> = _isAuthReady.asStateFlow()

    private val _isAuthenticating = MutableStateFlow(false)
    val isAuthenticating: StateFlow<Boolean> = _isAuthenticating.asStateFlow()

    private val _authError = MutableStateFlow<String?>(null)
    val authError: StateFlow<String?> = _authError.asStateFlow()

    private val _isPrinting = MutableStateFlow(false)
    val isPrinting: StateFlow<Boolean> = _isPrinting.asStateFlow()

    val settings: StateFlow<StoreSettingsEntity> = repository.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), StoreSettingsEntity())

    // Permission-scoped StateFlows: unauthorized or unauthenticated callers never receive unredacted financial rows.
    val categories: StateFlow<List<CategoryEntity>> = combine(repository.categories, _activeUser) { list, u ->
        if (u == null || !u.isActive) emptyList() else list
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val products: StateFlow<List<ProductEntity>> = combine(repository.products, _activeUser) { list, u ->
        if (u == null || !u.isActive) return@combine emptyList()
        val canReadCatalog = u.hasPermission(AppPermission.VIEW_INVENTORY) ||
            u.hasPermission(AppPermission.ADD_PRODUCT) ||
            u.hasPermission(AppPermission.EDIT_PRODUCT) ||
            u.hasPermission(AppPermission.CREATE_INVOICE) ||
            u.hasPermission(AppPermission.VIEW_SALES)
        if (!canReadCatalog) return@combine emptyList()
        val canSeeFinancials = u.hasPermission(AppPermission.VIEW_FINANCIALS) || u.hasPermission(AppPermission.VIEW_PROFIT_LOSS)
        if (canSeeFinancials) list else list.map { it.copy(purchasePrice = 0.0) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val stockMovements: StateFlow<List<StockMovementEntity>> = combine(repository.stockMovements, _activeUser) { list, u ->
        if (u != null && u.isActive && (u.hasPermission(AppPermission.VIEW_INVENTORY) || u.hasPermission(AppPermission.EDIT_PRODUCT))) list else emptyList()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val suppliers: StateFlow<List<SupplierEntity>> = combine(repository.suppliers, _activeUser) { list, u ->
        if (u != null && u.isActive && u.hasPermission(AppPermission.VIEW_FINANCIALS)) list else emptyList()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val customers: StateFlow<List<CustomerEntity>> = combine(repository.customers, _activeUser) { list, u ->
        if (u == null || !u.isActive) return@combine emptyList()
        val canSeeCustomers = u.hasPermission(AppPermission.VIEW_SALES) || u.hasPermission(AppPermission.CREATE_INVOICE) || u.hasPermission(AppPermission.VIEW_FINANCIALS)
        if (!canSeeCustomers) return@combine emptyList()
        val canSeeFinancials = u.hasPermission(AppPermission.VIEW_FINANCIALS) || u.hasPermission(AppPermission.VIEW_REPORTS)
        if (canSeeFinancials) list else list.map { it.copy(totalPurchases = 0.0, outstandingBalance = 0.0, storeCredit = 0.0) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val saleInvoices: StateFlow<List<SaleInvoiceEntity>> = combine(repository.saleInvoices, _activeUser) { list, u ->
        if (u == null || !u.isActive) return@combine emptyList()
        if (u.hasPermission(AppPermission.VIEW_SALES) || u.hasPermission(AppPermission.CREATE_INVOICE) || u.hasPermission(AppPermission.VIEW_REPORTS) || u.hasPermission(AppPermission.VIEW_FINANCIALS)) {
            list
        } else {
            emptyList()
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val saleItems: StateFlow<List<SaleItemEntity>> = combine(repository.saleItems, _activeUser) { list, u ->
        if (u == null || !u.isActive) return@combine emptyList()
        val canSeeSales = u.hasPermission(AppPermission.VIEW_SALES) || u.hasPermission(AppPermission.CREATE_INVOICE) || u.hasPermission(AppPermission.VIEW_REPORTS) || u.hasPermission(AppPermission.VIEW_FINANCIALS)
        if (!canSeeSales) return@combine emptyList()
        val canSeeCost = u.hasPermission(AppPermission.VIEW_PROFIT_LOSS) || u.hasPermission(AppPermission.VIEW_FINANCIALS)
        if (canSeeCost) list else list.map { it.copy(historicalCost = 0.0) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val purchaseInvoices: StateFlow<List<PurchaseInvoiceEntity>> = combine(repository.purchaseInvoices, _activeUser) { list, u ->
        if (u != null && u.isActive && u.hasPermission(AppPermission.VIEW_FINANCIALS)) list else emptyList()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val purchaseItems: StateFlow<List<PurchaseItemEntity>> = combine(repository.purchaseItems, _activeUser) { list, u ->
        if (u != null && u.isActive && u.hasPermission(AppPermission.VIEW_FINANCIALS)) list else emptyList()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val returnRecords: StateFlow<List<ReturnRecordEntity>> = combine(repository.returnRecords, _activeUser) { list, u ->
        if (u != null && u.isActive && (u.hasPermission(AppPermission.CANCEL_INVOICE) || u.hasPermission(AppPermission.VIEW_SALES) || u.hasPermission(AppPermission.VIEW_REPORTS))) {
            list
        } else emptyList()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val expenses: StateFlow<List<ExpenseEntity>> = combine(repository.expenses, _activeUser) { list, u ->
        if (u != null && u.isActive && u.hasPermission(AppPermission.VIEW_FINANCIALS)) list else emptyList()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val cashShifts: StateFlow<List<CashShiftEntity>> = combine(repository.cashShifts, _activeUser) { list, u ->
        if (u != null && u.isActive && u.hasPermission(AppPermission.VIEW_FINANCIALS)) list else emptyList()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val openShift: StateFlow<CashShiftEntity?> = combine(repository.openShift, _activeUser) { shift, u ->
        if (u != null && u.isActive && u.hasPermission(AppPermission.VIEW_FINANCIALS)) shift else null
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val cashMovements: StateFlow<List<CashMovementEntity>> = combine(repository.cashMovements, _activeUser) { list, u ->
        if (u != null && u.isActive && u.hasPermission(AppPermission.VIEW_FINANCIALS)) list else emptyList()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val users: StateFlow<List<UserEntity>> = combine(repository.users, _activeUser) { list, u ->
        if (u == null || !u.isActive) return@combine emptyList()
        if (!u.hasPermission(AppPermission.USER_MANAGEMENT) && !u.hasPermission(AppPermission.EMPLOYEE_MANAGEMENT)) {
            return@combine emptyList()
        }
        val canSeeSalaries = u.role == UserRole.ADMIN || u.hasPermission(AppPermission.VIEW_FINANCIALS)
        list.map { item ->
            item.copy(
                passwordHash = "",
                salary = if (canSeeSalaries) item.salary else 0.0
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val activityLogs: StateFlow<List<ActivityLogEntity>> = combine(repository.activityLogs, _activeUser) { list, u ->
        if (u != null && u.isActive && (u.hasPermission(AppPermission.USER_MANAGEMENT) || u.hasPermission(AppPermission.VIEW_FINANCIALS))) {
            list
        } else emptyList()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _currentDestination = MutableStateFlow(AppDestination.DASHBOARD)
    val currentDestination: StateFlow<AppDestination> = _currentDestination.asStateFlow()

    private val _globalSearchQuery = MutableStateFlow("")
    val globalSearchQuery: StateFlow<String> = _globalSearchQuery.asStateFlow()

    private val _cart = MutableStateFlow<List<CartItemUi>>(emptyList())
    val cart: StateFlow<List<CartItemUi>> = _cart.asStateFlow()

    private val _unknownBarcodePrompt = MutableStateFlow<String?>(null)
    val unknownBarcodePrompt: StateFlow<String?> = _unknownBarcodePrompt.asStateFlow()

    private val _completedInvoiceDialog = MutableStateFlow<Pair<SaleInvoiceEntity, List<SaleItemEntity>>?>(null)
    val completedInvoiceDialog: StateFlow<Pair<SaleInvoiceEntity, List<SaleItemEntity>>?> = _completedInvoiceDialog.asStateFlow()

    private val _toast = MutableStateFlow<ToastMessage?>(null)
    val toast: StateFlow<ToastMessage?> = _toast.asStateFlow()

    val notifications: StateFlow<List<NotificationItem>> = combine(products, openShift, _activeUser) { prodList, shift, u ->
        if (u == null || !u.isActive) return@combine emptyList()
        val alerts = mutableListOf<NotificationItem>()
        if (u.hasPermission(AppPermission.VIEW_INVENTORY)) {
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
        }
        if (u.hasPermission(AppPermission.VIEW_FINANCIALS) && shift == null) {
            alerts += NotificationItem("no_shift", "الخزينة", "لا توجد وردية مفتوحة حالياً", isWarning = false)
        }
        alerts
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        viewModelScope.launch {
            repository.initializeDatabaseIfEmpty()
            _isAuthReady.value = true
            // Observe live user changes to enforce immediate session revocation or permission updates
            repository.users.collect { list ->
                val current = _activeUser.value ?: return@collect
                val updated = list.firstOrNull { it.id == current.id }
                if (updated == null || !updated.isActive || updated.tokenVersion != current.tokenVersion) {
                    clearSessionMemory()
                    showToast("انتهت صلاحية الجلسة أو تم تعديل حالة الحساب", isError = true)
                } else {
                    _activeUser.value = updated
                    if (!isDestinationAllowed(updated, _currentDestination.value)) {
                        _currentDestination.value = firstPermittedDestinationFor(updated)
                    }
                }
            }
        }
    }

    private fun clearSessionMemory() {
        _activeUser.value = null
        _cart.value = emptyList()
        _completedInvoiceDialog.value = null
        _unknownBarcodePrompt.value = null
        _globalSearchQuery.value = ""
        _currentDestination.value = AppDestination.DASHBOARD
    }

    fun isDestinationAllowed(user: UserEntity?, dest: AppDestination): Boolean {
        if (user == null || !user.isActive) return false
        return when (dest) {
            AppDestination.DASHBOARD -> user.hasPermission(AppPermission.VIEW_DASHBOARD)
            AppDestination.POS -> user.hasPermission(AppPermission.CREATE_INVOICE) || user.hasPermission(AppPermission.VIEW_SALES)
            AppDestination.PRODUCTS -> user.hasPermission(AppPermission.VIEW_INVENTORY) || user.hasPermission(AppPermission.ADD_PRODUCT) || user.hasPermission(AppPermission.EDIT_PRODUCT)
            AppDestination.INVENTORY -> user.hasPermission(AppPermission.VIEW_INVENTORY) || user.hasPermission(AppPermission.EDIT_PRODUCT)
            AppDestination.CATEGORIES -> user.hasPermission(AppPermission.VIEW_INVENTORY) || user.hasPermission(AppPermission.ADD_PRODUCT) || user.hasPermission(AppPermission.EDIT_PRODUCT)
            AppDestination.PURCHASES -> user.hasPermission(AppPermission.VIEW_FINANCIALS)
            AppDestination.SUPPLIERS -> user.hasPermission(AppPermission.VIEW_FINANCIALS)
            AppDestination.CUSTOMERS -> user.hasPermission(AppPermission.VIEW_SALES) || user.hasPermission(AppPermission.CREATE_INVOICE) || user.hasPermission(AppPermission.VIEW_FINANCIALS)
            AppDestination.RETURNS -> user.hasPermission(AppPermission.CANCEL_INVOICE) || user.hasPermission(AppPermission.VIEW_SALES)
            AppDestination.EXPENSES -> user.hasPermission(AppPermission.VIEW_FINANCIALS)
            AppDestination.CASH_REGISTER -> user.hasPermission(AppPermission.VIEW_FINANCIALS)
            AppDestination.REPORTS -> user.hasPermission(AppPermission.VIEW_REPORTS)
            AppDestination.USERS -> user.hasPermission(AppPermission.USER_MANAGEMENT) || user.hasPermission(AppPermission.EMPLOYEE_MANAGEMENT)
            AppDestination.SETTINGS -> user.hasPermission(AppPermission.SETTINGS) || user.hasPermission(AppPermission.BACKUP_MANAGEMENT) || user.hasPermission(AppPermission.DATA_WIPE)
        }
    }

    fun firstPermittedDestinationFor(user: UserEntity?): AppDestination {
        if (user == null) return AppDestination.DASHBOARD
        return AppDestination.entries.firstOrNull { isDestinationAllowed(user, it) } ?: AppDestination.POS
    }

    fun login(username: String, password: String) {
        if (_isAuthenticating.value) return
        val cleanUser = username.trim()
        if (cleanUser.isEmpty() || password.isEmpty()) {
            _authError.value = if (settings.value.language == "ar") "أدخل اسم المستخدم وكلمة المرور" else "Enter username and password"
            return
        }
        viewModelScope.launch {
            _isAuthenticating.value = true
            _authError.value = null
            when (val res = repository.authenticateUserDetailed(cleanUser, password)) {
                is AuthResult.Success -> {
                    clearSessionMemory()
                    _activeUser.value = res.user
                    _currentDestination.value = firstPermittedDestinationFor(res.user)
                    _authError.value = null
                    showToast("مرحباً ${res.user.fullName}")
                }
                AuthResult.InvalidCredentials -> {
                    _authError.value = if (settings.value.language == "ar") {
                        "اسم المستخدم أو كلمة المرور غير صحيحة"
                    } else {
                        "Invalid username or password"
                    }
                }
                AuthResult.AccountDisabled -> {
                    _authError.value = if (settings.value.language == "ar") {
                        "تم تعطيل هذا الحساب. يرجى التواصل مع مدير النظام."
                    } else {
                        "This account is disabled. Please contact the administrator."
                    }
                }
            }
            _isAuthenticating.value = false
        }
    }

    fun clearAuthError() {
        _authError.value = null
    }

    fun logout() {
        val current = _activeUser.value
        viewModelScope.launch {
            if (current != null) {
                repository.recordLogout(current)
            }
            clearSessionMemory()
            _authError.value = null
            showToast(if (settings.value.language == "ar") "تم تسجيل الخروج بأمان" else "Signed out safely")
        }
    }

    fun navigate(destination: AppDestination) {
        val u = _activeUser.value ?: return
        if (!isDestinationAllowed(u, destination)) {
            showToast("ليس لديك صلاحية للوصول إلى هذه الشاشة", isError = true)
            return
        }
        _currentDestination.value = destination
    }

    fun updateGlobalSearch(query: String) {
        _globalSearchQuery.value = query
    }

    fun hasPermission(permission: AppPermission): Boolean {
        return _activeUser.value?.hasPermission(permission) ?: false
    }

    fun setPrintingBusy(busy: Boolean) {
        _isPrinting.value = busy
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
            repository.updateAppearancePreferences(isDarkMode = !current.isDarkMode, language = current.language, actor = actor)
        }
    }

    fun toggleLanguage() {
        val current = settings.value
        val actor = _activeUser.value ?: return
        val nextLang = if (current.language == "ar") "en" else "ar"
        viewModelScope.launch {
            repository.updateAppearancePreferences(isDarkMode = current.isDarkMode, language = nextLang, actor = actor)
        }
    }

    // Barcode & POS Cart
    fun handleBarcodeScan(rawCode: String) {
        if (!hasPermission(AppPermission.CREATE_INVOICE)) return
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
        if (!hasPermission(AppPermission.CREATE_INVOICE)) return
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
        if (!hasPermission(AppPermission.EDIT_INVOICE)) return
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
                // Fetch directly from DAO so the receipt NEVER renders 0 items due to Flow latency.
                val savedItems = repository.getSaleItemsByInvoiceId(inv.id)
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
        viewModelScope.launch {
            val items = repository.getSaleItemsByInvoiceId(invoice.id)
            _completedInvoiceDialog.value = invoice to items
        }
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
                .onSuccess { showToast(if (product.isArchived) "تمت الاستعادة" else "تمت الأرشفة") }
                .onFailure { showToast(it.message ?: "غير مصرح", isError = true) }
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
        val actor = _activeUser.value ?: return
        viewModelScope.launch {
            repository.saveCategory(category, actor)
                .onSuccess {
                    showToast("تم حفظ الفئة")
                    onSuccess()
                }
                .onFailure { showToast(it.message ?: "خطأ", isError = true) }
        }
    }

    fun toggleArchiveCategory(category: CategoryEntity) {
        val actor = _activeUser.value ?: return
        viewModelScope.launch {
            repository.toggleArchiveCategory(category, actor)
                .onFailure { showToast(it.message ?: "غير مصرح", isError = true) }
        }
    }

    fun saveSupplier(supplier: SupplierEntity, onSuccess: () -> Unit = {}) {
        val actor = _activeUser.value ?: return
        viewModelScope.launch {
            repository.saveSupplier(supplier, actor)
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
        val actor = _activeUser.value ?: return
        viewModelScope.launch {
            repository.saveCustomer(customer, actor)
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

    fun saveUser(
        request: UserSaveRequest,
        onSuccess: () -> Unit = {}
    ) {
        val actor = _activeUser.value ?: return
        viewModelScope.launch {
            repository.saveUser(request, actor)
                .onSuccess { showToast("تم حفظ بيانات المستخدم والموظف"); onSuccess() }
                .onFailure { showToast(it.message ?: "تعذر حفظ المستخدم", isError = true) }
        }
    }

    fun toggleUserActiveStatus(targetUserId: Long, isActive: Boolean) {
        val actor = _activeUser.value ?: return
        viewModelScope.launch {
            repository.toggleUserActiveStatus(targetUserId, isActive, actor)
                .onSuccess { showToast(if (isActive) "تم تفعيل الحساب" else "تم تعطيل الحساب") }
                .onFailure { showToast(it.message ?: "غير مسموح", isError = true) }
        }
    }

    fun saveRolePermissionTemplates(templates: Map<UserRole, Set<AppPermission>>, onSuccess: () -> Unit = {}) {
        val actor = _activeUser.value ?: return
        val json = SecurityUtils.serializeRolePermissionsTemplates(templates)
        viewModelScope.launch {
            repository.saveRolePermissionTemplates(json, actor)
                .onSuccess { showToast("تم حفظ صلاحيات الأدوار"); onSuccess() }
                .onFailure { showToast(it.message ?: "خطأ", isError = true) }
        }
    }

    fun updateSettings(newSettings: StoreSettingsEntity) {
        val actor = _activeUser.value ?: return
        viewModelScope.launch {
            repository.updateSettings(newSettings, actor)
                .onSuccess { showToast("تم حفظ الإعدادات") }
                .onFailure { showToast(it.message ?: "غير مصرح", isError = true) }
        }
    }

    fun resetDemoData(adminPassword: String, onSuccess: () -> Unit = {}) {
        val actor = _activeUser.value ?: return
        viewModelScope.launch {
            repository.resetDemoData(actor, adminPassword)
                .onSuccess {
                    showToast("تمت إعادة ضبط البيانات التجريبية")
                    onSuccess()
                }
                .onFailure { showToast(it.message ?: "تعذر إعادة الضبط", isError = true) }
        }
    }

    fun clearDemoAndStartFresh(adminPassword: String, onSuccess: () -> Unit = {}) {
        val actor = _activeUser.value ?: return
        viewModelScope.launch {
            repository.clearAllDemoAndStartFresh(actor, adminPassword)
                .onSuccess {
                    showToast("تم مسح البيانات التجريبية والبدء بقاعدة بيانات نظيفة")
                    onSuccess()
                }
                .onFailure { showToast(it.message ?: "تعذر مسح البيانات", isError = true) }
        }
    }
}
