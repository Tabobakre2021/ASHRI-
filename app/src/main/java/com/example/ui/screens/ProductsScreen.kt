package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.entity.AppPermission
import com.example.data.entity.CategoryEntity
import com.example.data.entity.ProductEntity
import com.example.data.repository.BackupManager
import com.example.data.repository.ExportPrintUtils
import com.example.ui.components.BarcodePreviewCard
import com.example.ui.components.EmptyGlassState
import com.example.ui.components.GlassBadge
import com.example.ui.components.GlassFilterChip
import com.example.ui.components.LiquidGlassCard
import com.example.ui.components.ProductThumbnail
import com.example.ui.i18n.AppStrings
import com.example.ui.theme.AshriChampagneGold
import com.example.ui.theme.LocalAshriGlass
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusCrimson
import com.example.ui.theme.StatusEmerald
import com.example.ui.viewmodel.AshriViewModel
import kotlinx.coroutines.launch

@Composable
fun ProductsScreen(
    viewModel: AshriViewModel,
    strings: AppStrings,
    modifier: Modifier = Modifier
) {
    val products by viewModel.products.collectAsStateWithLifecycle()
    val categories by viewModel.categories.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val palette = LocalAshriGlass.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val canSeeFinancials = viewModel.hasPermission(AppPermission.VIEW_FINANCIALS) || viewModel.hasPermission(AppPermission.VIEW_PROFIT_LOSS)
    val canAddProduct = viewModel.hasPermission(AppPermission.ADD_PRODUCT)
    val canEditProduct = viewModel.hasPermission(AppPermission.EDIT_PRODUCT)
    val canExport = viewModel.hasPermission(AppPermission.VIEW_REPORTS) || viewModel.hasPermission(AppPermission.VIEW_FINANCIALS)

    var searchQuery by remember { mutableStateOf("") }
    var selectedCatId by remember { mutableStateOf<Long?>(null) }
    var showArchived by remember { mutableStateOf(false) }
    var editingProduct by remember { mutableStateOf<ProductEntity?>(null) }
    var isCreatingNew by remember { mutableStateOf(false) }
    var barcodeLabelProduct by remember { mutableStateOf<ProductEntity?>(null) }

    val catMap = remember(categories) { categories.associateBy { it.id } }

    val exportCsvLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv")
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val names = categories.associate { it.id to it.nameAr }
                val csv = BackupManager.productsToCsv(products, names)
                context.contentResolver.openOutputStream(uri)?.use { it.write(csv.toByteArray(Charsets.UTF_8)) }
                viewModel.showToast("تم تصدير المنتجات بنجاح")
            }
        }
    }

    val importCsvLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.readText() ?: ""
                val actor = viewModel.activeUser.value ?: return@launch
                viewModel.repository.importProductsCsv(text, actor)
                    .onSuccess { count -> viewModel.showToast("تم استيراد $count منتج") }
                    .onFailure { viewModel.showToast(it.message ?: "فشل الاستيراد", isError = true) }
            }
        }
    }

    val filtered = remember(products, searchQuery, selectedCatId, showArchived) {
        val q = searchQuery.trim().lowercase()
        products.filter { p ->
            p.isArchived == showArchived &&
                (selectedCatId == null || p.categoryId == selectedCatId) &&
                (q.isBlank() || p.name.lowercase().contains(q) || p.sku.lowercase().contains(q) || p.barcode.lowercase().contains(q) || p.brand.lowercase().contains(q))
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        LiquidGlassCard(contentPadding = PaddingValues(12.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text(strings.searchHint) },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("products_search")
                    )
                    if (canAddProduct) {
                        Button(
                            onClick = { isCreatingNew = true },
                            modifier = Modifier.height(52.dp).testTag("products_add_button")
                        ) {
                            Icon(Icons.Default.Add, contentDescription = strings.addProduct)
                            Spacer(Modifier.width(6.dp))
                            Text(strings.addProduct)
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (canExport) {
                        OutlinedButton(
                            onClick = { exportCsvLauncher.launch("ashri_products.csv") },
                            modifier = Modifier.testTag("products_export_csv")
                        ) {
                            Icon(Icons.Default.FileDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(strings.exportCsv)
                        }
                    }
                    if (canAddProduct) {
                        OutlinedButton(
                            onClick = { importCsvLauncher.launch(arrayOf("text/csv", "text/comma-separated-values", "*/*")) },
                            modifier = Modifier.testTag("products_import_csv")
                        ) {
                            Icon(Icons.Default.FileUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(strings.importCsv)
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    GlassFilterChip(
                        label = if (showArchived) strings.archive else strings.all,
                        selected = showArchived,
                        onClick = { showArchived = !showArchived }
                    )
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item { GlassFilterChip(strings.all, selectedCatId == null, { selectedCatId = null }) }
                    items(categories.filter { !it.isArchived }) { cat ->
                        GlassFilterChip(
                            label = if (strings.isArabic) cat.nameAr else cat.nameEn,
                            selected = selectedCatId == cat.id,
                            onClick = { selectedCatId = cat.id }
                        )
                    }
                }
            }
        }

        if (filtered.isEmpty()) {
            EmptyGlassState(Icons.Default.Search, strings.noData)
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(filtered, key = { it.id }) { prod ->
                    val cat = catMap[prod.categoryId]
                    LiquidGlassCard(contentPadding = PaddingValues(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ProductThumbnail(
                                product = prod,
                                category = cat,
                                modifier = Modifier.size(64.dp)
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(prod.name, style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                                Text(
                                    "${prod.brand} • ${cat?.nameAr ?: ""} • SKU: ${prod.sku}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.textSecondary
                                )
                                Spacer(Modifier.height(4.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    GlassBadge(prod.barcode, AshriChampagneGold)
                                    GlassBadge(
                                        text = "${strings.quantity}: ${prod.quantity}",
                                        color = when {
                                            prod.quantity <= 0 -> StatusCrimson
                                            prod.quantity <= prod.minStock -> StatusAmber
                                            else -> StatusEmerald
                                        }
                                    )
                                }
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    ExportPrintUtils.formatCurrency(prod.sellingPrice, settings.currencyCode),
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.primary
                                )
                                if (canSeeFinancials) {
                                    Text(
                                        "${strings.cost}: ${ExportPrintUtils.formatCurrency(prod.purchasePrice, settings.currencyCode)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = palette.textSecondary
                                    )
                                }
                                Row {
                                    IconButton(
                                        onClick = { barcodeLabelProduct = prod },
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Icon(Icons.Default.QrCode2, contentDescription = strings.printBarcodeLabel)
                                    }
                                    if (canEditProduct) {
                                        IconButton(
                                            onClick = { editingProduct = prod },
                                            modifier = Modifier.minimumInteractiveComponentSize()
                                        ) {
                                            Icon(Icons.Default.Edit, contentDescription = strings.edit)
                                        }
                                        IconButton(
                                            onClick = { viewModel.toggleArchiveProduct(prod) },
                                            modifier = Modifier.minimumInteractiveComponentSize()
                                        ) {
                                            Icon(
                                                if (prod.isArchived) Icons.Default.Unarchive else Icons.Default.Archive,
                                                contentDescription = strings.archive
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (isCreatingNew || editingProduct != null) {
        val target = editingProduct ?: ProductEntity(
            name = "",
            sku = "${settings.barcodePrefix}-${System.currentTimeMillis() % 10000}",
            barcode = "6221${(System.currentTimeMillis() % 1000000000L)}",
            categoryId = categories.firstOrNull()?.id ?: 1L,
            brand = "",
            purchasePrice = 0.0,
            sellingPrice = 0.0,
            quantity = 0,
            minStock = 5
        )
        ProductEditorDialog(
            existing = target,
            categories = categories.filter { !it.isArchived },
            strings = strings,
            canSeeFinancials = canSeeFinancials,
            onDismiss = { isCreatingNew = false; editingProduct = null },
            onSave = { updated ->
                viewModel.saveProduct(updated) {
                    isCreatingNew = false
                    editingProduct = null
                }
            }
        )
    }

    if (barcodeLabelProduct != null) {
        val prod = barcodeLabelProduct!!
        AlertDialog(
            onDismissRequest = { barcodeLabelProduct = null },
            title = { Text(strings.printBarcodeLabel) },
            text = {
                BarcodePreviewCard(
                    productName = prod.name,
                    barcode = prod.barcode,
                    priceText = ExportPrintUtils.formatCurrency(prod.sellingPrice, settings.currencyCode)
                )
            },
            confirmButton = {
                Button(onClick = {
                    val html = """
                        <!DOCTYPE html><html dir="rtl" lang="ar"><body style="text-align:center;font-family:sans-serif;padding:12px;">
                        <div style="border:1px solid #8D1525;padding:10px;display:inline-block;width:54mm;">
                          <div style="font-size:11px;color:#8D1525;font-weight:bold;">ASHRI BOUTIQUE</div>
                          <div style="font-size:12px;margin:4px 0;">${ExportPrintUtils.escapeHtml(prod.name)}</div>
                          <div style="font-family:monospace;font-size:16px;letter-spacing:2px;">*${ExportPrintUtils.escapeHtml(prod.barcode)}*</div>
                          <div style="font-weight:bold;color:#8D1525;margin-top:4px;">${ExportPrintUtils.formatCurrency(prod.sellingPrice, settings.currencyCode)}</div>
                        </div></body></html>
                    """.trimIndent()
                    ExportPrintUtils.printHtmlDocument(context, "Label-${prod.barcode}", html) { res ->
                        viewModel.showToast(res.message, !res.ok)
                    }
                }) {
                    Icon(Icons.Default.Print, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(strings.print)
                }
            },
            dismissButton = {
                TextButton(onClick = { barcodeLabelProduct = null }) { Text(strings.close) }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProductEditorDialog(
    existing: ProductEntity,
    categories: List<CategoryEntity>,
    strings: AppStrings,
    canSeeFinancials: Boolean = true,
    onDismiss: () -> Unit,
    onSave: (ProductEntity) -> Unit
) {
    var name by remember { mutableStateOf(existing.name) }
    var sku by remember { mutableStateOf(existing.sku) }
    var barcode by remember { mutableStateOf(existing.barcode) }
    var brand by remember { mutableStateOf(existing.brand) }
    var categoryId by remember { mutableStateOf(existing.categoryId) }
    var catExpanded by remember { mutableStateOf(false) }
    var costText by remember { mutableStateOf(if (existing.purchasePrice > 0) existing.purchasePrice.toString() else "") }
    var priceText by remember { mutableStateOf(if (existing.sellingPrice > 0) existing.sellingPrice.toString() else "") }
    var qtyText by remember { mutableStateOf(existing.quantity.toString()) }
    var minStockText by remember { mutableStateOf(existing.minStock.toString()) }
    var description by remember { mutableStateOf(existing.description) }
    var imageUri by remember { mutableStateOf(existing.imageUri) }

    val photoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) imageUri = uri.toString()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing.id == 0L) strings.addProduct else strings.edit) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Image, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(strings.pickImage)
                }
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text(strings.productName) }, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("prod_name_input"))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = sku, onValueChange = { sku = it }, label = { Text(strings.sku) }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = barcode, onValueChange = { barcode = it }, label = { Text(strings.barcode) }, singleLine = true, modifier = Modifier.weight(1f).testTag("prod_barcode_input"))
                }
                ExposedDropdownMenuBox(expanded = catExpanded, onExpandedChange = { catExpanded = !catExpanded }) {
                    val selectedCat = categories.firstOrNull { it.id == categoryId }
                    OutlinedTextField(
                        value = selectedCat?.nameAr ?: "",
                        onValueChange = {},
                        readOnly = true,
                        label = { Text(strings.category) },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = catExpanded) },
                        modifier = Modifier.menuAnchor().fillMaxWidth()
                    )
                    ExposedDropdownMenu(expanded = catExpanded, onDismissRequest = { catExpanded = false }) {
                        categories.forEach { cat ->
                            DropdownMenuItem(
                                text = { Text(if (strings.isArabic) cat.nameAr else cat.nameEn) },
                                onClick = { categoryId = cat.id; catExpanded = false }
                            )
                        }
                    }
                }
                OutlinedTextField(value = brand, onValueChange = { brand = it }, label = { Text(strings.brand) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (canSeeFinancials) {
                        OutlinedTextField(
                            value = costText,
                            onValueChange = { costText = it },
                            label = { Text(strings.purchasePrice) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("prod_cost_input")
                        )
                    }
                    OutlinedTextField(
                        value = priceText,
                        onValueChange = { priceText = it },
                        label = { Text(strings.sellingPrice) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("prod_price_input")
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = qtyText,
                        onValueChange = { qtyText = it },
                        label = { Text(strings.quantity) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("prod_qty_input")
                    )
                    OutlinedTextField(
                        value = minStockText,
                        onValueChange = { minStockText = it },
                        label = { Text(strings.minStock) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(value = description, onValueChange = { description = it }, label = { Text("الوصف / Description") }, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        existing.copy(
                            name = name.trim(),
                            sku = sku.trim(),
                            barcode = barcode.trim(),
                            categoryId = categoryId,
                            brand = brand.trim(),
                            purchasePrice = if (canSeeFinancials) (costText.toDoubleOrNull() ?: 0.0) else existing.purchasePrice,
                            sellingPrice = priceText.toDoubleOrNull() ?: 0.0,
                            quantity = qtyText.toIntOrNull() ?: 0,
                            minStock = minStockText.toIntOrNull() ?: 5,
                            description = description.trim(),
                            imageUri = imageUri
                        )
                    )
                },
                modifier = Modifier.testTag("prod_save_button")
            ) {
                Text(strings.save)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(strings.cancel) }
        }
    )
}
