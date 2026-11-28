package com.MyPay.pos.bulkimport

import com.MyPay.pos.data.model.BulkImportHistoryEntity
import com.MyPay.pos.data.model.ProductItem
import com.MyPay.pos.data.model.ShopCatalogItem

enum class BulkImportSourceType(val label: String) {
    XLSX("Excel (.xlsx)"),
    CSV("CSV (.csv)"),
    MANUAL("Manual Entry")
}

enum class RowValidationStatus {
    NEW_ITEM,
    ALREADY_EXISTS,
    UPDATE_EXISTING,
    DUPLICATE,
    INVALID_DATA
}

enum class ExistingItemPolicy {
    SKIP,
    UPDATE
}

data class BulkImportRowInput(
    val rowNumber: Int,
    val categoryName: String = "",
    val itemName: String = "",
    val itemCode: String = "",
    val barcode: String = "",
    val hsnCode: String = "",
    val gstRateRaw: String = "",
    val primaryUnit: String = "",
    val secondaryUnit: String = "",
    val purchasePriceRaw: String = "",
    val sellingPriceRaw: String = "",
    val openingStockRaw: String = "",
    val minStockRaw: String = "",
    val description: String = ""
)

data class ValidatedImportRow(
    val rowNumber: Int,
    val raw: BulkImportRowInput,
    val status: RowValidationStatus,
    val resolvedCatalogItemId: String,
    val normalizedCategory: String,
    val normalizedItemName: String,
    val itemCode: String,
    val barcode: String,
    val hsnCode: String,
    val gstPercent: Double,
    val primaryUnit: String,
    val secondaryUnit: String,
    val purchasePrice: Double,
    val sellingPrice: Double,
    val openingStock: Double,
    val minStockAlert: Double,
    val description: String,
    val isNewCategory: Boolean,
    val matchedExistingCatalogId: String? = null,
    val validationErrors: List<String> = emptyList(),
    val infoNote: String = ""
) {
    fun toShopCatalogItem(nowMillis: Long = System.currentTimeMillis()): ShopCatalogItem = ShopCatalogItem(
        id = resolvedCatalogItemId,
        nameGu = normalizedItemName,
        nameEn = normalizedItemName,
        category = normalizedCategory,
        sellPrice = sellingPrice,
        costPrice = purchasePrice,
        unit = primaryUnit,
        defaultStock = openingStock,
        minStockAlert = minStockAlert,
        isCustom = true,
        gstPercent = gstPercent,
        taxIncluded = true,
        hsnCode = hsnCode,
        secondaryUnit = secondaryUnit,
        conversionRate = 1.0,
        openingStockDateMillis = if (openingStock > 0.0) nowMillis else 0L,
        photoUri = "",
        itemCode = itemCode,
        barcode = barcode,
        description = description,
        updatedAt = nowMillis
    )
}

data class BulkImportPreviewResult(
    val fileName: String,
    val sourceType: BulkImportSourceType,
    val rows: List<ValidatedImportRow>,
    val totalRows: Int,
    val validItems: Int,
    val newItems: Int,
    val existingItems: Int,
    val duplicateItems: Int,
    val invalidItems: Int,
    val newCategories: List<String>,
    val allCategoriesInFile: List<String>
) {
    val newCategoriesCount: Int get() = newCategories.size
}

data class BulkImportExecutionResult(
    val success: Boolean,
    val idempotencyKey: String,
    val fileName: String,
    val totalRows: Int,
    val validRows: Int,
    val insertedCount: Int,
    val updatedCount: Int,
    val skippedCount: Int,
    val failedCount: Int,
    val newCategoriesAdded: List<String>,
    val importedCatalogItems: List<ShopCatalogItem>,
    val historyEntry: BulkImportHistoryEntity? = null,
    val errorMessage: String = ""
)

data class InventoryAddReport(
    val requestedCount: Int,
    val addedProducts: List<ProductItem>,
    val skippedItems: List<ShopCatalogItem>,
    val unauthorizedCount: Int = 0
) {
    val addedCount: Int get() = addedProducts.size
    val skippedCount: Int get() = skippedItems.size
}

data class BulkImportUiState(
    val isLoading: Boolean = false,
    val isImporting: Boolean = false,
    val importProgress: Float = 0f,
    val statusMessage: String = "",
    val errorMessage: String? = null,
    val sourceType: BulkImportSourceType = BulkImportSourceType.XLSX,
    val rawRows: List<BulkImportRowInput> = emptyList(),
    val fileName: String = "",
    val existingPolicy: ExistingItemPolicy = ExistingItemPolicy.SKIP,
    val selectedCategoriesFilter: Set<String> = emptySet(), // empty = all categories
    val approveNewCategories: Boolean = false,
    val preview: BulkImportPreviewResult? = null,
    val lastExecutionResult: BulkImportExecutionResult? = null,
    val lastInventoryAddReport: InventoryAddReport? = null,
    val importHistory: List<BulkImportHistoryEntity> = emptyList()
)
