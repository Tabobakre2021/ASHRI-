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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Inventory
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import com.example.data.entity.AppPermission
import com.example.data.entity.ProductEntity
import com.example.data.repository.ExportPrintUtils
import com.example.ui.components.EmptyGlassState
import com.example.ui.components.GlassBadge
import com.example.ui.components.GlassFilterChip
import com.example.ui.components.LiquidGlassCard
import com.example.ui.components.StatGlassCard
import com.example.ui.i18n.AppStrings
import com.example.ui.theme.AshriChampagneGold
import com.example.ui.theme.LocalAshriGlass
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusCrimson
import com.example.ui.theme.StatusEmerald
import com.example.ui.viewmodel.AshriViewModel

private enum class InventoryTab { ALL, LOW_STOCK, OUT_OF_STOCK, EXPIRING, MOVEMENTS }

@Composable
fun InventoryScreen(
    viewModel: AshriViewModel,
    strings: AppStrings,
    modifier: Modifier = Modifier
) {
    val products by viewModel.products.collectAsStateWithLifecycle()
    val saleItems by viewModel.saleItems.collectAsStateWithLifecycle()
    val purchaseItems by viewModel.purchaseItems.collectAsStateWithLifecycle()
    val movements by viewModel.stockMovements.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val palette = LocalAshriGlass.current

    val canSeeFinancials = viewModel.hasPermission(AppPermission.VIEW_FINANCIALS) || viewModel.hasPermission(AppPermission.VIEW_PROFIT_LOSS)
    val canAdjustStock = viewModel.hasPermission(AppPermission.EDIT_PRODUCT)

    var selectedTab by remember { mutableStateOf(InventoryTab.ALL) }
    var adjustTarget by remember { mutableStateOf<ProductEntity?>(null) }

    val active = remember(products) { products.filter { !it.isArchived } }
    val now = System.currentTimeMillis()
    val thirtyDays = 30L * 86_400_000L

    val totalValuation = remember(active) { active.sumOf { it.quantity * it.purchasePrice } }
    val lowCount = remember(active) { active.count { it.quantity in 1..it.minStock } }
    val outCount = remember(active) { active.count { it.quantity <= 0 } }
    val expiringCount = remember(active) { active.count { it.expirationDate != null && it.expirationDate - now <= thirtyDays } }

    val soldByProd = remember(saleItems) { saleItems.groupBy { it.productId }.mapValues { (_, l) -> l.sumOf { it.quantity - it.returnedQuantity } } }
    val purchasedByProd = remember(purchaseItems) { purchaseItems.groupBy { it.productId }.mapValues { (_, l) -> l.sumOf { it.quantity } } }

    val filteredProducts = remember(active, selectedTab) {
        when (selectedTab) {
            InventoryTab.ALL -> active
            InventoryTab.LOW_STOCK -> active.filter { it.quantity in 1..it.minStock }
            InventoryTab.OUT_OF_STOCK -> active.filter { it.quantity <= 0 }
            InventoryTab.EXPIRING -> active.filter { it.expirationDate != null && it.expirationDate - now <= thirtyDays }
            InventoryTab.MOVEMENTS -> emptyList()
        }
    }

    Column(
        modifier = modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            if (canSeeFinancials) {
                StatGlassCard(strings.inventoryValue, ExportPrintUtils.formatCurrency(totalValuation, settings.currencyCode), icon = Icons.Default.Inventory, accentColor = AshriChampagneGold, modifier = Modifier.weight(1f))
            } else {
                StatGlassCard(strings.totalProducts, "${active.size}", icon = Icons.Default.Inventory, accentColor = AshriChampagneGold, modifier = Modifier.weight(1f))
            }
            StatGlassCard(strings.lowStockAlert, "$lowCount", icon = Icons.Default.WarningAmber, accentColor = StatusAmber, modifier = Modifier.weight(1f))
            StatGlassCard(strings.outOfStockAlert, "$outCount", icon = Icons.Default.WarningAmber, accentColor = StatusCrimson, modifier = Modifier.weight(1f))
        }

        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            item { GlassFilterChip(strings.all, selectedTab == InventoryTab.ALL, { selectedTab = InventoryTab.ALL }) }
            item { GlassFilterChip("${strings.lowStockAlert} ($lowCount)", selectedTab == InventoryTab.LOW_STOCK, { selectedTab = InventoryTab.LOW_STOCK }) }
            item { GlassFilterChip("${strings.outOfStockAlert} ($outCount)", selectedTab == InventoryTab.OUT_OF_STOCK, { selectedTab = InventoryTab.OUT_OF_STOCK }) }
            item { GlassFilterChip("${strings.expiringSoon} ($expiringCount)", selectedTab == InventoryTab.EXPIRING, { selectedTab = InventoryTab.EXPIRING }) }
            item { GlassFilterChip(strings.movementHistory, selectedTab == InventoryTab.MOVEMENTS, { selectedTab = InventoryTab.MOVEMENTS }, Modifier.testTag("inv_movements_tab")) }
        }

        if (selectedTab == InventoryTab.MOVEMENTS) {
            if (movements.isEmpty()) {
                EmptyGlassState(Icons.Default.History, strings.noData)
            } else {
                LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(movements, key = { it.id }) { mov ->
                        LiquidGlassCard(contentPadding = PaddingValues(12.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(mov.productName, style = MaterialTheme.typography.titleSmall, color = palette.textPrimary)
                                    Text("${mov.movementType.name} • ${mov.reason} • ${mov.userName}", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                                    Text("${ExportPrintUtils.formatDateTime(mov.createdAt)} • ${mov.referenceId}", style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    val sign = if (mov.quantityDelta >= 0) "+" else ""
                                    GlassBadge(
                                        text = "$sign${mov.quantityDelta}",
                                        color = if (mov.quantityDelta >= 0) StatusEmerald else StatusCrimson
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    Text("${mov.previousQty} → ${mov.newQty}", style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
                                }
                            }
                        }
                    }
                }
            }
        } else {
            if (filteredProducts.isEmpty()) {
                EmptyGlassState(Icons.Default.Inventory, strings.noData)
            } else {
                LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(filteredProducts, key = { it.id }) { prod ->
                        val sold = soldByProd[prod.id] ?: 0
                        val bought = purchasedByProd[prod.id] ?: 0
                        LiquidGlassCard(contentPadding = PaddingValues(12.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(prod.name, style = MaterialTheme.typography.titleSmall, color = palette.textPrimary)
                                    val statsText = if (canSeeFinancials) {
                                        "المباع: $sold | المشتريات: $bought | التقييم: ${ExportPrintUtils.formatCurrency(prod.quantity * prod.purchasePrice, settings.currencyCode)}"
                                    } else {
                                        "المباع: $sold | الحد الأدنى: ${prod.minStock}"
                                    }
                                    Text(
                                        statsText,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = palette.textSecondary
                                    )
                                    if (prod.expirationDate != null) {
                                        Text("${strings.expiryDate}: ${ExportPrintUtils.formatDate(prod.expirationDate)}", style = MaterialTheme.typography.labelSmall, color = AshriChampagneGold)
                                    }
                                }
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    GlassBadge(
                                        text = "${prod.quantity}",
                                        color = when {
                                            prod.quantity <= 0 -> StatusCrimson
                                            prod.quantity <= prod.minStock -> StatusAmber
                                            else -> StatusEmerald
                                        }
                                    )
                                    if (canAdjustStock) {
                                        OutlinedButton(
                                            onClick = { adjustTarget = prod },
                                            modifier = Modifier.testTag("inv_adjust_${prod.id}")
                                        ) {
                                            Icon(Icons.Default.Edit, contentDescription = strings.adjustStock)
                                            Spacer(Modifier.width(4.dp))
                                            Text(strings.adjustStock)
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

    if (adjustTarget != null) {
        val prod = adjustTarget!!
        var newQtyText by remember { mutableStateOf(prod.quantity.toString()) }
        var reason by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { adjustTarget = null },
            title = { Text("${strings.adjustStock}: ${prod.name}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${strings.quantity}: ${prod.quantity}")
                    OutlinedTextField(
                        value = newQtyText,
                        onValueChange = { newQtyText = it },
                        label = { Text("الكمية الجديدة / New Quantity") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = reason,
                        onValueChange = { reason = it },
                        label = { Text("سبب التعديل / Reason") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    val q = newQtyText.toIntOrNull() ?: prod.quantity
                    viewModel.adjustStock(prod.id, q, reason) { adjustTarget = null }
                }) { Text(strings.save) }
            },
            dismissButton = {
                TextButton(onClick = { adjustTarget = null }) { Text(strings.cancel) }
            }
        )
    }
}
