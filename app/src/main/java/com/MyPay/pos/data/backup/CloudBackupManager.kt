package com.MyPay.pos.data.backup

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.MyPay.pos.data.model.CustomerEntity
import com.MyPay.pos.data.model.MerchantProfile
import com.MyPay.pos.data.model.ProductItem
import com.MyPay.pos.data.model.SupplierEntity
import com.MyPay.pos.data.model.TransactionRecord
import com.MyPay.pos.data.repository.PosRepository
import com.MyPay.pos.ui.localization.toEnglishDigits
import com.MyPay.pos.util.safeStartActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class BackupMetadata(
    val timestamp: Long,
    val dateFormatted: String,
    val storeName: String,
    val totalProducts: Int,
    val totalTransactions: Int,
    val totalSales: Double
)

data class RestoreResult(
    val success: Boolean,
    val message: String,
    val productsCount: Int = 0,
    val transactionsCount: Int = 0
)

class CloudBackupManager(
    private val context: Context,
    private val repository: PosRepository
) {
    suspend fun createBackupJson(profile: MerchantProfile): String = withContext(Dispatchers.IO) {
        val root = JSONObject()
        val now = System.currentTimeMillis()
        val dateFormat = SimpleDateFormat("dd-MMM-yyyy HH:mm:ss", Locale.ENGLISH)

        val products = repository.getProductList()
        val transactions = repository.getTransactionList()
        val customers = repository.getCustomerList()
        val suppliers = repository.getSupplierList()

        // 1. Metadata
        val meta = JSONObject()
        meta.put("version", "1.1")
        meta.put("appName", "MyPay POS")
        meta.put("timestamp", now)
        meta.put("backupDate", dateFormat.format(Date(now)).toEnglishDigits())
        meta.put("storeName", profile.storeName)
        meta.put("ownerName", profile.ownerName)
        meta.put("registeredEmail", profile.email)
        meta.put("productCount", products.size)
        meta.put("transactionCount", transactions.size)
        meta.put("customerCount", customers.size)
        meta.put("supplierCount", suppliers.size)
        root.put("metadata", meta)

        // 2. Profile
        val profObj = JSONObject()
        profObj.put("storeName", profile.storeName)
        profObj.put("ownerName", profile.ownerName)
        profObj.put("mobileNumber", profile.mobileNumber)
        profObj.put("email", profile.email)
        profObj.put("upiVpa", profile.upiVpa)
        profObj.put("category", profile.category)
        profObj.put("activePlan", profile.activePlan)
        profObj.put("daysRemaining", profile.daysRemaining)
        profObj.put("isTrialActive", profile.isTrialActive)
        profObj.put("referralCode", profile.referralCode)
        profObj.put("shopAddress", profile.shopAddress)
        profObj.put("gstNumber", profile.gstNumber)
        root.put("merchantProfile", profObj)

        // 3. Products
        val prodArray = JSONArray()
        for (p in products) {
            val pObj = JSONObject()
            pObj.put("id", p.id)
            pObj.put("nameGu", p.nameGu)
            pObj.put("nameEn", p.nameEn)
            pObj.put("category", p.category)
            pObj.put("sellPrice", p.sellPrice)
            pObj.put("costPrice", p.costPrice)
            pObj.put("stock", p.stock)
            pObj.put("unit", p.unit)
            pObj.put("minStockAlert", p.minStockAlert)
            prodArray.put(pObj)
        }
        root.put("products", prodArray)

        // 4. Customers & Suppliers
        val custArray = JSONArray()
        for (c in customers) {
            custArray.put(
                JSONObject().apply {
                    put("id", c.id)
                    put("name", c.name)
                    put("phone", c.phone)
                    put("email", c.email)
                    put("address", c.address)
                    put("gstNumber", c.gstNumber)
                    put("udharBalance", c.udharBalance)
                    put("notes", c.notes)
                    put("isActive", c.isActive)
                    put("updatedAt", c.updatedAt)
                }
            )
        }
        root.put("customers", custArray)

        val supArray = JSONArray()
        for (s in suppliers) {
            supArray.put(
                JSONObject().apply {
                    put("id", s.id)
                    put("name", s.name)
                    put("phone", s.phone)
                    put("email", s.email)
                    put("address", s.address)
                    put("gstNumber", s.gstNumber)
                    put("balanceDue", s.balanceDue)
                    put("notes", s.notes)
                    put("isActive", s.isActive)
                    put("updatedAt", s.updatedAt)
                }
            )
        }
        root.put("suppliers", supArray)

        // 5. Transactions
        val txArray = JSONArray()
        for (t in transactions) {
            val tObj = JSONObject()
            tObj.put("id", t.id)
            tObj.put("customerName", t.customerName)
            tObj.put("upiRef", t.upiRef)
            tObj.put("amount", t.amount)
            tObj.put("type", t.type)
            tObj.put("paymentMode", t.paymentMode)
            tObj.put("timestamp", t.timestamp)
            tObj.put("itemsSummary", t.itemsSummary)
            tObj.put("entryTitle", t.entryTitle)
            tObj.put("discountAmount", t.discountAmount)
            tObj.put("partyId", t.partyId ?: JSONObject.NULL)
            tObj.put("partyType", t.partyType)
            tObj.put("partyPhone", t.partyPhone)
            tObj.put("cloudId", t.cloudId)
            txArray.put(tObj)
        }
        root.put("transactions", txArray)

        root.toString(2)
    }

    suspend fun restoreBackupFromJson(
        jsonString: String,
        onProfileRestored: (MerchantProfile) -> Unit
    ): RestoreResult = withContext(Dispatchers.IO) {
        val root = try {
            JSONObject(jsonString)
        } catch (_: Exception) {
            return@withContext RestoreResult(false, "Invalid backup file format")
        }

        try {
            // 1. Restore Profile
            val pObj = root.optJSONObject("merchantProfile")
            if (pObj != null) {
                val restoredProfile = MerchantProfile(
                    storeName = pObj.optString("storeName", "મારી દુકાન"),
                    ownerName = pObj.optString("ownerName", "વેપારી"),
                    mobileNumber = pObj.optString("mobileNumber", "9876543210"),
                    email = pObj.optString("email", ""),
                    upiVpa = pObj.optString("upiVpa", "store@upi"),
                    category = pObj.optString("category", "કરિયાણું & જનરલ સ્ટોર"),
                    activePlan = pObj.optString("activePlan", "રીસ્ટોર કરેલ પ્રો પ્લાન"),
                    daysRemaining = pObj.optInt("daysRemaining", 30),
                    isTrialActive = pObj.optBoolean("isTrialActive", false),
                    isRegistered = true,
                    shopAddress = pObj.optString("shopAddress", ""),
                    gstNumber = pObj.optString("gstNumber", "")
                )
                withContext(Dispatchers.Main) {
                    onProfileRestored(restoredProfile)
                }
            }

            // 2. Restore Products
            var restoredProductsCount = 0
            val prodArray = root.optJSONArray("products")
            if (prodArray != null) {
                val productList = mutableListOf<ProductItem>()
                for (i in 0 until prodArray.length()) {
                    val itemObj = prodArray.optJSONObject(i) ?: continue
                    val nameGu = itemObj.optString("nameGu", "").trim()
                    if (nameGu.isBlank()) continue
                    productList.add(
                        ProductItem(
                            id = itemObj.optLong("id", 0),
                            nameGu = nameGu,
                            nameEn = itemObj.optString("nameEn", nameGu).ifBlank { nameGu },
                            category = itemObj.optString("category", "સામાન્ય"),
                            sellPrice = itemObj.optDouble("sellPrice", 0.0),
                            costPrice = itemObj.optDouble("costPrice", 0.0),
                            stock = itemObj.optDouble("stock", 0.0),
                            unit = itemObj.optString("unit", "kg"),
                            minStockAlert = itemObj.optDouble("minStockAlert", 5.0)
                        )
                    )
                }
                if (productList.isNotEmpty()) {
                    repository.insertProducts(productList)
                    restoredProductsCount = productList.size
                }
            }

            // 3. Restore Customers & Suppliers before Transactions
            val custArray = root.optJSONArray("customers")
            if (custArray != null) {
                val custList = mutableListOf<CustomerEntity>()
                for (i in 0 until custArray.length()) {
                    val obj = custArray.optJSONObject(i) ?: continue
                    custList.add(
                        CustomerEntity(
                            id = obj.optLong("id", 0),
                            name = obj.optString("name", ""),
                            phone = obj.optString("phone", ""),
                            email = obj.optString("email", ""),
                            address = obj.optString("address", ""),
                            gstNumber = obj.optString("gstNumber", ""),
                            udharBalance = obj.optDouble("udharBalance", 0.0),
                            notes = obj.optString("notes", ""),
                            isActive = obj.optBoolean("isActive", true),
                            updatedAt = obj.optLong("updatedAt", System.currentTimeMillis())
                        )
                    )
                }
                if (custList.isNotEmpty()) {
                    repository.mergePulledCustomers(custList)
                }
            }

            val supArray = root.optJSONArray("suppliers")
            if (supArray != null) {
                val supList = mutableListOf<SupplierEntity>()
                for (i in 0 until supArray.length()) {
                    val obj = supArray.optJSONObject(i) ?: continue
                    supList.add(
                        SupplierEntity(
                            id = obj.optLong("id", 0),
                            name = obj.optString("name", ""),
                            phone = obj.optString("phone", ""),
                            email = obj.optString("email", ""),
                            address = obj.optString("address", ""),
                            gstNumber = obj.optString("gstNumber", ""),
                            balanceDue = obj.optDouble("balanceDue", 0.0),
                            notes = obj.optString("notes", ""),
                            isActive = obj.optBoolean("isActive", true),
                            updatedAt = obj.optLong("updatedAt", System.currentTimeMillis())
                        )
                    )
                }
                if (supList.isNotEmpty()) {
                    repository.mergePulledSuppliers(supList)
                }
            }

            // 4. Restore Transactions
            var restoredTxCount = 0
            val txArray = root.optJSONArray("transactions")
            if (txArray != null) {
                val txList = mutableListOf<TransactionRecord>()
                for (i in 0 until txArray.length()) {
                    val tObj = txArray.optJSONObject(i) ?: continue
                    val txType = tObj.optString("type", "SELL")
                    val defaultTitle = if (txType == "SELL") "વેચાણ આવક" else "માલ ખરીદી"
                    val parsedPartyId = tObj.optLong("partyId", 0L).takeIf { !tObj.isNull("partyId") && it > 0L }
                    txList.add(
                        TransactionRecord(
                            id = tObj.optLong("id", 0),
                            customerName = tObj.optString("customerName", "ગ્રાહક"),
                            upiRef = tObj.optString("upiRef", "UPI" + (100000000000L..999999999999L).random()),
                            amount = tObj.optDouble("amount", 0.0),
                            type = txType,
                            paymentMode = tObj.optString("paymentMode", "UPI"),
                            timestamp = tObj.optLong("timestamp", System.currentTimeMillis()),
                            itemsSummary = tObj.optString("itemsSummary", ""),
                            entryTitle = tObj.optString("entryTitle", defaultTitle).ifBlank { defaultTitle },
                            discountAmount = tObj.optDouble("discountAmount", 0.0).coerceAtLeast(0.0),
                            partyId = parsedPartyId,
                            partyType = tObj.optString("partyType", ""),
                            partyPhone = tObj.optString("partyPhone", ""),
                            cloudId = tObj.optString("cloudId", "")
                        )
                    )
                }
                if (txList.isNotEmpty()) {
                    repository.upsertPulledTransactions(txList)
                    restoredTxCount = txList.size
                }
            }

            RestoreResult(
                success = true,
                message = "Backup restored successfully",
                productsCount = restoredProductsCount,
                transactionsCount = restoredTxCount
            )
        } catch (_: Exception) {
            RestoreResult(false, "Invalid backup file format")
        }
    }

    suspend fun restoreFromJson(
        jsonString: String,
        onProfileRestored: (MerchantProfile) -> Unit
    ): Pair<Int, Int> {
        val result = restoreBackupFromJson(jsonString, onProfileRestored)
        return if (result.success) {
            Pair(result.productsCount, result.transactionsCount)
        } else {
            Pair(0, 0)
        }
    }

    suspend fun writeBackupToUri(uri: Uri, jsonContent: String): Boolean = withContext(Dispatchers.IO) {
        try {
            context.contentResolver.openOutputStream(uri)?.use { outputStream ->
                OutputStreamWriter(outputStream).use { writer ->
                    writer.write(jsonContent)
                    writer.flush()
                }
            }
            true
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    suspend fun readBackupFromUri(uri: Uri): String? = withContext(Dispatchers.IO) {
        try {
            context.contentResolver.openInputStream(uri)?.use { inputStream ->
                BufferedReader(InputStreamReader(inputStream)).use { reader ->
                    val sb = StringBuilder()
                    var line: String? = reader.readLine()
                    while (line != null) {
                        sb.append(line).append("\n")
                        line = reader.readLine()
                    }
                    sb.toString()
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    fun shareBackup(jsonContent: String, storeName: String, email: String = "") {
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            putExtra(Intent.EXTRA_EMAIL, arrayOf(email))
            putExtra(Intent.EXTRA_SUBJECT, "MyPay POS Google Drive બેકઅપ - $storeName ($email)")
            putExtra(Intent.EXTRA_TEXT, jsonContent)
            type = "application/json"
        }
        context.safeStartActivity(
            intent = sendIntent,
            fallbackChooserTitle = "Google Drive ($email) અથવા WhatsApp પર બેકઅપ સાચવો"
        )
    }
}
