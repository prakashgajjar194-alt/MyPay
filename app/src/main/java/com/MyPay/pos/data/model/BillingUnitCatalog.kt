package com.MyPay.pos.data.model

import com.MyPay.pos.ui.localization.toEnglishDigits
import java.util.Locale
import kotlin.math.abs
import kotlin.math.round

enum class BillingUnitFamily {
    WEIGHT_KG,
    VOLUME_LITRE,
    COUNT
}

data class BillingQuantityPreset(
    val label: String,
    val displayValue: Double,
    val displayUnit: String,
    val baseQuantity: Double
)

data class BillingQuantityResolution(
    val baseQuantity: Double,
    val displayQuantity: Double,
    val displayUnit: String,
    val selectedMainUnit: String
)

/**
 * Pure domain helper for Hybrid Item Billing Unit & Quantity logic:
 * - Auto-detects unit family (Kg, Litre, Tin/Pcs/Box/etc.) from item master or merchant override.
 * - Supplies dynamic quick-select presets for Kg (gm + Kg), Litre (ml + Ltr), and Count units.
 * - Parses direct manual input (including custom weights > 100 Kg, volumes > 50 Ltr, or inline "500 gm" / "250 ml").
 * - Always computes line totals proportionally from the base price of 1 main unit.
 */
object BillingUnitCatalog {

    val standardBillingUnits: List<String> = listOf(
        "કિલો (Kg)",
        "લિટર (Litre)",
        "ડબ્બો (Tin)",
        "નંગ (Pcs)",
        "બોક્સ (Box)",
        "પેકેટ (Pkt)",
        "બોટલ (Bottle)",
        "ડઝન (Dozen)",
        "થેલી (Bag)",
        "પાઉચ (Pouch)",
        "જોડી (Pair)",
        "પ્લેટ (Plate)",
        "પત્તું (Strip)"
    )

    private val kgGramPresetValues: List<Double> = listOf(
        50.0, 100.0, 150.0, 200.0, 250.0, 300.0, 400.0, 500.0, 750.0
    )

    private val kgMainPresetValues: List<Double> = listOf(
        1.0, 1.5, 2.0, 2.5, 3.0, 3.5, 4.0, 5.0,
        10.0, 15.0, 20.0, 25.0, 30.0, 35.0, 40.0,
        50.0, 60.0, 70.0, 80.0, 90.0, 100.0
    )

    private val litreMlPresetValues: List<Double> = listOf(
        50.0, 100.0, 200.0, 250.0, 500.0, 750.0
    )

    private val litreMainPresetValues: List<Double> = listOf(
        1.0, 1.5, 2.0, 2.5, 3.0, 4.0, 5.0,
        10.0, 15.0, 20.0, 25.0, 30.0, 40.0, 50.0
    )

    private val countPresetValues: List<Double> = listOf(
        1.0, 2.0, 3.0, 4.0, 5.0, 10.0, 15.0, 20.0, 25.0, 50.0
    )

    val pickerGramPresets: List<BillingQuantityPreset> = listOf(
        50.0, 100.0, 150.0, 200.0, 250.0, 500.0, 750.0
    ).map { g ->
        BillingQuantityPreset(
            label = "${formatCleanNumber(g)} g",
            displayValue = g,
            displayUnit = "gm",
            baseQuantity = round4(g / 1000.0)
        )
    }

    val pickerKgPresets: List<BillingQuantityPreset> = kgMainPresetValues.map { kg ->
        BillingQuantityPreset(
            label = "${formatCleanNumber(kg)} kg",
            displayValue = kg,
            displayUnit = "Kg",
            baseQuantity = kg
        )
    }

    val pickerMlPresets: List<BillingQuantityPreset> = litreMlPresetValues.map { ml ->
        BillingQuantityPreset(
            label = "${formatCleanNumber(ml)} ml",
            displayValue = ml,
            displayUnit = "ml",
            baseQuantity = round4(ml / 1000.0)
        )
    }

    val pickerLitrePresets: List<BillingQuantityPreset> = litreMainPresetValues.map { ltr ->
        BillingQuantityPreset(
            label = "${formatCleanNumber(ltr)} L",
            displayValue = ltr,
            displayUnit = "Ltr",
            baseQuantity = ltr
        )
    }

    private val pickerDiscreteValues: List<Double> = listOf(
        0.5, 1.0, 2.0, 3.0, 4.0, 5.0, 6.0, 10.0, 12.0, 15.0, 20.0, 25.0, 30.0, 50.0, 100.0
    )

    fun pickerDiscretePresetsForUnit(unit: String): List<BillingQuantityPreset> {
        val shortUnit = shortUnitLabel(unit).ifBlank { unit.trim() }
        return pickerDiscreteValues.map { count ->
            val label = formatCleanNumber(count)
            BillingQuantityPreset(
                label = label,
                displayValue = count,
                displayUnit = shortUnit,
                baseQuantity = count
            )
        }
    }

    private val tokenSplitRegex = Regex("""[\s()/\-,]+""")
    private val manualInputRegex = Regex("""^([0-9]+(?:\.[0-9]+)?)\s*([A-Za-z\u0A80-\u0AFF\u0900-\u097F.]*)$""")

    private fun tokenizeUnit(unit: String): Set<String> {
        return unit.trim()
            .lowercase(Locale.ROOT)
            .split(tokenSplitRegex)
            .map { it.trim().trimEnd('.') }
            .filter { it.isNotEmpty() }
            .toSet()
    }

    fun isSubUnitGram(unit: String): Boolean {
        val tokens = tokenizeUnit(unit)
        if (tokens.isEmpty()) return false
        val hasKg = tokens.any { it in setOf("kg", "kgs", "kilogram", "kilograms", "કિલો", "કિલોગ્રામ", "કિ.ગ્રા", "किलो") }
        if (hasKg) return false
        return tokens.any { it in setOf("g", "gm", "gms", "gram", "grams", "ગ્રામ", "ग्राम") }
    }

    fun isSubUnitMl(unit: String): Boolean {
        val tokens = tokenizeUnit(unit)
        if (tokens.isEmpty()) return false
        val hasLtr = tokens.any { it in setOf("l", "ltr", "ltrs", "litre", "litres", "liter", "liters", "લિટર", "લીટર", "लीटर") }
        if (hasLtr) return false
        return tokens.any { it in setOf("ml", "mls", "millilitre", "milliliter", "millilitres", "milliliters", "મિલી", "મિ.લિ", "मिली") }
    }

    fun classifyUnitFamily(unit: String): BillingUnitFamily {
        val tokens = tokenizeUnit(unit)
        if (tokens.isEmpty()) return BillingUnitFamily.COUNT
        if (tokens.any {
                it in setOf(
                    "kg", "kgs", "kilogram", "kilograms", "કિલો", "કિલોગ્રામ", "કિ.ગ્રા", "किलो",
                    "g", "gm", "gms", "gram", "grams", "ગ્રામ", "ग्राम"
                )
            }
        ) {
            return BillingUnitFamily.WEIGHT_KG
        }
        if (tokens.any {
                it in setOf(
                    "l", "ltr", "ltrs", "litre", "litres", "liter", "liters", "લિટર", "લીટર", "लीटर",
                    "ml", "mls", "millilitre", "milliliter", "millilitres", "milliliters", "મિલી", "મિ.લિ", "मिली"
                )
            }
        ) {
            return BillingUnitFamily.VOLUME_LITRE
        }
        return BillingUnitFamily.COUNT
    }

    fun toBaseUnitMultiplier(unit: String): Double {
        return when {
            isSubUnitGram(unit) -> 0.001
            isSubUnitMl(unit) -> 0.001
            else -> 1.0
        }
    }

    fun baseUnitForSubUnit(unit: String): String? {
        return when {
            isSubUnitGram(unit) -> "Kg"
            isSubUnitMl(unit) -> "Ltr"
            else -> null
        }
    }

    fun shortUnitLabel(unit: String): String {
        val clean = unit.trim()
        if (clean.isBlank()) return ""
        if (isSubUnitGram(clean)) return "gm"
        if (isSubUnitMl(clean)) return "ml"
        return when (classifyUnitFamily(clean)) {
            BillingUnitFamily.WEIGHT_KG -> "Kg"
            BillingUnitFamily.VOLUME_LITRE -> "Ltr"
            BillingUnitFamily.COUNT -> {
                val inParens = Regex("""\(([^)]+)\)""").find(clean)?.groupValues?.getOrNull(1)?.trim()
                val raw = (inParens?.takeIf { it.isNotBlank() } ?: clean).trim()
                when (raw.lowercase(Locale.ROOT)) {
                    "pcs", "pc", "piece", "pieces", "નંગ" -> if (inParens != null || raw.all { it.code < 128 }) "Pcs" else raw
                    "tin", "tins", "ડબ્બો" -> "Tin"
                    "box", "boxes", "બોક્સ" -> "Box"
                    "peti", "પેટી" -> "Peti"
                    "carton", "cartons", "કાર્ટૂન" -> "Carton"
                    "pkt", "pkts", "packet", "packets", "પેકેટ" -> "Pkt"
                    "bottle", "bottles", "બોટલ" -> "Bottle"
                    "dozen", "doz", "ડઝન" -> "Dozen"
                    "bag", "bags", "થેલી", "ગુણી" -> "Bag"
                    "pouch", "પાઉચ" -> "Pouch"
                    "pair", "pairs", "જોડી" -> "Pair"
                    "plate", "plates", "પ્લેટ" -> "Plate"
                    "strip", "strips", "પત્તું" -> "Strip"
                    "cup", "cups" -> "Cup"
                    "page", "pages" -> "Page"
                    "rim" -> "Rim"
                    else -> raw
                }
            }
        }
    }

    fun unitChoicesFor(productMasterUnit: String, currentSelectedUnit: String = ""): List<String> {
        val list = mutableListOf<String>()
        fun addIfDistinct(candidate: String) {
            val trimmed = candidate.trim()
            if (trimmed.isBlank()) return
            val candShort = shortUnitLabel(trimmed)
            val alreadyPresent = list.any {
                it.equals(trimmed, ignoreCase = true) ||
                    (candShort.isNotBlank() && shortUnitLabel(it).equals(candShort, ignoreCase = true) &&
                        !isSubUnitGram(trimmed) && !isSubUnitMl(trimmed))
            }
            if (!alreadyPresent) list.add(trimmed)
        }
        addIfDistinct(productMasterUnit)
        addIfDistinct(currentSelectedUnit)
        standardBillingUnits.forEach { addIfDistinct(it) }
        return list
    }

    fun presetsForUnit(unit: String): List<BillingQuantityPreset> {
        return when (classifyUnitFamily(unit)) {
            BillingUnitFamily.WEIGHT_KG -> {
                val grams = kgGramPresetValues.map { g ->
                    BillingQuantityPreset(
                        label = "${formatCleanNumber(g)} gm",
                        displayValue = g,
                        displayUnit = "gm",
                        baseQuantity = round4(g / 1000.0)
                    )
                }
                val kgs = kgMainPresetValues.map { kg ->
                    BillingQuantityPreset(
                        label = "${formatCleanNumber(kg)} Kg",
                        displayValue = kg,
                        displayUnit = "Kg",
                        baseQuantity = kg
                    )
                }
                grams + kgs
            }

            BillingUnitFamily.VOLUME_LITRE -> {
                val mls = litreMlPresetValues.map { ml ->
                    BillingQuantityPreset(
                        label = "${formatCleanNumber(ml)} ml",
                        displayValue = ml,
                        displayUnit = "ml",
                        baseQuantity = round4(ml / 1000.0)
                    )
                }
                val ltrs = litreMainPresetValues.map { ltr ->
                    BillingQuantityPreset(
                        label = "${formatCleanNumber(ltr)} Ltr",
                        displayValue = ltr,
                        displayUnit = "Ltr",
                        baseQuantity = ltr
                    )
                }
                mls + ltrs
            }

            BillingUnitFamily.COUNT -> {
                val shortUnit = shortUnitLabel(unit).ifBlank { unit.trim() }
                countPresetValues.map { count ->
                    val label = if (shortUnit.isNotBlank()) "${formatCleanNumber(count)} $shortUnit" else formatCleanNumber(count)
                    BillingQuantityPreset(
                        label = label,
                        displayValue = count,
                        displayUnit = shortUnit,
                        baseQuantity = count
                    )
                }
            }
        }
    }

    fun calculateLineTotal(baseUnitPrice: Double, baseQuantity: Double): Double {
        val safePrice = baseUnitPrice.coerceAtLeast(0.0)
        val safeQty = baseQuantity.coerceAtLeast(0.0)
        return round(safePrice * safeQty * 100.0) / 100.0
    }

    fun parseManualQuantity(
        rawInput: String,
        activeUnit: String
    ): BillingQuantityResolution? {
        val cleaned = rawInput.toEnglishDigits().trim()
        if (cleaned.isBlank()) return null
        val match = manualInputRegex.matchEntire(cleaned) ?: return null
        val numeric = match.groupValues[1].toDoubleOrNull() ?: return null
        if (numeric <= 0.0) return null

        val suffix = match.groupValues[2].trim()
        val family = classifyUnitFamily(activeUnit)
        val mainUnitShort = shortUnitLabel(activeUnit).ifBlank { activeUnit.trim() }

        if (suffix.isNotBlank()) {
            return when {
                isSubUnitGram(suffix) -> BillingQuantityResolution(
                    baseQuantity = round4(numeric / 1000.0),
                    displayQuantity = numeric,
                    displayUnit = "gm",
                    selectedMainUnit = if (family == BillingUnitFamily.WEIGHT_KG) activeUnit else "કિલો (Kg)"
                )
                isSubUnitMl(suffix) -> BillingQuantityResolution(
                    baseQuantity = round4(numeric / 1000.0),
                    displayQuantity = numeric,
                    displayUnit = "ml",
                    selectedMainUnit = if (family == BillingUnitFamily.VOLUME_LITRE) activeUnit else "લિટર (Litre)"
                )
                classifyUnitFamily(suffix) == BillingUnitFamily.WEIGHT_KG -> BillingQuantityResolution(
                    baseQuantity = numeric,
                    displayQuantity = numeric,
                    displayUnit = "Kg",
                    selectedMainUnit = if (family == BillingUnitFamily.WEIGHT_KG) activeUnit else "કિલો (Kg)"
                )
                classifyUnitFamily(suffix) == BillingUnitFamily.VOLUME_LITRE -> BillingQuantityResolution(
                    baseQuantity = numeric,
                    displayQuantity = numeric,
                    displayUnit = "Ltr",
                    selectedMainUnit = if (family == BillingUnitFamily.VOLUME_LITRE) activeUnit else "લિટર (Litre)"
                )
                else -> BillingQuantityResolution(
                    baseQuantity = numeric,
                    displayQuantity = numeric,
                    displayUnit = shortUnitLabel(suffix).ifBlank { mainUnitShort },
                    selectedMainUnit = activeUnit
                )
            }
        }

        // Plain number without suffix: interpret in the active unit (or sub-unit if activeUnit itself is gm/ml)
        return when {
            isSubUnitGram(activeUnit) -> BillingQuantityResolution(
                baseQuantity = round4(numeric / 1000.0),
                displayQuantity = numeric,
                displayUnit = "gm",
                selectedMainUnit = activeUnit
            )
            isSubUnitMl(activeUnit) -> BillingQuantityResolution(
                baseQuantity = round4(numeric / 1000.0),
                displayQuantity = numeric,
                displayUnit = "ml",
                selectedMainUnit = activeUnit
            )
            family == BillingUnitFamily.WEIGHT_KG -> BillingQuantityResolution(
                baseQuantity = numeric,
                displayQuantity = numeric,
                displayUnit = "Kg",
                selectedMainUnit = activeUnit
            )
            family == BillingUnitFamily.VOLUME_LITRE -> BillingQuantityResolution(
                baseQuantity = numeric,
                displayQuantity = numeric,
                displayUnit = "Ltr",
                selectedMainUnit = activeUnit
            )
            else -> BillingQuantityResolution(
                baseQuantity = numeric,
                displayQuantity = numeric,
                displayUnit = mainUnitShort,
                selectedMainUnit = activeUnit
            )
        }
    }

    fun buildDisplayForBaseQuantity(baseQuantity: Double, activeUnit: String): Pair<Double, String> {
        val safeBase = baseQuantity.coerceAtLeast(0.0)
        return when (classifyUnitFamily(activeUnit)) {
            BillingUnitFamily.WEIGHT_KG -> {
                if (safeBase > 0.0 && safeBase < 1.0) {
                    val grams = round(safeBase * 1000.0 * 100.0) / 100.0
                    grams to "gm"
                } else {
                    safeBase to "Kg"
                }
            }
            BillingUnitFamily.VOLUME_LITRE -> {
                if (safeBase > 0.0 && safeBase < 1.0) {
                    val mls = round(safeBase * 1000.0 * 100.0) / 100.0
                    mls to "ml"
                } else {
                    safeBase to "Ltr"
                }
            }
            BillingUnitFamily.COUNT -> {
                safeBase to shortUnitLabel(activeUnit)
            }
        }
    }

    fun resolveAfterUnitChange(
        currentBaseQty: Double,
        newUnit: String,
        maxStock: Double? = null
    ): BillingQuantityResolution {
        val targetFamily = classifyUnitFamily(newUnit)
        val rawBase = when {
            targetFamily == BillingUnitFamily.COUNT && currentBaseQty < 1.0 -> 1.0
            currentBaseQty > 0.0 -> currentBaseQty
            else -> 1.0
        }
        val clampedBase = if (maxStock != null && maxStock > 0.0) {
            rawBase.coerceAtMost(maxStock)
        } else {
            rawBase
        }
        val (dispQty, dispUnit) = buildDisplayForBaseQuantity(clampedBase, newUnit)
        return BillingQuantityResolution(
            baseQuantity = clampedBase,
            displayQuantity = dispQty,
            displayUnit = dispUnit,
            selectedMainUnit = newUnit
        )
    }

    fun formatQuantityWithUnit(quantity: Double, unit: String): String {
        val q = formatCleanNumber(quantity)
        val u = unit.trim()
        return if (u.isNotBlank()) "$q $u" else q
    }

    fun formatCompactPrintQtyWithUnit(quantity: Double, unit: String): String {
        val q = formatCleanNumber(quantity)
        val compactUnit = shortUnitLabel(unit)
        return if (compactUnit.isNotBlank()) "$q $compactUnit" else q
    }

    fun formatCleanNumber(value: Double): String {
        val rounded = round(value * 1000.0) / 1000.0
        return if (abs(rounded - rounded.toLong().toDouble()) < 0.0001) {
            rounded.toLong().toString()
        } else {
            String.format(Locale.US, "%.3f", rounded).trimEnd('0').trimEnd('.')
        }
    }

    private fun round4(value: Double): Double = round(value * 10000.0) / 10000.0
}
