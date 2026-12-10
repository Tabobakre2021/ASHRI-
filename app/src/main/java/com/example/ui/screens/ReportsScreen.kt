package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.Print
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.entity.AppPermission
import com.example.data.entity.PrinterFormat
import com.example.data.repository.AshriRepository
import com.example.data.repository.ExportPrintUtils
import com.example.ui.components.GlassBadge
import com.example.ui.components.GlassFilterChip
import com.example.ui.components.LiquidGlassCard
import com.example.ui.i18n.AppStrings
import com.example.ui.theme.AshriBurgundy
import com.example.ui.theme.AshriChampagneGold
import com.example.ui.theme.LocalAshriGlass
import com.example.ui.theme.StatusCrimson
import com.example.ui.theme.StatusEmerald
import com.example.ui.viewmodel.AshriViewModel
import kotlinx.coroutines.launch
import java.util.Calendar

enum class ReportType(val labelAr: String, val labelEn: String) {
    INVOICES_REPRINT("سجل الفواتير وإعادة الطباعة", "Invoices & Reprint"),
    DAILY_SALES("المبيعات اليومية", "Daily Sales"),
    MONTHLY_SALES("المبيعات الشهرية", "Monthly Sales"),
    ANNUAL_SALES("المبيعات السنوية", "Annual Sales"),
    CUSTOM_SALES("نطاق مخصص", "Custom Range"),
    PROFIT_LOSS("الأرباح والخسائر", "Profit & COGS"),
    EXPENSES("المصروفات", "Expenses"),
    PURCHASES("المشتريات", "Purchases"),
    INVENTORY("تقييم المخزون", "Inventory"),
    LOW_STOCK("منخفض المخزون", "Low Stock"),
    BEST_SELLERS("الأكثر مبيعاً", "Best Sellers"),
    RETURNS("المرتجعات", "Returns"),
    SUPPLIER_STATEMENTS("كشوف الموردين", "Supplier Statements"),
    CUSTOMER_STATEMENTS("كشوف العملاء", "Customer Statements"),
    CASH_REGISTER("تقارير الخزينة", "Cash Register")
}

@Composable
fun ReportsScreen(
    viewModel: AshriViewModel,
    strings: AppStrings,
    modifier: Modifier = Modifier
) {
    val invoices by viewModel.saleInvoices.collectAsStateWithLifecycle()
    val saleItems by viewModel.saleItems.collectAsStateWithLifecycle()
    val purchases by viewModel.purchaseInvoices.collectAsStateWithLifecycle()
    val products by viewModel.products.collectAsStateWithLifecycle()
    val returns by viewModel.returnRecords.collectAsStateWithLifecycle()
    val expenses by viewModel.expenses.collectAsStateWithLifecycle()
    val suppliers by viewModel.suppliers.collectAsStateWithLifecycle()
    val customers by viewModel.customers.collectAsStateWithLifecycle()
    val shifts by viewModel.cashShifts.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val palette = LocalAshriGlass.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val showProfit = viewModel.hasPermission(AppPermission.VIEW_PROFIT_LOSS)
    val canSeeFinancials = viewModel.hasPermission(AppPermission.VIEW_FINANCIALS)
    val canSeeSales = viewModel.hasPermission(AppPermission.VIEW_SALES) || viewModel.hasPermission(AppPermission.CREATE_INVOICE) || canSeeFinancials
    val canSeeInventory = viewModel.hasPermission(AppPermission.VIEW_INVENTORY)

    val availableReports = remember(showProfit, canSeeFinancials, canSeeSales, canSeeInventory) {
        ReportType.entries.filter { rt ->
            when (rt) {
                ReportType.INVOICES_REPRINT -> canSeeSales
                ReportType.DAILY_SALES,
                ReportType.MONTHLY_SALES,
                ReportType.ANNUAL_SALES,
                ReportType.CUSTOM_SALES,
                ReportType.BEST_SELLERS -> canSeeSales
                ReportType.PROFIT_LOSS -> showProfit
                ReportType.EXPENSES,
                ReportType.PURCHASES,
                ReportType.SUPPLIER_STATEMENTS,
                ReportType.CUSTOMER_STATEMENTS,
                ReportType.CASH_REGISTER -> canSeeFinancials
                ReportType.INVENTORY,
                ReportType.LOW_STOCK -> canSeeInventory || canSeeFinancials
                ReportType.RETURNS -> canSeeSales || viewModel.hasPermission(AppPermission.CANCEL_INVOICE)
            }
        }
    }

    var selectedReport by remember(availableReports) {
        mutableStateOf(
            if (ReportType.PROFIT_LOSS in availableReports) ReportType.PROFIT_LOSS
            else availableReports.firstOrNull() ?: ReportType.INVOICES_REPRINT
        )
    }
    if (selectedReport !in availableReports && availableReports.isNotEmpty()) {
        selectedReport = availableReports.first()
    }

    val now = System.currentTimeMillis()
    val startOfToday = remember(now) {
        Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }
    val startOfMonth = remember(now) {
        Calendar.getInstance().apply {
            set(Calendar.DAY_OF_MONTH, 1); set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }
    val startOfYear = remember(now) {
        Calendar.getInstance().apply {
            set(Calendar.DAY_OF_YEAR, 1); set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    val accounting = remember(invoices, saleItems, returns, expenses, customers, products) {
        AshriRepository.calculateAccounting(invoices, saleItems, returns, expenses, customers, products)
    }

    fun buildReportRows(): List<Pair<String, String>> = when (selectedReport) {
        ReportType.INVOICES_REPRINT -> invoices.map {
            "${it.invoiceNumber} • ${it.customerName} (${ExportPrintUtils.formatDateTime(it.createdAt)})" to
                ExportPrintUtils.formatCurrency(it.totalAmount, settings.currencyCode)
        }
        ReportType.DAILY_SALES -> invoices.filter { it.createdAt >= startOfToday }
            .map { "${it.invoiceNumber} (${it.customerName})" to ExportPrintUtils.formatCurrency(it.totalAmount, settings.currencyCode) }
        ReportType.MONTHLY_SALES -> invoices.filter { it.createdAt >= startOfMonth }
            .map { "${it.invoiceNumber} • ${ExportPrintUtils.formatDate(it.createdAt)}" to ExportPrintUtils.formatCurrency(it.totalAmount, settings.currencyCode) }
        ReportType.ANNUAL_SALES, ReportType.CUSTOM_SALES -> invoices.filter { it.createdAt >= startOfYear }
            .map { "${it.invoiceNumber} • ${ExportPrintUtils.formatDate(it.createdAt)}" to ExportPrintUtils.formatCurrency(it.totalAmount, settings.currencyCode) }
        ReportType.PROFIT_LOSS -> if (!showProfit) emptyList() else buildList {
            add("إجمالي المبيعات (قبل الخصم والمرتجع)" to ExportPrintUtils.formatCurrency(accounting.grossSales, settings.currencyCode))
            add("الخصومات" to "-${ExportPrintUtils.formatCurrency(accounting.totalDiscounts, settings.currencyCode)}")
            add("المرتجعات" to "-${ExportPrintUtils.formatCurrency(accounting.totalReturns, settings.currencyCode)}")
            add(strings.netSalesLabel to ExportPrintUtils.formatCurrency(accounting.netSales, settings.currencyCode))
            add(strings.cogsLabel to "-${ExportPrintUtils.formatCurrency(accounting.cogs, settings.currencyCode)}")
            add(strings.grossProfit to ExportPrintUtils.formatCurrency(accounting.grossProfit, settings.currencyCode))
            add(strings.navExpenses to "-${ExportPrintUtils.formatCurrency(accounting.operatingExpenses, settings.currencyCode)}")
            add(strings.netProfit to ExportPrintUtils.formatCurrency(accounting.netProfit, settings.currencyCode))
            add("المبيعات النقدية" to ExportPrintUtils.formatCurrency(accounting.totalCashSales, settings.currencyCode))
            add("التحويلات البنكية" to ExportPrintUtils.formatCurrency(accounting.totalBankTransfers, settings.currencyCode))
            add(strings.receivablesLabel to ExportPrintUtils.formatCurrency(accounting.totalReceivables, settings.currencyCode))
        }
        ReportType.EXPENSES -> expenses.map { "${it.description} (${it.category.name})" to ExportPrintUtils.formatCurrency(it.amount, settings.currencyCode) }
        ReportType.PURCHASES -> purchases.map { "${it.invoiceNumber} • ${it.supplierName}" to ExportPrintUtils.formatCurrency(it.totalAmount, settings.currencyCode) }
        ReportType.INVENTORY -> products.filter { !it.isArchived }.map {
            if (canSeeFinancials || showProfit) {
                "${it.name} (${it.quantity})" to ExportPrintUtils.formatCurrency(it.quantity * it.purchasePrice, settings.currencyCode)
            } else {
                it.name to "${it.quantity} قطعة"
            }
        }
        ReportType.LOW_STOCK -> products.filter { !it.isArchived && it.quantity <= it.minStock }.map { "${it.name} (الحد: ${it.minStock})" to "${it.quantity}" }
        ReportType.BEST_SELLERS -> saleItems.groupBy { it.productName }
            .map { (name, items) ->
                val qty = items.sumOf { it.quantity - it.returnedQuantity }
                val amt = items.sumOf { it.lineTotal }
                val valueStr = if (canSeeFinancials || showProfit) "$qty • ${ExportPrintUtils.formatCurrency(amt, settings.currencyCode)}" else "$qty"
                name to valueStr
            }
            .sortedByDescending { it.second }
        ReportType.RETURNS -> returns.map { "${it.returnNumber} (${it.originalInvoiceNumber})" to ExportPrintUtils.formatCurrency(it.totalRefund, settings.currencyCode) }
        ReportType.SUPPLIER_STATEMENTS -> suppliers.map { "${it.name} (مستحق: ${it.balanceDue.toLong()})" to ExportPrintUtils.formatCurrency(it.totalSupplied, settings.currencyCode) }
        ReportType.CUSTOMER_STATEMENTS -> customers.map { "${it.name} (آجل: ${it.outstandingBalance.toLong()})" to ExportPrintUtils.formatCurrency(it.totalPurchases, settings.currencyCode) }
        ReportType.CASH_REGISTER -> shifts.map { "وردية ${it.openedByName} (${it.status.name})" to ExportPrintUtils.formatCurrency(it.expectedClosingBalance, settings.currencyCode) }
    }

    val exportCsvLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv")
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val rows = buildReportRows()
                val sb = StringBuilder("\uFEFFItem,Value\n")
                rows.forEach { (k, v) -> sb.appendLine("\"${k.replace("\"", "\"\"")}\",\"${v.replace("\"", "\"\"")}\"") }
                context.contentResolver.openOutputStream(uri)?.use { it.write(sb.toString().toByteArray(Charsets.UTF_8)) }
                viewModel.showToast("تم تصدير التقرير بنجاح")
            }
        }
    }

    val reportRows = buildReportRows()

    Column(modifier = modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(strings.navReports, style = MaterialTheme.typography.titleLarge, color = palette.textPrimary)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { exportCsvLauncher.launch("ashri_report_${selectedReport.name.lowercase()}.csv") }) {
                    Icon(Icons.Default.FileDownload, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text(strings.exportCsv)
                }
                OutlinedButton(onClick = {
                    val trs = reportRows.joinToString("") { (k, v) ->
                        "<tr><td style='padding:6px;border-bottom:1px solid #eee;'>${ExportPrintUtils.escapeHtml(k)}</td><td style='padding:6px;border-bottom:1px solid #eee;text-align:left;font-weight:bold;'>${ExportPrintUtils.escapeHtml(v)}</td></tr>"
                    }
                    val html = """
                        <!DOCTYPE html><html dir="rtl" lang="ar"><head><meta charset="UTF-8" /></head>
                        <body style="font-family:sans-serif;padding:20px;">
                        <h2 style="color:#8D1525;">${ExportPrintUtils.escapeHtml(settings.storeNameAr)} - ${selectedReport.labelAr}</h2>
                        <p>${ExportPrintUtils.formatDateTime(System.currentTimeMillis())}</p>
                        <table style="width:100%;border-collapse:collapse;">$trs</table>
                        </body></html>
                    """.trimIndent()
                    ExportPrintUtils.printHtmlDocument(context, selectedReport.labelEn, html, PrinterFormat.A4) { res ->
                        viewModel.showToast(res.message, !res.ok)
                    }
                }) {
                    Icon(Icons.Default.Print, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text(strings.print)
                }
            }
        }

        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(availableReports) { rt ->
                GlassFilterChip(
                    label = if (strings.isArabic) rt.labelAr else rt.labelEn,
                    selected = selectedReport == rt,
                    onClick = { selectedReport = rt },
                    modifier = Modifier.testTag("report_tab_${rt.name.lowercase()}")
                )
            }
        }

        LiquidGlassCard(modifier = Modifier.weight(1f).fillMaxWidth()) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(if (strings.isArabic) selectedReport.labelAr else selectedReport.labelEn, style = MaterialTheme.typography.titleMedium, color = AshriBurgundy)
                GlassBadge("${if (selectedReport == ReportType.INVOICES_REPRINT) invoices.size else reportRows.size}", AshriChampagneGold)
            }
            Spacer(Modifier.height(10.dp))
            HorizontalDivider()
            Spacer(Modifier.height(8.dp))

            if (selectedReport == ReportType.INVOICES_REPRINT) {
                if (invoices.isEmpty()) {
                    Text(strings.noData, color = palette.textSecondary)
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(invoices, key = { it.id }) { inv ->
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text("${inv.invoiceNumber} • ${inv.customerName}", style = MaterialTheme.typography.labelLarge, color = palette.textPrimary)
                                    Text(
                                        "${ExportPrintUtils.formatDateTime(inv.createdAt)} • ${inv.paymentMethod.name} • ${ExportPrintUtils.formatCurrency(inv.totalAmount, settings.currencyCode)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = palette.textSecondary
                                    )
                                }
                                OutlinedButton(
                                    onClick = { viewModel.openInvoicePreview(inv) },
                                    modifier = Modifier.testTag("report_reprint_${inv.id}")
                                ) {
                                    Icon(Icons.Default.Print, contentDescription = strings.reprintInvoice)
                                    Spacer(Modifier.width(4.dp))
                                    Text(strings.reprintInvoice)
                                }
                            }
                            HorizontalDivider(color = palette.glassBorderSubtle.copy(alpha = 0.25f))
                        }
                    }
                }
            } else if (reportRows.isEmpty()) {
                Text(strings.noData, color = palette.textSecondary)
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(reportRows) { (label, value) ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(label, style = MaterialTheme.typography.bodyMedium, color = palette.textPrimary, modifier = Modifier.weight(1f))
                            Spacer(Modifier.width(12.dp))
                            Text(
                                value,
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = if (value.startsWith("-")) StatusCrimson else StatusEmerald
                            )
                        }
                        HorizontalDivider(color = palette.glassBorderSubtle.copy(alpha = 0.25f))
                    }
                }
            }
        }
    }
}
