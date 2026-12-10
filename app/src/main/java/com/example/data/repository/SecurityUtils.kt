package com.example.data.repository

import com.example.data.entity.AppPermission
import com.example.data.entity.UserEntity
import com.example.data.entity.UserRole
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

object SecurityUtils {
    val ASSIGNABLE_PERMISSIONS: List<AppPermission> = listOf(
        AppPermission.VIEW_DASHBOARD,
        AppPermission.VIEW_SALES,
        AppPermission.CREATE_INVOICE,
        AppPermission.EDIT_INVOICE,
        AppPermission.CANCEL_INVOICE,
        AppPermission.VIEW_INVENTORY,
        AppPermission.ADD_PRODUCT,
        AppPermission.EDIT_PRODUCT,
        AppPermission.VIEW_REPORTS,
        AppPermission.VIEW_FINANCIALS,
        AppPermission.VIEW_PROFIT_LOSS,
        AppPermission.USER_MANAGEMENT,
        AppPermission.EMPLOYEE_MANAGEMENT,
        AppPermission.SETTINGS,
        AppPermission.BACKUP_MANAGEMENT,
        AppPermission.DATA_WIPE
    )

    fun hashPassword(password: String): String {
        val salt = ByteArray(16)
        SecureRandom().nextBytes(salt)
        val saltB64 = Base64.getEncoder().encodeToString(salt)
        val digest = sha256("$saltB64:$password")
        return "$saltB64$$digest"
    }

    fun verifyPassword(password: String, storedHash: String): Boolean {
        val parts = storedHash.split("$")
        if (parts.size != 2) return false
        val saltB64 = parts[0]
        val expected = parts[1]
        val actual = sha256("$saltB64:$password")
        return MessageDigest.isEqual(
            actual.toByteArray(Charsets.UTF_8),
            expected.toByteArray(Charsets.UTF_8)
        )
    }

    fun validateUsername(username: String): String? {
        val clean = username.trim()
        if (clean.length < 3) return "اسم المستخدم يجب أن يكون 3 أحرف على الأقل"
        if (!clean.matches(Regex("^[a-zA-Z0-9._-]+$"))) {
            return "اسم المستخدم يجب أن يحتوي على حروف إنجليزية أو أرقام فقط"
        }
        return null
    }

    fun validatePasswordStrength(password: String): String? {
        if (password.length < 6) return "كلمة المرور يجب أن تكون 6 أحرف على الأقل"
        return null
    }

    fun sha256(input: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }

    fun defaultPermissionsForRole(role: UserRole): Set<AppPermission> = when (role) {
        UserRole.ADMIN -> ASSIGNABLE_PERMISSIONS.toSet()
        UserRole.MANAGER -> setOf(
            AppPermission.VIEW_DASHBOARD,
            AppPermission.VIEW_SALES,
            AppPermission.CREATE_INVOICE,
            AppPermission.EDIT_INVOICE,
            AppPermission.CANCEL_INVOICE,
            AppPermission.VIEW_INVENTORY,
            AppPermission.ADD_PRODUCT,
            AppPermission.EDIT_PRODUCT,
            AppPermission.VIEW_REPORTS,
            AppPermission.VIEW_FINANCIALS,
            AppPermission.VIEW_PROFIT_LOSS,
            AppPermission.EMPLOYEE_MANAGEMENT
        )
        UserRole.CASHIER -> setOf(
            AppPermission.VIEW_SALES,
            AppPermission.CREATE_INVOICE,
            AppPermission.VIEW_INVENTORY
        )
        UserRole.ACCOUNTANT -> setOf(
            AppPermission.VIEW_DASHBOARD,
            AppPermission.VIEW_SALES,
            AppPermission.VIEW_INVENTORY,
            AppPermission.VIEW_REPORTS,
            AppPermission.VIEW_FINANCIALS,
            AppPermission.VIEW_PROFIT_LOSS,
            AppPermission.BACKUP_MANAGEMENT
        )
        UserRole.EMPLOYEE -> setOf(
            AppPermission.VIEW_INVENTORY
        )
    }

    fun parseRolePermissionsTemplates(json: String): Map<UserRole, Set<AppPermission>> {
        val base = UserRole.entries.associateWith { defaultPermissionsForRole(it) }.toMutableMap()
        if (json.isBlank()) return base
        runCatching {
            val obj = JSONObject(json)
            UserRole.entries.forEach { role ->
                if (role != UserRole.ADMIN && obj.has(role.name)) {
                    val arr = obj.getJSONArray(role.name)
                    val set = mutableSetOf<AppPermission>()
                    for (i in 0 until arr.length()) {
                        runCatching { AppPermission.valueOf(arr.getString(i)) }.getOrNull()?.let { set += it }
                    }
                    base[role] = normalizeToGranular(set)
                }
            }
        }
        return base
    }

    fun serializeRolePermissionsTemplates(templates: Map<UserRole, Set<AppPermission>>): String {
        val obj = JSONObject()
        templates.forEach { (role, perms) ->
            if (role != UserRole.ADMIN) {
                obj.put(role.name, JSONArray(normalizeToGranular(perms).map { it.name }))
            }
        }
        return obj.toString()
    }

    fun permissionsForRole(role: UserRole, rolePermissionsJson: String = ""): Set<AppPermission> {
        if (role == UserRole.ADMIN) return ASSIGNABLE_PERMISSIONS.toSet()
        return parseRolePermissionsTemplates(rolePermissionsJson)[role] ?: defaultPermissionsForRole(role)
    }

    fun normalizeToGranular(raw: Set<AppPermission>): Set<AppPermission> {
        val expanded = mutableSetOf<AppPermission>()
        raw.forEach { token ->
            when (token) {
                AppPermission.SALES -> {
                    expanded += AppPermission.VIEW_SALES
                    expanded += AppPermission.CREATE_INVOICE
                    expanded += AppPermission.EDIT_INVOICE
                    expanded += AppPermission.CANCEL_INVOICE
                }
                AppPermission.PRODUCTS -> {
                    expanded += AppPermission.VIEW_INVENTORY
                    expanded += AppPermission.ADD_PRODUCT
                    expanded += AppPermission.EDIT_PRODUCT
                }
                AppPermission.INVENTORY -> {
                    expanded += AppPermission.VIEW_INVENTORY
                    expanded += AppPermission.EDIT_PRODUCT
                }
                AppPermission.PURCHASES -> {
                    expanded += AppPermission.VIEW_FINANCIALS
                }
                AppPermission.EXPENSES -> {
                    expanded += AppPermission.VIEW_FINANCIALS
                }
                AppPermission.REPORTS -> {
                    expanded += AppPermission.VIEW_REPORTS
                    expanded += AppPermission.VIEW_DASHBOARD
                }
                AppPermission.PROFIT_VISIBILITY -> {
                    expanded += AppPermission.VIEW_PROFIT_LOSS
                    expanded += AppPermission.VIEW_FINANCIALS
                }
                else -> expanded += token
            }
        }
        return expanded
    }

    fun encodePermissions(permissions: Set<AppPermission>): String =
        normalizeToGranular(permissions).joinToString(",") { it.name }

    fun decodePermissions(csv: String): Set<AppPermission> {
        val raw = csv.split(",")
            .mapNotNull { token -> runCatching { AppPermission.valueOf(token.trim()) }.getOrNull() }
            .toSet()
        return normalizeToGranular(raw)
    }

    fun UserEntity.hasPermission(permission: AppPermission): Boolean {
        if (!isActive) return false
        if (role == UserRole.ADMIN) return true
        val effective = decodePermissions(permissionsCsv)
        val required = when (permission) {
            AppPermission.SALES -> setOf(AppPermission.VIEW_SALES, AppPermission.CREATE_INVOICE)
            AppPermission.PRODUCTS -> setOf(AppPermission.ADD_PRODUCT, AppPermission.EDIT_PRODUCT)
            AppPermission.INVENTORY -> setOf(AppPermission.VIEW_INVENTORY)
            AppPermission.PURCHASES -> setOf(AppPermission.VIEW_FINANCIALS)
            AppPermission.EXPENSES -> setOf(AppPermission.VIEW_FINANCIALS)
            AppPermission.REPORTS -> setOf(AppPermission.VIEW_REPORTS)
            AppPermission.PROFIT_VISIBILITY -> setOf(AppPermission.VIEW_PROFIT_LOSS)
            else -> setOf(permission)
        }
        return required.any { it in effective }
    }

    fun roleLabel(role: UserRole, isArabic: Boolean): String = when (role) {
        UserRole.ADMIN -> if (isArabic) "مدير النظام (Super Admin)" else "Super Admin"
        UserRole.MANAGER -> if (isArabic) "مشرف المتجر (Manager)" else "Store Manager"
        UserRole.CASHIER -> if (isArabic) "كاشير (Cashier)" else "Cashier"
        UserRole.ACCOUNTANT -> if (isArabic) "محاسب (Accountant)" else "Accountant"
        UserRole.EMPLOYEE -> if (isArabic) "موظف (Employee)" else "Employee"
    }

    fun permissionLabel(permission: AppPermission, isArabic: Boolean): String = when (permission) {
        AppPermission.VIEW_DASHBOARD -> if (isArabic) "عرض لوحة التحكم" else "View Dashboard"
        AppPermission.VIEW_SALES -> if (isArabic) "عرض المبيعات والعملاء" else "View Sales & Customers"
        AppPermission.CREATE_INVOICE -> if (isArabic) "إنشاء الفواتير (POS)" else "Create Invoices (POS)"
        AppPermission.EDIT_INVOICE -> if (isArabic) "تعديل الفواتير والخصومات" else "Edit Invoices & Discounts"
        AppPermission.CANCEL_INVOICE -> if (isArabic) "إلغاء / إرجاع الفواتير" else "Cancel / Return Invoices"
        AppPermission.VIEW_INVENTORY -> if (isArabic) "عرض المخزون والمنتجات" else "View Inventory & Catalog"
        AppPermission.ADD_PRODUCT -> if (isArabic) "إضافة المنتجات والفئات" else "Add Products & Categories"
        AppPermission.EDIT_PRODUCT -> if (isArabic) "تعديل المنتجات وجرد المخزون" else "Edit Products & Stock Adjust"
        AppPermission.VIEW_REPORTS -> if (isArabic) "عرض التقارير وتصديرها" else "View & Export Reports"
        AppPermission.VIEW_FINANCIALS -> if (isArabic) "عرض البيانات المالية والخزينة والمشتريات" else "View Financials, Treasury & Purchases"
        AppPermission.VIEW_PROFIT_LOSS -> if (isArabic) "عرض الأرباح والخسائر والتكاليف" else "View Profit/Loss & Costs"
        AppPermission.USER_MANAGEMENT -> if (isArabic) "إدارة المستخدمين والصلاحيات" else "User & RBAC Management"
        AppPermission.EMPLOYEE_MANAGEMENT -> if (isArabic) "إدارة بيانات الموظفين والرواتب" else "Employee Profile Management"
        AppPermission.SETTINGS -> if (isArabic) "إدارة إعدادات المتجر" else "Store Settings"
        AppPermission.BACKUP_MANAGEMENT -> if (isArabic) "النسخ الاحتياطي والاستعادة" else "Backup & Restore"
        AppPermission.DATA_WIPE -> if (isArabic) "تصفير / مسح البيانات التجريبية" else "Reset / Wipe Demo Data"
        else -> permission.name
    }
}
