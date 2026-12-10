package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AttachMoney
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.entity.AppPermission
import com.example.data.repository.AshriRepository
import com.example.data.repository.ExportPrintUtils
import com.example.ui.components.AshriOfficialLogoBadge
import com.example.ui.components.CategorySalesBreakdown
import com.example.ui.components.CategorySlice
import com.example.ui.components.ChartBarPoint
import com.example.ui.components.GlassBadge
import com.example.ui.components.GlassFilterChip
import com.example.ui.components.LiquidGlassCard
import com.example.ui.components.SalesProfitTrendChart
import com.example.ui.components.StatGlassCard
import com.example.ui.i18n.AppStrings
import com.example.ui.theme.AshriBurgundy
import com.example.ui.theme.AshriChampagneGold
import com.example.ui.theme.AshriDustyRose
import com.example.ui.theme.LocalAshriGlass
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusCrimson
import com.example.ui.theme.StatusEmerald
import com.example.ui.viewmodel.AppDestination
import com.example.ui.viewmodel.AshriViewModel
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private enum class DashRange { TODAY, DAYS_7, DAYS_30, ALL }

@Composable
fun DashboardScreen(
    viewModel: AshriViewModel,
    strings: AppStrings,
    modifier: Modifier = Modifier
) {
    val invoices by viewModel.saleInvoices.collectAsStateWithLifecycle()
    val saleItems by viewModel.saleItems.collectAsStateWithLifecycle()
    val purchases by viewModel.purchaseInvoices.collectAsStateWithLifecycle()
    val products by viewModel.products.collectAsStateWithLifecycle()
    val categories by viewModel.categories.collectAsStateWithLifecycle()
    val expenses by viewModel.expenses.collectAsStateWithLifecycle()
    val returns by viewModel.returnRecords.collectAsStateWithLifecycle()
    val customers by viewModel.customers.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val palette = LocalAshriGlass.current

    var range by remember { mutableStateOf(DashRange.DAYS_30) }
    val showProfit = viewModel.hasPermission(AppPermission.VIEW_PROFIT_LOSS)
    val canSeeFinancials = viewModel.hasPermission(AppPermission.VIEW_FINANCIALS)
    val canSeeSales = viewModel.hasPermission(AppPermission.VIEW_SALES) || canSeeFinancials
    val canCreatePos = viewModel.hasPermission(AppPermission.CREATE_INVOICE)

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

    val fromTs = when (range) {
        DashRange.TODAY -> startOfToday
        DashRange.DAYS_7 -> now - 7L * 86_400_000L
        DashRange.DAYS_30 -> now - 30L * 86_400_000L
        DashRange.ALL -> null
    }

    val summary = remember(invoices, saleItems, returns, expenses, customers, products, fromTs) {
        AshriRepository.calculateAccounting(invoices, saleItems, returns, expenses, customers, products, fromTs, null)
    }
    val todaySales = remember(invoices, startOfToday) {
        invoices.filter { it.createdAt >= startOfToday }.sumOf { it.totalAmount }
    }
    val monthlySales = remember(invoices, startOfMonth) {
        invoices.filter { it.createdAt >= startOfMonth }.sumOf { it.totalAmount }
    }
    val todayExpenses = remember(expenses, startOfToday) {
        expenses.filter { it.expenseDate >= startOfToday }.sumOf { it.amount }
    }
    val activeProducts = remember(products) { products.filter { !it.isArchived } }
    val lowStockCount = remember(activeProducts) { activeProducts.count { it.quantity in 1..it.minStock } }
    val outOfStockCount = remember(activeProducts) { activeProducts.count { it.quantity <= 0 } }
    val filteredInvoiceCount = remember(invoices, fromTs) {
        invoices.count { fromTs == null || it.createdAt >= fromTs }
    }

    // 7-day trend points
    val trendPoints = remember(invoices, saleItems, expenses, showProfit, canSeeFinancials) {
        if (!canSeeFinancials) return@remember emptyList()
        val dayFmt = SimpleDateFormat("dd/MM", Locale.US)
        (6 downTo 0).map { offset ->
            val dayStart = startOfToday - offset * 86_400_000L
            val dayEnd = dayStart + 86_400_000L
            val dayInvs = invoices.filter { it.createdAt in dayStart until dayEnd }
            val dayIds = dayInvs.map { it.id }.toSet()
            val daySales = dayInvs.sumOf { it.totalAmount }
            val dayCogs = if (showProfit) {
                saleItems.filter { it.invoiceId in dayIds }
                    .sumOf { (it.quantity - it.returnedQuantity).coerceAtLeast(0) * it.historicalCost }
            } else 0.0
            val dayExp = expenses.filter { it.expenseDate in dayStart until dayEnd }.sumOf { it.amount }
            ChartBarPoint(
                label = dayFmt.format(Date(dayStart)),
                sales = daySales,
                profit = if (showProfit) (daySales - dayCogs - dayExp) else 0.0
            )
        }
    }

    // Category breakdown
    val categorySlices = remember(saleItems, products, categories, fromTs) {
        val prodMap = products.associateBy { it.id }
        val catMap = categories.associateBy { it.id }
        val invIds = invoices.filter { fromTs == null || it.createdAt >= fromTs }.map { it.id }.toSet()
        val totalsByCat = mutableMapOf<Long, Double>()
        saleItems.filter { it.invoiceId in invIds }.forEach { item ->
            val catId = prodMap[item.productId]?.categoryId ?: 0L
            totalsByCat[catId] = (totalsByCat[catId] ?: 0.0) + item.lineTotal
        }
        val colors = listOf(AshriBurgundy, AshriChampagneGold, AshriDustyRose, StatusEmerald, StatusAmber)
        totalsByCat.entries.sortedByDescending { it.value }.mapIndexed { idx, entry ->
            val cat = catMap[entry.key]
            val label = if (strings.isArabic) cat?.nameAr ?: "أخرى" else cat?.nameEn ?: "Other"
            CategorySlice(label, entry.value, colors[idx % colors.size])
        }
    }

    // Best sellers
    val bestSellers = remember(saleItems, fromTs) {
        val invIds = invoices.filter { fromTs == null || it.createdAt >= fromTs }.map { it.id }.toSet()
        saleItems.filter { it.invoiceId in invIds }
            .groupBy { it.productName }
            .map { (name, items) -> Triple(name, items.sumOf { it.quantity - it.returnedQuantity }, items.sumOf { it.lineTotal }) }
            .sortedByDescending { it.second }
            .take(5)
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            LiquidGlassCard(tinted = true, contentPadding = PaddingValues(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        AshriOfficialLogoBadge(
                            cornerRadius = 18,
                            modifier = Modifier.size(76.dp)
                        )
                        Spacer(Modifier.width(14.dp))
                        Column {
                            Text(
                                text = "${settings.storeNameAr} | ${settings.storeNameEn}",
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                color = palette.accentPrimary
                            )
                            Text(
                                text = "— جمال في كل تفصيله —",
                                style = MaterialTheme.typography.bodyMedium,
                                color = AshriChampagneGold
                            )
                            Text(
                                text = settings.address,
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.textSecondary
                            )
                        }
                    }
                    if (canCreatePos) {
                        Spacer(Modifier.width(10.dp))
                        Button(
                            onClick = { viewModel.navigate(AppDestination.POS) },
                            shape = RoundedCornerShape(50),
                            colors = ButtonDefaults.buttonColors(containerColor = AshriBurgundy),
                            modifier = Modifier.testTag("dash_quick_pos")
                        ) {
                            Icon(Icons.Default.PointOfSale, contentDescription = strings.navPos)
                            Spacer(Modifier.width(6.dp))
                            Text(strings.navPos)
                        }
                    }
                }
            }
        }

        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    GlassFilterChip(strings.filterToday, range == DashRange.TODAY, { range = DashRange.TODAY }, Modifier.testTag("dash_filter_today"))
                }
                item {
                    GlassFilterChip(strings.filter7Days, range == DashRange.DAYS_7, { range = DashRange.DAYS_7 }, Modifier.testTag("dash_filter_7d"))
                }
                item {
                    GlassFilterChip(strings.filter30Days, range == DashRange.DAYS_30, { range = DashRange.DAYS_30 }, Modifier.testTag("dash_filter_30d"))
                }
                item {
                    GlassFilterChip(strings.filterAll, range == DashRange.ALL, { range = DashRange.ALL }, Modifier.testTag("dash_filter_all"))
                }
            }
        }

        item {
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val cols = when {
                    maxWidth >= 900.dp -> 4
                    maxWidth >= 560.dp -> 2
                    else -> 2
                }
                val kpis = buildList {
                    if (canSeeSales) {
                        add(Triple(strings.todaySales, ExportPrintUtils.formatCurrency(todaySales, settings.currencyCode), Icons.Default.PointOfSale to AshriBurgundy))
                        add(Triple(strings.monthlySales, ExportPrintUtils.formatCurrency(monthlySales, settings.currencyCode), Icons.AutoMirrored.Filled.TrendingUp to AshriChampagneGold))
                    }
                    if (showProfit) {
                        add(Triple(strings.netProfit, ExportPrintUtils.formatCurrency(summary.netProfit, settings.currencyCode), Icons.Default.AttachMoney to StatusEmerald))
                    }
                    if (canSeeSales) {
                        add(Triple(strings.totalInvoices, filteredInvoiceCount.toString(), Icons.Default.ReceiptLong to AshriDustyRose))
                    }
                    add(Triple(strings.totalProducts, activeProducts.size.toString(), Icons.Default.ShoppingBag to AshriBurgundy))
                    if (canSeeFinancials) {
                        add(Triple(strings.inventoryValue, ExportPrintUtils.formatCurrency(summary.inventoryValuation, settings.currencyCode), Icons.Default.Inventory2 to AshriChampagneGold))
                        add(Triple(strings.todayExpenses, ExportPrintUtils.formatCurrency(todayExpenses, settings.currencyCode), Icons.Default.AccountBalanceWallet to StatusAmber))
                    }
                    add(Triple("${strings.lowStockAlert} / ${strings.outOfStockAlert}", "$lowStockCount / $outOfStockCount", Icons.Default.WarningAmber to StatusCrimson))
                }
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    kpis.chunked(cols).forEach { rowItems ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            rowItems.forEach { (title, value, iconAccent) ->
                                StatGlassCard(
                                    title = title,
                                    value = value,
                                    icon = iconAccent.first,
                                    accentColor = iconAccent.second,
                                    modifier = Modifier.weight(1f),
                                    onClick = {
                                        if (title.contains(strings.lowStockAlert)) {
                                            viewModel.navigate(AppDestination.INVENTORY)
                                        }
                                    }
                                )
                            }
                            repeat(cols - rowItems.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
        }

        if (canSeeFinancials) {
            item {
                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val wide = maxWidth >= 780.dp
                    if (wide) {
                        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.fillMaxWidth()) {
                            LiquidGlassCard(modifier = Modifier.weight(1.3f)) {
                                Text(strings.dailySalesChart, style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                                Spacer(Modifier.height(12.dp))
                                SalesProfitTrendChart(trendPoints, settings.currencyCode)
                            }
                            LiquidGlassCard(modifier = Modifier.weight(1f)) {
                                Text(strings.categorySalesChart, style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                                Spacer(Modifier.height(12.dp))
                                if (categorySlices.isEmpty()) {
                                    Text(strings.noData, color = palette.textSecondary)
                                } else {
                                    CategorySalesBreakdown(categorySlices, settings.currencyCode)
                                }
                            }
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                                Text(strings.dailySalesChart, style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                                Spacer(Modifier.height(12.dp))
                                SalesProfitTrendChart(trendPoints, settings.currencyCode)
                            }
                            LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                                Text(strings.categorySalesChart, style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                                Spacer(Modifier.height(12.dp))
                                if (categorySlices.isEmpty()) {
                                    Text(strings.noData, color = palette.textSecondary)
                                } else {
                                    CategorySalesBreakdown(categorySlices, settings.currencyCode)
                                }
                            }
                        }
                    }
                }
            }
        }

        if (canSeeSales) {
            item {
                LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                    Text(strings.bestSellers, style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                    Spacer(Modifier.height(10.dp))
                    if (bestSellers.isEmpty()) {
                        Text(strings.noData, color = palette.textSecondary)
                    } else {
                        bestSellers.forEachIndexed { idx, (name, qty, total) ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                    GlassBadge(text = "#${idx + 1}", color = AshriChampagneGold)
                                    Spacer(Modifier.width(10.dp))
                                    Text(name, style = MaterialTheme.typography.bodyMedium, color = palette.textPrimary)
                                }
                                Text(
                                    text = if (canSeeFinancials) "$qty • ${ExportPrintUtils.formatCurrency(total, settings.currencyCode)}" else "$qty",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            if (idx < bestSellers.lastIndex) HorizontalDivider(color = palette.glassBorderSubtle.copy(alpha = 0.35f))
                        }
                    }
                }
            }
        }

        if (canSeeSales || canSeeFinancials) {
            item {
                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val wide = maxWidth >= 780.dp
                    val recentSalesCard: @Composable (Modifier) -> Unit = { mod ->
                        LiquidGlassCard(modifier = mod) {
                            Text(strings.recentSales, style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                            Spacer(Modifier.height(10.dp))
                            if (invoices.isEmpty()) {
                                Text(strings.noData, color = palette.textSecondary)
                            } else {
                                invoices.take(5).forEach { inv ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 6.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(inv.invoiceNumber, style = MaterialTheme.typography.labelLarge, color = palette.textPrimary)
                                            Text("${inv.customerName} • ${ExportPrintUtils.formatDateTime(inv.createdAt)}", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                                        }
                                        Text(
                                            ExportPrintUtils.formatCurrency(inv.totalAmount, settings.currencyCode),
                                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                            color = StatusEmerald
                                        )
                                    }
                                }
                            }
                        }
                    }
                    val recentPurchasesCard: @Composable (Modifier) -> Unit = { mod ->
                        LiquidGlassCard(modifier = mod) {
                            Text(strings.recentPurchases, style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                            Spacer(Modifier.height(10.dp))
                            if (purchases.isEmpty()) {
                                Text(strings.noData, color = palette.textSecondary)
                            } else {
                                purchases.take(5).forEach { pur ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 6.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(pur.invoiceNumber, style = MaterialTheme.typography.labelLarge, color = palette.textPrimary)
                                            Text("${pur.supplierName} • ${ExportPrintUtils.formatDate(pur.createdAt)}", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                                        }
                                        Text(
                                            ExportPrintUtils.formatCurrency(pur.totalAmount, settings.currencyCode),
                                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                            color = AshriChampagneGold
                                        )
                                    }
                                }
                            }
                        }
                    }
                    when {
                        wide && canSeeSales && canSeeFinancials -> {
                            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                recentSalesCard(Modifier.weight(1f))
                                recentPurchasesCard(Modifier.weight(1f))
                            }
                        }
                        canSeeSales && canSeeFinancials -> {
                            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                                recentSalesCard(Modifier.fillMaxWidth())
                                recentPurchasesCard(Modifier.fillMaxWidth())
                            }
                        }
                        canSeeSales -> recentSalesCard(Modifier.fillMaxWidth())
                        else -> recentPurchasesCard(Modifier.fillMaxWidth())
                    }
                }
            }
        }
    }
}
