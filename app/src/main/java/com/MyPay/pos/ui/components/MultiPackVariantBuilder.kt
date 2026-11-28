package com.MyPay.pos.ui.components

import com.MyPay.pos.bulkimport.BulkImportRowInput
import java.util.Locale
import kotlin.math.roundToLong

enum class PackUnitFamily(
    val shortLabel: String,
    val canonicalUnit: String,
    val presetSizes: List<String>
) {
    KG(
        shortLabel = "kg",
        canonicalUnit = "કિલો (kg)",
        presetSizes = listOf("1kg", "2kg", "5kg", "10kg", "15kg", "20kg", "25kg", "50kg")
    ),
    LITRE(
        shortLabel = "Litre",
        canonicalUnit = "લિટર (ltr)",
        presetSizes = listOf("1L", "2L", "5L", "10L", "15L")
    ),
    GRAM(
        shortLabel = "gm",
        canonicalUnit = "કિલો (kg)",
        presetSizes = listOf("100g", "250g", "500g")
    ),
    ML(
        shortLabel = "ml",
        canonicalUnit = "લિટર (ltr)",
        presetSizes = listOf("100ml", "250ml", "500ml")
    ),
    TIN(
        shortLabel = "Tin",
        canonicalUnit = "નંગ (pcs)",
        presetSizes = listOf("1 Tin", "2 Tin", "5 Tin", "15kg Tin")
    ),
    PKT(
        shortLabel = "Pkt",
        canonicalUnit = "પેકેટ (pkt)",
        presetSizes = listOf("1 Pkt", "2 Pkt", "5 Pkt", "10 Pkt")
    ),
    BOX(
        shortLabel = "Box",
        canonicalUnit = "બોક્સ (box)",
        presetSizes = listOf("1 Box", "2 Box", "5 Box", "10 Box")
    ),
    PCS(
        shortLabel = "Pcs",
        canonicalUnit = "નંગ (pcs)",
        presetSizes = listOf("1 Pcs", "2 Pcs", "6 Pcs", "12 Pcs")
    );

    companion object {
        fun detectForUnit(unit: String): PackUnitFamily {
            val u = unit.trim().lowercase(Locale.ENGLISH)
            return when {
                u.contains("ltr") || u.contains("lit") || u.contains("લિટર") || u == "l" -> LITRE
                u.contains("ml") || u.contains("મિલી") -> ML
                u.contains("gm") || u.contains("gram") || u.contains("ગ્રામ") -> GRAM
                u.contains("kg") || u.contains("kilo") || u.contains("કિલો") -> KG
                u.contains("tin") || u.contains("ડબ્બ") -> TIN
                u.contains("pkt") || u.contains("pack") || u.contains("પેકેટ") -> PKT
                u.contains("box") || u.contains("બોક્સ") -> BOX
                else -> PCS
            }
        }
    }
}

data class EditablePackVariant(
    val id: String,
    val brandName: String,
    val packLabel: String,
    val displayName: String,
    val primaryUnit: String,
    val sellPriceText: String,
    val costPriceText: String,
    val openingStockText: String,
    val barcodeText: String = "",
    val gstPercentText: String = "0",
    val hsnCodeText: String = ""
)

object MultiPackVariantCatalog {

    val DEFAULT_BRANDS: List<String> = listOf(
        "Tirupati",
        "Gulab",
        "Fortune",
        "Amul",
        "India Gate",
        "Daawat",
        "Tata",
        "Patanjali"
    )

    private val PACK_TOKEN_REGEX = Regex(
        """^\s*(\d+(?:\.\d+)?)\s*(kg|kgs|kilo|kilogram|g|gm|gms|gram|grams|l|ltr|ltrs|lit|litre|liter|ml|tin|tins|pkt|pkts|pack|packet|box|boxes|pcs|pc|piece|pieces|bag|bags|bottle|bottles|pouch|dozen|strip)\b.*$""",
        RegexOption.IGNORE_CASE
    )

    private val BRANDS_DIRECTIVE_REGEX = Regex(
        """(?i)\bbrands?\s*:\s*([^;\n|]+)"""
    )

    /**
     * Merges default popular Indian retail brands with distinct brand prefixes inferred from
     * the merchant's existing items (e.g. "Balaji Wafers" -> "Balaji").
     */
    fun buildBrandSuggestions(existingItemNames: List<String>): List<String> {
        val seen = LinkedHashSet<String>()
        DEFAULT_BRANDS.forEach { seen.add(it) }
        val lowerSeen = seen.map { it.lowercase(Locale.ENGLISH) }.toMutableSet()

        val stopWords = setOf(
            "fresh", "pure", "desi", "organic", "loose", "pack", "new", "special", "extra",
            "small", "medium", "large", "mini", "super", "best", "local", "raw", "white", "red", "black", "green"
        )

        for (rawName in existingItemNames) {
            val clean = rawName.trim()
            if (clean.isBlank()) continue
            val matchedDefault = DEFAULT_BRANDS.firstOrNull { brand ->
                clean.startsWith("$brand ", ignoreCase = true)
            }
            if (matchedDefault != null) continue

            val tokens = clean.split(Regex("\\s+")).filter { it.isNotBlank() }
            if (tokens.size >= 2) {
                val first = tokens.first().trim(',', '-', ':', '(', ')')
                val firstLower = first.lowercase(Locale.ENGLISH)
                val looksLikeBrand = first.length in 3..18 &&
                    first.first().isUpperCase() &&
                    first.all { it.isLetter() || it == '-' || it == '&' } &&
                    firstLower !in stopWords &&
                    !PACK_TOKEN_REGEX.matches(first)
                if (looksLikeBrand && lowerSeen.add(firstLower)) {
                    seen.add(first)
                }
            }
            if (seen.size >= 16) break
        }
        return seen.toList()
    }

    /**
     * Formats an item name with optional Company/Brand prefix and Pack size suffix
     * without producing duplicate prefixes or suffixes.
     */
    fun formatBrandedItemName(
        brandName: String,
        baseItemName: String,
        packLabel: String = ""
    ): String {
        val cleanBrand = brandName.trim()
        val cleanBase = baseItemName.trim()
        val cleanPack = packLabel.trim()

        val withBrand = when {
            cleanBase.isBlank() -> cleanBrand
            cleanBrand.isBlank() -> cleanBase
            cleanBase.equals(cleanBrand, ignoreCase = true) -> cleanBase
            cleanBase.startsWith("$cleanBrand ", ignoreCase = true) -> cleanBase
            else -> "$cleanBrand $cleanBase"
        }

        if (cleanPack.isBlank()) return withBrand
        val lowerWithBrand = withBrand.lowercase(Locale.ENGLISH)
        val lowerPack = cleanPack.lowercase(Locale.ENGLISH)
        return if (lowerWithBrand.endsWith(" $lowerPack") || lowerWithBrand == lowerPack) {
            withBrand
        } else {
            "$withBrand $cleanPack"
        }
    }

    /**
     * Maps a pack size token like "5kg", "1L", "250g", "15kg Tin" to a canonical app unit string.
     */
    fun resolveUnitForPackLabel(packLabel: String, fallbackUnit: String): String {
        val p = packLabel.trim().lowercase(Locale.ENGLISH)
        if (p.isBlank()) return fallbackUnit.ifBlank { "નંગ (pcs)" }
        return when {
            p.contains("tin") -> "નંગ (pcs)"
            p.contains("pkt") || p.contains("pack") -> "પેકેટ (pkt)"
            p.contains("box") -> "બોક્સ (box)"
            p.contains("bag") -> "થેલી (bag)"
            p.contains("bottle") -> "બોટલ (bottle)"
            p.contains("pouch") -> "પાઉચ (pouch)"
            p.contains("pcs") || p.contains("piece") || p.endsWith("pc") -> "નંગ (pcs)"
            p.contains("ml") || p.endsWith("l") || p.contains("ltr") || p.contains("lit") -> "લિટર (ltr)"
            p.contains("kg") || p.contains("kilo") || p.contains("gm") || p.contains("gram") || p.endsWith("g") -> "કિલો (kg)"
            else -> fallbackUnit.ifBlank { "નંગ (pcs)" }
        }
    }

    /**
     * Computes proportional multiplier relative to a 1-base-unit price.
     * Examples:
     * - "500g" / "500 gm" -> 0.5 (when base unit is kg/weight)
     * - "250ml" -> 0.25 (when base unit is litre/volume)
     * - "5kg" -> 5.0, "15L" -> 15.0, "15kg Tin" -> 15.0, "12 Pcs" -> 12.0
     */
    fun parsePackMultiplier(packLabel: String, basePrimaryUnit: String = ""): Double {
        val clean = packLabel.trim()
        if (clean.isBlank()) return 1.0
        val match = PACK_TOKEN_REGEX.find(clean) ?: run {
            val leadNum = Regex("""^\s*(\d+(?:\.\d+)?)""").find(clean)?.groupValues?.getOrNull(1)?.toDoubleOrNull()
            return (leadNum ?: 1.0).coerceAtLeast(0.001)
        }
        val num = match.groupValues[1].toDoubleOrNull() ?: return 1.0
        val unitToken = match.groupValues[2].lowercase(Locale.ENGLISH)
        val baseLower = basePrimaryUnit.trim().lowercase(Locale.ENGLISH)
        val baseIsGramOnly = (baseLower == "g" || baseLower == "gm" || baseLower == "gram") && !baseLower.contains("kg")
        val baseIsMlOnly = baseLower == "ml" && !baseLower.contains("l")

        return when (unitToken) {
            "g", "gm", "gms", "gram", "grams" -> if (baseIsGramOnly) num else num / 1000.0
            "ml" -> if (baseIsMlOnly) num else num / 1000.0
            else -> num
        }.coerceAtLeast(0.001)
    }

    fun formatCleanNumber(value: Double): String {
        if (value <= 0.0) return ""
        val rounded = (value * 100.0).roundToLong() / 100.0
        return if (rounded % 1.0 == 0.0) rounded.toLong().toString() else String.format(Locale.ENGLISH, "%.2f", rounded).trimEnd('0').trimEnd('.')
    }

    /**
     * Synchronizes the editable variant matrix with currently selected brands and pack sizes,
     * preserving any user-edited prices/stock/barcodes/GST/HSN on existing rows.
     */
    fun syncVariantMatrix(
        baseItemName: String,
        selectedBrands: List<String>,
        selectedPackSizes: List<String>,
        excludedVariantIds: Set<String>,
        existingRows: List<EditablePackVariant>,
        basePrimaryUnit: String,
        baseSellPrice: Double,
        baseCostPrice: Double,
        defaultOpeningStockText: String,
        defaultGstText: String = "0",
        defaultHsnText: String = ""
    ): List<EditablePackVariant> {
        val brands = selectedBrands.map { it.trim() }.filter { it.isNotBlank() }.distinct()
        val packs = selectedPackSizes.map { it.trim() }.filter { it.isNotBlank() }.distinct()
        if (brands.isEmpty() && packs.isEmpty()) return emptyList()

        val effectiveBrands = if (brands.isEmpty()) listOf("") else brands
        val effectivePacks = if (packs.isEmpty()) listOf("") else packs
        val existingById = existingRows.associateBy { it.id }

        val out = mutableListOf<EditablePackVariant>()
        for (brand in effectiveBrands) {
            for (pack in effectivePacks) {
                val id = "${brand.lowercase(Locale.ENGLISH)}|${pack.lowercase(Locale.ENGLISH)}"
                if (id in excludedVariantIds) continue
                val displayName = formatBrandedItemName(brand, baseItemName.ifBlank { "Item" }, pack)
                val unit = resolveUnitForPackLabel(pack, basePrimaryUnit)
                val prev = existingById[id]
                if (prev != null) {
                    out.add(prev.copy(displayName = displayName, primaryUnit = unit))
                } else {
                    val mult = parsePackMultiplier(pack, basePrimaryUnit)
                    val suggestedSell = if (baseSellPrice > 0.0) formatCleanNumber(baseSellPrice * mult) else ""
                    val suggestedCost = if (baseCostPrice > 0.0) formatCleanNumber(baseCostPrice * mult) else ""
                    out.add(
                        EditablePackVariant(
                            id = id,
                            brandName = brand,
                            packLabel = pack,
                            displayName = displayName,
                            primaryUnit = unit,
                            sellPriceText = suggestedSell,
                            costPriceText = suggestedCost,
                            openingStockText = defaultOpeningStockText,
                            barcodeText = "",
                            gstPercentText = defaultGstText,
                            hsnCodeText = defaultHsnText
                        )
                    )
                }
            }
        }
        return out
    }

    /**
     * Expands a single Bulk Import / Global Catalog CSV/XLSX row when it specifies:
     * - Comma-separated pack sizes in `Primary Unit` (e.g. `"1L, 5L, 15kg"`)
     * - Optional `Brands: Tirupati, Gulab, Fortune` directive in `Description`
     *
     * Plain single-item rows without multiple brands or comma-separated pack sizes pass through
     * 100% unchanged for strict backward compatibility.
     */
    fun expandSpreadsheetRow(row: BulkImportRowInput): List<BulkImportRowInput> {
        val rawPacks = if (row.primaryUnit.contains(',')) {
            row.primaryUnit.split(',').map { it.trim() }.filter { it.isNotBlank() }
        } else {
            emptyList()
        }

        val brandMatch = BRANDS_DIRECTIVE_REGEX.find(row.description)
        val rawBrands = brandMatch?.groupValues?.getOrNull(1)
            ?.split(',')
            ?.map { it.trim() }
            ?.filter { it.isNotBlank() }
            .orEmpty()

        if (rawPacks.size <= 1 && rawBrands.isEmpty()) {
            return listOf(row)
        }

        val cleanedDescription = if (brandMatch != null) {
            row.description.replace(brandMatch.value, "")
                .replace(Regex("""\s*[;|]\s*[;|]\s*"""), " ")
                .trim(' ', ';', '|', ',')
        } else {
            row.description
        }

        val effectiveBrands = if (rawBrands.isEmpty()) listOf("") else rawBrands
        val effectivePacks = if (rawPacks.isEmpty()) listOf("") else rawPacks
        val baseSell = row.sellingPriceRaw.trim().toDoubleOrNull()
        val baseCost = row.purchasePriceRaw.trim().toDoubleOrNull()
        val totalCombos = effectiveBrands.size * effectivePacks.size

        val expanded = mutableListOf<BulkImportRowInput>()
        var variantIndex = 0
        for (brand in effectiveBrands) {
            for (pack in effectivePacks) {
                variantIndex++
                val formattedName = formatBrandedItemName(brand, row.itemName, pack)
                val mult = if (pack.isNotBlank()) parsePackMultiplier(pack, row.primaryUnit) else 1.0
                val scaledSell = if (baseSell != null && baseSell > 0.0 && pack.isNotBlank()) {
                    formatCleanNumber(baseSell * mult)
                } else {
                    row.sellingPriceRaw
                }
                val scaledCost = if (baseCost != null && baseCost > 0.0 && pack.isNotBlank()) {
                    formatCleanNumber(baseCost * mult)
                } else {
                    row.purchasePriceRaw
                }
                val resolvedUnit = if (pack.isNotBlank()) {
                    resolveSpreadsheetUnitForPack(pack)
                } else {
                    row.primaryUnit
                }
                val variantCode = if (row.itemCode.isNotBlank() && totalCombos > 1) {
                    "${row.itemCode.trim()}-V$variantIndex"
                } else {
                    row.itemCode
                }
                val variantBarcode = if (totalCombos > 1) "" else row.barcode

                expanded.add(
                    row.copy(
                        itemName = formattedName,
                        itemCode = variantCode,
                        barcode = variantBarcode,
                        primaryUnit = resolvedUnit,
                        purchasePriceRaw = scaledCost,
                        sellingPriceRaw = scaledSell,
                        description = cleanedDescription
                    )
                )
            }
        }
        return expanded
    }

    private fun resolveSpreadsheetUnitForPack(packLabel: String): String {
        val p = packLabel.trim().lowercase(Locale.ENGLISH)
        return when {
            p.contains("tin") -> "Pcs"
            p.contains("pkt") || p.contains("pack") -> "Pkt"
            p.contains("box") -> "Box"
            p.contains("bag") -> "Bag"
            p.contains("bottle") -> "Bottle"
            p.contains("pouch") -> "Pouch"
            p.contains("pcs") || p.contains("piece") || p.endsWith("pc") -> "Pcs"
            p.contains("ml") || p.endsWith("l") || p.contains("ltr") || p.contains("lit") -> "Ltr"
            p.contains("kg") || p.contains("kilo") || p.contains("gm") || p.contains("gram") || p.endsWith("g") -> "kg"
            else -> packLabel.trim()
        }
    }
}
