package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.entity.SupplierEntity
import com.example.data.repository.ExportPrintUtils
import com.example.data.repository.PurchaseLineRequest
import com.example.ui.components.EmptyGlassState
import com.example.ui.components.GlassBadge
import com.example.ui.components.LiquidGlassCard
import com.example.ui.i18n.AppStrings
import com.example.ui.theme.AshriChampagneGold
import com.example.ui.theme.LocalAshriGlass
import com.example.ui.theme.StatusCrimson
import com.example.ui.theme.StatusEmerald
import com.example.ui.viewmodel.AshriViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PurchasesScreen(
    viewModel: AshriViewModel,
    strings: AppStrings,
    modifier: Modifier = Modifier
) {
    val purchases by viewModel.purchaseInvoices.collectAsStateWithLifecycle()
    val suppliers by viewModel.suppliers.collectAsStateWithLifecycle()
    val products by viewModel.products.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val palette = LocalAshriGlass.current

    var showCreateDialog by remember { mutableStateOf(false) }

    Column(
        modifier = modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("${strings.navPurchases} (${purchases.size})", style = MaterialTheme.typography.titleLarge, color = palette.textPrimary)
            Button(onClick = { showCreateDialog = true }, modifier = Modifier.testTag("purchases_add_button")) {
                Icon(Icons.Default.Add, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text(strings.add)
            }
        }

        if (purchases.isEmpty()) {
            EmptyGlassState(Icons.Default.Receipt, strings.noData)
        } else {
            LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(purchases, key = { it.id }) { pur ->
                    LiquidGlassCard(contentPadding = PaddingValues(14.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${pur.invoiceNumber} • ${pur.supplierName}", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                                Text("${ExportPrintUtils.formatDateTime(pur.createdAt)} • ${pur.userName}", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                                if (pur.notes.isNotBlank()) Text(pur.notes, style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(ExportPrintUtils.formatCurrency(pur.totalAmount, settings.currencyCode), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.primary)
                                Text("${strings.paid}: ${ExportPrintUtils.formatCurrency(pur.paidAmount, settings.currencyCode)}", style = MaterialTheme.typography.labelSmall, color = StatusEmerald)
                                if (pur.remainingBalance > 0) {
                                    Text("${strings.remaining}: ${ExportPrintUtils.formatCurrency(pur.remainingBalance, settings.currencyCode)}", style = MaterialTheme.typography.labelSmall, color = StatusCrimson)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        var invNum by remember { mutableStateOf("PUR-${System.currentTimeMillis().toString().takeLast(6)}") }
        var selectedSupplierId by remember { mutableStateOf(suppliers.firstOrNull()?.id ?: 0L) }
        var supExpanded by remember { mutableStateOf(false) }
        var selectedProdId by remember { mutableStateOf(products.firstOrNull { !it.isArchived }?.id ?: 0L) }
        var prodExpanded by remember { mutableStateOf(false) }
        var lineQty by remember { mutableStateOf("5") }
        var lineCost by remember { mutableStateOf("10000") }
        var paidText by remember { mutableStateOf("") }
        var notes by remember { mutableStateOf("") }
        val lines = remember { mutableStateListOf<PurchaseLineRequest>() }
        val prodMap = remember(products) { products.associateBy { it.id } }

        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            title = { Text(strings.navPurchases) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = invNum, onValueChange = { invNum = it }, label = { Text("رقم الفاتورة") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    ExposedDropdownMenuBox(expanded = supExpanded, onExpandedChange = { supExpanded = !supExpanded }) {
                        val sName = suppliers.firstOrNull { it.id == selectedSupplierId }?.name ?: ""
                        OutlinedTextField(value = sName, onValueChange = {}, readOnly = true, label = { Text(strings.navSuppliers) }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(supExpanded) }, modifier = Modifier.menuAnchor().fillMaxWidth())
                        ExposedDropdownMenu(expanded = supExpanded, onDismissRequest = { supExpanded = false }) {
                            suppliers.forEach { s ->
                                DropdownMenuItem(text = { Text(s.name) }, onClick = { selectedSupplierId = s.id; supExpanded = false })
                            }
                        }
                    }
                    HorizontalDivider()
                    ExposedDropdownMenuBox(expanded = prodExpanded, onExpandedChange = { prodExpanded = !prodExpanded }) {
                        val p = prodMap[selectedProdId]
                        OutlinedTextField(value = p?.name ?: "", onValueChange = {}, readOnly = true, label = { Text(strings.productName) }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(prodExpanded) }, modifier = Modifier.menuAnchor().fillMaxWidth())
                        ExposedDropdownMenu(expanded = prodExpanded, onDismissRequest = { prodExpanded = false }) {
                            products.filter { !it.isArchived }.forEach { pr ->
                                DropdownMenuItem(text = { Text(pr.name) }, onClick = {
                                    selectedProdId = pr.id
                                    lineCost = pr.purchasePrice.toLong().toString()
                                    prodExpanded = false
                                })
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(value = lineQty, onValueChange = { lineQty = it }, label = { Text(strings.quantity) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = lineCost, onValueChange = { lineCost = it }, label = { Text(strings.cost) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedButton(onClick = {
                            val q = lineQty.toIntOrNull() ?: 0
                            val c = lineCost.toDoubleOrNull() ?: 0.0
                            if (selectedProdId > 0 && q > 0) lines += PurchaseLineRequest(selectedProdId, q, c)
                        }) { Text(strings.add) }
                    }
                    lines.forEachIndexed { idx, ln ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("${prodMap[ln.productId]?.name ?: ""} ×${ln.quantity} (${ln.unitCost})", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                            IconButton(onClick = { lines.removeAt(idx) }) { Icon(Icons.Default.Delete, contentDescription = null) }
                        }
                    }
                    val total = lines.sumOf { it.quantity * it.unitCost }
                    Text("${strings.total}: ${ExportPrintUtils.formatCurrency(total, settings.currencyCode)}", fontWeight = FontWeight.Bold)
                    OutlinedTextField(value = paidText, onValueChange = { paidText = it }, label = { Text(strings.paid) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("ملاحظات") }, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(onClick = {
                    val total = lines.sumOf { it.quantity * it.unitCost }
                    val paid = paidText.toDoubleOrNull() ?: total
                    viewModel.confirmPurchase(selectedSupplierId, invNum, lines.toList(), paid, notes) { showCreateDialog = false }
                }) { Text(strings.save) }
            },
            dismissButton = { TextButton(onClick = { showCreateDialog = false }) { Text(strings.cancel) } }
        )
    }
}

@Composable
fun SuppliersScreen(
    viewModel: AshriViewModel,
    strings: AppStrings,
    modifier: Modifier = Modifier
) {
    val suppliers by viewModel.suppliers.collectAsStateWithLifecycle()
    val purchases by viewModel.purchaseInvoices.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val palette = LocalAshriGlass.current

    var editingSupplier by remember { mutableStateOf<SupplierEntity?>(null) }
    var creatingNew by remember { mutableStateOf(false) }
    var statementSupplier by remember { mutableStateOf<SupplierEntity?>(null) }

    Column(modifier = modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("${strings.navSuppliers} (${suppliers.size})", style = MaterialTheme.typography.titleLarge, color = palette.textPrimary)
            Button(onClick = { creatingNew = true }, modifier = Modifier.testTag("suppliers_add_button")) {
                Icon(Icons.Default.Add, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text(strings.add)
            }
        }
        if (suppliers.isEmpty()) {
            EmptyGlassState(Icons.Default.LocalShipping, strings.noData)
        } else {
            LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(suppliers, key = { it.id }) { sup ->
                    LiquidGlassCard(onClick = { statementSupplier = sup }, contentPadding = PaddingValues(14.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(sup.name, style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                                Text("${sup.phone} • ${sup.address}", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                                if (sup.notes.isNotBlank()) Text(sup.notes, style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                GlassBadge("إجمالي التوريد: ${ExportPrintUtils.formatCurrency(sup.totalSupplied, settings.currencyCode)}", AshriChampagneGold)
                                Spacer(Modifier.height(4.dp))
                                if (sup.balanceDue > 0) {
                                    GlassBadge("مستحق: ${ExportPrintUtils.formatCurrency(sup.balanceDue, settings.currencyCode)}", StatusCrimson)
                                }
                                IconButton(onClick = { editingSupplier = sup }) {
                                    Icon(Icons.Default.Edit, contentDescription = strings.edit)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (creatingNew || editingSupplier != null) {
        val target = editingSupplier ?: SupplierEntity(name = "", phone = "")
        var name by remember { mutableStateOf(target.name) }
        var phone by remember { mutableStateOf(target.phone) }
        var address by remember { mutableStateOf(target.address) }
        var notes by remember { mutableStateOf(target.notes) }
        AlertDialog(
            onDismissRequest = { creatingNew = false; editingSupplier = null },
            title = { Text(if (target.id == 0L) strings.add else strings.edit) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("اسم المورد") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("الهاتف") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = address, onValueChange = { address = it }, label = { Text("العنوان") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("ملاحظات") }, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.saveSupplier(target.copy(name = name.trim(), phone = phone.trim(), address = address.trim(), notes = notes.trim())) {
                        creatingNew = false; editingSupplier = null
                    }
                }) { Text(strings.save) }
            },
            dismissButton = { TextButton(onClick = { creatingNew = false; editingSupplier = null }) { Text(strings.cancel) } }
        )
    }

    if (statementSupplier != null) {
        val sup = statementSupplier!!
        val supPurchases = purchases.filter { it.supplierId == sup.id }
        AlertDialog(
            onDismissRequest = { statementSupplier = null },
            title = { Text("كشف حساب المورد: ${sup.name}") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("إجمالي المشتريات: ${ExportPrintUtils.formatCurrency(sup.totalSupplied, settings.currencyCode)}")
                    Text("المتبقي للمورد: ${ExportPrintUtils.formatCurrency(sup.balanceDue, settings.currencyCode)}", color = StatusCrimson)
                    HorizontalDivider()
                    if (supPurchases.isEmpty()) Text(strings.noData)
                    supPurchases.forEach { p ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("${p.invoiceNumber}\n${ExportPrintUtils.formatDate(p.createdAt)}", style = MaterialTheme.typography.bodySmall)
                            Text(ExportPrintUtils.formatCurrency(p.totalAmount, settings.currencyCode), fontWeight = FontWeight.Bold)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { statementSupplier = null }) { Text(strings.close) } }
        )
    }
}
