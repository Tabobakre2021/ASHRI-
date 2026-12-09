package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Login
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Save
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
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.entity.AppPermission
import com.example.data.entity.PrinterFormat
import com.example.data.entity.UserEntity
import com.example.data.entity.UserRole
import com.example.data.repository.ExportPrintUtils
import com.example.data.repository.SecurityUtils
import com.example.ui.components.AshriOfficialLogoBadge
import com.example.ui.components.GlassBadge
import com.example.ui.components.GlassFilterChip
import com.example.ui.components.LiquidGlassCard
import com.example.ui.i18n.AppStrings
import com.example.ui.theme.AshriChampagneGold
import com.example.ui.theme.LocalAshriGlass
import com.example.ui.theme.StatusCrimson
import com.example.ui.theme.StatusEmerald
import com.example.ui.viewmodel.AshriViewModel
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UsersScreen(
    viewModel: AshriViewModel,
    strings: AppStrings,
    modifier: Modifier = Modifier
) {
    val users by viewModel.users.collectAsStateWithLifecycle()
    val activeUser by viewModel.activeUser.collectAsStateWithLifecycle()
    val logs by viewModel.activityLogs.collectAsStateWithLifecycle()
    val palette = LocalAshriGlass.current

    var editingUser by remember { mutableStateOf<UserEntity?>(null) }
    var creatingNew by remember { mutableStateOf(false) }
    var switchTarget by remember { mutableStateOf<UserEntity?>(null) }

    LazyColumn(
        modifier = modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("${strings.navUsers} (${users.size})", style = MaterialTheme.typography.titleLarge, color = palette.textPrimary)
                Button(onClick = { creatingNew = true }, modifier = Modifier.testTag("users_add_button")) {
                    Icon(Icons.Default.Add, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(strings.add)
                }
            }
        }
        items(users, key = { it.id }) { usr ->
            val isCurrent = activeUser?.id == usr.id
            LiquidGlassCard(tinted = isCurrent, contentPadding = PaddingValues(14.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(usr.fullName, style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                            if (isCurrent) GlassBadge("نشط حالياً", StatusEmerald)
                        }
                        Text("@${usr.username} • ${usr.role.name}", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (!isCurrent) {
                            OutlinedButton(onClick = { switchTarget = usr }) {
                                Icon(Icons.Default.Login, contentDescription = strings.switchUser)
                                Spacer(Modifier.width(4.dp))
                                Text(strings.switchUser)
                            }
                        }
                        IconButton(onClick = { editingUser = usr }) {
                            Icon(Icons.Default.Edit, contentDescription = strings.edit)
                        }
                    }
                }
            }
        }
        item {
            Spacer(Modifier.height(6.dp))
            Text("سجل النشاطات الحساسة (${logs.size})", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
        }
        items(logs.take(25), key = { "log_${it.id}" }) { log ->
            LiquidGlassCard(contentPadding = PaddingValues(10.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column(Modifier.weight(1f)) {
                        Text("${log.action} • ${log.userName}", style = MaterialTheme.typography.labelLarge)
                        Text(log.details, style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                    }
                    Text(ExportPrintUtils.formatDateTime(log.createdAt), style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
                }
            }
        }
    }

    if (switchTarget != null) {
        val target = switchTarget!!
        var password by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { switchTarget = null },
            title = { Text("${strings.switchUser}: ${target.fullName}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("كلمة المرور الافتراضية للتجربة: ${target.username}123", style = MaterialTheme.typography.bodySmall, color = AshriChampagneGold)
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text("كلمة المرور") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.switchUser(target.username, password) { ok -> if (ok) switchTarget = null }
                }) { Text(strings.switchUser) }
            },
            dismissButton = { TextButton(onClick = { switchTarget = null }) { Text(strings.cancel) } }
        )
    }

    if (creatingNew || editingUser != null) {
        val target = editingUser
        var username by remember { mutableStateOf(target?.username ?: "") }
        var fullName by remember { mutableStateOf(target?.fullName ?: "") }
        var password by remember { mutableStateOf("") }
        var role by remember { mutableStateOf(target?.role ?: UserRole.CASHIER) }
        var roleExpanded by remember { mutableStateOf(false) }
        var perms by remember {
            mutableStateOf(
                if (target != null) SecurityUtils.decodePermissions(target.permissionsCsv)
                else SecurityUtils.defaultPermissionsForRole(UserRole.CASHIER)
            )
        }
        var isActive by remember { mutableStateOf(target?.isActive ?: true) }

        AlertDialog(
            onDismissRequest = { creatingNew = false; editingUser = null },
            title = { Text(if (target == null) strings.add else strings.edit) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = username, onValueChange = { username = it }, label = { Text("اسم المستخدم") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = fullName, onValueChange = { fullName = it }, label = { Text("الاسم الكامل") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text(if (target == null) "كلمة المرور" else "كلمة مرور جديدة (اختياري)") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    ExposedDropdownMenuBox(expanded = roleExpanded, onExpandedChange = { roleExpanded = !roleExpanded }) {
                        OutlinedTextField(value = role.name, onValueChange = {}, readOnly = true, label = { Text("الدور") }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(roleExpanded) }, modifier = Modifier.menuAnchor().fillMaxWidth())
                        ExposedDropdownMenu(expanded = roleExpanded, onDismissRequest = { roleExpanded = false }) {
                            UserRole.entries.forEach { r ->
                                DropdownMenuItem(text = { Text(r.name) }, onClick = {
                                    role = r
                                    perms = SecurityUtils.defaultPermissionsForRole(r)
                                    roleExpanded = false
                                })
                            }
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = isActive, onCheckedChange = { isActive = it })
                        Text("الحساب نشط")
                    }
                    HorizontalDivider()
                    Text("الصلاحيات", fontWeight = FontWeight.Bold)
                    AppPermission.entries.forEach { perm ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = perm in perms,
                                onCheckedChange = { checked ->
                                    perms = if (checked) perms + perm else perms - perm
                                }
                            )
                            Text(perm.name, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.saveUser(
                        id = target?.id ?: 0L,
                        username = username,
                        fullName = fullName,
                        plainPassword = password.ifBlank { null },
                        role = role,
                        permissionsCsv = SecurityUtils.encodePermissions(perms),
                        isActive = isActive
                    ) {
                        creatingNew = false; editingUser = null
                    }
                }) { Text(strings.save) }
            },
            dismissButton = { TextButton(onClick = { creatingNew = false; editingUser = null }) { Text(strings.cancel) } }
        )
    }
}

@Composable
fun SettingsScreen(
    viewModel: AshriViewModel,
    strings: AppStrings,
    modifier: Modifier = Modifier
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val palette = LocalAshriGlass.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var storeNameAr by remember(settings) { mutableStateOf(settings.storeNameAr) }
    var storeNameEn by remember(settings) { mutableStateOf(settings.storeNameEn) }
    var address by remember(settings) { mutableStateOf(settings.address) }
    var phone by remember(settings) { mutableStateOf(settings.phone) }
    var currency by remember(settings) { mutableStateOf(settings.currencyCode) }
    var barcodePrefix by remember(settings) { mutableStateOf(settings.barcodePrefix) }
    var footer by remember(settings) { mutableStateOf(settings.receiptFooter) }
    var allowNegative by remember(settings) { mutableStateOf(settings.allowNegativeStock) }
    var printerFormat by remember(settings) { mutableStateOf(settings.printerFormat) }
    var confirmClearDemo by remember { mutableStateOf(false) }

    val backupExportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val json = viewModel.repository.exportBackupJson()
                context.contentResolver.openOutputStream(uri)?.use { it.write(json.toByteArray(Charsets.UTF_8)) }
                viewModel.showToast("تم حفظ النسخة الاحتياطية بنجاح")
            }
        }
    }

    val backupRestoreLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val json = context.contentResolver.openInputStream(uri)?.bufferedReader()?.readText() ?: ""
                val actor = viewModel.activeUser.value ?: return@launch
                viewModel.repository.restoreBackupJson(json, actor)
                    .onSuccess { viewModel.showToast("تم التحقق من سلامة النسخة واستعادتها بنجاح") }
                    .onFailure { viewModel.showToast(it.message ?: "ملف النسخة غير صالح", isError = true) }
            }
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            LiquidGlassCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AshriOfficialLogoBadge(cornerRadius = 16, modifier = Modifier.size(68.dp))
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text("هوية المتجر والفواتير", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                        Text("الشعار الرسمي محفوظ ومفعّل على الفواتير والتطبيق", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                    }
                }
                Spacer(Modifier.height(12.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = storeNameAr, onValueChange = { storeNameAr = it }, label = { Text("اسم المتجر (عربي)") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = storeNameEn, onValueChange = { storeNameEn = it }, label = { Text("Store Name (English)") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = address, onValueChange = { address = it }, label = { Text("العنوان") }, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("الهاتف") }, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = currency, onValueChange = { currency = it }, label = { Text("العملة (SDG)") }, modifier = Modifier.weight(0.7f))
                        OutlinedTextField(value = barcodePrefix, onValueChange = { barcodePrefix = it }, label = { Text("بادئة الباركود") }, modifier = Modifier.weight(0.7f))
                    }
                    OutlinedTextField(value = footer, onValueChange = { footer = it }, label = { Text("تذييل الفاتورة") }, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            PrinterFormat.THERMAL_58MM to "58mm",
                            PrinterFormat.THERMAL_80MM to "80mm",
                            PrinterFormat.A4 to "A4"
                        ).forEach { (fmt, lbl) ->
                            GlassFilterChip(lbl, printerFormat == fmt, { printerFormat = fmt }, Modifier.weight(1f))
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("السماح بالبيع مع رصيد سالب", style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = allowNegative, onCheckedChange = { allowNegative = it })
                    }
                    Button(
                        onClick = {
                            viewModel.updateSettings(
                                settings.copy(
                                    storeNameAr = storeNameAr,
                                    storeNameEn = storeNameEn,
                                    address = address,
                                    phone = phone,
                                    currencyCode = currency.ifBlank { "SDG" },
                                    barcodePrefix = barcodePrefix.ifBlank { "ASH" },
                                    receiptFooter = footer,
                                    printerFormat = printerFormat,
                                    allowNegativeStock = allowNegative
                                )
                            )
                        },
                        modifier = Modifier.fillMaxWidth().testTag("settings_save_button")
                    ) {
                        Icon(Icons.Default.Save, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text(strings.save)
                    }
                }
            }
        }

        item {
            LiquidGlassCard {
                Text("النسخ الاحتياطي المحلي والتحقق من السلامة", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                Spacer(Modifier.height(6.dp))
                if (settings.lastBackupAt != null) {
                    Text("آخر نسخة احتياطية: ${ExportPrintUtils.formatDateTime(settings.lastBackupAt!!)}", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = { backupExportLauncher.launch("ashri_backup_${System.currentTimeMillis()}.json") },
                        modifier = Modifier.weight(1f).testTag("settings_backup_button")
                    ) {
                        Icon(Icons.Default.Backup, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text(strings.backupData)
                    }
                    OutlinedButton(
                        onClick = { backupRestoreLauncher.launch(arrayOf("application/json", "*/*")) },
                        modifier = Modifier.weight(1f).testTag("settings_restore_button")
                    ) {
                        Icon(Icons.Default.Restore, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text(strings.restoreData)
                    }
                }
            }
        }

        item {
            LiquidGlassCard(tinted = true) {
                Text("بيئة العرض التجريبي (Demo Mode)", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                Spacer(Modifier.height(6.dp))
                Text(
                    if (settings.demoModeEnabled) strings.demoModeLabel else "قاعدة البيانات التشغيلية الفعلية",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = { viewModel.resetDemoData() },
                        modifier = Modifier.weight(1f).testTag("settings_reset_demo")
                    ) {
                        Icon(Icons.Default.RestartAlt, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text(strings.resetDemo)
                    }
                    OutlinedButton(
                        onClick = { confirmClearDemo = true },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = StatusCrimson),
                        modifier = Modifier.weight(1f).testTag("settings_clear_demo")
                    ) {
                        Icon(Icons.Default.DeleteForever, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text(strings.clearDemo)
                    }
                }
            }
        }
    }

    if (confirmClearDemo) {
        AlertDialog(
            onDismissRequest = { confirmClearDemo = false },
            title = { Text(strings.clearDemo) },
            text = { Text("سيتم حذف جميع المنتجات والفواتير التجريبية للبدء ببيانات متجرك الحقيقية. هل أنت متأكد؟") },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.clearDemoAndStartFresh()
                        confirmClearDemo = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = StatusCrimson)
                ) { Text(strings.clearDemo) }
            },
            dismissButton = { TextButton(onClick = { confirmClearDemo = false }) { Text(strings.cancel) } }
        )
    }
}
