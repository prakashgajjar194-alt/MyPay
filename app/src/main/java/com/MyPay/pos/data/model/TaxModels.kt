package com.MyPay.pos.data.model

import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import kotlin.math.round

data class GstSlabOption(
    val ratePercent: Double,
    val title: String,
    val breakdownText: String
)

object GstTaxCatalog {
    val slabs: List<GstSlabOption> = listOf(
        GstSlabOption(0.0, "0%", "No GST"),
        GstSlabOption(0.1, "0.1%", "0.05% CGST + 0.05% SGST/UT GST ; 0.1% IGST"),
        GstSlabOption(0.25, "0.25%", "0.125% CGST + 0.125% SGST/UT GST ; 0.25% IGST"),
        GstSlabOption(3.0, "3%", "1.5% CGST + 1.5% SGST/UT GST ; 3% IGST"),
        GstSlabOption(5.0, "5%", "2.5% CGST + 2.5% SGST/UT GST ; 5% IGST"),
        GstSlabOption(6.0, "6%", "3% CGST + 3% SGST/UT GST ; 6% IGST"),
        GstSlabOption(7.5, "7.5%", "3.75% CGST + 3.75% SGST/UT GST ; 7.5% IGST"),
        GstSlabOption(12.0, "12%", "6% CGST + 6% SGST/UT GST ; 12% IGST"),
        GstSlabOption(18.0, "18%", "9% CGST + 9% SGST/UT GST ; 18% IGST"),
        GstSlabOption(28.0, "28%", "14% CGST + 14% SGST/UT GST ; 28% IGST")
    )

    fun formatRate(ratePercent: Double): String {
        val clean = ratePercent.coerceAtLeast(0.0)
        return when {
            clean % 1.0 == 0.0 -> "${clean.toInt()}%"
            (clean * 10) % 1.0 == 0.0 -> String.format(Locale.US, "%.1f%%", clean)
            else -> String.format(Locale.US, "%.2f%%", clean).trimEnd('0')
        }
    }

    fun breakdownLabel(ratePercent: Double): String {
        return slabs.firstOrNull { kotlin.math.abs(it.ratePercent - ratePercent) < 0.001 }?.breakdownText
            ?: if (ratePercent <= 0.0) "No GST"
            else {
                val half = formatRate(ratePercent / 2.0)
                val full = formatRate(ratePercent)
                "$half CGST + $half SGST/UT GST ; $full IGST"
            }
    }
}

data class ProductTaxMeta(
    val itemKey: String = "",
    val productId: Long = 0L,
    val gstPercent: Double = 0.0,
    val taxIncluded: Boolean = true,
    val hsnCode: String = "",
    val primaryUnit: String = "નંગ (Pcs)",
    val secondaryUnit: String = "",
    val conversionRate: Double = 1.0,
    val openingStockDateMillis: Long = 0L,
    val photoUri: String = ""
) {
    companion object {
        fun buildNameKey(nameGu: String, category: String): String {
            return "${nameGu.trim().lowercase(Locale.ROOT)}::${category.trim().lowercase(Locale.ROOT)}"
        }
    }
}

object ProductTaxMetaCodec {
    fun encodeMap(map: Map<String, ProductTaxMeta>): String {
        val arr = JSONArray()
        for ((key, meta) in map) {
            if (key.isBlank()) continue
            arr.put(
                JSONObject().apply {
                    put("key", key)
                    put("itemKey", meta.itemKey)
                    put("productId", meta.productId)
                    put("gstPercent", meta.gstPercent)
                    put("taxIncluded", meta.taxIncluded)
                    put("hsnCode", meta.hsnCode)
                    put("primaryUnit", meta.primaryUnit)
                    put("secondaryUnit", meta.secondaryUnit)
                    put("conversionRate", meta.conversionRate)
                    put("openingStockDateMillis", meta.openingStockDateMillis)
                    put("photoUri", meta.photoUri)
                }
            )
        }
        return arr.toString()
    }

    fun decodeMap(json: String): Map<String, ProductTaxMeta> {
        if (json.isBlank() || json == "[]") return emptyMap()
        return try {
            val arr = JSONArray(json)
            val result = linkedMapOf<String, ProductTaxMeta>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val key = obj.optString("key", "").trim()
                if (key.isBlank()) continue
                result[key] = ProductTaxMeta(
                    itemKey = obj.optString("itemKey", key),
                    productId = obj.optLong("productId", 0L),
                    gstPercent = obj.optDouble("gstPercent", 0.0).coerceIn(0.0, 100.0),
                    taxIncluded = obj.optBoolean("taxIncluded", true),
                    hsnCode = obj.optString("hsnCode", "").trim().uppercase(Locale.ENGLISH),
                    primaryUnit = obj.optString("primaryUnit", "નંગ (Pcs)"),
                    secondaryUnit = obj.optString("secondaryUnit", ""),
                    conversionRate = obj.optDouble("conversionRate", 1.0).coerceAtLeast(0.0001),
                    openingStockDateMillis = obj.optLong("openingStockDateMillis", 0L),
                    photoUri = obj.optString("photoUri", "")
                )
            }
            result
        } catch (_: Exception) {
            emptyMap()
        }
    }
}

data class StoreTaxConfig(
    val isGstEnabled: Boolean = true,
    val defaultGstPercent: Double = 0.0,
    val defaultTaxIncluded: Boolean = true,
    val supplyType: String = "INTRA_STATE", // "INTRA_STATE" (CGST+SGST) or "INTER_STATE" (IGST)
    val applyDefaultGstToAllItems: Boolean = false,
    val invoicePrefix: String = "INV",
    val nextInvoiceNumber: Int = 1,
    val defaultInvoiceTemplate: String = "PREMIUM", // "PREMIUM", "THERMAL", "BASIC"
    val invoiceThemeColorHex: Long = 0xFF1D4ED8L
) {
    val isInterState: Boolean
        get() = supplyType.equals("INTER_STATE", ignoreCase = true)
}

object StoreTaxConfigCodec {
    fun encode(config: StoreTaxConfig): String {
        return JSONObject().apply {
            put("isGstEnabled", config.isGstEnabled)
            put("defaultGstPercent", config.defaultGstPercent)
            put("defaultTaxIncluded", config.defaultTaxIncluded)
            put("supplyType", config.supplyType)
            put("applyDefaultGstToAllItems", config.applyDefaultGstToAllItems)
            put("invoicePrefix", config.invoicePrefix)
            put("nextInvoiceNumber", config.nextInvoiceNumber)
            put("defaultInvoiceTemplate", config.defaultInvoiceTemplate)
            put("invoiceThemeColorHex", config.invoiceThemeColorHex)
        }.toString()
    }

    fun decode(json: String): StoreTaxConfig {
        if (json.isBlank()) return StoreTaxConfig()
        return try {
            val obj = JSONObject(json)
            StoreTaxConfig(
                isGstEnabled = obj.optBoolean("isGstEnabled", true),
                defaultGstPercent = obj.optDouble("defaultGstPercent", 0.0).coerceIn(0.0, 100.0),
                defaultTaxIncluded = obj.optBoolean("defaultTaxIncluded", true),
                supplyType = obj.optString("supplyType", "INTRA_STATE").ifBlank { "INTRA_STATE" },
                applyDefaultGstToAllItems = obj.optBoolean("applyDefaultGstToAllItems", false),
                invoicePrefix = obj.optString("invoicePrefix", "INV").ifBlank { "INV" },
                nextInvoiceNumber = obj.optInt("nextInvoiceNumber", 1).coerceAtLeast(1),
                defaultInvoiceTemplate = obj.optString("defaultInvoiceTemplate", "PREMIUM").ifBlank { "PREMIUM" },
                invoiceThemeColorHex = obj.optLong("invoiceThemeColorHex", 0xFF1D4ED8L)
            )
        } catch (_: Exception) {
            StoreTaxConfig()
        }
    }
}

data class BillItemTaxLine(
    val productId: Long = 0L,
    val name: String = "",
    val hsnCode: String = "",
    val unit: String = "",
    val quantity: Double = 1.0,
    val unitRate: Double = 0.0,
    val gstPercent: Double = 0.0,
    val taxIncluded: Boolean = true,
    val taxableAmount: Double = 0.0,
    val cgstAmount: Double = 0.0,
    val sgstAmount: Double = 0.0,
    val igstAmount: Double = 0.0,
    val gstAmount: Double = 0.0,
    val lineTotalWithTax: Double = 0.0
)

data class BillTaxBreakdown(
    val grossSubtotal: Double = 0.0,
    val discountAmount: Double = 0.0,
    val taxableAmount: Double = 0.0,
    val cgstAmount: Double = 0.0,
    val sgstAmount: Double = 0.0,
    val igstAmount: Double = 0.0,
    val totalGstAmount: Double = 0.0,
    val extraTaxToAddToBill: Double = 0.0,
    val includedTaxInBill: Double = 0.0,
    val finalPayableTotal: Double = 0.0,
    val isInterState: Boolean = false,
    val itemLines: List<BillItemTaxLine> = emptyList()
)

data class TransactionTaxRecord(
    val txKey: String = "",
    val invoiceNumber: String = "",
    val customerGstin: String = "",
    val taxableAmount: Double = 0.0,
    val cgstAmount: Double = 0.0,
    val sgstAmount: Double = 0.0,
    val igstAmount: Double = 0.0,
    val totalGstAmount: Double = 0.0,
    val gstRateSummary: String = "",
    val isInterState: Boolean = false,
    val itemLines: List<BillItemTaxLine> = emptyList()
)

object TransactionTaxRecordCodec {
    fun encodeMap(map: Map<String, TransactionTaxRecord>): String {
        val arr = JSONArray()
        for ((key, rec) in map) {
            if (key.isBlank()) continue
            val itemsArr = JSONArray()
            for (line in rec.itemLines) {
                itemsArr.put(
                    JSONObject().apply {
                        put("productId", line.productId)
                        put("name", line.name)
                        put("hsnCode", line.hsnCode)
                        put("unit", line.unit)
                        put("quantity", line.quantity)
                        put("unitRate", line.unitRate)
                        put("gstPercent", line.gstPercent)
                        put("taxIncluded", line.taxIncluded)
                        put("taxableAmount", line.taxableAmount)
                        put("cgstAmount", line.cgstAmount)
                        put("sgstAmount", line.sgstAmount)
                        put("igstAmount", line.igstAmount)
                        put("gstAmount", line.gstAmount)
                        put("lineTotalWithTax", line.lineTotalWithTax)
                    }
                )
            }
            arr.put(
                JSONObject().apply {
                    put("key", key)
                    put("txKey", rec.txKey)
                    put("invoiceNumber", rec.invoiceNumber)
                    put("customerGstin", rec.customerGstin)
                    put("taxableAmount", rec.taxableAmount)
                    put("cgstAmount", rec.cgstAmount)
                    put("sgstAmount", rec.sgstAmount)
                    put("igstAmount", rec.igstAmount)
                    put("totalGstAmount", rec.totalGstAmount)
                    put("gstRateSummary", rec.gstRateSummary)
                    put("isInterState", rec.isInterState)
                    put("itemLines", itemsArr)
                }
            )
        }
        return arr.toString()
    }

    fun decodeMap(json: String): Map<String, TransactionTaxRecord> {
        if (json.isBlank() || json == "[]") return emptyMap()
        return try {
            val arr = JSONArray(json)
            val result = linkedMapOf<String, TransactionTaxRecord>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val key = obj.optString("key", "").trim()
                if (key.isBlank()) continue
                val itemsArr = obj.optJSONArray("itemLines")
                val lines = mutableListOf<BillItemTaxLine>()
                if (itemsArr != null) {
                    for (j in 0 until itemsArr.length()) {
                        val lObj = itemsArr.optJSONObject(j) ?: continue
                        lines.add(
                            BillItemTaxLine(
                                productId = lObj.optLong("productId", 0L),
                                name = lObj.optString("name", ""),
                                hsnCode = lObj.optString("hsnCode", ""),
                                unit = lObj.optString("unit", ""),
                                quantity = lObj.optDouble("quantity", 1.0),
                                unitRate = lObj.optDouble("unitRate", 0.0),
                                gstPercent = lObj.optDouble("gstPercent", 0.0),
                                taxIncluded = lObj.optBoolean("taxIncluded", true),
                                taxableAmount = lObj.optDouble("taxableAmount", 0.0),
                                cgstAmount = lObj.optDouble("cgstAmount", 0.0),
                                sgstAmount = lObj.optDouble("sgstAmount", 0.0),
                                igstAmount = lObj.optDouble("igstAmount", 0.0),
                                gstAmount = lObj.optDouble("gstAmount", 0.0),
                                lineTotalWithTax = lObj.optDouble("lineTotalWithTax", 0.0)
                            )
                        )
                    }
                }
                result[key] = TransactionTaxRecord(
                    txKey = obj.optString("txKey", key),
                    invoiceNumber = obj.optString("invoiceNumber", ""),
                    customerGstin = obj.optString("customerGstin", ""),
                    taxableAmount = obj.optDouble("taxableAmount", 0.0),
                    cgstAmount = obj.optDouble("cgstAmount", 0.0),
                    sgstAmount = obj.optDouble("sgstAmount", 0.0),
                    igstAmount = obj.optDouble("igstAmount", 0.0),
                    totalGstAmount = obj.optDouble("totalGstAmount", 0.0),
                    gstRateSummary = obj.optString("gstRateSummary", ""),
                    isInterState = obj.optBoolean("isInterState", false),
                    itemLines = lines
                )
            }
            result
        } catch (_: Exception) {
            emptyMap()
        }
    }
}

data class GstSlabReportRow(
    val gstPercent: Double,
    val slabLabel: String,
    val taxableAmount: Double,
    val cgstAmount: Double,
    val sgstAmount: Double,
    val igstAmount: Double,
    val totalTaxAmount: Double,
    val invoiceCount: Int
)

object TaxCalculator {
    fun round2(value: Double): Double = round(value * 100.0) / 100.0

    fun resolveProductMeta(
        product: ProductItem,
        metaMap: Map<String, ProductTaxMeta>
    ): ProductTaxMeta? {
        metaMap["id::${product.id}"]?.let { return it }
        val nameKey = ProductTaxMeta.buildNameKey(product.nameGu, product.category)
        metaMap[nameKey]?.let { return it }
        return metaMap.values.firstOrNull {
            it.productId == product.id ||
                (it.itemKey.equals(nameKey, ignoreCase = true))
        }
    }

    fun calculateLineTax(
        productId: Long = 0L,
        name: String = "",
        hsnCode: String = "",
        unit: String = "",
        quantity: Double = 1.0,
        unitRate: Double = 0.0,
        lineNetAmountBeforeExtraTax: Double,
        gstPercent: Double,
        taxIncluded: Boolean,
        isInterState: Boolean
    ): BillItemTaxLine {
        val safeAmt = lineNetAmountBeforeExtraTax.coerceAtLeast(0.0)
        val safeRate = gstPercent.coerceIn(0.0, 100.0)
        if (safeRate <= 0.0 || safeAmt <= 0.0) {
            return BillItemTaxLine(
                productId = productId,
                name = name,
                hsnCode = hsnCode,
                unit = unit,
                quantity = quantity,
                unitRate = unitRate,
                gstPercent = 0.0,
                taxIncluded = taxIncluded,
                taxableAmount = round2(safeAmt),
                cgstAmount = 0.0,
                sgstAmount = 0.0,
                igstAmount = 0.0,
                gstAmount = 0.0,
                lineTotalWithTax = round2(safeAmt)
            )
        }

        val taxable: Double
        val gst: Double
        val lineTotal: Double
        if (taxIncluded) {
            taxable = safeAmt / (1.0 + safeRate / 100.0)
            gst = (safeAmt - taxable).coerceAtLeast(0.0)
            lineTotal = safeAmt
        } else {
            taxable = safeAmt
            gst = safeAmt * (safeRate / 100.0)
            lineTotal = safeAmt + gst
        }

        val roundedGst = round2(gst)
        val roundedTaxable = round2(taxable)
        val cgst: Double
        val sgst: Double
        val igst: Double
        if (isInterState) {
            igst = roundedGst
            cgst = 0.0
            sgst = 0.0
        } else {
            cgst = round2(roundedGst / 2.0)
            sgst = round2((roundedGst - cgst).coerceAtLeast(0.0))
            igst = 0.0
        }

        return BillItemTaxLine(
            productId = productId,
            name = name,
            hsnCode = hsnCode,
            unit = unit,
            quantity = quantity,
            unitRate = unitRate,
            gstPercent = safeRate,
            taxIncluded = taxIncluded,
            taxableAmount = roundedTaxable,
            cgstAmount = cgst,
            sgstAmount = sgst,
            igstAmount = igst,
            gstAmount = roundedGst,
            lineTotalWithTax = round2(lineTotal)
        )
    }

    fun calculateCartTax(
        cartItems: Collection<CartItem>,
        manualAmount: Double,
        discountAmount: Double,
        productTaxMap: Map<String, ProductTaxMeta>,
        storeTaxConfig: StoreTaxConfig,
        localizedName: (ProductItem) -> String = { it.nameGu }
    ): BillTaxBreakdown {
        val isInterState = storeTaxConfig.isInterState
        if (cartItems.isEmpty()) {
            val safeManual = manualAmount.coerceAtLeast(0.0)
            val safeDisc = discountAmount.coerceIn(0.0, safeManual)
            val netBase = (safeManual - safeDisc).coerceAtLeast(0.0)
            val rate = if (storeTaxConfig.isGstEnabled) storeTaxConfig.defaultGstPercent else 0.0
            val line = calculateLineTax(
                name = "Direct Sale",
                quantity = 1.0,
                unitRate = netBase,
                lineNetAmountBeforeExtraTax = netBase,
                gstPercent = rate,
                taxIncluded = storeTaxConfig.defaultTaxIncluded,
                isInterState = isInterState
            )
            val extra = if (!storeTaxConfig.defaultTaxIncluded && rate > 0.0) line.gstAmount else 0.0
            val included = if (storeTaxConfig.defaultTaxIncluded && rate > 0.0) line.gstAmount else 0.0
            return BillTaxBreakdown(
                grossSubtotal = round2(safeManual),
                discountAmount = round2(safeDisc),
                taxableAmount = line.taxableAmount,
                cgstAmount = line.cgstAmount,
                sgstAmount = line.sgstAmount,
                igstAmount = line.igstAmount,
                totalGstAmount = line.gstAmount,
                extraTaxToAddToBill = round2(extra),
                includedTaxInBill = round2(included),
                finalPayableTotal = round2(netBase + extra),
                isInterState = isInterState,
                itemLines = if (netBase > 0.0) listOf(line) else emptyList()
            )
        }

        val grossSubtotal = cartItems.sumOf { it.totalCost }.coerceAtLeast(0.0)
        val safeDisc = discountAmount.coerceIn(0.0, grossSubtotal)
        val netFactor = if (grossSubtotal > 0.0) ((grossSubtotal - safeDisc) / grossSubtotal).coerceIn(0.0, 1.0) else 1.0

        val lines = mutableListOf<BillItemTaxLine>()
        var extraTax = 0.0
        var includedTax = 0.0

        for (item in cartItems) {
            val p = item.product
            val meta = resolveProductMeta(p, productTaxMap)
            val effectiveGst = if (!storeTaxConfig.isGstEnabled) {
                0.0
            } else if (meta != null) {
                if (meta.gstPercent > 0.0) meta.gstPercent
                else if (storeTaxConfig.applyDefaultGstToAllItems) storeTaxConfig.defaultGstPercent
                else 0.0
            } else if (storeTaxConfig.applyDefaultGstToAllItems) {
                storeTaxConfig.defaultGstPercent
            } else {
                0.0
            }
            val taxIncl = meta?.taxIncluded ?: storeTaxConfig.defaultTaxIncluded
            val netLineBase = item.totalCost * netFactor

            val lineTax = calculateLineTax(
                productId = p.id,
                name = localizedName(p),
                hsnCode = meta?.hsnCode.orEmpty(),
                unit = item.effectiveDisplayUnit,
                quantity = item.effectiveDisplayQuantity,
                unitRate = p.sellPrice,
                lineNetAmountBeforeExtraTax = netLineBase,
                gstPercent = effectiveGst,
                taxIncluded = taxIncl,
                isInterState = isInterState
            )
            lines.add(lineTax)
            if (effectiveGst > 0.0) {
                if (taxIncl) includedTax += lineTax.gstAmount
                else extraTax += lineTax.gstAmount
            }
        }

        val sumTaxable = round2(lines.sumOf { it.taxableAmount })
        val sumCgst = round2(lines.sumOf { it.cgstAmount })
        val sumSgst = round2(lines.sumOf { it.sgstAmount })
        val sumIgst = round2(lines.sumOf { it.igstAmount })
        val sumGst = round2(lines.sumOf { it.gstAmount })
        val netAfterDisc = (grossSubtotal - safeDisc).coerceAtLeast(0.0)
        val finalPayable = round2(netAfterDisc + extraTax)

        return BillTaxBreakdown(
            grossSubtotal = round2(grossSubtotal),
            discountAmount = round2(safeDisc),
            taxableAmount = sumTaxable,
            cgstAmount = sumCgst,
            sgstAmount = sumSgst,
            igstAmount = sumIgst,
            totalGstAmount = sumGst,
            extraTaxToAddToBill = round2(extraTax),
            includedTaxInBill = round2(includedTax),
            finalPayableTotal = finalPayable,
            isInterState = isInterState,
            itemLines = lines
        )
    }

    fun buildSlabReportRows(
        transactions: List<TransactionRecord>,
        txTaxRecords: Map<String, TransactionTaxRecord>
    ): List<GstSlabReportRow> {
        val accumulator = linkedMapOf<Double, MutableList<BillItemTaxLine>>()
        val txCountByRate = linkedMapOf<Double, MutableSet<String>>()

        for (tx in transactions.filter { it.type == "SELL" }) {
            val taxRec = txTaxRecords[tx.upiRef] ?: txTaxRecords["id::${tx.id}"]
            if (taxRec != null && taxRec.itemLines.isNotEmpty()) {
                for (line in taxRec.itemLines) {
                    val rateKey = line.gstPercent
                    accumulator.getOrPut(rateKey) { mutableListOf() }.add(line)
                    txCountByRate.getOrPut(rateKey) { mutableSetOf() }.add(tx.upiRef.ifBlank { "${tx.id}" })
                }
            } else if (taxRec != null && taxRec.totalGstAmount > 0.0) {
                val inferredRate = if (taxRec.taxableAmount > 0.0) {
                    round2((taxRec.totalGstAmount / taxRec.taxableAmount) * 100.0)
                } else 0.0
                val fallbackLine = BillItemTaxLine(
                    gstPercent = inferredRate,
                    taxableAmount = taxRec.taxableAmount,
                    cgstAmount = taxRec.cgstAmount,
                    sgstAmount = taxRec.sgstAmount,
                    igstAmount = taxRec.igstAmount,
                    gstAmount = taxRec.totalGstAmount,
                    lineTotalWithTax = tx.amount
                )
                accumulator.getOrPut(inferredRate) { mutableListOf() }.add(fallbackLine)
                txCountByRate.getOrPut(inferredRate) { mutableSetOf() }.add(tx.upiRef.ifBlank { "${tx.id}" })
            } else {
                val zeroLine = BillItemTaxLine(
                    gstPercent = 0.0,
                    taxableAmount = tx.amount,
                    lineTotalWithTax = tx.amount
                )
                accumulator.getOrPut(0.0) { mutableListOf() }.add(zeroLine)
                txCountByRate.getOrPut(0.0) { mutableSetOf() }.add(tx.upiRef.ifBlank { "${tx.id}" })
            }
        }

        return accumulator.entries
            .sortedBy { it.key }
            .map { (rate, lines) ->
                GstSlabReportRow(
                    gstPercent = rate,
                    slabLabel = if (rate <= 0.0) "0% (Exempt)" else "${GstTaxCatalog.formatRate(rate)} GST",
                    taxableAmount = round2(lines.sumOf { it.taxableAmount }),
                    cgstAmount = round2(lines.sumOf { it.cgstAmount }),
                    sgstAmount = round2(lines.sumOf { it.sgstAmount }),
                    igstAmount = round2(lines.sumOf { it.igstAmount }),
                    totalTaxAmount = round2(lines.sumOf { it.gstAmount }),
                    invoiceCount = txCountByRate[rate]?.size ?: 0
                )
            }
    }

    fun amountToEnglishWords(amount: Double): String {
        val whole = kotlin.math.floor(amount.coerceAtLeast(0.0)).toLong()
        if (whole == 0L) return "Zero rupees only"
        return "${convertIndianNumberWords(whole)} rupees only"
    }

    private val ones = arrayOf(
        "", "One", "Two", "Three", "Four", "Five", "Six", "Seven", "Eight", "Nine",
        "Ten", "Eleven", "Twelve", "Thirteen", "Fourteen", "Fifteen", "Sixteen",
        "Seventeen", "Eighteen", "Nineteen"
    )
    private val tens = arrayOf(
        "", "", "Twenty", "Thirty", "Forty", "Fifty", "Sixty", "Seventy", "Eighty", "Ninety"
    )

    private fun twoDigits(n: Int): String {
        return when {
            n < 20 -> ones[n]
            else -> tens[n / 10] + if (n % 10 != 0) " ${ones[n % 10]}" else ""
        }
    }

    private fun convertIndianNumberWords(n: Long): String {
        if (n == 0L) return ""
        val parts = mutableListOf<String>()
        val crore = (n / 10_000_000L).toInt()
        val lakh = ((n / 100_000L) % 100L).toInt()
        val thousand = ((n / 1_000L) % 100L).toInt()
        val hundred = ((n / 100L) % 10L).toInt()
        val rem = (n % 100L).toInt()

        if (crore > 0) parts.add("${convertIndianNumberWords(crore.toLong())} Crore")
        if (lakh > 0) parts.add("${twoDigits(lakh)} Lakh")
        if (thousand > 0) parts.add("${twoDigits(thousand)} Thousand")
        if (hundred > 0) parts.add("${ones[hundred]} Hundred")
        if (rem > 0) parts.add(twoDigits(rem))
        return parts.joinToString(" ").trim()
    }
}
