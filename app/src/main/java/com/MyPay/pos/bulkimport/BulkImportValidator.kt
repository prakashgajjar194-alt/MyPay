package com.MyPay.pos.bulkimport

import com.MyPay.pos.data.model.GlobalShopItemCategory
import com.MyPay.pos.data.model.ShopCatalogItem
import com.MyPay.pos.data.model.ShopCategoryCatalog
import com.MyPay.pos.data.model.ShopCategoryOption
import java.util.Locale
import java.util.UUID
import kotlin.math.abs

/**
 * Validates and classifies Bulk Import rows against the merchant's existing Item List
 * (Single Source of Truth) without mutating the database until explicit user confirmation.
 */
object BulkImportValidator {

    val VALID_GST_RATES: List<Double> = listOf(0.0, 0.1, 0.25, 3.0, 5.0, 6.0, 7.5, 12.0, 18.0, 28.0)

    private val UNIT_CANONICAL_MAP: Map<String, String> = mapOf(
        "kg" to "કિલો (kg)",
        "kgs" to "કિલો (kg)",
        "kilogram" to "કિલો (kg)",
        "kilograms" to "કિલો (kg)",
        "કિલો" to "કિલો (kg)",
        "કિલો (kg)" to "કિલો (kg)",
        "g" to "ગ્રામ (g)",
        "gm" to "ગ્રામ (g)",
        "gms" to "ગ્રામ (g)",
        "gram" to "ગ્રામ (g)",
        "grams" to "ગ્રામ (g)",
        "ગ્રામ" to "ગ્રામ (g)",
        "ગ્રામ (g)" to "ગ્રામ (g)",
        "ltr" to "લિટર (Ltr)",
        "l" to "લિટર (Ltr)",
        "liter" to "લિટર (Ltr)",
        "litre" to "લિટર (Ltr)",
        "liters" to "લિટર (Ltr)",
        "litres" to "લિટર (Ltr)",
        "લિટર" to "લિટર (Ltr)",
        "લિટર (ltr)" to "લિટર (Ltr)",
        "ml" to "મિલી (ml)",
        "milliliter" to "મિલી (ml)",
        "મિલી (ml)" to "મિલી (ml)",
        "pcs" to "નંગ (Pcs)",
        "pc" to "નંગ (Pcs)",
        "piece" to "નંગ (Pcs)",
        "pieces" to "નંગ (Pcs)",
        "nos" to "નંગ (Pcs)",
        "no" to "નંગ (Pcs)",
        "unit" to "નંગ (Pcs)",
        "units" to "નંગ (Pcs)",
        "નંગ" to "નંગ (Pcs)",
        "નંગ (pcs)" to "નંગ (Pcs)",
        "pkt" to "પેકેટ (Pkt)",
        "packet" to "પેકેટ (Pkt)",
        "pack" to "પેકેટ (Pkt)",
        "પેકેટ" to "પેકેટ (Pkt)",
        "પેકેટ (pkt)" to "પેકેટ (Pkt)",
        "box" to "બોક્સ (Box)",
        "boxes" to "બોક્સ (Box)",
        "બોક્સ" to "બોક્સ (Box)",
        "બોક્સ (box)" to "બોક્સ (Box)",
        "bag" to "થેલી (Bag)",
        "bags" to "થેલી (Bag)",
        "થેલી" to "થેલી (Bag)",
        "થેલી (bag)" to "થેલી (Bag)",
        "tin" to "ડબ્બો (Tin)",
        "can" to "ડબ્બો (Tin)",
        "ડબ્બો" to "ડબ્બો (Tin)",
        "ડબ્બો (tin)" to "ડબ્બો (Tin)",
        "bottle" to "બોટલ (Bottle)",
        "btl" to "બોટલ (Bottle)",
        "બોટલ" to "બોટલ (Bottle)",
        "બોટલ (bottle)" to "બોટલ (Bottle)",
        "dozen" to "ડઝન (Dozen)",
        "dz" to "ડઝન (Dozen)",
        "doz" to "ડઝન (Dozen)",
        "ડઝન" to "ડઝન (Dozen)",
        "ડઝન (dozen)" to "ડઝન (Dozen)",
        "meter" to "મીટર (Meter)",
        "metre" to "મીટર (Meter)",
        "mtr" to "મીટર (Meter)",
        "m" to "મીટર (Meter)",
        "મીટર" to "મીટર (Meter)",
        "મીટર (meter)" to "મીટર (Meter)",
        "pair" to "જોડી (Pair)",
        "pairs" to "જોડી (Pair)",
        "જોડી" to "જોડી (Pair)",
        "જોડી (pair)" to "જોડી (Pair)",
        "set" to "સેટ (Set)",
        "sets" to "સેટ (Set)",
        "સેટ" to "સેટ (Set)",
        "સેટ (set)" to "સેટ (Set)",
        "strip" to "પત્તું (Strip)",
        "strips" to "પત્તું (Strip)",
        "પત્તું (strip)" to "પત્તું (Strip)",
        "pouch" to "પાઉચ (Pouch)",
        "પાઉચ (pouch)" to "પાઉચ (Pouch)",
        "roll" to "રોલ (Roll)",
        "રોલ (roll)" to "રોલ (Roll)",
        "cup" to "કપ (Cup)",
        "કપ (cup)" to "કપ (Cup)",
        "plate" to "પ્લેટ (Plate)",
        "પ્લેટ (plate)" to "પ્લેટ (Plate)",
        "glass" to "ગ્લાસ (Glass)",
        "ગ્લાસ (glass)" to "ગ્લાસ (Glass)",
        "tube" to "ટ્યુબ (Tube)",
        "ટ્યુબ (tube)" to "ટ્યુબ (Tube)",
        "bunch" to "જૂડી (Bunch)",
        "જૂડી (bunch)" to "જૂડી (Bunch)",
        "page" to "પેજ (Page)",
        "પેજ (page)" to "પેજ (Page)",
        "rim" to "રીમ (Rim)",
        "ream" to "રીમ (Rim)",
        "રીમ (rim)" to "રીમ (Rim)",
        "quintal" to "ક્વિન્ટલ (Quintal)",
        "ton" to "ટન (Ton)",
        "carton" to "કાર્ટન (Carton)",
        "ctn" to "કાર્ટન (Carton)"
    )

    fun normalizeCategoryKey(raw: String): String {
        return raw.trim().replace(Regex("\\s+"), " ").lowercase(Locale.ROOT)
    }

    fun cleanCategoryDisplay(raw: String): String {
        return raw.trim().replace(Regex("\\s+"), " ")
    }

    fun normalizeItemNameKey(raw: String): String {
        return raw.trim().replace(Regex("\\s+"), " ").lowercase(Locale.ROOT)
    }

    fun normalizeCodeKey(raw: String): String {
        return raw.trim().replace(Regex("\\s+"), "").uppercase(Locale.ROOT)
    }

    fun isValidGstRate(rate: Double): Boolean {
        return VALID_GST_RATES.any { abs(it - rate) < 0.001 }
    }

    fun isValidHsnCode(hsn: String): Boolean {
        val clean = hsn.trim()
        if (clean.isEmpty()) return true // Optional field
        if (!clean.all { it.isDigit() }) return false
        return clean.length == 4 || clean.length == 6 || clean.length == 8
    }

    fun resolvePrimaryUnit(raw: String): String? {
        val clean = raw.trim().replace(Regex("\\s+"), " ")
        if (clean.isEmpty()) return "નંગ (Pcs)" // Default when omitted
        val key = clean.lowercase(Locale.ROOT)
        UNIT_CANONICAL_MAP[key]?.let { return it }
        // Accept standard "Label (alias)" forms if parenthetical alias is valid
        val parenMatch = Regex("\\(([^)]+)\\)").find(key)?.groupValues?.getOrNull(1)?.trim()
        if (parenMatch != null) {
            UNIT_CANONICAL_MAP[parenMatch]?.let { return it }
        }
        return null
    }

    fun resolveSecondaryUnit(raw: String): String? {
        val clean = raw.trim().replace(Regex("\\s+"), " ")
        if (clean.isEmpty()) return "" // Optional
        return resolvePrimaryUnit(clean)
    }

    fun validateRows(
        rows: List<BulkImportRowInput>,
        existingCatalogItems: List<ShopCatalogItem>,
        knownCategories: List<String>,
        fileName: String,
        sourceType: BulkImportSourceType,
        existingPolicy: ExistingItemPolicy = ExistingItemPolicy.SKIP,
        shopType: String = "",
        globalItemCategories: List<GlobalShopItemCategory> = emptyList(),
        extraShopTypes: List<ShopCategoryOption> = emptyList()
    ): BulkImportPreviewResult {
        // Canonical category map (case- and extra-space-insensitive to prevent duplicate categories; exclude Shop Types)
        val cleanShopType = shopType.trim()
        val existingCategoryLookup = LinkedHashMap<String, String>()
        val seedItemCategories = if (cleanShopType.isNotBlank()) {
            ShopCategoryCatalog.defaultItemCategoriesForShopType(cleanShopType, globalItemCategories)
        } else {
            emptyList()
        }
        for (cat in seedItemCategories + knownCategories + existingCatalogItems.map { it.category }) {
            val display = cleanCategoryDisplay(cat)
            if (display.isNotBlank() &&
                !ShopCategoryCatalog.isShopTypeLabel(display, extraShopTypes) &&
                !(cleanShopType.isNotBlank() && (
                    display.equals(cleanShopType, ignoreCase = true) ||
                        ShopCategoryCatalog.matchesShopTypeIdentifier(display, cleanShopType)
                    ))
            ) {
                existingCategoryLookup.putIfAbsent(normalizeCategoryKey(display), display)
            }
        }
        val newCategoryCanonicalMap = LinkedHashMap<String, String>()

        // Existing Item List indices (Single Source of Truth)
        val existingByNameAndCat = HashMap<String, ShopCatalogItem>()
        val existingBySku = HashMap<String, ShopCatalogItem>()
        val existingByBarcode = HashMap<String, ShopCatalogItem>()
        for (item in existingCatalogItems) {
            val catKey = normalizeCategoryKey(item.category)
            val nameGuKey = normalizeItemNameKey(item.nameGu)
            val nameEnKey = normalizeItemNameKey(item.nameEn)
            if (nameGuKey.isNotBlank()) existingByNameAndCat["$catKey::$nameGuKey"] = item
            if (nameEnKey.isNotBlank()) existingByNameAndCat["$catKey::$nameEnKey"] = item
            val skuKey = normalizeCodeKey(item.itemCode)
            if (skuKey.isNotBlank()) existingBySku[skuKey] = item
            val barKey = normalizeCodeKey(item.barcode)
            if (barKey.isNotBlank()) existingByBarcode[barKey] = item
        }

        // In-file duplicate trackers
        val seenFileNameCat = HashSet<String>()
        val seenFileSku = HashSet<String>()
        val seenFileBarcode = HashSet<String>()

        val validatedRows = ArrayList<ValidatedImportRow>(rows.size)
        val allCategoriesInFile = LinkedHashMap<String, String>()

        var validCount = 0
        var newCount = 0
        var existingCount = 0
        var duplicateCount = 0
        var invalidCount = 0

        for (raw in rows) {
            val errors = mutableListOf<String>()

            val rawCatDisplay = cleanCategoryDisplay(raw.categoryName)
            val cleanedCatDisplay = when {
                rawCatDisplay.isBlank() -> ""
                ShopCategoryCatalog.isShopTypeLabel(rawCatDisplay, extraShopTypes) ->
                    ShopCategoryCatalog.defaultItemCategoriesForShopType(rawCatDisplay, globalItemCategories).first()
                cleanShopType.isNotBlank() && (
                    rawCatDisplay.equals(cleanShopType, ignoreCase = true) ||
                        ShopCategoryCatalog.matchesShopTypeIdentifier(rawCatDisplay, cleanShopType)
                    ) ->
                    ShopCategoryCatalog.defaultItemCategoriesForShopType(cleanShopType, globalItemCategories).first()
                else -> rawCatDisplay
            }
            val catKey = normalizeCategoryKey(cleanedCatDisplay)
            if (cleanedCatDisplay.isBlank()) {
                errors.add("Category Name is required")
            }

            val cleanedName = raw.itemName.trim().replace(Regex("\\s+"), " ")
            val nameKey = normalizeItemNameKey(cleanedName)
            if (cleanedName.isBlank()) {
                errors.add("Item Name cannot be empty")
            }

            val cleanSku = raw.itemCode.trim()
            val skuKey = normalizeCodeKey(cleanSku)
            val cleanBarcode = raw.barcode.trim()
            val barcodeKey = normalizeCodeKey(cleanBarcode)
            val cleanHsn = raw.hsnCode.trim().uppercase(Locale.ENGLISH)
            if (!isValidHsnCode(cleanHsn)) {
                errors.add("Invalid HSN Code '$cleanHsn' (must be 4, 6, or 8 digits)")
            }

            // GST Rate
            val gstTrim = raw.gstRateRaw.trim().removeSuffix("%").trim()
            val parsedGst = if (gstTrim.isEmpty()) 0.0 else gstTrim.toDoubleOrNull()
            if (parsedGst == null || !isValidGstRate(parsedGst)) {
                errors.add("Invalid GST Rate '${raw.gstRateRaw}' (allowed: 0, 0.1, 0.25, 3, 5, 6, 7.5, 12, 18, 28)")
            }

            // Primary & Secondary Unit
            val resolvedUnit = resolvePrimaryUnit(raw.primaryUnit)
            if (resolvedUnit == null) {
                errors.add("Invalid Primary Unit '${raw.primaryUnit}'")
            }
            val resolvedSecondaryUnit = resolveSecondaryUnit(raw.secondaryUnit)
            if (resolvedSecondaryUnit == null) {
                errors.add("Invalid Secondary Unit '${raw.secondaryUnit}'")
            }

            // Prices & Stocks
            val purchasePrice = parseNonNegativeNumber(raw.purchasePriceRaw, "Purchase Price", errors)
            val sellingPrice = parseNonNegativeNumber(raw.sellingPriceRaw, "Selling Price", errors)
            val openingStock = parseNonNegativeNumber(raw.openingStockRaw, "Opening Stock", errors)
            val minStock = parseNonNegativeNumber(raw.minStockRaw, "Minimum Stock", errors)

            // Resolve canonical Category Name (prevents case/space duplicates)
            var isNewCategory = false
            val resolvedCategory = if (catKey.isNotBlank()) {
                existingCategoryLookup[catKey] ?: run {
                    isNewCategory = true
                    newCategoryCanonicalMap.getOrPut(catKey) { cleanedCatDisplay }
                }
            } else {
                ""
            }
            if (resolvedCategory.isNotBlank()) {
                allCategoriesInFile.putIfAbsent(catKey, resolvedCategory)
            }

            if (errors.isNotEmpty()) {
                invalidCount++
                validatedRows.add(
                    ValidatedImportRow(
                        rowNumber = raw.rowNumber,
                        raw = raw,
                        status = RowValidationStatus.INVALID_DATA,
                        resolvedCatalogItemId = "",
                        normalizedCategory = resolvedCategory,
                        normalizedItemName = cleanedName,
                        itemCode = cleanSku,
                        barcode = cleanBarcode,
                        hsnCode = cleanHsn,
                        gstPercent = parsedGst ?: 0.0,
                        primaryUnit = resolvedUnit ?: raw.primaryUnit.trim(),
                        secondaryUnit = resolvedSecondaryUnit ?: raw.secondaryUnit.trim(),
                        purchasePrice = purchasePrice,
                        sellingPrice = sellingPrice,
                        openingStock = openingStock,
                        minStockAlert = minStock,
                        description = raw.description.trim(),
                        isNewCategory = isNewCategory,
                        validationErrors = errors
                    )
                )
                continue
            }

            // Check in-file duplicate (Item Name + Category OR SKU OR Barcode)
            val fileCompositeKey = "$catKey::$nameKey"
            val dupReasons = mutableListOf<String>()
            if (fileCompositeKey in seenFileNameCat) {
                dupReasons.add("Duplicate item row in file ($cleanedName)")
            }
            if (skuKey.isNotBlank() && skuKey in seenFileSku) {
                dupReasons.add("Duplicate Item Code / SKU in file ($cleanSku)")
            }
            if (barcodeKey.isNotBlank() && barcodeKey in seenFileBarcode) {
                dupReasons.add("Duplicate Barcode in file ($cleanBarcode)")
            }

            if (dupReasons.isNotEmpty()) {
                duplicateCount++
                validatedRows.add(
                    ValidatedImportRow(
                        rowNumber = raw.rowNumber,
                        raw = raw,
                        status = RowValidationStatus.DUPLICATE,
                        resolvedCatalogItemId = "",
                        normalizedCategory = resolvedCategory,
                        normalizedItemName = cleanedName,
                        itemCode = cleanSku,
                        barcode = cleanBarcode,
                        hsnCode = cleanHsn,
                        gstPercent = parsedGst ?: 0.0,
                        primaryUnit = resolvedUnit ?: "નંગ (Pcs)",
                        secondaryUnit = resolvedSecondaryUnit.orEmpty(),
                        purchasePrice = purchasePrice,
                        sellingPrice = sellingPrice,
                        openingStock = openingStock,
                        minStockAlert = minStock,
                        description = raw.description.trim(),
                        isNewCategory = isNewCategory,
                        validationErrors = dupReasons
                    )
                )
                continue
            }

            seenFileNameCat.add(fileCompositeKey)
            if (skuKey.isNotBlank()) seenFileSku.add(skuKey)
            if (barcodeKey.isNotBlank()) seenFileBarcode.add(barcodeKey)

            // Match against existing Item List (Single Source of Truth)
            val matchedBySku = if (skuKey.isNotBlank()) existingBySku[skuKey] else null
            val matchedByBarcode = if (barcodeKey.isNotBlank()) existingByBarcode[barcodeKey] else null
            val matchedByNameCat = existingByNameAndCat[fileCompositeKey]
            val existingMatch = matchedBySku ?: matchedByBarcode ?: matchedByNameCat

            if (existingMatch != null) {
                existingCount++
                validCount++
                val matchReason = when {
                    matchedBySku != null -> "Matched existing Item Code / SKU ($cleanSku)"
                    matchedByBarcode != null -> "Matched existing Barcode ($cleanBarcode)"
                    else -> "Matched existing item in Item List"
                }
                val rowStatus = if (existingPolicy == ExistingItemPolicy.UPDATE) {
                    RowValidationStatus.UPDATE_EXISTING
                } else {
                    RowValidationStatus.ALREADY_EXISTS
                }
                validatedRows.add(
                    ValidatedImportRow(
                        rowNumber = raw.rowNumber,
                        raw = raw,
                        status = rowStatus,
                        resolvedCatalogItemId = existingMatch.id, // Preserve stable Product ID!
                        normalizedCategory = resolvedCategory,
                        normalizedItemName = cleanedName,
                        itemCode = cleanSku.ifBlank { existingMatch.itemCode },
                        barcode = cleanBarcode.ifBlank { existingMatch.barcode },
                        hsnCode = cleanHsn.ifBlank { existingMatch.hsnCode },
                        gstPercent = parsedGst ?: existingMatch.gstPercent,
                        primaryUnit = resolvedUnit ?: existingMatch.unit,
                        secondaryUnit = resolvedSecondaryUnit.orEmpty().ifBlank { existingMatch.secondaryUnit },
                        purchasePrice = purchasePrice,
                        sellingPrice = sellingPrice,
                        openingStock = openingStock,
                        minStockAlert = minStock,
                        description = raw.description.trim().ifBlank { existingMatch.description },
                        isNewCategory = isNewCategory,
                        matchedExistingCatalogId = existingMatch.id,
                        infoNote = matchReason
                    )
                )
            } else {
                newCount++
                validCount++
                val stableNewId = "cat_${UUID.randomUUID().toString().replace("-", "").take(16)}"
                validatedRows.add(
                    ValidatedImportRow(
                        rowNumber = raw.rowNumber,
                        raw = raw,
                        status = RowValidationStatus.NEW_ITEM,
                        resolvedCatalogItemId = stableNewId,
                        normalizedCategory = resolvedCategory,
                        normalizedItemName = cleanedName,
                        itemCode = cleanSku,
                        barcode = cleanBarcode,
                        hsnCode = cleanHsn,
                        gstPercent = parsedGst ?: 0.0,
                        primaryUnit = resolvedUnit ?: "નંગ (Pcs)",
                        secondaryUnit = resolvedSecondaryUnit.orEmpty(),
                        purchasePrice = purchasePrice,
                        sellingPrice = sellingPrice,
                        openingStock = openingStock,
                        minStockAlert = minStock,
                        description = raw.description.trim(),
                        isNewCategory = isNewCategory,
                        infoNote = if (isNewCategory) "New Category: $resolvedCategory" else "Ready to add to Item List"
                    )
                )
            }
        }

        // Only expose new categories that actually have at least one valid/importable row
        val validNewCatKeys = validatedRows
            .filter {
                it.isNewCategory &&
                    (it.status == RowValidationStatus.NEW_ITEM || it.status == RowValidationStatus.UPDATE_EXISTING)
            }
            .map { normalizeCategoryKey(it.normalizedCategory) }
            .toSet()
        val finalNewCategories = newCategoryCanonicalMap
            .filterKeys { it in validNewCatKeys }
            .values
            .toList()

        return BulkImportPreviewResult(
            fileName = fileName,
            sourceType = sourceType,
            rows = validatedRows,
            totalRows = rows.size,
            validItems = validCount,
            newItems = newCount,
            existingItems = existingCount,
            duplicateItems = duplicateCount,
            invalidItems = invalidCount,
            newCategories = finalNewCategories,
            allCategoriesInFile = allCategoriesInFile.values.toList()
        )
    }

    private fun parseNonNegativeNumber(
        raw: String,
        fieldLabel: String,
        errors: MutableList<String>
    ): Double {
        val clean = raw.trim().replace(",", "")
        if (clean.isEmpty()) return 0.0
        val parsed = clean.toDoubleOrNull()
        if (parsed == null) {
            errors.add("$fieldLabel must be a valid number ('$raw')")
            return 0.0
        }
        if (parsed < 0.0) {
            errors.add("$fieldLabel cannot be negative ($raw)")
            return 0.0
        }
        return parsed
    }
}
