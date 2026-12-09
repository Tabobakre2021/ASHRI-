package com.example.data.repository

import com.example.data.entity.AppPermission
import com.example.data.entity.UserEntity
import com.example.data.entity.UserRole
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

object SecurityUtils {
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
        return sha256("$saltB64:$password") == expected
    }

    fun sha256(input: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }

    fun defaultPermissionsForRole(role: UserRole): Set<AppPermission> = when (role) {
        UserRole.ADMIN -> AppPermission.entries.toSet()
        UserRole.MANAGER -> setOf(
            AppPermission.SALES,
            AppPermission.PRODUCTS,
            AppPermission.INVENTORY,
            AppPermission.PURCHASES,
            AppPermission.EXPENSES,
            AppPermission.REPORTS,
            AppPermission.PROFIT_VISIBILITY
        )
        UserRole.CASHIER -> setOf(AppPermission.SALES)
    }

    fun encodePermissions(permissions: Set<AppPermission>): String =
        permissions.joinToString(",") { it.name }

    fun decodePermissions(csv: String): Set<AppPermission> =
        csv.split(",")
            .mapNotNull { token -> runCatching { AppPermission.valueOf(token.trim()) }.getOrNull() }
            .toSet()

    fun UserEntity.hasPermission(permission: AppPermission): Boolean {
        if (role == UserRole.ADMIN) return true
        return decodePermissions(permissionsCsv).contains(permission)
    }
}
