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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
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
import com.example.data.entity.CashMovementType
import com.example.data.entity.ExpenseCategory
import com.example.data.entity.ShiftStatus
import com.example.data.repository.ExportPrintUtils
import com.example.ui.components.EmptyGlassState
import com.example.ui.components.GlassBadge
import com.example.ui.components.LiquidGlassCard
import com.example.ui.components.StatGlassCard
import com.example.ui.i18n.AppStrings
import com.example.ui.theme.AshriBurgundy
import com.example.ui.theme.AshriChampagneGold
import com.example.ui.theme.LocalAshriGlass
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusCrimson
import com.example.ui.theme.StatusEmerald
import com.example.ui.viewmodel.AshriViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExpensesScreen(
    viewModel: AshriViewModel,
    strings: AppStrings,
    modifier: Modifier = Modifier
) {
    val expenses by viewModel.expenses.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val palette = LocalAshriGlass.current

    var showAddDialog by remember { mutableStateOf(false) }

    Column(modifier = modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column {
                Text(strings.navExpenses, style = MaterialTheme.typography.titleLarge, color = palette.textPrimary)
                Text("${strings.total}: ${ExportPrintUtils.formatCurrency(expenses.sumOf { it.amount }, settings.currencyCode)}", style = MaterialTheme.typography.bodySmall, color = StatusCrimson)
            }
            Button(onClick = { showAddDialog = true }, modifier = Modifier.testTag("expenses_add_button")) {
                Icon(Icons.Default.Add, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text(strings.add)
            }
        }

        if (expenses.isEmpty()) {
            EmptyGlassState(Icons.Default.AccountBalanceWallet, strings.noData)
        } else {
            LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(expenses, key = { it.id }) { exp ->
                    LiquidGlassCard(contentPadding = PaddingValues(14.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(exp.description, style = MaterialTheme.typography.titleSmall, color = palette.textPrimary)
                                Text("${exp.category.name} • ${ExportPrintUtils.formatDate(exp.expenseDate)} • ${exp.userName}", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(ExportPrintUtils.formatCurrency(exp.amount, settings.currencyCode), fontWeight = FontWeight.Bold, color = StatusCrimson)
                                GlassBadge(if (exp.paidFromCashDrawer) "من الخزينة" else "تحويل/خارجي", AshriChampagneGold)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        var cat by remember { mutableStateOf(ExpenseCategory.OTHER) }
        var expanded by remember { mutableStateOf(false) }
        var amountText by remember { mutableStateOf("") }
        var desc by remember { mutableStateOf("") }
        var fromDrawer by remember { mutableStateOf(true) }

        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text(strings.navExpenses) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = !expanded }) {
                        OutlinedTextField(value = cat.name, onValueChange = {}, readOnly = true, label = { Text(strings.category) }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) }, modifier = Modifier.menuAnchor().fillMaxWidth())
                        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                            ExpenseCategory.entries.forEach { c ->
                                DropdownMenuItem(text = { Text(c.name) }, onClick = { cat = c; expanded = false })
                            }
                        }
                    }
                    OutlinedTextField(value = amountText, onValueChange = { amountText = it }, label = { Text("المبلغ") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("الوصف") }, modifier = Modifier.fillMaxWidth())
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = fromDrawer, onCheckedChange = { fromDrawer = it })
                        Text("خصم من درج النقدية (الوردية الحالية)", style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val amt = amountText.toDoubleOrNull() ?: 0.0
                    viewModel.addExpense(cat, amt, desc, fromDrawer) { showAddDialog = false }
                }) { Text(strings.save) }
            },
            dismissButton = { TextButton(onClick = { showAddDialog = false }) { Text(strings.cancel) } }
        )
    }
}

@Composable
fun CashRegisterScreen(
    viewModel: AshriViewModel,
    strings: AppStrings,
    modifier: Modifier = Modifier
) {
    val openShift by viewModel.openShift.collectAsStateWithLifecycle()
    val shifts by viewModel.cashShifts.collectAsStateWithLifecycle()
    val movements by viewModel.cashMovements.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val palette = LocalAshriGlass.current

    var showOpenDialog by remember { mutableStateOf(false) }
    var showCloseDialog by remember { mutableStateOf(false) }
    var cashMovementDialog by remember { mutableStateOf<CashMovementType?>(null) }

    LazyColumn(
        modifier = modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            val active = openShift
            if (active == null) {
                LiquidGlassCard(tinted = true) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(strings.noOpenShift, style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                            Text("افتح وردية جديدة لبدء تتبع النقدية والمبيعات", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                        }
                        Button(onClick = { showOpenDialog = true }, modifier = Modifier.testTag("cash_open_shift_button")) {
                            Icon(Icons.Default.LockOpen, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text(strings.openShift)
                        }
                    }
                }
            } else {
                LiquidGlassCard(strong = true) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column {
                                GlassBadge(strings.activeShift, StatusEmerald)
                                Spacer(Modifier.height(4.dp))
                                Text("${active.openedByName} • ${ExportPrintUtils.formatDateTime(active.openedAt)}", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                            }
                            Button(onClick = { showCloseDialog = true }, modifier = Modifier.testTag("cash_close_shift_button")) {
                                Icon(Icons.Default.Lock, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text(strings.closeShift)
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                            StatGlassCard(strings.openingBalance, ExportPrintUtils.formatCurrency(active.openingBalance, settings.currencyCode), icon = Icons.Default.AccountBalanceWallet, accentColor = AshriChampagneGold, modifier = Modifier.weight(1f))
                            StatGlassCard(strings.expectedBalance, ExportPrintUtils.formatCurrency(active.expectedClosingBalance, settings.currencyCode), icon = Icons.Default.PointOfSale, accentColor = StatusEmerald, modifier = Modifier.weight(1f))
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("${strings.cash}: +${ExportPrintUtils.formatCurrency(active.cashSales, settings.currencyCode)}", color = StatusEmerald, style = MaterialTheme.typography.bodySmall)
                            Text("${strings.bankTransfer} (منفصل): ${ExportPrintUtils.formatCurrency(active.bankTransfers, settings.currencyCode)}", color = AshriChampagneGold, style = MaterialTheme.typography.bodySmall)
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("مصروفات نقدية: -${ExportPrintUtils.formatCurrency(active.cashExpenses, settings.currencyCode)}", color = StatusCrimson, style = MaterialTheme.typography.bodySmall)
                            Text("إيداعات/سحوبات: +${active.cashDeposits.toLong()} / -${active.cashWithdrawals.toLong()}", color = palette.textSecondary, style = MaterialTheme.typography.bodySmall)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { cashMovementDialog = CashMovementType.DEPOSIT }, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Default.ArrowDownward, contentDescription = null)
                                Spacer(Modifier.width(4.dp))
                                Text(strings.depositCash)
                            }
                            OutlinedButton(onClick = { cashMovementDialog = CashMovementType.WITHDRAWAL }, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Default.ArrowUpward, contentDescription = null)
                                Spacer(Modifier.width(4.dp))
                                Text(strings.withdrawCash)
                            }
                        }
                    }
                }
            }
        }

        item {
            Text("سجل الورديات وإغلاق الصندوق (${shifts.size})", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
        }
        items(shifts, key = { it.id }) { sh ->
            LiquidGlassCard(contentPadding = PaddingValues(12.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("${sh.openedByName} • ${ExportPrintUtils.formatDateTime(sh.openedAt)}", style = MaterialTheme.typography.titleSmall)
                        Text("الافتتاحي: ${ExportPrintUtils.formatCurrency(sh.openingBalance, settings.currencyCode)} | مبيعات نقدية: ${ExportPrintUtils.formatCurrency(sh.cashSales, settings.currencyCode)} | تحويل بنكي: ${ExportPrintUtils.formatCurrency(sh.bankTransfers, settings.currencyCode)}", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                        if (sh.status == ShiftStatus.CLOSED) {
                            Text("المتوقع: ${ExportPrintUtils.formatCurrency(sh.expectedClosingBalance, settings.currencyCode)} | الفعلي: ${ExportPrintUtils.formatCurrency(sh.actualClosingBalance ?: 0.0, settings.currencyCode)}", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    GlassBadge(
                        text = if (sh.status == ShiftStatus.OPEN) "مفتوحة" else "مغلقة (${"%.0f".format(sh.difference)})",
                        color = if (sh.status == ShiftStatus.OPEN) StatusEmerald else if (sh.difference == 0.0) AshriChampagneGold else StatusAmber
                    )
                }
            }
        }
    }

    if (showOpenDialog) {
        var openText by remember { mutableStateOf("50000") }
        var notes by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showOpenDialog = false },
            title = { Text(strings.openShift) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = openText, onValueChange = { openText = it }, label = { Text(strings.openingBalance) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("ملاحظات") }, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(onClick = { viewModel.openCashShift(openText.toDoubleOrNull() ?: 0.0, notes) { showOpenDialog = false } }) { Text(strings.openShift) }
            },
            dismissButton = { TextButton(onClick = { showOpenDialog = false }) { Text(strings.cancel) } }
        )
    }

    if (showCloseDialog && openShift != null) {
        val active = openShift!!
        var actualText by remember { mutableStateOf(active.expectedClosingBalance.toLong().toString()) }
        var notes by remember { mutableStateOf("") }
        val actualVal = actualText.toDoubleOrNull() ?: 0.0
        val diff = actualVal - active.expectedClosingBalance
        AlertDialog(
            onDismissRequest = { showCloseDialog = false },
            title = { Text(strings.closeShift) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${strings.expectedBalance}: ${ExportPrintUtils.formatCurrency(active.expectedClosingBalance, settings.currencyCode)}", fontWeight = FontWeight.Bold)
                    OutlinedTextField(value = actualText, onValueChange = { actualText = it }, label = { Text(strings.actualBalance) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth())
                    Text("${strings.difference}: ${ExportPrintUtils.formatCurrency(diff, settings.currencyCode)}", color = if (diff == 0.0) StatusEmerald else StatusCrimson)
                    OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("ملاحظات الإغلاق") }, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(onClick = { viewModel.closeCashShift(actualVal, notes) { showCloseDialog = false } }) { Text(strings.closeShift) }
            },
            dismissButton = { TextButton(onClick = { showCloseDialog = false }) { Text(strings.cancel) } }
        )
    }

    if (cashMovementDialog != null) {
        val type = cashMovementDialog!!
        var amtText by remember { mutableStateOf("") }
        var reason by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { cashMovementDialog = null },
            title = { Text(if (type == CashMovementType.DEPOSIT) strings.depositCash else strings.withdrawCash) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = amtText, onValueChange = { amtText = it }, label = { Text("المبلغ") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = reason, onValueChange = { reason = it }, label = { Text("السبب") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(onClick = { viewModel.addCashMovement(type, amtText.toDoubleOrNull() ?: 0.0, reason) { cashMovementDialog = null } }) { Text(strings.save) }
            },
            dismissButton = { TextButton(onClick = { cashMovementDialog = null }) { Text(strings.cancel) } }
        )
    }
}
