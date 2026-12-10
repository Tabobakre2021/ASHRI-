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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lock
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.entity.AppPermission
import com.example.data.entity.PrinterFormat
import com.example.data.entity.UserEntity
import com.example.data.entity.UserRole
import com.example.data.repository.ExportPrintUtils
import com.example.data.repository.SecurityUtils
import com.example.data.repository.UserSaveRequest
import com.example.ui.components.AshriOfficialLogoBadge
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UsersScreen(
    viewModel: AshriViewModel,
    strings: AppStrings,
    modifier: Modifier = Modifier
) {
    val users by viewModel.users.collectAsStateWithLifecycle()
    val activeUser by viewModel.activeUser.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val logs by viewModel.activityLogs.collectAsStateWithLifecycle()
    val palette = LocalAshriGlass.current

    val canManageUsers = viewModel.hasPermission(AppPermission.USER_MANAGEMENT)
    val canManageEmployees = viewModel.hasPermission(AppPermission.EMPLOYEE_MANAGEMENT)
    val canSeeSalaries = activeUser?.role == UserRole.ADMIN || viewModel.hasPermission(AppPermission.VIEW_FINANCIALS)

    var editingUser by remember { mutableStateOf<UserEntity?>(null) }
    var creatingNew by remember { mutableStateOf(false) }
    var showRoleTemplates by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("${strings.navUsers} (${users.size})", style = MaterialTheme.typography.titleLarge, color = palette.textPrimary)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (canManageUsers) {
                        OutlinedButton(
                            onClick = { showRoleTemplates = true },
                            modifier = Modifier.testTag("users_role_templates_button")
                        ) {
                            Icon(Icons.Default.AdminPanelSettings, contentDescription = null)
                            Spacer(Modifier.width(4.dp))
                            Text(if (strings.isArabic) "صلاحيات الأدوار" else "Role Templates")
                        }
                        Button(onClick = { creatingNew = true }, modifier = Modifier.testTag("users_add_button")) {
                            Icon(Icons.Default.Add, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text(strings.add)
                        }
                    }
                }
            }
        }

        items(users, key = { it.id }) { usr ->
            val isCurrent = activeUser?.id == usr.id
            val userPerms = SecurityUtils.decodePermissions(usr.permissionsCsv)
            LiquidGlassCard(tinted = isCurrent, contentPadding = PaddingValues(14.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(usr.fullName, style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                            GlassBadge(SecurityUtils.roleLabel(usr.role, strings.isArabic), AshriChampagneGold)
                            GlassBadge(
                                text = if (usr.isActive) (if (strings.isArabic) "نشط" else "Active") else (if (strings.isArabic) "معطل" else "Disabled"),
                                color = if (usr.isActive) StatusEmerald else StatusCrimson
                            )
                            if (isCurrent) {
                                GlassBadge(if (strings.isArabic) "جلستك" else "You", AshriBurgundy)
                            }
                        }
                        Text(
                            "@${usr.username} • ${usr.employeeTitle.ifBlank { SecurityUtils.roleLabel(usr.role, strings.isArabic) }}" +
                                (if (usr.department.isNotBlank()) " (${usr.department})" else ""),
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary
                        )
                        val contactLine = buildList {
                            if (usr.phone.isNotBlank()) add("${strings.phoneLabel}: ${usr.phone}")
                            if (usr.hireDate.isNotBlank()) add("${strings.hireDateLabel}: ${usr.hireDate}")
                            if (canSeeSalaries && usr.salary > 0) add("${strings.salaryLabel}: ${ExportPrintUtils.formatCurrency(usr.salary, settings.currencyCode)}")
                            add("${userPerms.size} صلاحية")
                        }.joinToString(" • ")
                        Text(contactLine, style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (canManageUsers && !isCurrent) {
                            Switch(
                                checked = usr.isActive,
                                onCheckedChange = { checked ->
                                    viewModel.toggleUserActiveStatus(usr.id, checked)
                                },
                                modifier = Modifier.testTag("user_active_switch_${usr.id}")
                            )
                        }
                        if (canManageUsers || canManageEmployees) {
                            IconButton(
                                onClick = { editingUser = usr },
                                modifier = Modifier.testTag("user_edit_${usr.id}")
                            ) {
                                Icon(Icons.Default.Edit, contentDescription = strings.edit)
                            }
                        }
                    }
                }
            }
        }

        item {
            Spacer(Modifier.height(6.dp))
            Text("سجل التدقيق والنشاطات الحساسة (${logs.size})", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
        }
        items(logs.take(30), key = { "log_${it.id}" }) { log ->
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

    if (showRoleTemplates && canManageUsers) {
        val initialTemplates = remember(settings.rolePermissionsJson) {
            UserRole.entries.associateWith { r ->
                SecurityUtils.permissionsForRole(r, settings.rolePermissionsJson)
            }
        }
        var selectedRole by remember { mutableStateOf(UserRole.CASHIER) }
        var templates by remember { mutableStateOf(initialTemplates) }

        AlertDialog(
            onDismissRequest = { showRoleTemplates = false },
            title = { Text(if (strings.isArabic) "تخصيص صلاحيات الأدوار" else "Customize Role Permissions") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(UserRole.entries.filter { it != UserRole.ADMIN }) { r ->
                            GlassFilterChip(
                                label = SecurityUtils.roleLabel(r, strings.isArabic),
                                selected = selectedRole == r,
                                onClick = { selectedRole = r }
                            )
                        }
                    }
                    HorizontalDivider()
                    val currentSet = templates[selectedRole] ?: SecurityUtils.defaultPermissionsForRole(selectedRole)
                    SecurityUtils.ASSIGNABLE_PERMISSIONS.forEach { perm ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = perm in currentSet,
                                onCheckedChange = { checked ->
                                    val updated = if (checked) currentSet + perm else currentSet - perm
                                    templates = templates + (selectedRole to updated)
                                }
                            )
                            Text(SecurityUtils.permissionLabel(perm, strings.isArabic), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.saveRolePermissionTemplates(templates) {
                        showRoleTemplates = false
                    }
                }) { Text(strings.save) }
            },
            dismissButton = {
                TextButton(onClick = { showRoleTemplates = false }) { Text(strings.cancel) }
            }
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
                else SecurityUtils.permissionsForRole(UserRole.CASHIER, settings.rolePermissionsJson)
            )
        }
        var isActive by remember { mutableStateOf(target?.isActive ?: true) }
        var employeeTitle by remember { mutableStateOf(target?.employeeTitle ?: "") }
        var department by remember { mutableStateOf(target?.department ?: "") }
        var phone by remember { mutableStateOf(target?.phone ?: "") }
        var hireDate by remember { mutableStateOf(target?.hireDate ?: "") }
        var salaryText by remember { mutableStateOf(if (target != null && target.salary > 0) target.salary.toLong().toString() else "") }
        var notes by remember { mutableStateOf(target?.notes ?: "") }

        val isEditingSelf = target != null && activeUser?.id == target.id

        AlertDialog(
            onDismissRequest = { creatingNew = false; editingUser = null },
            title = { Text(if (target == null) (if (strings.isArabic) "إضافة مستخدم وموظف" else "Add User & Employee") else (if (strings.isArabic) "تعديل المستخدم والموظف" else "Edit User & Employee")) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = username,
                        onValueChange = { username = it },
                        label = { Text(strings.usernameLabel) },
                        enabled = canManageUsers,
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("user_editor_username")
                    )
                    OutlinedTextField(
                        value = fullName,
                        onValueChange = { fullName = it },
                        label = { Text("الاسم الكامل / Full Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("user_editor_fullname")
                    )
                    if (canManageUsers) {
                        OutlinedTextField(
                            value = password,
                            onValueChange = { password = it },
                            label = { Text(if (target == null) "${strings.passwordLabel} (6+)" else "كلمة مرور جديدة (اختياري، 6+)") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("user_editor_password")
                        )
                        ExposedDropdownMenuBox(expanded = roleExpanded, onExpandedChange = { if (!isEditingSelf) roleExpanded = !roleExpanded }) {
                            OutlinedTextField(
                                value = SecurityUtils.roleLabel(role, strings.isArabic),
                                onValueChange = {},
                                readOnly = true,
                                enabled = !isEditingSelf,
                                label = { Text("الدور الوظيفي / Role") },
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(roleExpanded) },
                                modifier = Modifier.menuAnchor().fillMaxWidth()
                            )
                            ExposedDropdownMenu(expanded = roleExpanded, onDismissRequest = { roleExpanded = false }) {
                                UserRole.entries.forEach { r ->
                                    DropdownMenuItem(text = { Text(SecurityUtils.roleLabel(r, strings.isArabic)) }, onClick = {
                                        role = r
                                        perms = SecurityUtils.permissionsForRole(r, settings.rolePermissionsJson)
                                        roleExpanded = false
                                    })
                                }
                            }
                        }
                        if (!isEditingSelf) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(checked = isActive, onCheckedChange = { isActive = it })
                                Text(if (strings.isArabic) "الحساب نشط" else "Account Active")
                            }
                        }
                    }

                    HorizontalDivider()
                    Text(if (strings.isArabic) "بيانات الموظف المرتبطة" else "Linked Employee Profile", fontWeight = FontWeight.Bold)
                    OutlinedTextField(value = employeeTitle, onValueChange = { employeeTitle = it }, label = { Text(strings.employeeTitleLabel) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = department, onValueChange = { department = it }, label = { Text(strings.departmentLabel) }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text(strings.phoneLabel) }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = hireDate, onValueChange = { hireDate = it }, label = { Text(strings.hireDateLabel) }, singleLine = true, modifier = Modifier.weight(1f))
                        if (canSeeSalaries) {
                            OutlinedTextField(
                                value = salaryText,
                                onValueChange = { salaryText = it },
                                label = { Text(strings.salaryLabel) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("ملاحظات / Notes") }, modifier = Modifier.fillMaxWidth())

                    if (canManageUsers) {
                        HorizontalDivider()
                        Text(if (strings.isArabic) "الصلاحيات الفردية المخصصة" else "Individual Permissions", fontWeight = FontWeight.Bold)
                        SecurityUtils.ASSIGNABLE_PERMISSIONS.forEach { perm ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(
                                    checked = perm in perms,
                                    enabled = !(isEditingSelf && perm == AppPermission.USER_MANAGEMENT),
                                    onCheckedChange = { checked ->
                                        perms = if (checked) perms + perm else perms - perm
                                    }
                                )
                                Text(SecurityUtils.permissionLabel(perm, strings.isArabic), style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.saveUser(
                            UserSaveRequest(
                                existingId = target?.id ?: 0L,
                                username = username,
                                fullName = fullName,
                                plainPassword = password.ifBlank { null },
                                role = role,
                                permissionsCsv = SecurityUtils.encodePermissions(perms),
                                isActive = isActive,
                                employeeTitle = employeeTitle,
                                department = department,
                                phone = phone,
                                hireDate = hireDate,
                                salary = if (canSeeSalaries) (salaryText.toDoubleOrNull() ?: 0.0) else (target?.salary ?: 0.0),
                                notes = notes
                            )
                        ) {
                            creatingNew = false; editingUser = null
                        }
                    },
                    modifier = Modifier.testTag("user_editor_save_button")
                ) { Text(strings.save) }
            },
            dismissButton = { TextButton(onClick = { creatingNew = false; editingUser = null }) { Text(strings.cancel) } }
        )
    }
}

private enum class SensitiveActionType { RESET_DEMO, CLEAR_DEMO, RESTORE_BACKUP }

@Composable
fun SettingsScreen(
    viewModel: AshriViewModel,
    strings: AppStrings,
    modifier: Modifier = Modifier
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val activeUser by viewModel.activeUser.collectAsStateWithLifecycle()
    val palette = LocalAshriGlass.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val canEditSettings = viewModel.hasPermission(AppPermission.SETTINGS)
    val canBackup = viewModel.hasPermission(AppPermission.BACKUP_MANAGEMENT)
    val canWipeData = activeUser?.role == UserRole.ADMIN && viewModel.hasPermission(AppPermission.DATA_WIPE)

    var storeNameAr by remember(settings) { mutableStateOf(settings.storeNameAr) }
    var storeNameEn by remember(settings) { mutableStateOf(settings.storeNameEn) }
    var address by remember(settings) { mutableStateOf(settings.address) }
    var phone by remember(settings) { mutableStateOf(settings.phone) }
    var currency by remember(settings) { mutableStateOf(settings.currencyCode) }
    var barcodePrefix by remember(settings) { mutableStateOf(settings.barcodePrefix) }
    var footer by remember(settings) { mutableStateOf(settings.receiptFooter) }
    var allowNegative by remember(settings) { mutableStateOf(settings.allowNegativeStock) }
    var printerFormat by remember(settings) { mutableStateOf(settings.printerFormat) }

    var pendingSensitiveAction by remember { mutableStateOf<SensitiveActionType?>(null) }
    var pendingRestorePassword by remember { mutableStateOf<String?>(null) }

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
        val pwd = pendingRestorePassword
        pendingRestorePassword = null
        if (uri != null && !pwd.isNullOrBlank()) {
            scope.launch {
                val json = context.contentResolver.openInputStream(uri)?.bufferedReader()?.readText() ?: ""
                val actor = viewModel.activeUser.value ?: return@launch
                viewModel.repository.restoreBackupJson(json, actor, pwd)
                    .onSuccess { viewModel.showToast("تم التحقق من سلامة النسخة واستعادتها بنجاح") }
                    .onFailure { viewModel.showToast(it.message ?: "ملف النسخة غير صالح أو كلمة المرور خاطئة", isError = true) }
            }
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (canEditSettings) {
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
        }

        if (canBackup) {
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
                        if (activeUser?.role == UserRole.ADMIN) {
                            OutlinedButton(
                                onClick = { pendingSensitiveAction = SensitiveActionType.RESTORE_BACKUP },
                                modifier = Modifier.weight(1f).testTag("settings_restore_button")
                            ) {
                                Icon(Icons.Default.Restore, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text(strings.restoreData)
                            }
                        }
                    }
                }
            }
        }

        if (canWipeData) {
            item {
                LiquidGlassCard(tinted = true) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.Lock, contentDescription = null, tint = StatusCrimson)
                        Text("إدارة قاعدة البيانات والوضع التجريبي (Admin فقط)", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        if (settings.demoModeEnabled) strings.demoModeLabel else "قاعدة البيانات التشغيلية الفعلية • يتطلب كلمة مرور المدير",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = { pendingSensitiveAction = SensitiveActionType.RESET_DEMO },
                            modifier = Modifier.weight(1f).testTag("settings_reset_demo")
                        ) {
                            Icon(Icons.Default.RestartAlt, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text(strings.resetDemo)
                        }
                        OutlinedButton(
                            onClick = { pendingSensitiveAction = SensitiveActionType.CLEAR_DEMO },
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
    }

    if (pendingSensitiveAction != null) {
        val action = pendingSensitiveAction!!
        var adminPassword by remember { mutableStateOf("") }
        val (title, desc) = when (action) {
            SensitiveActionType.RESET_DEMO -> strings.resetDemo to
                "تحذير: سيؤدي هذا الإجراء إلى استبدال جميع المنتجات والفواتير والموردين والمصروفات والورديات ببيانات العرض التجريبية. أدخل كلمة مرور المدير للمتابعة."
            SensitiveActionType.CLEAR_DEMO -> strings.clearDemo to
                "تحذير حرج: سيتم حذف جميع المنتجات والفواتير والمشتريات والمصروفات وسجلات العملاء نهائياً مع الإبقاء على الفئات الأساسية وحسابات المستخدمين فقط. أدخل كلمة مرور المدير للمتابعة."
            SensitiveActionType.RESTORE_BACKUP -> strings.restoreData to
                "تحذير: استعادة النسخة الاحتياطية ستستبدل كافة بيانات المتجر الحالية. أدخل كلمة مرور المدير للتحقق قبل اختيار الملف."
        }
        AlertDialog(
            onDismissRequest = { pendingSensitiveAction = null },
            title = { Text(title, color = StatusCrimson, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(desc, style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(
                        value = adminPassword,
                        onValueChange = { adminPassword = it },
                        label = { Text(strings.passwordLabel) },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("sensitive_action_password")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        when (action) {
                            SensitiveActionType.RESET_DEMO -> {
                                viewModel.resetDemoData(adminPassword) {
                                    pendingSensitiveAction = null
                                }
                            }
                            SensitiveActionType.CLEAR_DEMO -> {
                                viewModel.clearDemoAndStartFresh(adminPassword) {
                                    pendingSensitiveAction = null
                                }
                            }
                            SensitiveActionType.RESTORE_BACKUP -> {
                                pendingRestorePassword = adminPassword
                                pendingSensitiveAction = null
                                backupRestoreLauncher.launch(arrayOf("application/json", "*/*"))
                            }
                        }
                    },
                    enabled = adminPassword.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = StatusCrimson),
                    modifier = Modifier.testTag("sensitive_action_confirm")
                ) { Text(title) }
            },
            dismissButton = { TextButton(onClick = { pendingSensitiveAction = null }) { Text(strings.cancel) } }
        )
    }
}
