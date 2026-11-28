package com.MyPay.pos.data.model

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

const val DEFAULT_SCOPE_KEY = "unscoped"

object ContactNormalizer {
    fun normalizePhone(raw: String): String {
        val digits = raw.filter { it.isDigit() }
        return when {
            digits.length == 12 && digits.startsWith("91") -> digits.substring(2)
            digits.length == 11 && digits.startsWith("0") -> digits.substring(1)
            else -> digits
        }
    }

    fun normalizeNameKey(raw: String): String {
        return raw.trim().lowercase(java.util.Locale.ROOT).replace(Regex("\\s+"), " ")
    }

    fun phonesMatch(a: String, b: String): Boolean {
        val na = normalizePhone(a)
        val nb = normalizePhone(b)
        if (na.isBlank() || nb.isBlank()) return false
        if (na == nb) return true
        return na.length >= 10 && nb.length >= 10 && (na.endsWith(nb) || nb.endsWith(na))
    }
}

@Entity(
    tableName = "products",
    indices = [
        Index(value = ["merchantScopeKey", "catalogItemId"], unique = true)
    ]
)
data class ProductItem(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val nameGu: String,
    val nameEn: String,
    val category: String, // કરિયાણું, તેલ, કઠોળ, મસાલા, ડેરી
    val sellPrice: Double,
    val costPrice: Double,
    val stock: Double,
    val unit: String = "kg", // kg, liter, pkt, tin, pc
    val minStockAlert: Double = 5.0,
    val merchantScopeKey: String = DEFAULT_SCOPE_KEY,
    val catalogItemId: String? = null, // Stable Product ID linking Inventory -> Item List master
    val itemCode: String = "", // SKU / Item Code
    val barcode: String = "",
    val secondaryUnit: String = "",
    val openingStock: Double = 0.0,
    val gstPercent: Double = 0.0,
    val hsnCode: String = "",
    val description: String = ""
) {
    fun localizedName(langCode: String): String {
        val raw = if (langCode == "gu") nameGu else nameEn.ifBlank { nameGu }
        return buildString(raw.length) {
            for (ch in raw) {
                if (ch in '0'..'9') append(ch)
                else if (Character.isDigit(ch)) {
                    val v = Character.digit(ch, 10)
                    append(if (v in 0..9) ('0'.code + v).toChar() else ch)
                } else append(ch)
            }
        }
    }
}

@Entity(
    tableName = "transactions",
    indices = [
        Index(value = ["merchantScopeKey", "sourceDraftUuid"], unique = true),
        Index(value = ["merchantScopeKey", "partyId"])
    ]
)
data class TransactionRecord(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val customerName: String,
    val upiRef: String,
    val amount: Double,
    val type: String = "SELL", // "SELL" (જમા / Credit) or "BUY" (ઉધાર / Debit)
    val paymentMode: String = "UPI", // GPay, PhonePe, Paytm, BHIM, Cash, ઉધાર
    val timestamp: Long = System.currentTimeMillis(),
    val itemsSummary: String = "",
    val entryTitle: String = "વેચાણ આવક",
    val merchantScopeKey: String = DEFAULT_SCOPE_KEY,
    val isSynced: Boolean = true,
    val cloudId: String = "",
    val discountAmount: Double = 0.0,
    val sourceDraftUuid: String? = null,
    val partyId: Long? = null,
    val partyType: String = "", // "CUSTOMER", "SUPPLIER", or ""
    val partyPhone: String = ""
)

data class DailyBookTitlePreset(
    val title: String,
    val routedType: String, // "SELL" (જમા) or "BUY" (ઉધાર)
    val targetKhatavahi: String,
    val defaultPaymentMode: String,
    val defaultPartyHint: String
)

data class TitleRoutingResult(
    val normalizedTitle: String,
    val routedType: String, // "SELL" or "BUY"
    val rojmelSideLabel: String,
    val khatavahiHeadLabel: String,
    val isAutoDetected: Boolean
)

object DailyBookTitleRouter {
    val presets: List<DailyBookTitlePreset> = listOf(
        DailyBookTitlePreset(
            title = "વેચાણ આવક",
            routedType = "SELL",
            targetKhatavahi = "વેચાણ / ગ્રાહક જમા ખાતું",
            defaultPaymentMode = "Cash",
            defaultPartyHint = "ગ્રાહક (રોકડ વેચાણ)"
        ),
        DailyBookTitlePreset(
            title = "ઉઘરાણી જમા",
            routedType = "SELL",
            targetKhatavahi = "ગ્રાહક ઉઘરાણી ખાતું",
            defaultPaymentMode = "UPI",
            defaultPartyHint = "ગ્રાહકનું નામ"
        ),
        DailyBookTitlePreset(
            title = "અન્ય આવક",
            routedType = "SELL",
            targetKhatavahi = "અન્ય આવક ખાતું",
            defaultPaymentMode = "Cash",
            defaultPartyHint = "આવક સ્ત્રોત"
        ),
        DailyBookTitlePreset(
            title = "માલ ખરીદી",
            routedType = "BUY",
            targetKhatavahi = "સપ્લાયર / વેપારી ખાતું",
            defaultPaymentMode = "ખરીદી",
            defaultPartyHint = "હોલસેલ વેપારી"
        ),
        DailyBookTitlePreset(
            title = "ઉધાર વેચાણ",
            routedType = "SELL",
            targetKhatavahi = "ગ્રાહક ઉધાર ખાતું",
            defaultPaymentMode = "ઉધાર",
            defaultPartyHint = "ગ્રાહકનું નામ"
        ),
        DailyBookTitlePreset(
            title = "ઉધાર બાકી આપેલ",
            routedType = "SELL",
            targetKhatavahi = "ગ્રાહક બાકી ઉધાર ખાતું",
            defaultPaymentMode = "ઉધાર",
            defaultPartyHint = "ગ્રાહકનું નામ"
        ),
        DailyBookTitlePreset(
            title = "દુકાન ખર્ચ",
            routedType = "BUY",
            targetKhatavahi = "દુકાન ખર્ચ ખાતું",
            defaultPaymentMode = "Cash",
            defaultPartyHint = "દુકાન ખર્ચ (લાઈટ/ભાડું)"
        ),
        DailyBookTitlePreset(
            title = "ઉપાડ / પગાર",
            routedType = "BUY",
            targetKhatavahi = "પગાર & ઉપાડ ખાતું",
            defaultPaymentMode = "Cash",
            defaultPartyHint = "સ્ટાફ / ઘર ઉપાડ"
        )
    )

    private val udharKeywords = listOf(
        "ખર્ચ", "ખરીદી", "બિલ", "ભાડું", "પગાર", "ઉપાડ", "ઉધાર", "બાકી",
        "ચૂકવ્યા", "આપ્યા", "મજૂરી", "નાસ્તો", "પેટ્રોલ", "રીપેર",
        "expense", "buy", "purchase", "debit", "udhar", "salary", "rent", "paid", "bill"
    )

    private val jamaKeywords = listOf(
        "વેચાણ", "આવક", "જમા", "ઉઘરાણી", "મળ્યા", "રસીદ", "વસૂલી", "કમિશન",
        "sale", "sell", "income", "credit", "jama", "receipt", "received", "collection"
    )

    fun resolveRoutingForTitle(
        rawTitle: String,
        manualTypeOverride: String? = null
    ): TitleRoutingResult {
        val cleanTitle = rawTitle.trim().ifBlank { "વેચાણ આવક" }
        val exactPreset = presets.firstOrNull { it.title.equals(cleanTitle, ignoreCase = true) }

        val (resolvedType, headLabel, autoDetected) = when {
            manualTypeOverride == "SELL" || manualTypeOverride == "BUY" -> {
                val head = exactPreset?.targetKhatavahi
                    ?: if (manualTypeOverride == "SELL") "જમા ખાતું" else "ઉધાર / ખર્ચ ખાતું"
                Triple(manualTypeOverride, head, exactPreset != null)
            }
            exactPreset != null -> {
                Triple(exactPreset.routedType, exactPreset.targetKhatavahi, true)
            }
            else -> {
                val lower = cleanTitle.lowercase(java.util.Locale.ROOT)
                val isUdharCredit = lower.contains("ઉધાર") || lower.contains("udhar") || lower.contains("બાકી")
                val isSupplierOrPurchase = LedgerAccountingEngine.isSupplierPurchaseTitle(cleanTitle)
                val isUdhar = udharKeywords.any { lower.contains(it) }
                val isJama = jamaKeywords.any { lower.contains(it) }
                when {
                    isUdharCredit && isSupplierOrPurchase -> Triple("BUY", "$cleanTitle ખાતું (સપ્લાયર ઉધાર)", true)
                    isUdharCredit && isJama -> Triple("SELL", "$cleanTitle ખાતું (ઉધાર વેચાણ)", true)
                    isUdharCredit -> Triple("SELL", "$cleanTitle ખાતું (ઉધાર)", true)
                    isUdhar && !isJama -> Triple("BUY", "$cleanTitle ખાતું (ઉધાર)", true)
                    isJama -> Triple("SELL", "$cleanTitle ખાતું (જમા)", true)
                    else -> Triple("SELL", "$cleanTitle ખાતું", false)
                }
            }
        }

        val sideLabel = if (resolvedType == "SELL") "જમા (આવક)" else "ઉધાર (જાવક)"
        return TitleRoutingResult(
            normalizedTitle = cleanTitle,
            routedType = resolvedType,
            rojmelSideLabel = sideLabel,
            khatavahiHeadLabel = headLabel,
            isAutoDetected = autoDetected
        )
    }

    fun effectiveTitle(tx: TransactionRecord): String {
        return tx.entryTitle.ifBlank {
            if (tx.type == "SELL") "વેચાણ આવક" else "માલ ખરીદી"
        }
    }
}

/**
 * Single-Source-of-Truth Accounting Classifier for MyPay.
 * Keeps TransactionRecord.type strictly "SELL" or "BUY" for Room v8 & Supabase CHECK compatibility
 * while accurately distinguishing cash/UPI flows, credit sales (including legacy BUY rows),
 * customer collections, supplier credit purchases, and supplier payments.
 */
data class RojmelDaySummary(
    val openingBalance: Double,
    val cashInflow: Double,
    val cashOutflow: Double,
    val closingBalance: Double,
    val todayCreditUdharTotal: Double,
    val jamaCashTransactions: List<TransactionRecord>,
    val udharCashTransactions: List<TransactionRecord>,
    val todayCreditTransactions: List<TransactionRecord>
)

data class PartyLedgerSummary(
    val isSupplierAccount: Boolean,
    val openingBalance: Double,
    val debitEntries: List<TransactionRecord>,       // Customer: Udhar sales | Supplier: Paid entries
    val creditEntries: List<TransactionRecord>,      // Customer: Collections | Supplier: Credit purchases
    val settledHistoryEntries: List<TransactionRecord>, // Settled Cash/UPI sales with ₹0 balance impact
    val totalJamaOrPaid: Double,                     // Customer: Collections | Supplier: Paid
    val totalUdharOrPayable: Double,                 // Customer: Opening + Udhar sales | Supplier: Opening + Credit purchases
    val netBalanceDue: Double                        // >0 = unpaid balance (Customer receivable / Supplier payable), 0 = settled, <0 = advance/jama
)

object LedgerAccountingEngine {

    fun isUdharMode(paymentMode: String): Boolean {
        val clean = paymentMode.trim().lowercase(java.util.Locale.ROOT)
        return clean == "ઉધાર" ||
            clean == "udhar" ||
            clean == "credit" ||
            clean == "બાકી" ||
            clean.startsWith("ઉધાર") ||
            clean.startsWith("udhar")
    }

    fun isCashOrUpiFlow(tx: TransactionRecord): Boolean = !isUdharMode(tx.paymentMode)

    fun isLegacyCustomerUdharSale(tx: TransactionRecord): Boolean {
        if (tx.type != "BUY") return false
        val titleLower = tx.entryTitle.trim().lowercase(java.util.Locale.ROOT)
        return tx.entryTitle.contains("ઉધાર વેચાણ") ||
            tx.entryTitle.contains("ઉધાર બાકી આપેલ") ||
            titleLower.contains("udhar sale") ||
            titleLower.contains("credit sale")
    }

    fun isCustomerUdharSale(tx: TransactionRecord): Boolean {
        return (tx.type == "SELL" && isUdharMode(tx.paymentMode)) || isLegacyCustomerUdharSale(tx)
    }

    fun isCustomerCollection(tx: TransactionRecord): Boolean {
        if (tx.type != "SELL" || isUdharMode(tx.paymentMode)) return false
        val titleLower = tx.entryTitle.trim().lowercase(java.util.Locale.ROOT)
        return titleLower.contains("ઉઘરાણી") ||
            titleLower.contains("જમા") ||
            titleLower.contains("વસૂલી") ||
            titleLower.contains("collection") ||
            titleLower.contains("receipt")
    }

    fun isSupplierUdharPurchase(tx: TransactionRecord): Boolean {
        return tx.type == "BUY" && isUdharMode(tx.paymentMode) && !isLegacyCustomerUdharSale(tx)
    }

    fun isSupplierPayment(tx: TransactionRecord): Boolean {
        return tx.type == "BUY" &&
            !isUdharMode(tx.paymentMode) &&
            tx.partyType.trim().equals("SUPPLIER", ignoreCase = true)
    }

    fun isSupplierPurchaseTitle(title: String): Boolean {
        val lower = title.trim().lowercase(java.util.Locale.ROOT)
        return lower.contains("ખરીદી") ||
            lower.contains("સપ્લાયર") ||
            lower.contains("વેપારી") ||
            lower.contains("purchase") ||
            lower.contains("supplier")
    }

    /**
     * Net effect on CustomerEntity.udharBalance:
     * +amount for Customer Udhar Sale, -amount for Customer Collection, 0.0 for settled Cash/UPI sales.
     */
    fun customerBalanceDelta(tx: TransactionRecord): Double = when {
        isCustomerUdharSale(tx) -> tx.amount
        isCustomerCollection(tx) -> -tx.amount
        else -> 0.0
    }

    /**
     * Net effect on SupplierEntity.balanceDue:
     * +amount for Supplier Udhar Purchase, -amount for Supplier Payment, 0.0 otherwise.
     */
    fun supplierBalanceDelta(tx: TransactionRecord): Double = when {
        isSupplierUdharPurchase(tx) -> tx.amount
        isSupplierPayment(tx) -> -tx.amount
        else -> 0.0
    }

    fun dayBoundsMillis(calendar: java.util.Calendar): Pair<Long, Long> {
        val startCal = (calendar.clone() as java.util.Calendar).apply {
            set(java.util.Calendar.HOUR_OF_DAY, 0)
            set(java.util.Calendar.MINUTE, 0)
            set(java.util.Calendar.SECOND, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        val start = startCal.timeInMillis
        val endCal = (startCal.clone() as java.util.Calendar).apply {
            add(java.util.Calendar.DAY_OF_YEAR, 1)
        }
        return start to endCal.timeInMillis
    }

    fun computeRojmelForDay(
        allTransactions: List<TransactionRecord>,
        dayStartMillis: Long,
        dayEndExclusiveMillis: Long
    ): RojmelDaySummary {
        var openingInflow = 0.0
        var openingOutflow = 0.0
        val dayJamaCash = mutableListOf<TransactionRecord>()
        val dayUdharCash = mutableListOf<TransactionRecord>()
        val dayCredit = mutableListOf<TransactionRecord>()

        for (tx in allTransactions) {
            when {
                tx.timestamp < dayStartMillis -> {
                    if (isCashOrUpiFlow(tx)) {
                        if (tx.type == "SELL") openingInflow += tx.amount
                        else if (tx.type == "BUY") openingOutflow += tx.amount
                    }
                }
                tx.timestamp < dayEndExclusiveMillis -> {
                    if (isCashOrUpiFlow(tx)) {
                        if (tx.type == "SELL") dayJamaCash.add(tx)
                        else if (tx.type == "BUY") dayUdharCash.add(tx)
                    } else {
                        dayCredit.add(tx)
                    }
                }
            }
        }

        val openingBalance = openingInflow - openingOutflow
        val cashInflow = dayJamaCash.sumOf { it.amount }
        val cashOutflow = dayUdharCash.sumOf { it.amount }
        val closingBalance = openingBalance + cashInflow - cashOutflow
        val todayCreditTotal = dayCredit.sumOf { it.amount }

        return RojmelDaySummary(
            openingBalance = openingBalance,
            cashInflow = cashInflow,
            cashOutflow = cashOutflow,
            closingBalance = closingBalance,
            todayCreditUdharTotal = todayCreditTotal,
            jamaCashTransactions = dayJamaCash,
            udharCashTransactions = dayUdharCash,
            todayCreditTransactions = dayCredit
        )
    }

    fun computePartyLedger(
        partyTransactions: List<TransactionRecord>,
        customer: CustomerEntity? = null,
        supplier: SupplierEntity? = null
    ): PartyLedgerSummary {
        val inferredSupplier = when {
            supplier != null && customer == null -> true
            customer != null && supplier == null -> false
            supplier != null && customer != null -> {
                val hasSupTx = partyTransactions.any { isSupplierUdharPurchase(it) || isSupplierPayment(it) }
                val hasCustTx = partyTransactions.any { isCustomerUdharSale(it) || isCustomerCollection(it) }
                if (hasSupTx && !hasCustTx) true
                else if (hasCustTx && !hasSupTx) false
                else supplier.balanceDue > customer.udharBalance
            }
            else -> partyTransactions.any {
                it.partyType.equals("SUPPLIER", ignoreCase = true) ||
                    isSupplierUdharPurchase(it) ||
                    isSupplierPayment(it)
            }
        }

        return if (inferredSupplier) {
            val creditPurchases = partyTransactions.filter { isSupplierUdharPurchase(it) }
            val payments = partyTransactions.filter { isSupplierPayment(it) }
            val settled = partyTransactions.filter {
                it !in creditPurchases && it !in payments
            }
            val txCreditTotal = creditPurchases.sumOf { it.amount }
            val txPaidTotal = payments.sumOf { it.amount }
            val txNet = txCreditTotal - txPaidTotal
            val opening = if (supplier != null) (supplier.balanceDue - txNet).coerceAtLeast(0.0) else 0.0
            val totalPayable = opening + txCreditTotal
            val netDue = totalPayable - txPaidTotal

            PartyLedgerSummary(
                isSupplierAccount = true,
                openingBalance = opening,
                debitEntries = payments,
                creditEntries = creditPurchases,
                settledHistoryEntries = settled,
                totalJamaOrPaid = txPaidTotal,
                totalUdharOrPayable = totalPayable,
                netBalanceDue = netDue
            )
        } else {
            val udharSales = partyTransactions.filter { isCustomerUdharSale(it) }
            val collections = partyTransactions.filter { isCustomerCollection(it) }
            val settledSales = partyTransactions.filter {
                it.type == "SELL" && !isCustomerUdharSale(it) && !isCustomerCollection(it)
            }
            val txUdharTotal = udharSales.sumOf { it.amount }
            val txCollectionTotal = collections.sumOf { it.amount }
            val txNet = txUdharTotal - txCollectionTotal
            val opening = if (customer != null) (customer.udharBalance - txNet).coerceAtLeast(0.0) else 0.0
            val totalUdhar = opening + txUdharTotal
            val netReceivable = totalUdhar - txCollectionTotal

            PartyLedgerSummary(
                isSupplierAccount = false,
                openingBalance = opening,
                debitEntries = udharSales,
                creditEntries = collections,
                settledHistoryEntries = settledSales,
                totalJamaOrPaid = txCollectionTotal,
                totalUdharOrPayable = totalUdhar,
                netBalanceDue = netReceivable
            )
        }
    }
}

data class CartItem(
    val product: ProductItem,
    val quantity: Double,
    val selectedUnit: String = "",
    val displayQuantity: Double = quantity,
    val displayUnitLabel: String = ""
) {
    val effectiveUnit: String
        get() = selectedUnit.trim().ifBlank { product.unit.trim() }

    val effectiveDisplayQuantity: Double
        get() = if (displayUnitLabel.isNotBlank() && displayQuantity > 0.0) displayQuantity else quantity

    val effectiveDisplayUnit: String
        get() = displayUnitLabel.trim().ifBlank { effectiveUnit }

    val totalCost: Double
        get() = BillingUnitCatalog.calculateLineTotal(product.sellPrice, quantity)
}

data class MerchantProfile(
    val storeName: String = "શ્રી ગણેશ પ્રોવિઝન",
    val ownerName: String = "રાજેશભાઈ પટેલ",
    val mobileNumber: String = "9876543210",
    val email: String = "",
    val upiVpa: String = "shreeganesh@okaxis",
    val category: String = "કરિયાણું / પ્રોવિઝન સ્ટોર",
    val soundboxEnabled: Boolean = true,
    val soundboxLanguage: String = "ગુજરાતી", // ગુજરાતી, हिन्दी, English
    val activeLanguage: String = "ગુજરાતી",
    val activePlan: String = "7-દિવસીય ફ્રી ટ્રાયલ પ્લાન (Free Trial)",
    val daysRemaining: Int = 7,
    val isTrialActive: Boolean = true,
    val isRegistered: Boolean = false,
    val referralCode: String = "VYAPAR-FREE-738B",
    val referralCount: Int = 3,
    val shopAddress: String = "",
    val gstNumber: String = "",
    val status: String = "ACTIVE",
    val securityPinHash: String = "",
    val hasCustomSecurityPin: Boolean = false,
    val lastUpiUpdatedAt: Long = 0L,
    val customInventoryCategories: List<String> = emptyList()
)

data class AdminMerchantAudit(
    val id: String,
    val storeName: String,
    val ownerName: String,
    val mobileNumber: String = "9876543210",
    val email: String = "",
    val upiId: String,
    val category: String = "કરિયાણું / પ્રોવિઝન સ્ટોર",
    val plan: String,
    val isTrial: Boolean = true,
    val expiry: String,
    val daysRemaining: Int = 7,
    val referrals: Int = 0,
    val status: String = "ACTIVE",
    val lastGeneratedKey: String? = null
)

data class SubscriptionPlan(
    val id: String,
    val name: String,
    val price: Double,
    val durationDays: Int,
    val badge: String = "POPULAR",
    val description: String,
    val features: List<String> = emptyList()
)

data class ReferralScheme(
    val id: String,
    val title: String,
    val targetReferrals: Int,
    val rewardDays: Int,
    val rewardDescription: String,
    val isActive: Boolean = true
)

data class LicenseOrPaymentRecord(
    val id: String,
    val recordType: String, // "LICENSE_KEY" or "UTR_PAYMENT"
    val merchantId: String = "",
    val licenseKey: String = "",
    val planId: String = "",
    val planName: String = "",
    val amount: Double = 0.0,
    val durationDays: Int = 30,
    val utrNumber: String = "",
    val status: String = "SUBMITTED", // GENERATED, REDEEMED, SUBMITTED, VERIFIED, REVOKED
    val redeemedByMerchantId: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

data class PlatformSbiSettings(
    val settingKey: String = "sbi_settlement",
    val sbiAccount: String = "3211187661",
    val sbiIfsc: String = "SBIN0001824",
    val sbiBranch: String = "અમદાવાદ મેઇન બ્રાન્ચ",
    val updatedAt: Long = 0L
)

data class ShopCategoryOption(
    val labelGu: String,
    val labelEn: String,
    val id: String = "",
    val isCustom: Boolean = false,
    val sortOrder: Int = 0,
    val updatedAt: Long = 0L
) {
    val displayName: String
        get() {
            val gu = labelGu.trim()
            val en = labelEn.trim()
            return when {
                gu.isBlank() -> en
                en.isBlank() -> gu
                gu.equals(en, ignoreCase = true) -> gu
                else -> "$gu ($en)"
            }
        }
}

/**
 * Product-level Global Item Category strictly scoped to a store-level [shopType].
 * Never mixed with store-level Shop Types (`ShopCategoryOption`).
 */
data class GlobalShopItemCategory(
    val id: String,
    val shopType: String,
    val categoryName: String,
    val isActive: Boolean = true,
    val sortOrder: Int = 0,
    val updatedAt: Long = 0L
)

object ShopCategoryCatalog {
    val defaultOptions: List<ShopCategoryOption> = listOf(
        ShopCategoryOption("Grocery, Kirana", "Grocery Store"),
        ShopCategoryOption("કપડાં, સાડી", "Garment Store"),
        ShopCategoryOption("મોબાઇલ, Accessories", "Mobile Shop"),
        ShopCategoryOption("દવા, મેડિકલ", "Medical Store"),
        ShopCategoryOption("ઇલેક્ટ્રોનિક્સ", "Electronics Shop"),
        ShopCategoryOption("શાકભાજી, ફળ", "Vegetable & Fruit Shop"),
        ShopCategoryOption("સ્ટેશનરી, પુસ્તકો", "Stationery Shop"),
        ShopCategoryOption("હાર્ડવેર, કલર", "Hardware Store"),
        ShopCategoryOption("જૂતાં, ચપ્પલ", "Footwear Shop"),
        ShopCategoryOption("કોસ્મેટિક્સ", "Cosmetics Store"),
        ShopCategoryOption("મીઠાઈ, નાસ્તો", "Sweet & Snacks Shop"),
        ShopCategoryOption("જનરલ વસ્તુઓ", "General Store")
    )

    val defaultCategoryNames: List<String> = defaultOptions.map { it.displayName }

    fun isBuiltInShopType(shopType: String): Boolean {
        val clean = shopType.trim()
        if (clean.isBlank()) return false
        return defaultOptions.any { opt ->
            opt.displayName.equals(clean, ignoreCase = true) ||
                opt.labelGu.equals(clean, ignoreCase = true) ||
                opt.labelEn.equals(clean, ignoreCase = true)
        }
    }

    /**
     * Merges built-in Shop Types with Superadmin-published Global Shop Types (`shop_categories`),
     * preserving built-in order first and deduplicating case-insensitively.
     */
    fun mergedShopTypeOptions(cloudShopTypes: List<ShopCategoryOption> = emptyList()): List<ShopCategoryOption> {
        val result = LinkedHashMap<String, ShopCategoryOption>()
        for (opt in defaultOptions) {
            result[opt.displayName.lowercase(java.util.Locale.ROOT)] = opt.copy(isCustom = false)
        }
        for (raw in cloudShopTypes) {
            val display = raw.displayName.trim()
            if (display.isBlank()) continue
            val key = display.lowercase(java.util.Locale.ROOT)
            val alreadyBuiltIn = defaultOptions.any { builtIn ->
                builtIn.displayName.equals(display, ignoreCase = true) ||
                    (raw.labelEn.isNotBlank() && builtIn.labelEn.equals(raw.labelEn.trim(), ignoreCase = true))
            }
            if (!alreadyBuiltIn && !result.containsKey(key)) {
                result[key] = raw.copy(
                    labelGu = raw.labelGu.trim(),
                    labelEn = raw.labelEn.trim(),
                    isCustom = true
                )
            }
        }
        return result.values.toList()
    }

    fun mergedShopTypeNames(cloudShopTypes: List<ShopCategoryOption> = emptyList()): List<String> =
        mergedShopTypeOptions(cloudShopTypes).map { it.displayName }

    private fun extractShopTypeTokens(value: String): Set<String> {
        val clean = value.trim()
        if (clean.isBlank()) return emptySet()
        val tokens = linkedSetOf(clean.lowercase(java.util.Locale.ROOT))
        val openIdx = clean.indexOf('(')
        val closeIdx = clean.lastIndexOf(')')
        if (openIdx >= 0 && closeIdx > openIdx) {
            val before = clean.substring(0, openIdx).trim()
            val inside = clean.substring(openIdx + 1, closeIdx).trim()
            if (before.isNotBlank()) tokens.add(before.lowercase(java.util.Locale.ROOT))
            if (inside.isNotBlank()) tokens.add(inside.lowercase(java.util.Locale.ROOT))
        }
        return tokens
    }

    private fun builtInShopTypeKey(shopType: String): String? {
        val s = shopType.trim().lowercase(java.util.Locale.ROOT)
        if (s.isBlank()) return null
        return when {
            s.contains("grocery") || s.contains("kirana") || s.contains("કરિયાણું") || s.contains("પ્રોવિઝન") -> "grocery"
            s.contains("કપડાં") || s.contains("સાડી") || s.contains("garment") || s.contains("cloth") -> "garment"
            s.contains("મોબાઇલ") || s.contains("મોબાઈલ") || s.contains("mobile") -> "mobile"
            s.contains("દવા") || s.contains("મેડિકલ") || s.contains("medical") || s.contains("pharma") -> "medical"
            s.contains("ઇલેક્ટ્રોનિક્સ") || s.contains("ઈલેક્ટ્રોનિક્સ") || s.contains("electronic") -> "electronics"
            s.contains("શાકભાજી") || s.contains("ફળ") || s.contains("vegetable") || s.contains("fruit") -> "vegetable"
            s.contains("સ્ટેશનરી") || s.contains("પુસ્તકો") || s.contains("stationery") -> "stationery"
            s.contains("હાર્ડવેર") || s.contains("કલર") || s.contains("hardware") -> "hardware"
            s.contains("જૂતાં") || s.contains("ચપ્પલ") || s.contains("footwear") -> "footwear"
            s.contains("કોસ્મેટિક્સ") || s.contains("cosmetic") -> "cosmetics"
            s.contains("મીઠાઈ") || s.contains("નાસ્તો") || s.contains("sweet") || s.contains("snack") || s.contains("hotel") -> "sweets"
            s.contains("જનરલ") || s.contains("general") -> "general"
            else -> null
        }
    }

    /**
     * Checks whether two Shop Type identifiers refer to the same store-level Shop Type
     * (e.g. `"કૃષિ કેન્દ્ર (Agro Center)"` matches `"Agro Center"` and `"કૃષિ કેન્દ્ર"`,
     * while NEVER matching `"Grocery, Kirana (Grocery Store)"`).
     */
    fun matchesShopTypeIdentifier(a: String, b: String): Boolean {
        val cleanA = a.trim()
        val cleanB = b.trim()
        if (cleanA.isBlank() || cleanB.isBlank()) return false
        if (cleanA.equals(cleanB, ignoreCase = true)) return true

        val keyA = builtInShopTypeKey(cleanA)
        val keyB = builtInShopTypeKey(cleanB)
        if (keyA != null && keyB != null) return keyA == keyB
        if (keyA != null || keyB != null) return false

        val tokensA = extractShopTypeTokens(cleanA)
        val tokensB = extractShopTypeTokens(cleanB)
        return tokensA.any { it in tokensB }
    }

    fun globalItemCategoryNamesForShopType(
        shopType: String,
        globalItemCategories: List<GlobalShopItemCategory>
    ): List<String> {
        val cleanShop = shopType.trim()
        if (cleanShop.isBlank() || globalItemCategories.isEmpty()) return emptyList()
        val dedup = LinkedHashMap<String, String>()
        globalItemCategories
            .filter { it.isActive && matchesShopTypeIdentifier(it.shopType, cleanShop) }
            .sortedWith(compareBy<GlobalShopItemCategory> { it.sortOrder }.thenBy { it.updatedAt })
            .forEach { entry ->
                val cat = entry.categoryName.trim()
                if (cat.isNotBlank() &&
                    !isCategorySameAsShopType(cat, cleanShop)
                ) {
                    dedup.putIfAbsent(cat.lowercase(java.util.Locale.ROOT), cat)
                }
            }
        return dedup.values.toList()
    }

    /**
     * Returns dedicated product-level Item Categories for a store-level [shopType],
     * automatically merging Superadmin-published [globalItemCategories] scoped strictly to [shopType].
     * Strictly separated from Shop Types: NEVER returns the Shop Type string itself.
     */
    fun defaultItemCategoriesForShopType(
        shopType: String,
        globalItemCategories: List<GlobalShopItemCategory> = emptyList()
    ): List<String> {
        val s = shopType.trim().lowercase(java.util.Locale.ROOT)
        val builtInForKnownShop: List<String>? = when {
            s.contains("grocery") || s.contains("kirana") || s.contains("કરિયાણું") || s.contains("પ્રોવિઝન") ->
                listOf("કરિયાણું", "તેલ", "કઠોળ", "મસાલા", "ડેરી", "નાસ્તો & પીણાં")
            s.contains("કપડાં") || s.contains("સાડી") || s.contains("garment") || s.contains("cloth") ->
                listOf("મેન્સવેર", "વુમન્સવેર", "કેઝ્યુઅલ", "કાપડ", "ગાર્મેન્ટ એસેસરીઝ")
            s.contains("મોબાઇલ") || s.contains("મોબાઈલ") || s.contains("mobile") ->
                listOf("મોબાઇલ એસેસરીઝ", "પ્રોટેક્શન", "મોબાઇલ ઓડિયો", "કનેક્ટર્સ", "સ્ટોરેજ")
            s.contains("દવા") || s.contains("મેડિકલ") || s.contains("medical") || s.contains("pharma") ->
                listOf("દવાઓ", "સીરપ", "ફર્સ્ટ એઇડ", "પેઇન રિલીફ", "હેલ્થ", "ડિવાઇસ", "હાઈજીન", "વિટામિન્સ")
            s.contains("ઇલેક્ટ્રોનિક્સ") || s.contains("ઈલેક્ટ્રોનિક્સ") || s.contains("electronic") ->
                listOf("હોમ એપ્લાયન્સિસ", "કિચન ઇલેક્ટ્રોનિક્સ", "ઇલેક્ટ્રોનિક્સ ઓડિયો", "પાવર & બોર્ડ")
            s.contains("શાકભાજી") || s.contains("ફળ") || s.contains("vegetable") || s.contains("fruit") ->
                listOf("શાકભાજી", "ફળફળાદિ")
            s.contains("સ્ટેશનરી") || s.contains("પુસ્તકો") || s.contains("stationery") ->
                listOf("સ્ટેશનરી", "ઝેરોક્ષ", "પેપર")
            s.contains("હાર્ડવેર") || s.contains("કલર") || s.contains("hardware") ->
                listOf("બિલ્ડિંગ મટીરીયલ", "ઈલેક્ટ્રિકલ", "પેઇન્ટ્સ", "પ્લમ્બિંગ", "ટૂલ્સ")
            s.contains("જૂતાં") || s.contains("ચપ્પલ") || s.contains("footwear") ->
                listOf("મેન્સ ફૂટવેર", "લેડીઝ ફૂટવેર", "કિડ્સ ફૂટવેર", "સ્લિપર & મોજાં")
            s.contains("કોસ્મેટિક્સ") || s.contains("cosmetic") ->
                listOf("સ્કિન કેર", "હેર કેર", "મેકઅપ", "પરફ્યુમ")
            s.contains("મીઠાઈ") || s.contains("નાસ્તો") || s.contains("sweet") || s.contains("snack") || s.contains("hotel") ->
                listOf("મીઠાઈ", "નાસ્તો", "પીણાં", "સેન્ડવિચ")
            s.contains("જનરલ") || s.contains("general") ->
                listOf("દૈનિક વપરાશ", "પર્સનલ કેર", "હોમ ક્લીનિંગ")
            else -> null
        }

        val globalMatched = globalItemCategoryNamesForShopType(shopType, globalItemCategories)
        val combined = LinkedHashMap<String, String>()
        if (builtInForKnownShop != null) {
            for (cat in builtInForKnownShop + globalMatched) {
                combined.putIfAbsent(cat.lowercase(java.util.Locale.ROOT), cat)
            }
        } else if (globalMatched.isNotEmpty()) {
            // Custom Global Shop Type with Superadmin-defined Item Categories: use them directly first
            for (cat in globalMatched) {
                combined.putIfAbsent(cat.lowercase(java.util.Locale.ROOT), cat)
            }
        } else {
            for (cat in listOf("દૈનિક વપરાશ", "પર્સનલ કેર", "હોમ ક્લીનિંગ")) {
                combined.putIfAbsent(cat.lowercase(java.util.Locale.ROOT), cat)
            }
        }
        return combined.values.toList()
    }

    private val extraKnownShopTypeLabels: Set<String> = setOf(
        "કરિયાણું / પ્રોવિઝન",
        "મેડિકલ / ફાર્મસી",
        "કપડાં / ગાર્મેન્ટ",
        "મોબાઇલ / એસેસરીઝ",
        "ઇલેક્ટ્રોનિક્સ / હોમ એપ્લાયન્સ",
        "હાર્ડવેર / બિલ્ડિંગ મટીરીયલ",
        "સ્ટેશનરી / બુક સ્ટોર",
        "શાકભાજી / ફળફળાદિ",
        "જૂતાં / ચપ્પલ",
        "મીઠાઈ / નાસ્તો / હોટેલ",
        "general / custom shop",
        "grocery / kirana",
        "medical / pharmacy",
        "garment / cloth",
        "sweet & snacks / hotel"
    )

    /**
     * Detects whether [value] is a store-level Shop Type label (rather than a product-level Item Category).
     */
    fun isShopTypeLabel(
        value: String,
        extraShopTypes: List<ShopCategoryOption> = emptyList()
    ): Boolean {
        val clean = value.trim()
        if (clean.isBlank()) return false
        val lower = clean.lowercase(java.util.Locale.ROOT)
        if (lower in extraKnownShopTypeLabels) return true
        val allOptions = if (extraShopTypes.isEmpty()) defaultOptions else defaultOptions + extraShopTypes
        return allOptions.any { opt ->
            opt.displayName.equals(clean, ignoreCase = true) ||
                opt.labelGu.equals(clean, ignoreCase = true) ||
                opt.labelEn.equals(clean, ignoreCase = true)
        }
    }

    /**
     * Checks whether a candidate Item Category string is actually a store-level Shop Type
     * (either matching [shopType] directly, matching any known/global Shop Type label, or
     * matching a custom non-built-in Shop Type's Gu/En sub-token). Genuine product-level
     * Item Categories such as "કરિયાણું" or "શાકભાજી" return false.
     */
    fun isCategorySameAsShopType(
        candidate: String,
        shopType: String,
        extraShopTypes: List<ShopCategoryOption> = emptyList()
    ): Boolean {
        val cleanCandidate = candidate.trim()
        val cleanShop = shopType.trim()
        if (cleanCandidate.isBlank()) return false
        if (cleanShop.isNotBlank() && cleanCandidate.equals(cleanShop, ignoreCase = true)) return true
        if (isShopTypeLabel(cleanCandidate, extraShopTypes)) return true
        if (cleanShop.isNotBlank() &&
            builtInShopTypeKey(cleanCandidate) == null &&
            builtInShopTypeKey(cleanShop) == null &&
            matchesShopTypeIdentifier(cleanCandidate, cleanShop)
        ) {
            return true
        }
        return false
    }

    /**
     * Guarantees a genuine product-level Item Category for [shopType].
     * If [rawCategory] is blank, equals [shopType], or is any Shop Type label,
     * resolves to the first default Item Category for that Shop Type.
     */
    fun resolveItemCategoryForShopType(
        rawCategory: String,
        shopType: String,
        globalItemCategories: List<GlobalShopItemCategory> = emptyList(),
        extraShopTypes: List<ShopCategoryOption> = emptyList()
    ): String {
        val cleanRaw = rawCategory.trim()
        val cleanShop = shopType.trim()
        val effectiveShopForFallback = when {
            cleanRaw.isNotBlank() && isShopTypeLabel(cleanRaw, extraShopTypes) -> cleanRaw
            cleanShop.isNotBlank() -> cleanShop
            else -> defaultCategoryNames.first()
        }
        val fallback = defaultItemCategoriesForShopType(effectiveShopForFallback, globalItemCategories).first()
        if (cleanRaw.isBlank()) return fallback
        if (isCategorySameAsShopType(cleanRaw, cleanShop, extraShopTypes)) return fallback
        return cleanRaw
    }

    /**
     * Builds the clean Item Category options for a merchant's [shopType]:
     * default + global item categories for that Shop Type + existing item categories + custom item categories,
     * strictly excluding Shop Type labels and other shops' categories.
     */
    fun buildItemCategoriesForShopType(
        shopType: String,
        existingItemCategories: List<String> = emptyList(),
        customInventoryCategories: List<String> = emptyList(),
        globalItemCategories: List<GlobalShopItemCategory> = emptyList(),
        extraShopTypes: List<ShopCategoryOption> = emptyList()
    ): List<String> {
        val cleanShop = shopType.trim()
        val regMatchedDefaults = defaultCategoryNames.filter {
            matchesCategory(cleanShop, it) || it.equals(cleanShop, ignoreCase = true)
        }
        val otherShopTypes = defaultCategoryNames.filterNot { it in regMatchedDefaults }

        val defaults = defaultItemCategoriesForShopType(cleanShop, globalItemCategories)
        val otherGlobalShopCats = globalItemCategories
            .filter { it.isActive && !matchesShopTypeIdentifier(it.shopType, cleanShop) }
            .map { it.categoryName.trim() }
            .filter { it.isNotBlank() && defaults.none { d -> d.equals(it, ignoreCase = true) } }

        val existingSafe = existingItemCategories.map { it.trim() }.filter { cat ->
            cat.isNotBlank() &&
                !isCategorySameAsShopType(cat, cleanShop, extraShopTypes) &&
                otherGlobalShopCats.none { it.equals(cat, ignoreCase = true) }
        }
        val customSafe = customInventoryCategories.map { it.trim() }.filter { custom ->
            custom.isNotBlank() &&
                !isCategorySameAsShopType(custom, cleanShop, extraShopTypes) &&
                otherShopTypes.none { matchesCategory(custom, it) } &&
                otherGlobalShopCats.none { it.equals(custom, ignoreCase = true) }
        }
        val combined = LinkedHashMap<String, String>()
        for (cat in defaults + existingSafe + customSafe) {
            val key = cat.lowercase(java.util.Locale.ROOT)
            combined.putIfAbsent(key, cat)
        }
        return combined.values.toList()
    }

    fun matchesCategory(productCategory: String, selectedCategory: String): Boolean {
        if (selectedCategory == "ALL" || selectedCategory.isBlank()) return true
        val p = productCategory.trim().lowercase()
        val s = selectedCategory.trim().lowercase()
        if (p == s || p.contains(s) || s.contains(p)) return true
        if (isShopTypeLabel(productCategory) && isShopTypeLabel(selectedCategory)) {
            return defaultItemCategoriesForShopType(productCategory) == defaultItemCategoriesForShopType(selectedCategory)
        }

        // Strictly map sub-categories to their respective Shop Types (zero cross-shop leakage)
        return when {
            s.contains("grocery") || s.contains("kirana") || s.contains("કરિયાણું") || s.contains("પ્રોવિઝન") ->
                p in listOf("કરિયાણું", "તેલ", "કઠોળ", "મસાલા", "ડેરી", "નાસ્તો & પીણાં")
            s.contains("કપડાં") || s.contains("સાડી") || s.contains("garment") ->
                p in listOf("મેન્સવેર", "કેઝ્યુઅલ", "વુમન્સવેર", "કાપડ", "ગાર્મેન્ટ એસેસરીઝ")
            s.contains("મોબાઇલ") || s.contains("મોબાઈલ") || s.contains("mobile") ->
                p in listOf("મોબાઇલ એસેસરીઝ", "પ્રોટેક્શન", "મોબાઇલ ઓડિયો", "કનેક્ટર્સ", "સ્ટોરેજ")
            s.contains("દવા") || s.contains("મેડિકલ") || s.contains("medical") ->
                p in listOf("દવાઓ", "સીરપ", "ફર્સ્ટ એઇડ", "પેઇન રિલીફ", "હેલ્થ", "ડિવાઇસ", "હાઈજીન", "વિટામિન્સ")
            s.contains("ઇલેક્ટ્રોનિક્સ") || s.contains("ઈલેક્ટ્રોનિક્સ") || s.contains("electronic") ->
                p in listOf("હોમ એપ્લાયન્સિસ", "કિચન ઇલેક્ટ્રોનિક્સ", "ઇલેક્ટ્રોનિક્સ ઓડિયો", "પાવર & બોર્ડ", "ઇલેક્ટ્રોનિક્સ")
            s.contains("શાકભાજી") || s.contains("ફળ") || s.contains("vegetable") || s.contains("fruit") ->
                p in listOf("શાકભાજી", "ફળફળાદિ")
            s.contains("સ્ટેશનરી") || s.contains("પુસ્તકો") || s.contains("stationery") ->
                p in listOf("સ્ટેશનરી", "ઝેરોક્ષ", "પેપર")
            s.contains("હાર્ડવેર") || s.contains("કલર") || s.contains("hardware") ->
                p in listOf("બિલ્ડિંગ મટીરીયલ", "ઈલેક્ટ્રિકલ", "પેઇન્ટ્સ", "હાર્ડવેર", "પ્લમ્બિંગ", "ટૂલ્સ")
            s.contains("જૂતાં") || s.contains("ચપ્પલ") || s.contains("footwear") ->
                p.contains("જૂતાં") || p.contains("ચપ્પલ") || p.contains("footwear") || p.contains("શૂઝ") || p.contains("ફૂટવેર") || p.contains("સ્લિપર")
            s.contains("કોસ્મેટિક્સ") || s.contains("cosmetic") ->
                p.contains("કોસ્મેટિક્સ") || p.contains("બ્યુટી") || p.contains("cosmetic") || p in listOf("સ્કિન કેર", "હેર કેર", "મેકઅપ", "પરફ્યુમ")
            s.contains("મીઠાઈ") || s.contains("નાસ્તો") || s.contains("sweet") || s.contains("snack") ->
                p in listOf("મીઠાઈ", "નાસ્તો", "પીણાં", "સેન્ડવિચ", "બેકરી", "કોલ્ડ્રિંક્સ", "આઈસક્રીમ")
            s.contains("જનરલ") || s.contains("general") ->
                p.contains("જનરલ") || p.contains("general") || p in listOf("દૈનિક વપરાશ", "પર્સનલ કેર", "હોમ ક્લીનિંગ", "પાન", "તમાકુ")
            else -> false
        }
    }

    /**
     * Strict registration-time Shop Type filter:
     * Only items belonging to the merchant's registered shop type (including Superadmin-published
     * global item categories for that shop type and custom sub-categories created within that shop,
     * excluding all other shop types) may appear in Inventory.
     */
    fun belongsToRegisteredShop(
        productCategory: String,
        registeredShopCategory: String,
        customSubCategories: List<String> = emptyList(),
        globalItemCategories: List<GlobalShopItemCategory> = emptyList()
    ): Boolean {
        val reg = registeredShopCategory.trim()
        if (reg.isBlank()) return true
        val prod = productCategory.trim()
        if (prod.isBlank()) return false

        val matchedGlobalForReg = globalItemCategoryNamesForShopType(reg, globalItemCategories)
        if (matchedGlobalForReg.any { it.equals(prod, ignoreCase = true) }) return true

        if (matchesCategory(prod, reg)) return true

        val regMatchedDefaults = defaultCategoryNames.filter {
            matchesCategory(reg, it) || it.equals(reg, ignoreCase = true)
        }
        val otherDefaults = defaultCategoryNames.filterNot { it in regMatchedDefaults }
        if (otherDefaults.any { matchesCategory(prod, it) }) {
            return false
        }

        val belongsToOtherGlobalShop = globalItemCategories.any {
            it.isActive &&
                !matchesShopTypeIdentifier(it.shopType, reg) &&
                it.categoryName.trim().equals(prod, ignoreCase = true)
        }
        if (belongsToOtherGlobalShop) return false

        return customSubCategories.any { custom ->
            custom.equals(prod, ignoreCase = true) && otherDefaults.none { matchesCategory(custom, it) }
        }
    }
}

object DailyBookDateHelper {
    fun isSameDay(ts1: Long, ts2: Long): Boolean {
        val c1 = java.util.Calendar.getInstance().apply { timeInMillis = ts1 }
        val c2 = java.util.Calendar.getInstance().apply { timeInMillis = ts2 }
        return c1.get(java.util.Calendar.YEAR) == c2.get(java.util.Calendar.YEAR) &&
            c1.get(java.util.Calendar.DAY_OF_YEAR) == c2.get(java.util.Calendar.DAY_OF_YEAR)
    }

    fun isSameWeek(ts1: Long, ts2: Long): Boolean {
        val c1 = java.util.Calendar.getInstance().apply { timeInMillis = ts1 }
        val c2 = java.util.Calendar.getInstance().apply { timeInMillis = ts2 }
        return c1.get(java.util.Calendar.YEAR) == c2.get(java.util.Calendar.YEAR) &&
            c1.get(java.util.Calendar.WEEK_OF_YEAR) == c2.get(java.util.Calendar.WEEK_OF_YEAR)
    }

    fun isSameMonth(ts1: Long, ts2: Long): Boolean {
        val c1 = java.util.Calendar.getInstance().apply { timeInMillis = ts1 }
        val c2 = java.util.Calendar.getInstance().apply { timeInMillis = ts2 }
        return c1.get(java.util.Calendar.YEAR) == c2.get(java.util.Calendar.YEAR) &&
            c1.get(java.util.Calendar.MONTH) == c2.get(java.util.Calendar.MONTH)
    }

    fun filterByPeriod(
        transactions: List<TransactionRecord>,
        timeFilter: String,
        selectedDateMillis: Long,
        nowMillis: Long = System.currentTimeMillis()
    ): List<TransactionRecord> {
        return transactions.filter { tx ->
            when (timeFilter) {
                "DATE" -> isSameDay(tx.timestamp, selectedDateMillis)
                "TODAY" -> isSameDay(tx.timestamp, nowMillis)
                "WEEK" -> isSameWeek(tx.timestamp, nowMillis)
                "MONTH" -> isSameMonth(tx.timestamp, nowMillis)
                else -> true
            }
        }
    }
}

@Entity(tableName = "customers")
data class CustomerEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val merchantScopeKey: String = DEFAULT_SCOPE_KEY,
    val name: String,
    val phone: String = "",
    val email: String = "",
    val address: String = "",
    val gstNumber: String = "",
    val udharBalance: Double = 0.0,
    val notes: String = "",
    val isActive: Boolean = true,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "suppliers")
data class SupplierEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val merchantScopeKey: String = DEFAULT_SCOPE_KEY,
    val name: String,
    val phone: String = "",
    val email: String = "",
    val address: String = "",
    val gstNumber: String = "",
    val balanceDue: Double = 0.0,
    val notes: String = "",
    val isActive: Boolean = true,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "stock_movements")
data class StockMovementEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val merchantScopeKey: String = DEFAULT_SCOPE_KEY,
    val productId: Long,
    val productName: String = "",
    val movementType: String = "SALE", // IN, OUT, SALE, RETURN, ADJUSTMENT
    val quantity: Double = 0.0,
    val unitCost: Double = 0.0,
    val referenceId: String = "",
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "offline_sync_queue")
data class OfflineSyncQueueItem(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val authUid: String,
    val merchantId: String,
    val scopeKey: String,
    val operationType: String, // UPSERT, DELETE
    val tableName: String, // products, transactions, customers, suppliers, stock_movements
    val localRecordId: Long = 0,
    val payloadJson: String,
    val createdAt: Long = System.currentTimeMillis(),
    val retryBlocked: Boolean = false,
    val lastError: String = "",
    val retryCount: Int = 0,
    val nextRetryAt: Long = 0L,
    val updatedAt: Long = System.currentTimeMillis()
)

data class MerchantMembership(
    val merchantId: String,
    val role: com.MyPay.pos.security.MerchantRole,
    val permissions: Map<String, Boolean> = emptyMap(),
    val isActive: Boolean = true,
    val displayName: String = "",
    val storeName: String = "",
    val ownerName: String = "",
    val mobileNumber: String = "",
    val email: String = "",
    val upiVpa: String = "",
    val category: String = "",
    val shopAddress: String = "",
    val gstNumber: String = "",
    val activePlan: String = "7-Day Free Trial",
    val daysRemaining: Int = 7,
    val isTrialActive: Boolean = true,
    val status: String = "ACTIVE",
    val activeLanguage: String = "ગુજરાતી",
    val soundboxLanguage: String = "ગુજરાતી",
    val soundboxEnabled: Boolean = true,
    val referralCode: String = "",
    val referralCount: Int = 0,
    val ownerAuthUserId: String = ""
)

data class PlatformAdminStatus(
    val isPlatformAdmin: Boolean = false,
    val role: com.MyPay.pos.security.PlatformAdminRole = com.MyPay.pos.security.PlatformAdminRole.NONE,
    val aal: String = "aal1",
    val isAal2: Boolean = false,
    val email: String = ""
)

data class AuditLogEntry(
    val id: String,
    val actorAuthUid: String = "",
    val actorRole: String = "",
    val action: String = "",
    val targetTable: String = "",
    val targetId: String = "",
    val merchantId: String = "",
    val status: String = "SUCCESS",
    val createdAt: Long = System.currentTimeMillis()
)

data class UtrPaymentReviewItem(
    val id: String,
    val merchantId: String = "",
    val storeName: String = "",
    val ownerName: String = "",
    val mobileNumber: String = "",
    val planId: String = "",
    val planName: String = "",
    val amount: Double = 0.0,
    val durationDays: Int = 30,
    val utrNumber: String = "",
    val status: String = "SUBMITTED",
    val createdAt: Long = System.currentTimeMillis()
)

data class MerchantStaffMember(
    val id: String,
    val merchantId: String,
    val authUid: String,
    val email: String = "",
    val displayName: String = "",
    val role: com.MyPay.pos.security.MerchantRole = com.MyPay.pos.security.MerchantRole.CASHIER,
    val permissions: Map<String, Boolean> = emptyMap(),
    val isActive: Boolean = true,
    val createdAt: Long = System.currentTimeMillis()
)

object DraftAuditActions {
    const val DRAFT_CREATED = "DRAFT_CREATED"
    const val DRAFT_UPDATED = "DRAFT_UPDATED"
    const val DRAFT_RESUMED = "DRAFT_RESUMED"
    const val DRAFT_DISCARDED = "DRAFT_DISCARDED"
    const val DRAFT_CONVERTED = "DRAFT_CONVERTED"
    const val DRAFT_CONVERSION_FAILED = "DRAFT_CONVERSION_FAILED"
    const val DRAFT_DUPLICATE_CONVERSION_BLOCKED = "DRAFT_DUPLICATE_CONVERSION_BLOCKED"
    const val DRAFT_SAVE_FAILED = "DRAFT_SAVE_FAILED"
}

enum class DraftSaveStatus {
    IDLE,
    SAVING,
    SAVED,
    PENDING_RETRY,
    FAILED
}

@Entity(
    tableName = "transaction_drafts",
    indices = [
        Index(value = ["merchantScopeKey", "draftUuid"], unique = true)
    ]
)
data class TransactionDraftEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val draftUuid: String = java.util.UUID.randomUUID().toString(),
    val merchantScopeKey: String = DEFAULT_SCOPE_KEY,
    val cartJson: String = "[]",
    val customerName: String = "",
    val customerPhone: String = "",
    val partyId: Long? = null,
    val partyType: String = "",
    val notes: String = "",
    val quickCollectAmount: Double = 0.0,
    val quickCollectInputText: String = "",
    val discountAmount: Double = 0.0,
    val paymentMode: String = "UPI",
    val transactionType: String = "SELL",
    val status: String = "DRAFT", // "DRAFT" | "CONVERTED" | "DISCARDED"
    val convertedTransactionId: Long? = null,
    val revision: Long = 1L,
    val lastSaveError: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

object DraftCartCodec {
    fun encodeCart(cartItems: Map<Long, CartItem>): String {
        val arr = org.json.JSONArray()
        for (item in cartItems.values) {
            val p = item.product
            val obj = org.json.JSONObject().apply {
                put("productId", p.id)
                put("nameGu", p.nameGu)
                put("nameEn", p.nameEn)
                put("category", p.category)
                put("sellPrice", p.sellPrice)
                put("costPrice", p.costPrice)
                put("stock", p.stock)
                put("unit", p.unit)
                put("minStockAlert", p.minStockAlert)
                put("merchantScopeKey", p.merchantScopeKey)
                put("quantity", item.quantity)
                if (item.selectedUnit.isNotBlank()) put("selectedUnit", item.selectedUnit)
                if (item.displayUnitLabel.isNotBlank()) {
                    put("displayQuantity", item.effectiveDisplayQuantity)
                    put("displayUnitLabel", item.displayUnitLabel)
                }
            }
            arr.put(obj)
        }
        return arr.toString()
    }

    fun decodeCart(cartJson: String): Map<Long, CartItem> {
        if (cartJson.isBlank() || cartJson == "[]") return emptyMap()
        return try {
            val arr = org.json.JSONArray(cartJson)
            val result = linkedMapOf<Long, CartItem>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optLong("productId", 0L)
                val qty = obj.optDouble("quantity", 0.0)
                if (id <= 0L || qty <= 0.0) continue
                val product = ProductItem(
                    id = id,
                    nameGu = obj.optString("nameGu", ""),
                    nameEn = obj.optString("nameEn", ""),
                    category = obj.optString("category", ""),
                    sellPrice = obj.optDouble("sellPrice", 0.0),
                    costPrice = obj.optDouble("costPrice", 0.0),
                    stock = obj.optDouble("stock", 0.0),
                    unit = obj.optString("unit", "kg"),
                    minStockAlert = obj.optDouble("minStockAlert", 5.0),
                    merchantScopeKey = obj.optString("merchantScopeKey", DEFAULT_SCOPE_KEY)
                )
                val savedSelectedUnit = obj.optString("selectedUnit", "")
                val savedDisplayUnit = obj.optString("displayUnitLabel", "")
                val savedDisplayQty = obj.optDouble("displayQuantity", qty).takeIf { !it.isNaN() && it > 0.0 } ?: qty
                result[id] = CartItem(
                    product = product,
                    quantity = qty,
                    selectedUnit = savedSelectedUnit,
                    displayQuantity = savedDisplayQty,
                    displayUnitLabel = savedDisplayUnit
                )
            }
            result
        } catch (_: Exception) {
            emptyMap()
        }
    }

    fun cartTotal(cartJson: String): Double {
        return decodeCart(cartJson).values.sumOf { it.totalCost }
    }

    fun grossAmount(draft: TransactionDraftEntity): Double {
        val cartSum = cartTotal(draft.cartJson)
        return if (cartSum > 0.0) cartSum else draft.quickCollectAmount.coerceAtLeast(0.0)
    }

    fun effectiveAmount(draft: TransactionDraftEntity): Double {
        val gross = grossAmount(draft)
        val discount = draft.discountAmount.coerceAtLeast(0.0)
        return (gross - discount).coerceAtLeast(0.0)
    }
}

data class BillLineItem(
    val name: String,
    val quantity: Double = 1.0,
    val unit: String = "",
    val unitRate: Double = 0.0,
    val lineTotal: Double = 0.0,
    val isPurchase: Boolean = false,
    val category: String = "",
    val discountPercent: Double = 0.0,
    val discountAmount: Double = 0.0
)

data class ParsedBillSummary(
    val items: List<BillLineItem> = emptyList(),
    val notes: String = ""
) {
    val itemsSubtotal: Double
        get() = items.sumOf { it.lineTotal }
}

object BillItemsCodec {
    private val saleRateRegex = Regex(
        """^(.+?)\s+x\s+([0-9]+(?:\.[0-9]+)?)\s*(.*?)\s*@\s*₹\s*([0-9]+(?:\.[0-9]+)?)(?:\s*=\s*₹\s*([0-9]+(?:\.[0-9]+)?))?$"""
    )
    private val purchaseRateRegex = Regex(
        """^(.+?)\s+સ્ટોક ઇન:\s*([0-9]+(?:\.[0-9]+)?)\s*(.*?)\s*@\s*₹\s*([0-9]+(?:\.[0-9]+)?)(?:\s*=\s*₹\s*([0-9]+(?:\.[0-9]+)?))?$"""
    )
    private val simpleQtyRegex = Regex(
        """^(.+?)\s+x\s+([0-9]+(?:\.[0-9]+)?)(?:\s+(.*))?$"""
    )

    fun formatQuantity(qty: Double): String {
        val rounded = kotlin.math.round(qty * 1000.0) / 1000.0
        return if (kotlin.math.abs(rounded - rounded.toLong().toDouble()) < 1e-6) {
            rounded.toLong().toString()
        } else {
            String.format(java.util.Locale.US, "%.3f", rounded).trimEnd('0').trimEnd('.')
        }
    }

    /**
     * Renders fractional sub-unit quantities clearly alongside their base unit while
     * keeping whole/large quantities concise (e.g. "500 g (0.5 kg)", "250 ml (0.25 Litre)",
     * "25 kg", "2 Tin").
     */
    fun formatQuantityWithSubUnit(qty: Double, unit: String): String {
        val safeQty = qty.coerceAtLeast(0.0)
        val trimmedUnit = unit.trim()
        return when (BillingUnitCatalog.classifyUnitFamily(trimmedUnit)) {
            BillingUnitFamily.WEIGHT_KG -> {
                if (BillingUnitCatalog.isSubUnitGram(trimmedUnit)) {
                    val baseKg = kotlin.math.round((safeQty / 1000.0) * 10000.0) / 10000.0
                    if (safeQty > 0.0 && safeQty < 1000.0) {
                        "${formatQuantity(safeQty)} g (${formatQuantity(baseKg)} kg)"
                    } else {
                        "${formatQuantity(baseKg)} kg"
                    }
                } else if (safeQty > 0.0 && safeQty < 1.0) {
                    val grams = kotlin.math.round(safeQty * 1000.0 * 100.0) / 100.0
                    "${formatQuantity(grams)} g (${formatQuantity(safeQty)} kg)"
                } else {
                    "${formatQuantity(safeQty)} kg"
                }
            }
            BillingUnitFamily.VOLUME_LITRE -> {
                if (BillingUnitCatalog.isSubUnitMl(trimmedUnit)) {
                    val baseLitre = kotlin.math.round((safeQty / 1000.0) * 10000.0) / 10000.0
                    if (safeQty > 0.0 && safeQty < 1000.0) {
                        "${formatQuantity(safeQty)} ml (${formatQuantity(baseLitre)} Litre)"
                    } else {
                        "${formatQuantity(baseLitre)} Litre"
                    }
                } else if (safeQty > 0.0 && safeQty < 1.0) {
                    val ml = kotlin.math.round(safeQty * 1000.0 * 100.0) / 100.0
                    "${formatQuantity(ml)} ml (${formatQuantity(safeQty)} Litre)"
                } else {
                    "${formatQuantity(safeQty)} Litre"
                }
            }
            BillingUnitFamily.COUNT -> {
                val shortU = BillingUnitCatalog.shortUnitLabel(trimmedUnit).ifBlank { trimmedUnit }
                if (shortU.isNotBlank()) "${formatQuantity(safeQty)} $shortU" else formatQuantity(safeQty)
            }
        }
    }

    fun formatNumber(value: Double): String {
        val rounded = kotlin.math.round(value * 100.0) / 100.0
        return if (rounded % 1.0 == 0.0) {
            rounded.toInt().toString()
        } else {
            String.format(java.util.Locale.US, "%.2f", rounded).trimEnd('0').trimEnd('.')
        }
    }

    fun formatSaleLine(item: CartItem): String {
        val qtyStr = formatQuantity(item.effectiveDisplayQuantity)
        val unitStr = item.effectiveDisplayUnit.trim()
        val unitPart = if (unitStr.isNotEmpty()) " $unitStr" else ""
        return "${item.product.nameGu} x $qtyStr$unitPart @ ₹${formatNumber(item.product.sellPrice)} = ₹${formatNumber(item.totalCost)}"
    }

    fun formatPurchaseLine(
        productName: String,
        quantity: Double,
        unit: String,
        costPrice: Double
    ): String {
        val qtyStr = formatQuantity(quantity)
        val unitStr = unit.trim()
        val unitPart = if (unitStr.isNotEmpty()) " $unitStr" else ""
        val total = BillingUnitCatalog.calculateLineTotal(
            costPrice,
            quantity * BillingUnitCatalog.toBaseUnitMultiplier(unitStr)
        )
        return "${productName.trim()} સ્ટોક ઇન: $qtyStr$unitPart @ ₹${formatNumber(costPrice)} = ₹${formatNumber(total)}"
    }

    fun fromCartItems(
        cartItems: Collection<CartItem>,
        localizedName: (ProductItem) -> String,
        localizedUnit: (String) -> String,
        discountDetails: Map<Long, CartItemDiscountDetail> = emptyMap()
    ): List<BillLineItem> {
        return cartItems.map { item ->
            val detail = discountDetails[item.product.id]
            val lineUnit = if (item.displayUnitLabel.isNotBlank()) {
                item.displayUnitLabel.trim()
            } else {
                localizedUnit(item.effectiveUnit)
            }
            BillLineItem(
                name = localizedName(item.product),
                quantity = item.effectiveDisplayQuantity,
                unit = lineUnit,
                unitRate = item.product.sellPrice,
                lineTotal = item.totalCost,
                isPurchase = false,
                category = item.product.category,
                discountPercent = if (detail?.isDiscountEnabled == true) detail.discountPercent else 0.0,
                discountAmount = detail?.discountAmount ?: 0.0
            )
        }
    }

    fun parse(itemsSummary: String, fallbackIsPurchase: Boolean = false): ParsedBillSummary {
        val trimmed = itemsSummary.trim()
        if (trimmed.isBlank()) return ParsedBillSummary()

        var body = trimmed
        val extractedNotes = mutableListOf<String>()

        // Extract inline legacy note separator if present (" • નોંધ: ...")
        val inlineNoteRegex = Regex("""\s*•\s*(?:નોંધ|Note)\s*:\s*(.+)$""")
        val inlineMatch = inlineNoteRegex.find(body)
        if (inlineMatch != null) {
            val n = inlineMatch.groupValues[1].trim()
            if (n.isNotBlank()) extractedNotes.add(n)
            body = body.substring(0, inlineMatch.range.first).trim()
        }

        val rawSegments = if (body.contains("\n")) {
            body.lines().map { it.trim() }.filter { it.isNotBlank() }
        } else if (body.contains("સ્ટોક ઇન:") && body.count { it == '@' } <= 1) {
            listOf(body)
        } else {
            body.split(",").map { it.trim() }.filter { it.isNotBlank() }
        }

        val items = mutableListOf<BillLineItem>()
        for (segment in rawSegments) {
            if (segment.startsWith("નોંધ:") || segment.startsWith("Note:", ignoreCase = true)) {
                val noteBody = segment.substringAfter(":").trim()
                if (noteBody.isNotBlank()) extractedNotes.add(noteBody)
                continue
            }

            val purchaseMatch = purchaseRateRegex.matchEntire(segment)
            if (purchaseMatch != null) {
                val name = purchaseMatch.groupValues[1].trim()
                val qty = purchaseMatch.groupValues[2].toDoubleOrNull() ?: 1.0
                val unit = purchaseMatch.groupValues[3].trim()
                val rate = purchaseMatch.groupValues[4].toDoubleOrNull() ?: 0.0
                val explicitTotal = purchaseMatch.groupValues[5].toDoubleOrNull()
                val total = explicitTotal ?: BillingUnitCatalog.calculateLineTotal(
                    rate,
                    qty * BillingUnitCatalog.toBaseUnitMultiplier(unit)
                )
                items.add(
                    BillLineItem(
                        name = name,
                        quantity = qty,
                        unit = unit,
                        unitRate = rate,
                        lineTotal = total,
                        isPurchase = true
                    )
                )
                continue
            }

            val saleMatch = saleRateRegex.matchEntire(segment)
            if (saleMatch != null) {
                val name = saleMatch.groupValues[1].trim()
                val qty = saleMatch.groupValues[2].toDoubleOrNull() ?: 1.0
                val unit = saleMatch.groupValues[3].trim()
                val rate = saleMatch.groupValues[4].toDoubleOrNull() ?: 0.0
                val explicitTotal = saleMatch.groupValues[5].toDoubleOrNull()
                val total = explicitTotal ?: BillingUnitCatalog.calculateLineTotal(
                    rate,
                    qty * BillingUnitCatalog.toBaseUnitMultiplier(unit)
                )
                items.add(
                    BillLineItem(
                        name = name,
                        quantity = qty,
                        unit = unit,
                        unitRate = rate,
                        lineTotal = total,
                        isPurchase = false
                    )
                )
                continue
            }

            val simpleMatch = simpleQtyRegex.matchEntire(segment)
            if (simpleMatch != null) {
                val name = simpleMatch.groupValues[1].trim()
                val qty = simpleMatch.groupValues[2].toDoubleOrNull() ?: 1.0
                val unit = simpleMatch.groupValues[3].trim()
                items.add(
                    BillLineItem(
                        name = name,
                        quantity = qty,
                        unit = unit,
                        unitRate = 0.0,
                        lineTotal = 0.0,
                        isPurchase = fallbackIsPurchase
                    )
                )
                continue
            }

            items.add(
                BillLineItem(
                    name = segment,
                    quantity = 1.0,
                    unit = "",
                    unitRate = 0.0,
                    lineTotal = 0.0,
                    isPurchase = fallbackIsPurchase
                )
            )
        }

        return ParsedBillSummary(
            items = items,
            notes = extractedNotes.joinToString(" • ")
        )
    }
}

data class CategoryDiscountRule(
    val category: String,
    val isDiscountEnabled: Boolean = false,
    val discountPercent: Double = 0.0
)

data class CartItemDiscountDetail(
    val productId: Long,
    val category: String,
    val isDiscountEnabled: Boolean,
    val discountPercent: Double,
    val discountAmount: Double
)

data class CartDiscountSummary(
    val totalAutoDiscount: Double = 0.0,
    val eligibleSubtotal: Double = 0.0,
    val itemDetails: Map<Long, CartItemDiscountDetail> = emptyMap(),
    val appliedCategoryLabels: List<String> = emptyList()
)

object CategoryDiscountCatalog {
    fun normalizeKey(category: String): String = category.trim().lowercase(java.util.Locale.ROOT)

    /**
     * Retail category defaults:
     * Categories where discounts are commonly given (Garment, Footwear, Cosmetics,
     * Medical/Health, Electronics & Mobile Accessories, Hardware/Stationery) enable discount
     * by default. Fixed-MRP / daily essential categories (Kirana, Grocery, Oil, Dairy, Veg/Fruit,
     * Sweets/Snacks) default to OFF unless enabled by the merchant.
     */
    fun defaultRuleForCategory(category: String): CategoryDiscountRule {
        val clean = category.trim()
        val k = normalizeKey(clean)
        return when {
            k.contains("કપડાં") || k.contains("સાડી") || k.contains("garment") ||
                k in listOf("મેન્સવેર", "કેઝ્યુઅલ", "વુમન્સવેર", "કાપડ", "ગાર્મેન્ટ એસેસરીઝ") ->
                CategoryDiscountRule(clean, isDiscountEnabled = true, discountPercent = 10.0)

            k.contains("જૂતાં") || k.contains("ચપ્પલ") || k.contains("footwear") ||
                k.contains("ફૂટવેર") || k.contains("શૂઝ") || k.contains("સ્લિપર") ->
                CategoryDiscountRule(clean, isDiscountEnabled = true, discountPercent = 10.0)

            k.contains("કોસ્મેટિક્સ") || k.contains("બ્યુટી") || k.contains("cosmetic") ||
                k in listOf("સ્કિન કેર", "હેર કેર", "મેકઅપ", "પરફ્યુમ") ->
                CategoryDiscountRule(clean, isDiscountEnabled = true, discountPercent = 10.0)

            k.contains("દવા") || k.contains("મેડિકલ") || k.contains("medical") ||
                k in listOf("દવાઓ", "સીરપ", "ફર્સ્ટ એઇડ", "પેઇન રિલીફ", "હેલ્થ", "ડિવાઇસ", "હાઈજીન", "વિટામિન્સ") ->
                CategoryDiscountRule(clean, isDiscountEnabled = true, discountPercent = 10.0)

            k.contains("ઇલેક્ટ્રોનિક્સ") || k.contains("ઈલેક્ટ્રોનિક્સ") || k.contains("electronic") ||
                k in listOf("હોમ એપ્લાયન્સિસ", "કિચન ઇલેક્ટ્રોનિક્સ", "ઇલેક્ટ્રોનિક્સ ઓડિયો", "પાવર & બોર્ડ") ||
                k.contains("મોબાઇલ") || k.contains("મોબાઈલ") || k.contains("mobile") ||
                k in listOf("મોબાઇલ એસેસરીઝ", "પ્રોટેક્શન", "મોબાઇલ ઓડિયો", "કનેક્ટર્સ", "સ્ટોરેજ") ->
                CategoryDiscountRule(clean, isDiscountEnabled = true, discountPercent = 5.0)

            k.contains("હાર્ડવેર") || k.contains("કલર") || k.contains("hardware") ||
                k in listOf("બિલ્ડિંગ મટીરીયલ", "ઈલેક્ટ્રિકલ", "પેઇન્ટ્સ", "પ્લમ્બિંગ", "ટૂલ્સ") ||
                k.contains("સ્ટેશનરી") || k.contains("પુસ્તકો") || k.contains("stationery") ||
                k in listOf("ઝેરોક્ષ", "પેપર") ->
                CategoryDiscountRule(clean, isDiscountEnabled = true, discountPercent = 5.0)

            else ->
                CategoryDiscountRule(clean, isDiscountEnabled = false, discountPercent = 0.0)
        }
    }

    fun resolveRule(
        category: String,
        savedRules: Map<String, CategoryDiscountRule>
    ): CategoryDiscountRule {
        val clean = category.trim()
        val normalized = normalizeKey(clean)
        savedRules[normalized]?.let { return it }
        savedRules.values.firstOrNull { normalizeKey(it.category) == normalized }?.let { return it }
        return defaultRuleForCategory(clean)
    }

    fun calculateCartDiscount(
        cartItems: Collection<CartItem>,
        savedRules: Map<String, CategoryDiscountRule>
    ): CartDiscountSummary {
        if (cartItems.isEmpty()) return CartDiscountSummary()
        val details = linkedMapOf<Long, CartItemDiscountDetail>()
        val appliedCategories = linkedSetOf<String>()
        var totalDiscount = 0.0
        var eligibleSubtotal = 0.0

        for (item in cartItems) {
            val rule = resolveRule(item.product.category, savedRules)
            val pct = rule.discountPercent.coerceIn(0.0, 95.0)
            val enabled = rule.isDiscountEnabled
            val itemDisc = if (enabled && pct > 0.0) {
                kotlin.math.round((item.totalCost * pct / 100.0) * 100.0) / 100.0
            } else {
                0.0
            }
            if (enabled && pct > 0.0) {
                eligibleSubtotal += item.totalCost
                totalDiscount += itemDisc
                if (item.product.category.isNotBlank()) {
                    appliedCategories.add("${item.product.category} (${BillItemsCodec.formatNumber(pct)}%)")
                }
            }
            details[item.product.id] = CartItemDiscountDetail(
                productId = item.product.id,
                category = item.product.category,
                isDiscountEnabled = enabled,
                discountPercent = pct,
                discountAmount = itemDisc
            )
        }

        val roundedTotal = kotlin.math.round(totalDiscount * 100.0) / 100.0
        return CartDiscountSummary(
            totalAutoDiscount = roundedTotal,
            eligibleSubtotal = eligibleSubtotal,
            itemDetails = details,
            appliedCategoryLabels = appliedCategories.toList()
        )
    }

    fun encodeRulesJson(rules: Map<String, CategoryDiscountRule>): String {
        val arr = org.json.JSONArray()
        for (rule in rules.values) {
            if (rule.category.isBlank()) continue
            arr.put(
                org.json.JSONObject().apply {
                    put("category", rule.category.trim())
                    put("enabled", rule.isDiscountEnabled)
                    put("percent", rule.discountPercent.coerceIn(0.0, 95.0))
                }
            )
        }
        return arr.toString()
    }

    fun decodeRulesJson(json: String): Map<String, CategoryDiscountRule> {
        if (json.isBlank() || json == "[]") return emptyMap()
        return try {
            val arr = org.json.JSONArray(json)
            val result = linkedMapOf<String, CategoryDiscountRule>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val cat = obj.optString("category", "").trim()
                if (cat.isBlank()) continue
                val enabled = obj.optBoolean("enabled", false)
                val pct = obj.optDouble("percent", 0.0).coerceIn(0.0, 95.0)
                result[normalizeKey(cat)] = CategoryDiscountRule(
                    category = cat,
                    isDiscountEnabled = enabled,
                    discountPercent = pct
                )
            }
            result
        } catch (_: Exception) {
            emptyMap()
        }
    }
}

data class ShopCatalogItem(
    val id: String,
    val nameGu: String,
    val nameEn: String,
    val category: String,
    val sellPrice: Double,
    val costPrice: Double,
    val unit: String,
    val defaultStock: Double = 10.0,
    val minStockAlert: Double = 5.0,
    val isCustom: Boolean = false,
    val gstPercent: Double = 0.0,
    val taxIncluded: Boolean = true,
    val hsnCode: String = "",
    val secondaryUnit: String = "",
    val conversionRate: Double = 1.0,
    val openingStockDateMillis: Long = 0L,
    val photoUri: String = "",
    val itemCode: String = "",
    val barcode: String = "",
    val description: String = "",
    val updatedAt: Long = 0L,
    val shopType: String = ""
) {
    fun localizedName(langCode: String): String {
        return if (langCode == "gu") nameGu else nameEn.ifBlank { nameGu }
    }

    fun toProductItem(
        stockOverride: Double = defaultStock,
        sellPriceOverride: Double = sellPrice,
        costPriceOverride: Double = costPrice
    ): ProductItem = ProductItem(
        nameGu = nameGu.trim(),
        nameEn = nameEn.ifBlank { nameGu }.trim(),
        category = category.trim(),
        sellPrice = sellPriceOverride,
        costPrice = costPriceOverride,
        stock = stockOverride.coerceAtLeast(0.0),
        unit = unit,
        minStockAlert = minStockAlert.coerceAtLeast(0.0),
        catalogItemId = id.trim().ifBlank { null },
        itemCode = itemCode.trim(),
        barcode = barcode.trim(),
        secondaryUnit = secondaryUnit.trim(),
        openingStock = stockOverride.coerceAtLeast(0.0),
        gstPercent = gstPercent.coerceIn(0.0, 100.0),
        hsnCode = hsnCode.trim().uppercase(java.util.Locale.ENGLISH),
        description = description.trim()
    )

    fun toProductTaxMeta(): ProductTaxMeta = ProductTaxMeta(
        itemKey = ProductTaxMeta.buildNameKey(nameGu, category),
        productId = 0L,
        gstPercent = gstPercent,
        taxIncluded = taxIncluded,
        hsnCode = hsnCode.trim().uppercase(java.util.Locale.ENGLISH),
        primaryUnit = unit,
        secondaryUnit = secondaryUnit.trim(),
        conversionRate = conversionRate.coerceAtLeast(0.0001),
        openingStockDateMillis = openingStockDateMillis,
        photoUri = photoUri
    )

    fun toCatalogEntity(scopeKey: String): MerchantCatalogItemEntity = MerchantCatalogItemEntity(
        merchantScopeKey = scopeKey,
        catalogItemId = id.trim(),
        nameGu = nameGu.trim(),
        nameEn = nameEn.ifBlank { nameGu }.trim(),
        category = category.trim(),
        itemCode = itemCode.trim(),
        barcode = barcode.trim(),
        hsnCode = hsnCode.trim().uppercase(java.util.Locale.ENGLISH),
        gstPercent = gstPercent.coerceIn(0.0, 100.0),
        taxIncluded = taxIncluded,
        unit = unit.trim().ifBlank { "નંગ (Pcs)" },
        secondaryUnit = secondaryUnit.trim(),
        conversionRate = conversionRate.coerceAtLeast(0.0001),
        costPrice = costPrice.coerceAtLeast(0.0),
        sellPrice = sellPrice.coerceAtLeast(0.0),
        defaultStock = defaultStock.coerceAtLeast(0.0),
        minStockAlert = minStockAlert.coerceAtLeast(0.0),
        description = description.trim(),
        openingStockDateMillis = openingStockDateMillis,
        photoUri = photoUri.trim(),
        isCustom = isCustom,
        updatedAt = if (updatedAt > 0L) updatedAt else System.currentTimeMillis(),
        shopType = shopType.trim()
    )
}

@Entity(
    tableName = "merchant_catalog_items",
    indices = [
        Index(value = ["merchantScopeKey", "catalogItemId"], unique = true),
        Index(value = ["merchantScopeKey", "category"]),
        Index(value = ["merchantScopeKey", "shopType"])
    ]
)
data class MerchantCatalogItemEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val merchantScopeKey: String = DEFAULT_SCOPE_KEY,
    val catalogItemId: String,
    val nameGu: String,
    val nameEn: String = "",
    val category: String,
    val itemCode: String = "",
    val barcode: String = "",
    val hsnCode: String = "",
    val gstPercent: Double = 0.0,
    val taxIncluded: Boolean = true,
    val unit: String = "નંગ (Pcs)",
    val secondaryUnit: String = "",
    val conversionRate: Double = 1.0,
    val costPrice: Double = 0.0,
    val sellPrice: Double = 0.0,
    val defaultStock: Double = 0.0,
    val minStockAlert: Double = 5.0,
    val description: String = "",
    val openingStockDateMillis: Long = 0L,
    val photoUri: String = "",
    val isCustom: Boolean = true,
    val updatedAt: Long = System.currentTimeMillis(),
    val shopType: String = ""
) {
    fun toShopCatalogItem(): ShopCatalogItem = ShopCatalogItem(
        id = catalogItemId,
        nameGu = nameGu,
        nameEn = nameEn.ifBlank { nameGu },
        category = category,
        sellPrice = sellPrice,
        costPrice = costPrice,
        unit = unit,
        defaultStock = defaultStock,
        minStockAlert = minStockAlert,
        isCustom = isCustom,
        gstPercent = gstPercent,
        taxIncluded = taxIncluded,
        hsnCode = hsnCode,
        secondaryUnit = secondaryUnit,
        conversionRate = conversionRate,
        openingStockDateMillis = openingStockDateMillis,
        photoUri = photoUri,
        itemCode = itemCode,
        barcode = barcode,
        description = description,
        updatedAt = updatedAt,
        shopType = shopType
    )
}

@Entity(
    tableName = "bulk_import_history",
    indices = [
        Index(value = ["merchantScopeKey", "idempotencyKey"], unique = true),
        Index(value = ["merchantScopeKey", "importedAt"])
    ]
)
data class BulkImportHistoryEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val merchantScopeKey: String = DEFAULT_SCOPE_KEY,
    val merchantId: String = "",
    val idempotencyKey: String,
    val fileName: String,
    val sourceType: String = "XLSX", // XLSX, CSV, MANUAL
    val totalRows: Int = 0,
    val validRows: Int = 0,
    val insertedCount: Int = 0,
    val updatedCount: Int = 0,
    val skippedCount: Int = 0,
    val failedCount: Int = 0,
    val newCategoriesCount: Int = 0,
    val syncStatus: String = "PENDING_SYNC", // LOCAL_ONLY, PENDING_SYNC, SYNCED, FAILED
    val errorSummary: String = "",
    val importedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "batch_product_audit_logs",
    indices = [
        Index(value = ["merchantScopeKey", "createdAt"])
    ]
)
data class BatchProductAuditLogEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val merchantScopeKey: String = DEFAULT_SCOPE_KEY,
    val merchantId: String = "",
    val variantsCreated: Int = 0,
    val triggeringScreen: String = "",
    val itemSummary: String = "",
    val savedToCustomCatalog: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

object ShopMasterCatalog {
    private fun tpl(
        id: String,
        nameGu: String,
        nameEn: String,
        category: String,
        sellPrice: Double,
        costPrice: Double,
        stock: Double,
        unit: String,
        minStockAlert: Double
    ): ShopCatalogItem = ShopCatalogItem(
        id = id,
        nameGu = nameGu,
        nameEn = nameEn,
        category = category,
        sellPrice = sellPrice,
        costPrice = costPrice,
        unit = unit,
        defaultStock = stock,
        minStockAlert = minStockAlert,
        isCustom = false
    )

    fun templatesForShopCategory(categoryName: String): List<ShopCatalogItem> {
        val c = categoryName.lowercase()
        return when {
            c.contains("શાકભાજી") || c.contains("ફળ") || c.contains("veg") || c.contains("fruit") -> listOf(
                tpl("veg_1", "દેશી બટાકા (Potatoes)", "Potatoes", "શાકભાજી", 30.0, 20.0, 80.0, "કિલો (kg)", 10.0),
                tpl("veg_2", "લાલ ડુંગળી (Onions)", "Onions", "શાકભાજી", 38.0, 26.0, 60.0, "કિલો (kg)", 10.0),
                tpl("veg_3", "દેશી ટામેટા (Tomatoes)", "Tomatoes", "શાકભાજી", 35.0, 24.0, 45.0, "કિલો (kg)", 8.0),
                tpl("veg_4", "પાકા કેળા (Fresh Bananas)", "Bananas", "ફળફળાદિ", 50.0, 35.0, 25.0, "ડઝન (Dozen)", 5.0),
                tpl("veg_5", "કાશ્મીરી સફરજન (Apples)", "Apples", "ફળફળાદિ", 160.0, 120.0, 30.0, "કિલો (kg)", 5.0),
                tpl("veg_6", "તીખા લીલા મરચા (Green Chilli)", "Green Chilli", "શાકભાજી", 60.0, 40.0, 15.0, "કિલો (kg)", 3.0),
                tpl("veg_7", "તાજી કોથમીર (Coriander)", "Coriander", "શાકભાજી", 15.0, 8.0, 50.0, "જૂડી (Bunch)", 10.0),
                tpl("veg_8", "દેશી આદુ (Fresh Ginger)", "Ginger", "શાકભાજી", 120.0, 90.0, 20.0, "કિલો (kg)", 4.0),
                tpl("veg_9", "દેશી લસણ (Garlic)", "Garlic", "શાકભાજી", 180.0, 140.0, 25.0, "કિલો (kg)", 5.0),
                tpl("veg_10", "પીળા પાકા લીંબુ (Lemons)", "Lemons", "શાકભાજી", 60.0, 40.0, 40.0, "ડઝન (Dozen)", 6.0),
                tpl("veg_11", "તાજા લીલા ભીંડા (Lady Finger)", "Lady Finger", "શાકભાજી", 45.0, 30.0, 30.0, "કિલો (kg)", 5.0),
                tpl("veg_12", "ફ્રેશ ફુલાવર (Cauliflower)", "Cauliflower", "શાકભાજી", 40.0, 25.0, 25.0, "કિલો (kg)", 4.0)
            )
            c.contains("સ્ટેશનરી") || c.contains("ઝેરોક્ષ") || c.contains("બુક") || c.contains("book") || c.contains("xerox") || c.contains("stationery") -> listOf(
                tpl("sta_1", "ક્લાસમેટ નોટબુક 200P", "Classmate Notebook 200P", "સ્ટેશનરી", 55.0, 42.0, 40.0, "નંગ (Pcs)", 8.0),
                tpl("sta_2", "બ્લુ બોલપેન બોક્સ (Blue Pens)", "Blue Pen Box", "સ્ટેશનરી", 50.0, 40.0, 25.0, "બોક્સ (Box)", 5.0),
                tpl("sta_3", "ઝેરોક્ષ / પ્રિન્ટ આઉટ (Xerox)", "Xerox Print", "ઝેરોક્ષ", 2.0, 0.8, 500.0, "પેજ (Page)", 100.0),
                tpl("sta_4", "અપ્સરા પેન્સિલ બોક્સ", "Apsara Pencil Box", "સ્ટેશનરી", 60.0, 45.0, 20.0, "બોક્સ (Box)", 5.0),
                tpl("sta_5", "A4 રીમ પેપર 75GSM", "A4 Rim 75GSM", "પેપર", 260.0, 210.0, 15.0, "રીમ (Rim)", 3.0),
                tpl("sta_6", "ફેવિકોલ ગ્લુ (Fevicol Glue)", "Fevicol Glue", "સ્ટેશનરી", 25.0, 18.0, 30.0, "બોટલ (Bottle)", 6.0),
                tpl("sta_7", "સ્ટેપલર & પીન બોક્સ સેટ", "Stapler Set", "સ્ટેશનરી", 85.0, 60.0, 15.0, "સેટ (Set)", 3.0),
                tpl("sta_8", "પ્લાસ્ટિક સ્કેલ & કંપાસ", "Scale Compass", "સ્ટેશનરી", 35.0, 22.0, 25.0, "નંગ (Pcs)", 5.0),
                tpl("sta_9", "બ્રાઉન કવર રોલ (Book Cover)", "Book Cover Roll", "સ્ટેશનરી", 40.0, 28.0, 20.0, "રોલ (Roll)", 4.0),
                tpl("sta_10", "કલર પેન્સિલ બોક્સ (12 Shades)", "Color Pencils 12 Shades", "સ્ટેશનરી", 90.0, 65.0, 15.0, "બોક્સ (Box)", 3.0),
                tpl("sta_11", "ડોક્યુમેન્ટ ફાઇલ ફોલ્ડર", "Document Folder", "સ્ટેશનરી", 30.0, 18.0, 35.0, "નંગ (Pcs)", 5.0),
                tpl("sta_12", "હાઈલાઈટર માર્કર સેટ (4 કલર)", "Highlighter Marker Set", "સ્ટેશનરી", 75.0, 50.0, 20.0, "પેકેટ (Pkt)", 4.0)
            )
            c.contains("કાપડ") || c.contains("ગાર્મેન્ટ્સ") || c.contains("ટેક્સટાઈલ") || c.contains("cloth") || c.contains("garment") || c.contains("કપડાં") || c.contains("સાડી") -> listOf(
                tpl("gar_1", "કોટન શર્ટ (Cotton Shirt)", "Cotton Shirt", "મેન્સવેર", 450.0, 280.0, 25.0, "નંગ (Pcs)", 5.0),
                tpl("gar_2", "ડેનિમ જીન્સ (Denim Jeans)", "Denim Jeans", "મેન્સવેર", 799.0, 450.0, 20.0, "નંગ (Pcs)", 4.0),
                tpl("gar_3", "કોટન ટી-શર્ટ (T-Shirt)", "Cotton T-Shirt", "કેઝ્યુઅલ", 299.0, 160.0, 35.0, "નંગ (Pcs)", 6.0),
                tpl("gar_4", "ડિઝાઇનર સાડી (Designer Saree)", "Designer Saree", "વુમન્સવેર", 950.0, 550.0, 15.0, "નંગ (Pcs)", 3.0),
                tpl("gar_5", "કોટન કુર્તી (Cotton Kurti)", "Cotton Kurti", "વુમન્સવેર", 499.0, 290.0, 25.0, "નંગ (Pcs)", 5.0),
                tpl("gar_6", "લેગિંગ્સ (Stretch Leggings)", "Leggings", "વુમન્સવેર", 249.0, 140.0, 30.0, "નંગ (Pcs)", 6.0),
                tpl("gar_7", "પેન્ટ પીસ કાપડ (Pant Piece)", "Pant Piece 1.2m", "કાપડ", 320.0, 210.0, 20.0, "મીટર (Meter)", 4.0),
                tpl("gar_8", "કોટન શર્ટિંગ કાપડ (Shirting)", "Shirting Fabric", "કાપડ", 180.0, 110.0, 40.0, "મીટર (Meter)", 8.0),
                tpl("gar_9", "કોટન રૂમાલ સેટ (Hanky Set)", "Cotton Hanky Set", "ગાર્મેન્ટ એસેસરીઝ", 100.0, 60.0, 40.0, "સેટ (Set)", 8.0),
                tpl("gar_10", "દુપટ્ટો / સ્ટોલ (Dupatta)", "Dupatta Stole", "વુમન્સવેર", 150.0, 90.0, 25.0, "નંગ (Pcs)", 5.0),
                tpl("gar_11", "કોટન અંડરગાર્મેન્ટ્સ સેટ", "Innerwear Set", "ગાર્મેન્ટ એસેસરીઝ", 220.0, 140.0, 30.0, "પેકેટ (Pkt)", 6.0),
                tpl("gar_12", "નાઈટ સુટ / પાયજામા (Night Suit)", "Night Suit", "કેઝ્યુઅલ", 399.0, 240.0, 18.0, "જોડી (Pair)", 4.0)
            )
            c.contains("ઇલેક્ટ્રોનિક્સ") || c.contains("ઈલેક્ટ્રોનિક્સ") || c.contains("electronic") -> listOf(
                tpl("elc_1", "સ્ટીમ આયર્ન પ્રેસ (Steam Iron)", "Steam Iron Press", "હોમ એપ્લાયન્સિસ", 1250.0, 890.0, 12.0, "નંગ (Pcs)", 3.0),
                tpl("elc_2", "મિક્સર ગ્રાઇન્ડર 750W (Mixer)", "Mixer Grinder 750W", "કિચન ઇલેક્ટ્રોનિક્સ", 2850.0, 2150.0, 8.0, "નંગ (Pcs)", 2.0),
                tpl("elc_3", "હાઈ-સ્પીડ સીલિંગ ફેન (Ceiling Fan)", "High Speed Ceiling Fan", "હોમ એપ્લાયન્સિસ", 1650.0, 1250.0, 15.0, "નંગ (Pcs)", 3.0),
                tpl("elc_4", "ઇન્ડક્શન કૂકટોપ 2000W (Induction)", "Induction Cooktop 2000W", "કિચન ઇલેક્ટ્રોનિક્સ", 2499.0, 1850.0, 10.0, "નંગ (Pcs)", 2.0),
                tpl("elc_5", "એક્સટેન્શન પાવર બોર્ડ 4-સોકેટ", "Extension Power Strip", "પાવર & બોર્ડ", 350.0, 210.0, 25.0, "નંગ (Pcs)", 5.0),
                tpl("elc_6", "ઇલેક્ટ્રિક કેટલ 1.5L (Kettle)", "Electric Kettle 1.5L", "કિચન ઇલેક્ટ્રોનિક્સ", 799.0, 540.0, 14.0, "નંગ (Pcs)", 3.0),
                tpl("elc_7", "વોલ્ટેજ સ્ટેબિલાઇઝર (Stabilizer)", "Voltage Stabilizer", "પાવર & બોર્ડ", 1899.0, 1400.0, 8.0, "નંગ (Pcs)", 2.0),
                tpl("elc_8", "હોમ થિયેટર સાઉન્ડબાર (Soundbar)", "Home Theater Soundbar", "ઇલેક્ટ્રોનિક્સ ઓડિયો", 3499.0, 2600.0, 6.0, "નંગ (Pcs)", 2.0)
            )
            c.contains("હાર્ડવેર") || c.contains("કલર") || c.contains("ઇલેક્ટ્રિકલ") || c.contains("ઈલેક્ટ્રિકલ") || c.contains("hardware") -> listOf(
                tpl("hdw_1", "અલ્ટ્રાટેક સિમેન્ટ 50kg", "Ultratech Cement 50kg", "બિલ્ડિંગ મટીરીયલ", 380.0, 340.0, 30.0, "થેલી (Bag)", 5.0),
                tpl("hdw_2", "9W LED બલ્બ (Philips)", "9W LED Bulb", "ઈલેક્ટ્રિકલ", 85.0, 55.0, 50.0, "નંગ (Pcs)", 10.0),
                tpl("hdw_3", "પીવીસી ઇન્સ્યુલેશન ટેપ", "PVC Tape", "ઈલેક્ટ્રિકલ", 15.0, 8.0, 80.0, "નંગ (Pcs)", 15.0),
                tpl("hdw_4", "એશિયન પેઇન્ટ્સ 1 લિટર", "Asian Paints 1L", "પેઇન્ટ્સ", 250.0, 190.0, 15.0, "ડબ્બો (Tin)", 3.0),
                tpl("hdw_5", "સ્ક્રુ / ખીલી બોક્સ (Screws)", "Screws & Nails", "હાર્ડવેર", 100.0, 70.0, 40.0, "કિલો (kg)", 8.0),
                tpl("hdw_6", "મોડ્યુલર સ્વિચ & સોકેટ", "Modular Switch", "ઈલેક્ટ્રિકલ", 65.0, 40.0, 45.0, "નંગ (Pcs)", 10.0),
                tpl("hdw_7", "1.5 Sq mm વાયર રોલ 90m", "1.5mm Wire Roll 90m", "ઈલેક્ટ્રિકલ", 850.0, 680.0, 10.0, "રોલ (Roll)", 2.0),
                tpl("hdw_8", "વોટરટેપ બ્રાસ નળ (Tap)", "Brass Water Tap", "પ્લમ્બિંગ", 180.0, 120.0, 20.0, "નંગ (Pcs)", 4.0),
                tpl("hdw_9", "સ્ટીલ હેમર / હથોડી", "Steel Hammer", "ટૂલ્સ", 220.0, 150.0, 12.0, "નંગ (Pcs)", 2.0),
                tpl("hdw_10", "પીવીસી પાઇપ 10 ફૂટ (Pipe)", "PVC Pipe 10ft", "પ્લમ્બિંગ", 120.0, 85.0, 25.0, "નંગ (Pcs)", 5.0),
                tpl("hdw_11", "એમ-સીલ પેકેટ (M-Seal 100g)", "M-Seal 100g", "પ્લમ્બિંગ", 20.0, 14.0, 50.0, "પેકેટ (Pkt)", 10.0),
                tpl("hdw_12", "વોટરપ્રૂફિંગ કેમિકલ 1 લિટર", "Waterproofing Chemical 1L", "બિલ્ડિંગ મટીરીયલ", 210.0, 160.0, 15.0, "લિટર (Ltr)", 3.0)
            )
            c.contains("મેડિકલ") || c.contains("ફાર્મસી") || c.contains("દવા") || c.contains("medical") || c.contains("pharmacy") -> listOf(
                tpl("med_1", "ડોલો 650 ટેબ્લેટ (Dolo 650)", "Dolo 650 Tablet", "દવાઓ", 32.0, 25.0, 50.0, "પત્તું (Strip)", 10.0),
                tpl("med_2", "પેરાસીટામોલ 500mg", "Paracetamol 500mg", "દવાઓ", 18.0, 12.0, 40.0, "પત્તું (Strip)", 8.0),
                tpl("med_3", "કફ સીરપ 100ml (Cough Syrup)", "Cough Syrup 100ml", "સીરપ", 85.0, 65.0, 20.0, "બોટલ (Bottle)", 5.0),
                tpl("med_4", "હેન્ડીપ્લાસ્ટ બેન્ડેજ પટ્ટી", "Hansaplast Bandage", "ફર્સ્ટ એઇડ", 35.0, 25.0, 35.0, "પેકેટ (Pkt)", 6.0),
                tpl("med_5", "ડેટોલ એન્ટીસેપ્ટિક 100ml", "Dettol Liquid 100ml", "ફર્સ્ટ એઇડ", 45.0, 38.0, 25.0, "બોટલ (Bottle)", 5.0),
                tpl("med_6", "વોલિની પેઇન સ્પ્રે (Volini)", "Volini Pain Spray", "પેઇન રિલીફ", 135.0, 110.0, 15.0, "બોટલ (Bottle)", 3.0),
                tpl("med_7", "ડાઈજીન એન્ટાસિડ સીરપ", "Digene Antacid Syrup", "સીરપ", 95.0, 75.0, 20.0, "બોટલ (Bottle)", 4.0),
                tpl("med_8", "ORS ઇલેક્ટ્રોલાઇટ પાઉચ", "ORS Electrolyte", "હેલ્થ", 22.0, 16.0, 60.0, "પાઉચ (Pouch)", 12.0),
                tpl("med_9", "કપાસ રૂ રોલ 100g (Cotton)", "Cotton Roll 100g", "ફર્સ્ટ એઇડ", 50.0, 35.0, 20.0, "રોલ (Roll)", 4.0),
                tpl("med_10", "ડિજિટલ થર્મોમીટર", "Digital Thermometer", "ડિવાઇસ", 150.0, 100.0, 12.0, "નંગ (Pcs)", 2.0),
                tpl("med_11", "હેન્ડ સેનિટાઈઝર 100ml", "Hand Sanitizer 100ml", "હાઈજીન", 40.0, 25.0, 30.0, "બોટલ (Bottle)", 5.0),
                tpl("med_12", "લિમ્સી વિટામિન C 500mg", "Limcee Vitamin C 500mg", "વિટામિન્સ", 28.0, 19.0, 40.0, "પત્તું (Strip)", 8.0)
            )
            c.contains("જૂતાં") || c.contains("ચપ્પલ") || c.contains("footwear") || c.contains("shoe") -> listOf(
                tpl("ftw_1", "મેન્સ સ્પોર્ટ્સ શૂઝ", "Mens Sports Shoes", "મેન્સ ફૂટવેર", 799.0, 480.0, 20.0, "જોડી (Pair)", 4.0),
                tpl("ftw_2", "કેઝ્યુઅલ લેધર ચપ્પલ", "Leather Chappal", "મેન્સ ફૂટવેર", 399.0, 240.0, 30.0, "જોડી (Pair)", 5.0),
                tpl("ftw_3", "લેડીઝ ફેશન સેન્ડલ", "Ladies Sandal", "લેડીઝ ફૂટવેર", 499.0, 290.0, 25.0, "જોડી (Pair)", 5.0),
                tpl("ftw_4", "કિડ્સ સ્કૂલ શૂઝ", "Kids School Shoes", "કિડ્સ ફૂટવેર", 349.0, 210.0, 25.0, "જોડી (Pair)", 5.0),
                tpl("ftw_5", "વોટરપ્રૂફ સ્લિપર (Slipper)", "Waterproof Slipper", "સ્લિપર & મોજાં", 199.0, 110.0, 40.0, "જોડી (Pair)", 8.0),
                tpl("ftw_6", "કોટન મોજાં પેક (Socks)", "Cotton Socks", "સ્લિપર & મોજાં", 99.0, 50.0, 50.0, "જોડી (Pair)", 10.0)
            )
            c.contains("કોસ્મેટિક્સ") || c.contains("cosmetic") || c.contains("beauty") -> listOf(
                tpl("cos_1", "ફેસ વોશ 100ml (Face Wash)", "Face Wash 100ml", "સ્કિન કેર", 149.0, 105.0, 30.0, "ટ્યુબ (Tube)", 6.0),
                tpl("cos_2", "મોઈશ્ચરાઈઝિંગ ક્રીમ 50g", "Moisturizer Cream 50g", "સ્કિન કેર", 199.0, 140.0, 25.0, "ડબ્બી (Box)", 5.0),
                tpl("cos_3", "હર્બલ હેર ઓઈલ 200ml", "Herbal Hair Oil 200ml", "હેર કેર", 160.0, 115.0, 30.0, "બોટલ (Bottle)", 6.0),
                tpl("cos_4", "મેટ લિપસ્ટિક શેડ", "Matte Lipstick", "મેકઅપ", 249.0, 150.0, 20.0, "નંગ (Pcs)", 4.0),
                tpl("cos_5", "બોડી પરફ્યુમ સ્પ્રે 150ml", "Body Perfume Spray 150ml", "પરફ્યુમ", 225.0, 150.0, 25.0, "બોટલ (Bottle)", 5.0),
                tpl("cos_6", "કાજલ & આઈલાઈનર સેટ", "Kajal Eyeliner", "મેકઅપ", 180.0, 110.0, 25.0, "નંગ (Pcs)", 5.0)
            )
            c.contains("હોટેલ") || c.contains("રેસ્ટોરન્ટ") || c.contains("કાફે") || c.contains("નાસ્તો") || c.contains("મીઠાઈ") || c.contains("sweet") || c.contains("snack") || c.contains("hotel") || c.contains("restaurant") || c.contains("food") -> listOf(
                tpl("swt_1", "સ્પેશિયલ મસાલા ચા", "Special Masala Tea", "પીણાં", 12.0, 5.0, 200.0, "કપ (Cup)", 30.0),
                tpl("swt_2", "ગરમ આલૂ સમોસા", "Hot Aloo Samosa", "નાસ્તો", 25.0, 10.0, 50.0, "પ્લેટ (Plate)", 10.0),
                tpl("swt_3", "મસ્કા બન (Bun Maska)", "Bun Maska", "નાસ્તો", 30.0, 14.0, 40.0, "પ્લેટ (Plate)", 8.0),
                tpl("swt_4", "ચીઝ મસાલા સેન્ડવિચ", "Cheese Sandwich", "સેન્ડવિચ", 70.0, 35.0, 30.0, "પ્લેટ (Plate)", 6.0),
                tpl("swt_5", "મસાલા છાશ ગ્લાસ", "Masala Chhachh", "પીણાં", 15.0, 6.0, 60.0, "ગ્લાસ (Glass)", 12.0),
                tpl("swt_6", "ગરમ પૌંઆ બટાકા પ્લેટ", "Poha Batata", "નાસ્તો", 30.0, 12.0, 40.0, "પ્લેટ (Plate)", 8.0),
                tpl("swt_7", "નાયલોન ખમણ ઢોકળા 250g", "Khaman Dhokla 250g", "નાસ્તો", 50.0, 25.0, 30.0, "પ્લેટ (Plate)", 5.0),
                tpl("swt_8", "ગરમ કેસર જલેબી 250g", "Hot Jalebi 250g", "મીઠાઈ", 75.0, 40.0, 20.0, "કિલો (kg)", 4.0),
                tpl("swt_9", "કાજુ કતરી બોક્સ 250g", "Kaju Katli 250g", "મીઠાઈ", 240.0, 175.0, 20.0, "બોક્સ (Box)", 4.0),
                tpl("swt_10", "મોહનથાળ / મગસ 250g", "Mohanthal Sweet 250g", "મીઠાઈ", 140.0, 95.0, 25.0, "પેકેટ (Pkt)", 5.0),
                tpl("swt_11", "રતલામી સેવ / ગાંઠિયા 250g", "Ganthiya Namkeen 250g", "નાસ્તો", 70.0, 45.0, 35.0, "પેકેટ (Pkt)", 6.0),
                tpl("swt_12", "શુદ્ધ ઘી ના પેંડા 250g", "Pure Ghee Peda 250g", "મીઠાઈ", 130.0, 90.0, 25.0, "પેકેટ (Pkt)", 5.0)
            )
            c.contains("મોબાઇલ") || c.contains("મોબાઈલ") || c.contains("mobile") -> listOf(
                tpl("mob_1", "ફાસ્ટ ટાઈપ-C કેબલ (Type-C)", "Type-C Fast Cable", "મોબાઇલ એસેસરીઝ", 120.0, 45.0, 30.0, "નંગ (Pcs)", 6.0),
                tpl("mob_2", "20W ફાસ્ટ ચાર્જર (Adapter)", "20W Fast Charger", "મોબાઇલ એસેસરીઝ", 299.0, 140.0, 20.0, "નંગ (Pcs)", 4.0),
                tpl("mob_3", "પ્રીમિયમ ટેમ્પર્ડ ગ્લાસ 11D", "Tempered Glass 11D", "પ્રોટેક્શન", 99.0, 25.0, 60.0, "નંગ (Pcs)", 10.0),
                tpl("mob_4", "બ્લુટૂથ નેકબેન્ડ (Neckband)", "Bluetooth Neckband", "મોબાઇલ ઓડિયો", 599.0, 280.0, 15.0, "નંગ (Pcs)", 3.0),
                tpl("mob_5", "10000mAh ફાસ્ટ પાવરબેંક", "10000mAh Powerbank", "મોબાઇલ એસેસરીઝ", 899.0, 520.0, 10.0, "નંગ (Pcs)", 2.0),
                tpl("mob_6", "વાયર્ડ ઈયરફોન 3.5mm", "Wired Earphones 3.5mm", "મોબાઇલ ઓડિયો", 149.0, 60.0, 25.0, "નંગ (Pcs)", 5.0),
                tpl("mob_7", "મોબાઈલ સિલિકોન બેક કવર", "Mobile Back Cover", "પ્રોટેક્શન", 120.0, 40.0, 40.0, "નંગ (Pcs)", 8.0),
                tpl("mob_8", "OTG એડેપ્ટર (Type-C to USB)", "OTG Adapter", "કનેક્ટર્સ", 60.0, 20.0, 30.0, "નંગ (Pcs)", 6.0),
                tpl("mob_9", "કાર મોબાઈલ હોલ્ડર સ્ટેન્ડ", "Car Mobile Holder", "મોબાઇલ એસેસરીઝ", 250.0, 120.0, 15.0, "નંગ (Pcs)", 3.0),
                tpl("mob_10", "વાયરલેસ બ્લુટૂથ સ્પીકર", "Bluetooth Speaker", "મોબાઇલ ઓડિયો", 699.0, 380.0, 10.0, "નંગ (Pcs)", 2.0),
                tpl("mob_11", "32GB મેમરી કાર્ડ (MicroSD)", "32GB Memory Card", "સ્ટોરેજ", 350.0, 220.0, 15.0, "નંગ (Pcs)", 3.0),
                tpl("mob_12", "સ્માર્ટવોચ સિલિકોન સ્ટ્રેપ", "Smartwatch Strap", "મોબાઇલ એસેસરીઝ", 199.0, 80.0, 20.0, "નંગ (Pcs)", 4.0)
            )
            c.contains("જનરલ") || c.contains("general") -> listOf(
                tpl("gen_1", "કોલગેટ ટૂથપેસ્ટ 100g (Colgate)", "Colgate Toothpaste 100g", "પર્સનલ કેર", 62.0, 50.0, 35.0, "પેકેટ (Pkt)", 6.0),
                tpl("gen_2", "ડવ / લક્સ બાથ સોપ (Bath Soap)", "Bath Soap Bar", "પર્સનલ કેર", 38.0, 30.0, 50.0, "નંગ (Pcs)", 10.0),
                tpl("gen_3", "સર્ફ એક્સેલ ડિટર્જન્ટ 1kg", "Detergent Powder 1kg", "હોમ ક્લીનિંગ", 135.0, 112.0, 25.0, "પેકેટ (Pkt)", 5.0),
                tpl("gen_4", "વિમ ડિશવોશ બાર (Vim Bar)", "Vim Dishwash Bar", "હોમ ક્લીનિંગ", 20.0, 16.0, 60.0, "નંગ (Pcs)", 10.0),
                tpl("gen_5", "પાર્લે-જી / બિસ્કિટ પેકેટ", "Glucose Biscuits Pack", "દૈનિક વપરાશ", 10.0, 8.5, 80.0, "પેકેટ (Pkt)", 15.0),
                tpl("gen_6", "ડ્યુરાસેલ AA બેટરી પેર", "AA Battery Pair", "દૈનિક વપરાશ", 40.0, 28.0, 30.0, "જોડી (Pair)", 6.0),
                tpl("gen_7", "ગુડનાઇટ / મોસ્કિટો કોઇલ", "Mosquito Repellent Coil", "હોમ ક્લીનિંગ", 45.0, 35.0, 30.0, "બોક્સ (Box)", 6.0),
                tpl("gen_8", "હેર શેમ્પૂ પાઉચ સ્ટ્રિપ (16 પાઉચ)", "Shampoo Sachet Strip", "પર્સનલ કેર", 32.0, 24.0, 40.0, "પેકેટ (Pkt)", 8.0)
            )
            c.contains("grocery") || c.contains("kirana") || c.contains("કરિયાણું") || c.contains("પ્રોવિઝન") -> listOf(
                tpl("gro_1", "ખાંડ 1kg (Sugar)", "Sugar 1kg", "કરિયાણું", 44.0, 38.0, 50.0, "કિલો (kg)", 10.0),
                tpl("gro_2", "સીંગતેલ 1 લિટર (Oil 1L)", "Groundnut Oil 1L", "તેલ", 165.0, 140.0, 24.0, "લિટર (Ltr)", 5.0),
                tpl("gro_3", "વાઘ બકરી ચા 250g (Tea)", "Wagh Bakri Tea 250g", "કરિયાણું", 150.0, 130.0, 30.0, "પેકેટ (Pkt)", 6.0),
                tpl("gro_4", "ઘઉં નો લોટ 5kg (Flour)", "Wheat Flour 5kg", "કરિયાણું", 40.0, 34.0, 60.0, "કિલો (kg)", 12.0),
                tpl("gro_5", "બાસમતી ચોખા (Basmati Rice)", "Basmati Rice", "કરિયાણું", 95.0, 75.0, 40.0, "કિલો (kg)", 8.0),
                tpl("gro_6", "તુવેર દાળ દેશી (Tuver Dal)", "Tuver Dal", "કઠોળ", 160.0, 130.0, 25.0, "કિલો (kg)", 5.0),
                tpl("gro_7", "ટાટા નમક 1kg (Tata Salt)", "Tata Salt 1kg", "કરિયાણું", 28.0, 24.0, 40.0, "પેકેટ (Pkt)", 8.0),
                tpl("gro_8", "અમૂલ શુદ્ધ ગાયનું ઘી 500ml", "Amul Cow Ghee 500ml", "ડેરી", 310.0, 280.0, 18.0, "ડબ્બો (Tin)", 4.0),
                tpl("gro_9", "આખું જીરું 100g (Cumin)", "Jeera Seeds 100g", "મસાલા", 65.0, 48.0, 30.0, "પેકેટ (Pkt)", 6.0),
                tpl("gro_10", "હળદર પાવડર 100g (Turmeric)", "Turmeric Powder 100g", "મસાલા", 35.0, 26.0, 35.0, "પેકેટ (Pkt)", 6.0),
                tpl("gro_11", "ચણાનો લોટ / બેસન 500g", "Besan Gram Flour 500g", "કરિયાણું", 55.0, 42.0, 30.0, "પેકેટ (Pkt)", 5.0),
                tpl("gro_12", "મગ દાળ ફોતરાવાળી 500g", "Moong Dal 500g", "કઠોળ", 65.0, 50.0, 25.0, "કિલો (kg)", 5.0)
            )
            else -> {
                val label = categoryName.trim().ifBlank { "Custom Shop" }
                listOf(
                    tpl("cus_1", "$label - સ્ટાન્ડર્ડ આઇટમ 1", "$label Standard Item 1", label, 100.0, 75.0, 25.0, "નંગ (Pcs)", 5.0),
                    tpl("cus_2", "$label - સ્પેશિયલ આઇટમ 2", "$label Special Item 2", label, 250.0, 190.0, 15.0, "નંગ (Pcs)", 3.0),
                    tpl("cus_3", "$label - પ્રીમિયમ પેક 3", "$label Premium Pack 3", label, 500.0, 380.0, 10.0, "પેકેટ (Pkt)", 2.0)
                )
            }
        }
    }

    fun matchesRegisteredShopType(itemShopType: String, registeredShopCategory: String): Boolean {
        val cleanItemShop = itemShopType.trim()
        val cleanRegistered = registeredShopCategory.trim()
        if (cleanItemShop.isBlank() || cleanRegistered.isBlank()) return false
        if (ShopCategoryCatalog.matchesShopTypeIdentifier(cleanItemShop, cleanRegistered)) return true
        val regMatchedDefaults = ShopCategoryCatalog.defaultCategoryNames.filter {
            ShopCategoryCatalog.matchesCategory(cleanRegistered, it) || it.equals(cleanRegistered, ignoreCase = true)
        }
        val otherDefaults = ShopCategoryCatalog.defaultCategoryNames.filterNot { it in regMatchedDefaults }
        if (otherDefaults.any { ShopCategoryCatalog.matchesCategory(cleanItemShop, it) || cleanItemShop.equals(it, ignoreCase = true) }) {
            return false
        }
        return ShopCategoryCatalog.matchesCategory(cleanItemShop, cleanRegistered) ||
            ShopCategoryCatalog.matchesCategory(cleanRegistered, cleanItemShop)
    }

    fun buildShopScopedItemList(
        registeredShopCategory: String,
        customCatalogItems: List<ShopCatalogItem>,
        customSubCategories: List<String> = emptyList(),
        globalCloudCatalogItems: List<ShopCatalogItem> = emptyList()
    ): List<ShopCatalogItem> {
        val cleanRegistered = registeredShopCategory.trim()
        // 1. Built-in default templates (immutable factory defaults: isCustom = false)
        val baseTemplates = templatesForShopCategory(registeredShopCategory)
            .map { it.copy(isCustom = false, shopType = cleanRegistered) }

        // 2. Super Admin uploaded global cloud items strictly matching this shop type (strictly read-only: isCustom = false)
        val scopedGlobal = globalCloudCatalogItems
            .filter { item ->
                item.nameGu.isNotBlank() &&
                    item.shopType.isNotBlank() &&
                    matchesRegisteredShopType(item.shopType, cleanRegistered)
            }
            .map { it.copy(isCustom = false) }
        val protectedGlobalIds = scopedGlobal.map { it.id.trim() }.filter { it.isNotBlank() }.toSet()

        // 3. Merchant's own custom/bulk-imported items strictly scoped to this shop type (isCustom = true)
        val scopedCustom = customCatalogItems
            .filter { item ->
                val idKey = item.id.trim()
                if (idKey.isNotBlank() && idKey in protectedGlobalIds) {
                    false
                } else if (item.shopType.isNotBlank()) {
                    matchesRegisteredShopType(item.shopType, cleanRegistered)
                } else {
                    ShopCategoryCatalog.belongsToRegisteredShop(
                        productCategory = item.category,
                        registeredShopCategory = registeredShopCategory,
                        customSubCategories = customSubCategories
                    )
                }
            }
            .map { it.copy(isCustom = true) }

        val scopedCustomById = scopedCustom
            .filter { it.id.isNotBlank() }
            .associateBy { it.id.trim() }

        val ordered = mutableListOf<ShopCatalogItem>()
        val seenIds = mutableSetOf<String>()

        // Built-in templates (with merchant-private custom override if this merchant explicitly customized it in Item List)
        for (tpl in baseTemplates) {
            val idKey = tpl.id.trim()
            val resolved = if (idKey in protectedGlobalIds) tpl else (scopedCustomById[idKey] ?: tpl)
            if (idKey.isBlank() || seenIds.add(idKey)) {
                ordered.add(resolved)
            }
        }
        // Super Admin uploaded global cloud items (immutable, never shadowed by merchant custom entries)
        for (cloudGlobal in scopedGlobal) {
            val idKey = cloudGlobal.id.trim()
            if (idKey.isBlank() || seenIds.add(idKey)) {
                ordered.add(cloudGlobal)
            }
        }
        // Merchant's own custom & bulk-imported items
        for (custom in scopedCustom) {
            val idKey = custom.id.trim()
            if (idKey.isBlank() || seenIds.add(idKey)) {
                ordered.add(custom)
            }
        }

        val combined = LinkedHashMap<String, ShopCatalogItem>()
        for (item in ordered) {
            val dedupKey = "${item.nameGu.trim().lowercase()}::${item.category.trim().lowercase()}"
            val existing = combined[dedupKey]
            val existingIsProtectedGlobal = existing != null && existing.id.trim() in protectedGlobalIds
            if (!existingIsProtectedGlobal) {
                combined[dedupKey] = item
            }
        }
        return combined.values.toList()
    }

    fun encodeCustomItemsJson(items: List<ShopCatalogItem>): String {
        val arr = org.json.JSONArray()
        for (item in items) {
            if (item.nameGu.isBlank()) continue
            arr.put(
                org.json.JSONObject().apply {
                    put("id", item.id)
                    put("nameGu", item.nameGu)
                    put("nameEn", item.nameEn)
                    put("category", item.category)
                    put("sellPrice", item.sellPrice)
                    put("costPrice", item.costPrice)
                    put("unit", item.unit)
                    put("defaultStock", item.defaultStock)
                    put("minStockAlert", item.minStockAlert)
                    put("isCustom", true)
                    put("gstPercent", item.gstPercent)
                    put("taxIncluded", item.taxIncluded)
                    put("hsnCode", item.hsnCode)
                    put("secondaryUnit", item.secondaryUnit)
                    put("conversionRate", item.conversionRate)
                    put("openingStockDateMillis", item.openingStockDateMillis)
                    put("photoUri", item.photoUri)
                    put("itemCode", item.itemCode)
                    put("barcode", item.barcode)
                    put("description", item.description)
                    put("updatedAt", item.updatedAt)
                    put("shopType", item.shopType)
                }
            )
        }
        return arr.toString()
    }

    fun decodeCustomItemsJson(json: String): List<ShopCatalogItem> {
        if (json.isBlank() || json == "[]") return emptyList()
        return try {
            val arr = org.json.JSONArray(json)
            val result = mutableListOf<ShopCatalogItem>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val nameGu = obj.optString("nameGu", "").trim()
                if (nameGu.isBlank()) continue
                val cat = obj.optString("category", "").trim()
                if (cat.isBlank()) continue
                result.add(
                    ShopCatalogItem(
                        id = obj.optString("id", "custom_${i}_${nameGu.hashCode()}"),
                        nameGu = nameGu,
                        nameEn = obj.optString("nameEn", nameGu).ifBlank { nameGu },
                        category = cat,
                        sellPrice = obj.optDouble("sellPrice", 0.0).coerceAtLeast(0.0),
                        costPrice = obj.optDouble("costPrice", 0.0).coerceAtLeast(0.0),
                        unit = obj.optString("unit", "નંગ (Pcs)").ifBlank { "નંગ (Pcs)" },
                        defaultStock = obj.optDouble("defaultStock", 10.0).coerceAtLeast(0.0),
                        minStockAlert = obj.optDouble("minStockAlert", 5.0).coerceAtLeast(0.0),
                        isCustom = true,
                        gstPercent = obj.optDouble("gstPercent", 0.0).coerceIn(0.0, 100.0),
                        taxIncluded = obj.optBoolean("taxIncluded", true),
                        hsnCode = obj.optString("hsnCode", "").trim(),
                        secondaryUnit = obj.optString("secondaryUnit", "").trim(),
                        conversionRate = obj.optDouble("conversionRate", 1.0).coerceAtLeast(0.0001),
                        openingStockDateMillis = obj.optLong("openingStockDateMillis", 0L),
                        photoUri = obj.optString("photoUri", ""),
                        itemCode = obj.optString("itemCode", "").trim(),
                        barcode = obj.optString("barcode", "").trim(),
                        description = obj.optString("description", "").trim(),
                        updatedAt = obj.optLong("updatedAt", 0L),
                        shopType = obj.optString("shopType", "").trim()
                    )
                )
            }
            result
        } catch (_: Exception) {
            emptyList()
        }
    }
}

