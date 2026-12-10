package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.ShoppingCartCheckout
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.entity.AppPermission
import com.example.data.entity.PaymentMethod
import com.example.data.entity.PrinterFormat
import com.example.data.entity.ProductEntity
import com.example.data.entity.SaleInvoiceEntity
import com.example.data.entity.SaleItemEntity
import com.example.data.entity.StoreSettingsEntity
import com.example.data.repository.ExportPrintUtils
import com.example.ui.components.AshriOfficialLogoBadge
import com.example.ui.components.EmptyGlassState
import com.example.ui.components.GlassBadge
import com.example.ui.components.GlassFilterChip
import com.example.ui.components.LiquidGlassCard
import com.example.ui.components.ProductThumbnail
import com.example.ui.i18n.AppStrings
import com.example.ui.theme.AshriBurgundy
import com.example.ui.theme.AshriChampagneGold
import com.example.ui.theme.LocalAshriGlass
import com.example.ui.theme.StatusCrimson
import com.example.ui.theme.StatusEmerald
import com.example.ui.viewmodel.AshriViewModel
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PosScreen(
    viewModel: AshriViewModel,
    strings: AppStrings,
    modifier: Modifier = Modifier
) {
    val products by viewModel.products.collectAsStateWithLifecycle()
    val categories by viewModel.categories.collectAsStateWithLifecycle()
    val customers by viewModel.customers.collectAsStateWithLifecycle()
    val cart by viewModel.cart.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val unknownBarcode by viewModel.unknownBarcodePrompt.collectAsStateWithLifecycle()
    val activeUser by viewModel.activeUser.collectAsStateWithLifecycle()
    val palette = LocalAshriGlass.current

    val canEditInvoice = viewModel.hasPermission(AppPermission.EDIT_INVOICE)
    val canAddProduct = viewModel.hasPermission(AppPermission.ADD_PRODUCT)
    val canCreateInvoice = viewModel.hasPermission(AppPermission.CREATE_INVOICE)
    val canSeeFinancials = viewModel.hasPermission(AppPermission.VIEW_FINANCIALS) ||
        viewModel.hasPermission(AppPermission.VIEW_PROFIT_LOSS)

    var searchQuery by remember { mutableStateOf("") }
    var selectedCategoryId by remember { mutableStateOf<Long?>(null) }
    var scannerInput by remember { mutableStateOf("") }
    val scannerFocus = remember { FocusRequester() }

    // Payment panel states
    var paymentMethod by remember { mutableStateOf(PaymentMethod.CASH) }
    var selectedCustomerId by remember { mutableStateOf<Long?>(null) }
    var customerExpanded by remember { mutableStateOf(false) }
    var invoiceDiscountText by remember { mutableStateOf("0") }
    var cashReceivedText by remember { mutableStateOf("") }
    var bankReceivedText by remember { mutableStateOf("") }
    var isCreditSale by remember { mutableStateOf(false) }

    var showRegisterBarcodeProduct by remember { mutableStateOf<String?>(null) }

    val activeProducts = remember(products) { products.filter { !it.isArchived } }
    val categoryMap = remember(categories) { categories.associateBy { it.id } }

    val filteredProducts = remember(activeProducts, searchQuery, selectedCategoryId) {
        val q = searchQuery.trim().lowercase()
        activeProducts.filter { p ->
            (selectedCategoryId == null || p.categoryId == selectedCategoryId) &&
                (q.isBlank() || p.name.lowercase().contains(q) ||
                    p.nameEn.lowercase().contains(q) ||
                    p.sku.lowercase().contains(q) ||
                    p.barcode.lowercase().contains(q))
        }
    }

    val subtotal = remember(cart) { cart.sumOf { it.lineTotal } }
    val invoiceDiscount = if (canEditInvoice) (invoiceDiscountText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0) else 0.0
    val grandTotal = (subtotal - invoiceDiscount).coerceAtLeast(0.0)

    LaunchedEffect(grandTotal, paymentMethod) {
        if (paymentMethod == PaymentMethod.CASH && !isCreditSale) {
            cashReceivedText = if (grandTotal > 0) grandTotal.toLong().toString() else ""
            bankReceivedText = ""
        } else if (paymentMethod == PaymentMethod.BANK_TRANSFER && !isCreditSale) {
            bankReceivedText = if (grandTotal > 0) grandTotal.toLong().toString() else ""
            cashReceivedText = ""
        }
    }

    val cashAmount = cashReceivedText.toDoubleOrNull() ?: 0.0
    val bankAmount = bankReceivedText.toDoubleOrNull() ?: 0.0
    val tendered = when (paymentMethod) {
        PaymentMethod.CASH -> cashAmount
        PaymentMethod.BANK_TRANSFER -> bankAmount
        PaymentMethod.MIXED -> cashAmount + bankAmount
        PaymentMethod.CREDIT -> 0.0
    }
    val changeAmount = (tendered - grandTotal).coerceAtLeast(0.0)
    val remainingDue = (grandTotal - tendered).coerceAtLeast(0.0)

    fun submitScannerCode() {
        val code = scannerInput.trim()
        if (code.isNotBlank()) {
            viewModel.handleBarcodeScan(code)
            scannerInput = ""
        }
    }

    val catalogPane: @Composable (Modifier) -> Unit = { mod ->
        Column(modifier = mod, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            LiquidGlassCard(contentPadding = PaddingValues(12.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = scannerInput,
                        onValueChange = { raw ->
                            if (raw.contains("\n") || raw.contains("\r")) {
                                scannerInput = raw.replace("\n", "").replace("\r", "")
                                submitScannerCode()
                            } else {
                                scannerInput = raw
                            }
                        },
                        label = { Text(strings.scanOrEnterBarcode) },
                        placeholder = { Text(strings.scanBarcodeHint) },
                        leadingIcon = { Icon(Icons.Default.QrCodeScanner, contentDescription = strings.barcode) },
                        trailingIcon = {
                            if (scannerInput.isNotBlank()) {
                                TextButton(onClick = { submitScannerCode() }) {
                                    Text(strings.add)
                                }
                            }
                        },
                        singleLine = true,
                        enabled = canCreateInvoice,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { submitScannerCode() }),
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(scannerFocus)
                            .onPreviewKeyEvent { ev ->
                                if (ev.type == KeyEventType.KeyUp && (ev.key == Key.Enter || ev.key == Key.NumPadEnter)) {
                                    submitScannerCode()
                                    true
                                } else false
                            }
                            .testTag("pos_barcode_input")
                    )

                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text(strings.searchHint) },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        trailingIcon = {
                            if (searchQuery.isNotBlank()) {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(Icons.Default.Clear, contentDescription = strings.cancel)
                                }
                            }
                        },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("pos_product_search")
                    )

                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        item {
                            GlassFilterChip(strings.all, selectedCategoryId == null, { selectedCategoryId = null })
                        }
                        items(categories.filter { !it.isArchived }) { cat ->
                            GlassFilterChip(
                                label = if (strings.isArabic) cat.nameAr else cat.nameEn,
                                selected = selectedCategoryId == cat.id,
                                onClick = { selectedCategoryId = cat.id }
                            )
                        }
                    }
                }
            }

            if (filteredProducts.isEmpty()) {
                EmptyGlassState(Icons.Default.Search, strings.noData)
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 158.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    items(filteredProducts, key = { it.id }) { product ->
                        val cat = categoryMap[product.categoryId]
                        LiquidGlassCard(
                            onClick = { if (canCreateInvoice) viewModel.addToCart(product) },
                            contentPadding = PaddingValues(10.dp),
                            modifier = Modifier.testTag("pos_product_card_${product.id}")
                        ) {
                            ProductThumbnail(
                                product = product,
                                category = cat,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(92.dp)
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = product.name,
                                style = MaterialTheme.typography.titleSmall,
                                color = palette.textPrimary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(4.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = ExportPrintUtils.formatCurrency(product.sellingPrice, settings.currencyCode),
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.primary
                                )
                                GlassBadge(
                                    text = "${product.quantity}",
                                    color = if (product.quantity <= 0) StatusCrimson else StatusEmerald
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    val cartPane: @Composable (Modifier) -> Unit = { mod ->
        LiquidGlassCard(
            modifier = mod,
            strong = true,
            contentPadding = PaddingValues(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("${strings.cartTitle} (${cart.sumOf { it.quantity }})", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                if (cart.isNotEmpty()) {
                    TextButton(onClick = { viewModel.clearCart() }, modifier = Modifier.testTag("pos_clear_cart")) {
                        Text(strings.clearCart, color = StatusCrimson)
                    }
                }
            }
            HorizontalDivider(color = palette.glassBorderSubtle.copy(alpha = 0.4f))
            Spacer(Modifier.height(8.dp))

            if (cart.isEmpty()) {
                Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Text(strings.emptyCartTip, style = MaterialTheme.typography.bodyMedium, color = palette.textSecondary)
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(cart, key = { it.product.id }) { line ->
                        LiquidGlassCard(
                            tinted = true,
                            contentPadding = PaddingValues(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                ProductThumbnail(
                                    product = line.product,
                                    category = categoryMap[line.product.categoryId],
                                    modifier = Modifier.size(46.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(line.product.name, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        ExportPrintUtils.formatCurrency(line.product.sellingPrice, settings.currencyCode),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = palette.textSecondary
                                    )
                                }
                                IconButton(
                                    onClick = { viewModel.removeFromCart(line.product.id) },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(Icons.Default.DeleteOutline, contentDescription = strings.cancel, tint = StatusCrimson)
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(
                                        onClick = { viewModel.updateCartQty(line.product.id, line.quantity - 1) },
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Icon(Icons.Default.Remove, contentDescription = "-")
                                    }
                                    Text("${line.quantity}", style = MaterialTheme.typography.titleMedium)
                                    IconButton(
                                        onClick = { viewModel.updateCartQty(line.product.id, line.quantity + 1) },
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Icon(Icons.Default.Add, contentDescription = "+")
                                    }
                                }
                                Text(
                                    text = ExportPrintUtils.formatCurrency(line.lineTotal, settings.currencyCode),
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
            HorizontalDivider(color = palette.glassBorderSubtle.copy(alpha = 0.4f))
            Spacer(Modifier.height(8.dp))

            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ExposedDropdownMenuBox(
                    expanded = customerExpanded,
                    onExpandedChange = { customerExpanded = !customerExpanded }
                ) {
                    val selectedCust = customers.firstOrNull { it.id == selectedCustomerId }
                    OutlinedTextField(
                        value = selectedCust?.name ?: strings.walkInCustomer,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text(strings.navCustomers) },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = customerExpanded) },
                        modifier = Modifier
                            .menuAnchor()
                            .fillMaxWidth()
                    )
                    ExposedDropdownMenu(
                        expanded = customerExpanded,
                        onDismissRequest = { customerExpanded = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text(strings.walkInCustomer) },
                            onClick = { selectedCustomerId = null; customerExpanded = false }
                        )
                        customers.forEach { cust ->
                            DropdownMenuItem(
                                text = { Text("${cust.name} (${cust.phone})") },
                                onClick = { selectedCustomerId = cust.id; customerExpanded = false }
                            )
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(
                        PaymentMethod.CASH to strings.cash,
                        PaymentMethod.BANK_TRANSFER to strings.bankTransfer,
                        PaymentMethod.MIXED to strings.mixed
                    ).forEach { (method, label) ->
                        GlassFilterChip(
                            label = label,
                            selected = paymentMethod == method,
                            onClick = { paymentMethod = method },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (canEditInvoice) {
                        OutlinedTextField(
                            value = invoiceDiscountText,
                            onValueChange = { invoiceDiscountText = it },
                            label = { Text(strings.discount) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (paymentMethod == PaymentMethod.CASH || paymentMethod == PaymentMethod.MIXED) {
                        OutlinedTextField(
                            value = cashReceivedText,
                            onValueChange = { cashReceivedText = it },
                            label = { Text(strings.cash) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (paymentMethod == PaymentMethod.BANK_TRANSFER || paymentMethod == PaymentMethod.MIXED) {
                        OutlinedTextField(
                            value = bankReceivedText,
                            onValueChange = { bankReceivedText = it },
                            label = { Text(strings.bankTransfer) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = isCreditSale, onCheckedChange = { isCreditSale = it })
                    Text(strings.creditSale, style = MaterialTheme.typography.bodyMedium)
                }

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(strings.total, style = MaterialTheme.typography.titleMedium)
                    Text(
                        ExportPrintUtils.formatCurrency(grandTotal, settings.currencyCode),
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("${strings.change}: ${ExportPrintUtils.formatCurrency(changeAmount, settings.currencyCode)}", style = MaterialTheme.typography.bodySmall, color = StatusEmerald)
                    Text("${strings.remaining}: ${ExportPrintUtils.formatCurrency(remainingDue, settings.currencyCode)}", style = MaterialTheme.typography.bodySmall, color = if (remainingDue > 0) StatusCrimson else palette.textSecondary)
                }

                Button(
                    onClick = {
                        viewModel.checkout(
                            customerId = selectedCustomerId,
                            invoiceDiscount = invoiceDiscount,
                            paymentMethod = paymentMethod,
                            cashAmount = cashAmount,
                            bankAmount = bankAmount,
                            isCreditSale = isCreditSale,
                            notes = ""
                        )
                    },
                    enabled = cart.isNotEmpty() && canCreateInvoice && activeUser != null,
                    colors = ButtonDefaults.buttonColors(containerColor = AshriBurgundy),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("pos_checkout_button")
                ) {
                    Icon(Icons.Default.ShoppingCartCheckout, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(strings.completeCheckout, fontWeight = FontWeight.Bold)
                }
            }
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .padding(14.dp)
    ) {
        if (maxWidth >= 820.dp) {
            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                catalogPane(Modifier.weight(1.35f).fillMaxHeight())
                cartPane(Modifier.weight(1f).fillMaxHeight())
            }
        } else {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                catalogPane(Modifier.weight(1.1f).fillMaxWidth())
                cartPane(Modifier.weight(1f).fillMaxWidth())
            }
        }
    }

    // Unknown barcode dialog
    if (unknownBarcode != null) {
        val code = unknownBarcode!!
        AlertDialog(
            onDismissRequest = { viewModel.dismissUnknownBarcode() },
            title = { Text(strings.unknownBarcodeTitle) },
            text = { Text("${strings.barcode}: $code") },
            confirmButton = {
                if (canAddProduct) {
                    Button(onClick = {
                        viewModel.dismissUnknownBarcode()
                        showRegisterBarcodeProduct = code
                    }) {
                        Text(strings.registerNewBarcodeProduct)
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.dismissUnknownBarcode() }) {
                    Text(strings.close)
                }
            }
        )
    }

    // Quick register product with unknown barcode
    if (showRegisterBarcodeProduct != null && canAddProduct) {
        ProductEditorDialog(
            existing = ProductEntity(
                name = "",
                sku = "SKU-${System.currentTimeMillis() % 10000}",
                barcode = showRegisterBarcodeProduct!!,
                categoryId = categories.firstOrNull()?.id ?: 1L,
                brand = "ASHRI",
                purchasePrice = 0.0,
                sellingPrice = 0.0,
                quantity = 10
            ),
            categories = categories,
            strings = strings,
            canSeeFinancials = canSeeFinancials,
            onDismiss = { showRegisterBarcodeProduct = null },
            onSave = { prod ->
                viewModel.saveProduct(prod) {
                    showRegisterBarcodeProduct = null
                    viewModel.handleBarcodeScan(prod.barcode)
                }
            }
        )
    }
}

@Composable
fun InvoiceReceiptDialog(
    invoice: SaleInvoiceEntity,
    items: List<SaleItemEntity>,
    settings: StoreSettingsEntity,
    strings: AppStrings,
    isPrinting: Boolean,
    onSetPrinting: (Boolean) -> Unit,
    onNotify: (String, Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var selectedFormat by remember(settings.printerFormat) { mutableStateOf(settings.printerFormat) }
    var showPreviewSheet by remember { mutableStateOf(true) }

    val savePdfLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val res = context.contentResolver.openOutputStream(uri)?.use { out ->
                    ExportPrintUtils.generateSaleInvoicePdf(
                        context = context,
                        outputStream = out,
                        invoice = invoice,
                        items = items,
                        settings = settings,
                        format = selectedFormat
                    )
                } ?: Result.failure(IllegalStateException("تعذر فتح ملف الحفظ"))
                res.onSuccess {
                    onNotify(if (strings.isArabic) "تم حفظ الفاتورة بصيغة PDF بنجاح" else "Invoice PDF saved successfully", false)
                }.onFailure { err ->
                    onNotify(err.message ?: "تعذر حفظ ملف PDF", true)
                }
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${strings.invoiceReadyTitle} • ${invoice.invoiceNumber}") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
                        listOf(
                            PrinterFormat.THERMAL_58MM to "58mm",
                            PrinterFormat.THERMAL_80MM to "80mm",
                            PrinterFormat.A4 to "A4"
                        ).forEach { (fmt, label) ->
                            GlassFilterChip(label, selectedFormat == fmt, { selectedFormat = fmt }, Modifier.weight(1f))
                        }
                    }
                    Spacer(Modifier.width(6.dp))
                    IconButton(
                        onClick = { showPreviewSheet = !showPreviewSheet },
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("receipt_preview_toggle")
                    ) {
                        Icon(
                            Icons.Default.Visibility,
                            contentDescription = strings.printPreview,
                            tint = if (showPreviewSheet) AshriBurgundy else LocalAshriGlass.current.textSecondary
                        )
                    }
                }

                LiquidGlassCard(
                    tinted = showPreviewSheet,
                    contentPadding = PaddingValues(12.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            AshriOfficialLogoBadge(cornerRadius = 14, modifier = Modifier.size(62.dp))
                            Spacer(Modifier.height(4.dp))
                            Text(settings.storeNameAr, fontWeight = FontWeight.Bold, color = AshriBurgundy)
                            Text(settings.storeNameEn, style = MaterialTheme.typography.labelSmall, color = AshriChampagneGold)
                            if (settings.address.isNotBlank()) {
                                Text(settings.address, style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center)
                            }
                            if (settings.phone.isNotBlank()) {
                                Text(settings.phone, style = MaterialTheme.typography.labelSmall)
                            }
                        }
                        HorizontalDivider()
                        Text("${strings.date}: ${ExportPrintUtils.formatDateTime(invoice.createdAt)}", style = MaterialTheme.typography.bodySmall)
                        Text("${strings.navCustomers}: ${invoice.customerName}", style = MaterialTheme.typography.bodySmall)
                        Text("الكاشير / Cashier: ${invoice.cashierName} • ${invoice.paymentMethod.name}", style = MaterialTheme.typography.bodySmall)
                        HorizontalDivider()
                        if (items.isEmpty()) {
                            Text(strings.noData, style = MaterialTheme.typography.bodySmall, color = StatusCrimson)
                        } else {
                            items.forEach { item ->
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("${item.productName} ×${item.quantity}", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                                    Text(ExportPrintUtils.formatCurrency(item.lineTotal, settings.currencyCode), style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                        HorizontalDivider()
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(strings.subtotal, style = MaterialTheme.typography.bodySmall)
                            Text(ExportPrintUtils.formatCurrency(invoice.subtotal, settings.currencyCode), style = MaterialTheme.typography.bodySmall)
                        }
                        if (invoice.discount > 0.0) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(strings.discount, style = MaterialTheme.typography.bodySmall)
                                Text("-${ExportPrintUtils.formatCurrency(invoice.discount, settings.currencyCode)}", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(strings.total, fontWeight = FontWeight.Bold)
                            Text(ExportPrintUtils.formatCurrency(invoice.totalAmount, settings.currencyCode), fontWeight = FontWeight.Bold, color = AshriBurgundy)
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(strings.paid)
                            Text(ExportPrintUtils.formatCurrency(invoice.paidAmount, settings.currencyCode))
                        }
                        if (invoice.changeGiven > 0.01) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(strings.change, color = StatusEmerald)
                                Text(ExportPrintUtils.formatCurrency(invoice.changeGiven, settings.currencyCode), color = StatusEmerald)
                            }
                        }
                        if (invoice.remainingBalance > 0.01) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(strings.remaining, color = StatusCrimson)
                                Text(ExportPrintUtils.formatCurrency(invoice.remainingBalance, settings.currencyCode), color = StatusCrimson)
                            }
                        }
                        if (showPreviewSheet && settings.receiptFooter.isNotBlank()) {
                            HorizontalDivider()
                            Text(
                                settings.receiptFooter,
                                style = MaterialTheme.typography.labelSmall,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { savePdfLauncher.launch("${invoice.invoiceNumber}.pdf") },
                    modifier = Modifier.testTag("invoice_save_pdf_button")
                ) {
                    Icon(Icons.Default.PictureAsPdf, contentDescription = strings.savePdf)
                    Spacer(Modifier.width(4.dp))
                    Text(strings.savePdf)
                }
                Button(
                    onClick = {
                        if (isPrinting) return@Button
                        onSetPrinting(true)
                        val logoUri = ExportPrintUtils.loadOfficialLogoDataUri(context)
                        val html = ExportPrintUtils.buildSaleInvoiceHtml(invoice, items, settings, selectedFormat, logoUri)
                        ExportPrintUtils.printHtmlDocument(context, invoice.invoiceNumber, html, selectedFormat) { res ->
                            onSetPrinting(false)
                            onNotify(res.message, !res.ok)
                        }
                    },
                    enabled = !isPrinting,
                    modifier = Modifier.testTag("invoice_print_button")
                ) {
                    Icon(Icons.Default.Print, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(strings.print)
                }
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) { Text(strings.close) }
        }
    )
}

