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
import androidx.compose.material.icons.filled.AssignmentReturn
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import com.example.data.entity.CustomerEntity
import com.example.data.entity.RefundMethod
import com.example.data.entity.SaleInvoiceEntity
import com.example.data.repository.ExportPrintUtils
import com.example.data.repository.ReturnLineRequest
import com.example.ui.components.EmptyGlassState
import com.example.ui.components.GlassBadge
import com.example.ui.components.GlassFilterChip
import com.example.ui.components.LiquidGlassCard
import com.example.ui.i18n.AppStrings
import com.example.ui.theme.AshriChampagneGold
import com.example.ui.theme.LocalAshriGlass
import com.example.ui.theme.StatusCrimson
import com.example.ui.theme.StatusEmerald
import com.example.ui.viewmodel.AshriViewModel

@Composable
fun CustomersScreen(
    viewModel: AshriViewModel,
    strings: AppStrings,
    modifier: Modifier = Modifier
) {
    val customers by viewModel.customers.collectAsStateWithLifecycle()
    val invoices by viewModel.saleInvoices.collectAsStateWithLifecycle()
    val returns by viewModel.returnRecords.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val palette = LocalAshriGlass.current

    val canSeeFinancials = viewModel.hasPermission(AppPermission.VIEW_FINANCIALS) || viewModel.hasPermission(AppPermission.VIEW_REPORTS)
    val canSettleDebt = viewModel.hasPermission(AppPermission.VIEW_FINANCIALS)

    var query by remember { mutableStateOf("") }
    var editingCustomer by remember { mutableStateOf<CustomerEntity?>(null) }
    var creatingNew by remember { mutableStateOf(false) }
    var historyCustomer by remember { mutableStateOf<CustomerEntity?>(null) }
    var settleCustomer by remember { mutableStateOf<CustomerEntity?>(null) }

    val filtered = remember(customers, query) {
        val q = query.trim().lowercase()
        customers.filter { q.isBlank() || it.name.lowercase().contains(q) || it.phone.lowercase().contains(q) }
    }

    Column(modifier = modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text(strings.searchHint) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            Button(onClick = { creatingNew = true }, modifier = Modifier.height(52.dp).testTag("customers_add_button")) {
                Icon(Icons.Default.Add, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text(strings.add)
            }
        }

        if (filtered.isEmpty()) {
            EmptyGlassState(Icons.Default.People, strings.noData)
        } else {
            LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(filtered, key = { it.id }) { cust ->
                    LiquidGlassCard(onClick = { historyCustomer = cust }, contentPadding = PaddingValues(14.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(cust.name, style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                                Text("${cust.phone} • ${cust.address}", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                                Spacer(Modifier.height(4.dp))
                                if (canSeeFinancials) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        GlassBadge("المشتريات: ${ExportPrintUtils.formatCurrency(cust.totalPurchases, settings.currencyCode)}", AshriChampagneGold)
                                        if (cust.storeCredit > 0) GlassBadge("رصيد متجر: ${ExportPrintUtils.formatCurrency(cust.storeCredit, settings.currencyCode)}", StatusEmerald)
                                    }
                                }
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                if (canSeeFinancials && cust.outstandingBalance > 0) {
                                    GlassBadge("متبقي: ${ExportPrintUtils.formatCurrency(cust.outstandingBalance, settings.currencyCode)}", StatusCrimson)
                                    Spacer(Modifier.height(4.dp))
                                    if (canSettleDebt) {
                                        OutlinedButton(onClick = { settleCustomer = cust }) {
                                            Icon(Icons.Default.Payments, contentDescription = null)
                                            Spacer(Modifier.width(4.dp))
                                            Text("تحصيل")
                                        }
                                    }
                                }
                                IconButton(onClick = { editingCustomer = cust }) {
                                    Icon(Icons.Default.Edit, contentDescription = strings.edit)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (creatingNew || editingCustomer != null) {
        val target = editingCustomer ?: CustomerEntity(name = "", phone = "")
        var name by remember { mutableStateOf(target.name) }
        var phone by remember { mutableStateOf(target.phone) }
        var address by remember { mutableStateOf(target.address) }
        AlertDialog(
            onDismissRequest = { creatingNew = false; editingCustomer = null },
            title = { Text(if (target.id == 0L) strings.add else strings.edit) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("اسم العميل") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("الهاتف") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = address, onValueChange = { address = it }, label = { Text("العنوان") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.saveCustomer(target.copy(name = name.trim(), phone = phone.trim(), address = address.trim())) {
                        creatingNew = false; editingCustomer = null
                    }
                }) { Text(strings.save) }
            },
            dismissButton = { TextButton(onClick = { creatingNew = false; editingCustomer = null }) { Text(strings.cancel) } }
        )
    }

    if (settleCustomer != null) {
        val cust = settleCustomer!!
        var payText by remember { mutableStateOf(cust.outstandingBalance.toLong().toString()) }
        AlertDialog(
            onDismissRequest = { settleCustomer = null },
            title = { Text("تحصيل دين: ${cust.name}") },
            text = {
                OutlinedTextField(
                    value = payText,
                    onValueChange = { payText = it },
                    label = { Text("المبلغ المستلم") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    val amt = payText.toDoubleOrNull() ?: 0.0
                    viewModel.settleCustomerBalance(cust.id, amt) { settleCustomer = null }
                }) { Text(strings.save) }
            },
            dismissButton = { TextButton(onClick = { settleCustomer = null }) { Text(strings.cancel) } }
        )
    }

    if (historyCustomer != null) {
        val cust = historyCustomer!!
        val custInvoices = invoices.filter { it.customerId == cust.id }
        val custReturns = returns.filter { it.customerId == cust.id }
        AlertDialog(
            onDismissRequest = { historyCustomer = null },
            title = { Text("سجل العميل: ${cust.name}") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("الفواتير (${custInvoices.size})", fontWeight = FontWeight.Bold)
                    custInvoices.forEach { inv ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("${inv.invoiceNumber} • ${ExportPrintUtils.formatDate(inv.createdAt)}", style = MaterialTheme.typography.bodySmall)
                            Text(ExportPrintUtils.formatCurrency(inv.totalAmount, settings.currencyCode), fontWeight = FontWeight.Bold)
                        }
                    }
                    HorizontalDivider()
                    Text("المرتجعات (${custReturns.size})", fontWeight = FontWeight.Bold)
                    custReturns.forEach { ret ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("${ret.returnNumber} (${ret.originalInvoiceNumber})", style = MaterialTheme.typography.bodySmall)
                            Text(ExportPrintUtils.formatCurrency(ret.totalRefund, settings.currencyCode), color = StatusCrimson)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { historyCustomer = null }) { Text(strings.close) } }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReturnsScreen(
    viewModel: AshriViewModel,
    strings: AppStrings,
    modifier: Modifier = Modifier
) {
    val invoices by viewModel.saleInvoices.collectAsStateWithLifecycle()
    val saleItems by viewModel.saleItems.collectAsStateWithLifecycle()
    val returnRecords by viewModel.returnRecords.collectAsStateWithLifecycle()
    val products by viewModel.products.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val palette = LocalAshriGlass.current
    val context = LocalContext.current

    val canCancelOrReturn = viewModel.hasPermission(AppPermission.CANCEL_INVOICE)

    var invoiceSearch by remember { mutableStateOf("") }
    var selectedInvoice by remember { mutableStateOf<SaleInvoiceEntity?>(null) }

    val matchingInvoices = remember(invoices, invoiceSearch) {
        val q = invoiceSearch.trim().lowercase()
        invoices.filter { q.isBlank() || it.invoiceNumber.lowercase().contains(q) || it.customerName.lowercase().contains(q) }
    }

    Column(modifier = modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        LiquidGlassCard(contentPadding = PaddingValues(12.dp)) {
            OutlinedTextField(
                value = invoiceSearch,
                onValueChange = { invoiceSearch = it },
                label = { Text("البحث عن فاتورة برقم الفاتورة أو اسم العميل") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("returns_invoice_search")
            )
        }

        Text("الفواتير المتاحة للإرجاع / الاستبدال", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
        LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(matchingInvoices.take(15), key = { it.id }) { inv ->
                LiquidGlassCard(onClick = { if (canCancelOrReturn) selectedInvoice = inv }, contentPadding = PaddingValues(12.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("${inv.invoiceNumber} • ${inv.customerName}", style = MaterialTheme.typography.titleSmall, color = palette.textPrimary)
                            Text("${ExportPrintUtils.formatDateTime(inv.createdAt)} • ${inv.status.name}", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(ExportPrintUtils.formatCurrency(inv.totalAmount, settings.currencyCode), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                            if (canCancelOrReturn) {
                                OutlinedButton(onClick = { selectedInvoice = inv }) {
                                    Text("إرجاع")
                                }
                            }
                        }
                    }
                }
            }
            item {
                Spacer(Modifier.height(8.dp))
                Text("سجل المرتجعات (${returnRecords.size})", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
            }
            if (returnRecords.isEmpty()) {
                item { EmptyGlassState(Icons.Default.AssignmentReturn, strings.noData) }
            } else {
                items(returnRecords, key = { "ret_${it.id}" }) { ret ->
                    LiquidGlassCard(tinted = true, contentPadding = PaddingValues(12.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("${ret.returnNumber} ← ${ret.originalInvoiceNumber}", style = MaterialTheme.typography.titleSmall)
                                Text("${ret.reason} • ${ret.refundMethod.name} • ${if (ret.restockAccepted) "أُعيد للمخزون" else "تالف/غير معاد"}", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(ExportPrintUtils.formatCurrency(ret.totalRefund, settings.currencyCode), fontWeight = FontWeight.Bold, color = StatusCrimson)
                                IconButton(onClick = {
                                    val logoUri = ExportPrintUtils.loadOfficialLogoDataUri(context)
                                    val html = ExportPrintUtils.buildReturnReceiptHtml(ret, settings, logoUri)
                                    ExportPrintUtils.printHtmlDocument(context, ret.returnNumber, html, settings.printerFormat) { res ->
                                        viewModel.showToast(res.message, !res.ok)
                                    }
                                }) {
                                    Icon(Icons.Default.Print, contentDescription = strings.print)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (selectedInvoice != null) {
        val inv = selectedInvoice!!
        val items = remember(saleItems, inv.id) { saleItems.filter { it.invoiceId == inv.id } }
        val returnQtys = remember { mutableStateMapOf<Long, Int>() }
        var reason by remember { mutableStateOf("") }
        var refundMethod by remember { mutableStateOf(RefundMethod.CASH) }
        var restockAccepted by remember { mutableStateOf(true) }
        var exchangeProdId by remember { mutableStateOf<Long?>(null) }
        var exExpanded by remember { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { selectedInvoice = null },
            title = { Text("إرجاع من الفاتورة ${inv.invoiceNumber}") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items.forEach { item ->
                        val maxReturnable = (item.quantity - item.returnedQuantity).coerceAtLeast(0)
                        val cur = returnQtys[item.id] ?: 0
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(item.productName, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                                Text("متاح للإرجاع: $maxReturnable", style = MaterialTheme.typography.labelSmall)
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                TextButton(onClick = { if (cur > 0) returnQtys[item.id] = cur - 1 }) { Text("-") }
                                Text("$cur")
                                TextButton(onClick = { if (cur < maxReturnable) returnQtys[item.id] = cur + 1 }) { Text("+") }
                            }
                        }
                    }
                    HorizontalDivider()
                    OutlinedTextField(value = reason, onValueChange = { reason = it }, label = { Text("سبب الإرجاع") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(
                            RefundMethod.CASH to "نقداً",
                            RefundMethod.STORE_CREDIT to "رصيد متجر",
                            RefundMethod.EXCHANGE to "استبدال"
                        ).forEach { (m, label) ->
                            GlassFilterChip(label, refundMethod == m, { refundMethod = m }, Modifier.weight(1f))
                        }
                    }
                    if (refundMethod == RefundMethod.EXCHANGE) {
                        ExposedDropdownMenuBox(expanded = exExpanded, onExpandedChange = { exExpanded = !exExpanded }) {
                            val exName = products.firstOrNull { it.id == exchangeProdId }?.name ?: "اختر منتج الاستبدال"
                            OutlinedTextField(value = exName, onValueChange = {}, readOnly = true, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(exExpanded) }, modifier = Modifier.menuAnchor().fillMaxWidth())
                            ExposedDropdownMenu(expanded = exExpanded, onDismissRequest = { exExpanded = false }) {
                                products.filter { !it.isArchived && it.quantity > 0 }.forEach { pr ->
                                    DropdownMenuItem(text = { Text("${pr.name} (${pr.sellingPrice})") }, onClick = { exchangeProdId = pr.id; exExpanded = false })
                                }
                            }
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = restockAccepted, onCheckedChange = { restockAccepted = it })
                        Text("المنتج سليم وصالح لإعادة البيع (إرجاع للمخزون)", style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val reqs = returnQtys.entries.map { ReturnLineRequest(it.key, it.value) }
                    viewModel.processReturn(inv.id, reqs, reason, refundMethod, restockAccepted, exchangeProdId) {
                        selectedInvoice = null
                    }
                }) { Text("تأكيد المرتجع") }
            },
            dismissButton = { TextButton(onClick = { selectedInvoice = null }) { Text(strings.cancel) } }
        )
    }
}
