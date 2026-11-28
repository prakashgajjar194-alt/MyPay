package com.MyPay.pos.security

enum class MerchantRole {
    OWNER,
    MANAGER,
    CASHIER,
    STAFF;

    companion object {
        fun fromRaw(raw: String?): MerchantRole {
            return entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: STAFF
        }
    }
}

enum class PlatformAdminRole {
    NONE,
    SUPPORT,
    ADMIN,
    SUPER_ADMIN;

    companion object {
        fun fromRaw(raw: String?): PlatformAdminRole {
            return entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: NONE
        }
    }
}

object RbacPolicy {
    const val PERM_PRODUCTS_CREATE = "products_create"
    const val PERM_PRODUCTS_UPDATE = "products_update"
    const val PERM_PRODUCTS_DELETE = "products_delete"
    const val PERM_STOCK_MANAGE = "stock_manage"
    const val PERM_TRANSACTIONS_CREATE = "transactions_create"
    const val PERM_TRANSACTIONS_VIEW = "transactions_view"
    const val PERM_CUSTOMERS_MANAGE = "customers_manage"
    const val PERM_SUPPLIERS_MANAGE = "suppliers_manage"
    const val PERM_REPORTS_VIEW = "reports_view"
    const val PERM_BILLING_MANAGE = "billing_manage"
    const val PERM_SETTINGS_MANAGE = "settings_manage"
    const val PERM_STAFF_MANAGE = "staff_manage"

    val allPermissions: Set<String> = setOf(
        PERM_PRODUCTS_CREATE,
        PERM_PRODUCTS_UPDATE,
        PERM_PRODUCTS_DELETE,
        PERM_STOCK_MANAGE,
        PERM_TRANSACTIONS_CREATE,
        PERM_TRANSACTIONS_VIEW,
        PERM_CUSTOMERS_MANAGE,
        PERM_SUPPLIERS_MANAGE,
        PERM_REPORTS_VIEW,
        PERM_BILLING_MANAGE,
        PERM_SETTINGS_MANAGE,
        PERM_STAFF_MANAGE
    )

    fun defaultPermissionsForRole(role: MerchantRole): Set<String> {
        return when (role) {
            MerchantRole.OWNER -> allPermissions
            MerchantRole.MANAGER -> setOf(
                PERM_PRODUCTS_CREATE,
                PERM_PRODUCTS_UPDATE,
                PERM_PRODUCTS_DELETE,
                PERM_STOCK_MANAGE,
                PERM_TRANSACTIONS_CREATE,
                PERM_TRANSACTIONS_VIEW,
                PERM_CUSTOMERS_MANAGE,
                PERM_SUPPLIERS_MANAGE,
                PERM_REPORTS_VIEW,
                PERM_BILLING_MANAGE
            )
            MerchantRole.CASHIER -> setOf(
                PERM_TRANSACTIONS_CREATE,
                PERM_TRANSACTIONS_VIEW,
                PERM_CUSTOMERS_MANAGE,
                PERM_REPORTS_VIEW
            )
            MerchantRole.STAFF -> setOf(
                PERM_STOCK_MANAGE,
                PERM_PRODUCTS_UPDATE,
                PERM_TRANSACTIONS_VIEW
            )
        }
    }

    fun effectivePermissions(roleRaw: String?, overrides: Map<String, Boolean> = emptyMap()): Set<String> {
        val role = MerchantRole.fromRaw(roleRaw)
        if (role == MerchantRole.OWNER) return allPermissions
        val resolved = defaultPermissionsForRole(role).toMutableSet()
        for ((key, allowed) in overrides) {
            if (key == "all" && allowed) return allPermissions
            if (allowed) resolved.add(key) else resolved.remove(key)
        }
        return resolved
    }

    fun hasPermission(
        roleRaw: String?,
        overrides: Map<String, Boolean> = emptyMap(),
        permission: String
    ): Boolean {
        return effectivePermissions(roleRaw, overrides).contains(permission)
    }

    fun canPlatformAdminMutateSensitive(role: PlatformAdminRole, isAal2: Boolean): Boolean {
        if (!isAal2) return false
        return role == PlatformAdminRole.SUPER_ADMIN || role == PlatformAdminRole.ADMIN
    }

    fun canPlatformAdminManageAdmins(role: PlatformAdminRole, isAal2: Boolean): Boolean {
        return isAal2 && role == PlatformAdminRole.SUPER_ADMIN
    }

    fun requiredPermissionForSync(tableName: String, operationType: String): String? {
        val op = operationType.uppercase()
        return when (tableName.lowercase()) {
            "products" -> when (op) {
                "DELETE" -> PERM_PRODUCTS_DELETE
                "INSERT" -> PERM_PRODUCTS_CREATE
                else -> PERM_PRODUCTS_UPDATE
            }
            "merchant_custom_catalog_items" -> when (op) {
                "DELETE" -> PERM_PRODUCTS_DELETE
                "UPDATE" -> PERM_PRODUCTS_UPDATE
                else -> PERM_PRODUCTS_CREATE
            }
            "bulk_import_catalog", "bulk_import_history" -> PERM_PRODUCTS_CREATE
            "product_tax_meta" -> when (op) {
                "DELETE" -> PERM_PRODUCTS_DELETE
                else -> PERM_PRODUCTS_UPDATE
            }
            "merchant_tax_configs" -> PERM_SETTINGS_MANAGE
            "transactions", "transaction_tax_records" -> if (op == "DELETE") PERM_STAFF_MANAGE else PERM_TRANSACTIONS_CREATE
            "reserve_next_invoice_number" -> PERM_TRANSACTIONS_CREATE
            "customers" -> PERM_CUSTOMERS_MANAGE
            "suppliers" -> PERM_SUPPLIERS_MANAGE
            "stock_movements" -> PERM_STOCK_MANAGE
            "merchants", "merchant_shop_categories" -> PERM_SETTINGS_MANAGE
            "manage_license_payment" -> PERM_BILLING_MANAGE
            "manage_merchant_user" -> PERM_STAFF_MANAGE
            else -> null
        }
    }
}
