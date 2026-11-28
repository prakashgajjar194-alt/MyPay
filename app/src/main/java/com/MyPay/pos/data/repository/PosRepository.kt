package com.MyPay.pos.data.repository

import android.database.sqlite.SQLiteConstraintException
import android.database.sqlite.SQLiteException
import androidx.room.RoomDatabase
import androidx.room.withTransaction
import com.MyPay.pos.bulkimport.BulkImportExecutionResult
import com.MyPay.pos.bulkimport.BulkImportPreviewResult
import com.MyPay.pos.bulkimport.BulkImportValidator
import com.MyPay.pos.bulkimport.InventoryAddReport
import com.MyPay.pos.bulkimport.RowValidationStatus
import com.MyPay.pos.data.db.BatchProductAuditLogDao
import com.MyPay.pos.data.db.BulkImportHistoryDao
import com.MyPay.pos.data.db.CustomerDao
import com.MyPay.pos.data.db.MerchantCatalogDao
import com.MyPay.pos.data.db.OfflineSyncQueueDao
import com.MyPay.pos.data.db.ProductDao
import com.MyPay.pos.data.db.StockMovementDao
import com.MyPay.pos.data.db.SupplierDao
import com.MyPay.pos.data.db.TransactionDao
import com.MyPay.pos.data.db.TransactionDraftDao
import com.MyPay.pos.data.model.BatchProductAuditLogEntity
import com.MyPay.pos.data.model.BulkImportHistoryEntity
import com.MyPay.pos.data.model.CartItem
import com.MyPay.pos.data.model.ContactNormalizer
import com.MyPay.pos.data.model.CustomerEntity
import com.MyPay.pos.data.model.DEFAULT_SCOPE_KEY
import com.MyPay.pos.data.model.DraftAuditActions
import com.MyPay.pos.data.model.DraftCartCodec
import com.MyPay.pos.data.model.LedgerAccountingEngine
import com.MyPay.pos.data.model.MerchantCatalogItemEntity
import com.MyPay.pos.data.model.OfflineSyncQueueItem
import com.MyPay.pos.data.model.ProductItem
import com.MyPay.pos.data.model.ShopCatalogItem
import com.MyPay.pos.data.model.StockMovementEntity
import com.MyPay.pos.data.model.SupplierEntity
import com.MyPay.pos.data.model.TransactionDraftEntity
import com.MyPay.pos.data.model.TransactionRecord
import com.MyPay.pos.security.SecurityUtils
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class ScopeSyncStatus(
    val scopeKey: String = DEFAULT_SCOPE_KEY,
    val unsyncedTransactionsCount: Int = 0,
    val pendingQueueCount: Int = 0,
    val distinctPendingCount: Int = 0,
    val blockedQueueCount: Int = 0
) {
    val allSynced: Boolean
        get() = unsyncedTransactionsCount == 0 && pendingQueueCount == 0
}

data class DirectorySaveResult(
    val customer: CustomerEntity? = null,
    val supplier: SupplierEntity? = null
)

data class StockAdjustmentResult(
    val product: ProductItem? = null,
    val movement: StockMovementEntity? = null
)

data class PurchaseAtomicResult(
    val transaction: TransactionRecord,
    val product: ProductItem? = null,
    val supplier: SupplierEntity? = null,
    val movement: StockMovementEntity? = null
)

data class DailyBookEntryResult(
    val transaction: TransactionRecord,
    val updatedCustomer: CustomerEntity? = null,
    val updatedSupplier: SupplierEntity? = null
)

data class SaleCompletionResult(
    val transaction: TransactionRecord,
    val updatedCustomer: CustomerEntity? = null,
    val stockMovements: List<StockMovementEntity> = emptyList()
)

data class SplitSaleCompletionResult(
    val paidTransaction: TransactionRecord,
    val udharTransaction: TransactionRecord,
    val updatedCustomer: CustomerEntity? = null,
    val stockMovements: List<StockMovementEntity> = emptyList()
)

data class TransactionMutationResult(
    val transaction: TransactionRecord? = null,
    val affectedCustomers: List<CustomerEntity> = emptyList(),
    val affectedSuppliers: List<SupplierEntity> = emptyList()
)

private class DuplicateDraftConversionException(message: String) : IllegalStateException(message)
class DuplicatePartyException(message: String, val fieldType: String = "NAME_OR_PHONE") : IllegalStateException(message)
class InsufficientStockException(message: String) : IllegalStateException(message)
class ProductNotFoundException(message: String) : IllegalStateException(message)

@OptIn(ExperimentalCoroutinesApi::class)
class PosRepository(
    private val productDao: ProductDao,
    private val transactionDao: TransactionDao,
    private val customerDao: CustomerDao? = null,
    private val supplierDao: SupplierDao? = null,
    private val stockMovementDao: StockMovementDao? = null,
    private val offlineSyncQueueDao: OfflineSyncQueueDao? = null,
    private val transactionDraftDao: TransactionDraftDao? = null,
    private val database: RoomDatabase? = null,
    private val merchantCatalogDao: MerchantCatalogDao? = null,
    private val bulkImportHistoryDao: BulkImportHistoryDao? = null,
    private val batchProductAuditLogDao: BatchProductAuditLogDao? = null
) {
    private val _activeScopeKey = MutableStateFlow(DEFAULT_SCOPE_KEY)
    val activeScopeKey: StateFlow<String> = _activeScopeKey.asStateFlow()
    private val draftMutationMutex = Mutex()
    private val partyMutationMutex = Mutex()

    val merchantCatalogItems: Flow<List<ShopCatalogItem>> = _activeScopeKey.flatMapLatest { scope ->
        merchantCatalogDao?.observeCatalogByScope(scope)?.map { list ->
            list.map { it.toShopCatalogItem() }
        } ?: flowOf(emptyList())
    }

    val bulkImportHistory: Flow<List<BulkImportHistoryEntity>> = _activeScopeKey.flatMapLatest { scope ->
        bulkImportHistoryDao?.observeHistoryByScope(scope) ?: flowOf(emptyList())
    }

    val batchProductAuditLogs: Flow<List<BatchProductAuditLogEntity>> = _activeScopeKey.flatMapLatest { scope ->
        batchProductAuditLogDao?.observeAuditLogsByScope(scope) ?: flowOf(emptyList())
    }

    @Volatile
    internal var simulateNextDraftSaveError: String? = null

    @Volatile
    internal var simulateNextBulkImportError: String? = null

    @Volatile
    internal var onAfterTransactionInsertHook: (() -> Unit)? = null

    @Volatile
    internal var lastConversionErrorCode: String? = null

    var onDraftAuditEvent: ((action: String, status: String, targetId: String, scopeKey: String, detail: String) -> Unit)? = null

    private fun emitDraftAudit(
        action: String,
        status: String,
        targetId: String,
        scopeKey: String,
        detail: String = ""
    ) {
        val safeTarget = SecurityUtils.redactForLog(targetId)
        val safeDetail = SecurityUtils.redactForLog(detail)
        onDraftAuditEvent?.invoke(action, status, safeTarget, scopeKey, safeDetail)
    }

    private suspend fun <T> runAtomicDbTransaction(block: suspend () -> T): T {
        val db = database
        return if (db != null) {
            db.withTransaction { block() }
        } else {
            block()
        }
    }

    fun currentScopeKey(): String = _activeScopeKey.value

    fun setActiveScope(scopeKey: String) {
        val normalized = scopeKey.trim().ifBlank { DEFAULT_SCOPE_KEY }
        if (_activeScopeKey.value != normalized) {
            _activeScopeKey.value = normalized
        }
    }

    val allProducts: Flow<List<ProductItem>> = _activeScopeKey.flatMapLatest { scope ->
        productDao.getProductsByScope(scope)
    }

    val allTransactions: Flow<List<TransactionRecord>> = _activeScopeKey.flatMapLatest { scope ->
        transactionDao.getTransactionsByScope(scope)
    }

    val totalSales: Flow<Double?> = _activeScopeKey.flatMapLatest { scope ->
        transactionDao.getTotalSalesByScope(scope)
    }

    val totalPurchases: Flow<Double?> = _activeScopeKey.flatMapLatest { scope ->
        transactionDao.getTotalPurchasesByScope(scope)
    }

    val transactionCount: Flow<Int> = _activeScopeKey.flatMapLatest { scope ->
        transactionDao.getTransactionCountByScope(scope)
    }

    val lowStockProducts: Flow<List<ProductItem>> = _activeScopeKey.flatMapLatest { scope ->
        productDao.getLowStockProductsByScope(scope)
    }

    val allCustomers: Flow<List<CustomerEntity>> = _activeScopeKey.flatMapLatest { scope ->
        customerDao?.getCustomersByScope(scope) ?: flowOf(emptyList())
    }

    val allSuppliers: Flow<List<SupplierEntity>> = _activeScopeKey.flatMapLatest { scope ->
        supplierDao?.getSuppliersByScope(scope) ?: flowOf(emptyList())
    }

    val stockMovements: Flow<List<StockMovementEntity>> = _activeScopeKey.flatMapLatest { scope ->
        stockMovementDao?.getStockMovementsByScope(scope) ?: flowOf(emptyList())
    }

    val activeDrafts: Flow<List<TransactionDraftEntity>> = _activeScopeKey.flatMapLatest { scope ->
        transactionDraftDao?.observeActiveDraftsByScope(scope) ?: flowOf(emptyList())
    }

    val unsyncedTransactions: Flow<List<TransactionRecord>> = allTransactions.map { list ->
        list.filter { !it.isSynced }
    }

    val syncedTransactions: Flow<List<TransactionRecord>> = _activeScopeKey.flatMapLatest { scope ->
        transactionDao.getSyncedTransactionsByScope(scope)
    }

    suspend fun getProductList(): List<ProductItem> =
        productDao.getProductListByScope(_activeScopeKey.value)

    suspend fun getTransactionList(): List<TransactionRecord> =
        transactionDao.getTransactionListByScope(_activeScopeKey.value)

    suspend fun getCustomerList(): List<CustomerEntity> =
        customerDao?.getCustomerListByScope(_activeScopeKey.value) ?: emptyList()

    suspend fun getSupplierList(): List<SupplierEntity> =
        supplierDao?.getSupplierListByScope(_activeScopeKey.value) ?: emptyList()

    suspend fun getStockMovementList(): List<StockMovementEntity> =
        stockMovementDao?.getStockMovementListByScope(_activeScopeKey.value) ?: emptyList()

    suspend fun insertProducts(products: List<ProductItem>) {
        val scope = _activeScopeKey.value
        val sanitized = mutableListOf<ProductItem>()
        for (p in products) {
            val safeId = if (p.id > 0L && productDao.countOtherScopeById(p.id, scope) > 0) 0L else p.id
            sanitized.add(p.copy(id = safeId, merchantScopeKey = scope))
        }
        productDao.insertProducts(sanitized)
    }

    suspend fun insertTransactions(transactions: List<TransactionRecord>) {
        val scope = _activeScopeKey.value
        val sanitized = mutableListOf<TransactionRecord>()
        for (tx in transactions) {
            val safeId = if (tx.id > 0L && transactionDao.countOtherScopeById(tx.id, scope) > 0) 0L else tx.id
            sanitized.add(tx.copy(id = safeId, merchantScopeKey = scope))
        }
        transactionDao.insertTransactions(sanitized)
    }

    private fun buildUniqueCloudId(scope: String, ref: String, timestamp: Long): String {
        val merchantId = scope.substringAfter("::", "").trim()
        return if (merchantId.isNotBlank() && scope != DEFAULT_SCOPE_KEY && scope.contains("::")) {
            "${merchantId}_TX_${ref}_$timestamp"
        } else {
            ""
        }
    }

    suspend fun getProductById(id: Long): ProductItem? =
        productDao.getProductById(id, _activeScopeKey.value)

    suspend fun insertProduct(product: ProductItem): Long {
        val scope = _activeScopeKey.value
        val safeId = if (product.id > 0L && productDao.countOtherScopeById(product.id, scope) > 0) 0L else product.id
        return productDao.insertProduct(product.copy(id = safeId, merchantScopeKey = scope))
    }

    suspend fun updateProduct(product: ProductItem) {
        val scope = _activeScopeKey.value
        productDao.updateProductByScope(
            id = product.id,
            scopeKey = scope,
            nameGu = product.nameGu,
            nameEn = product.nameEn,
            category = product.category,
            sellPrice = product.sellPrice,
            costPrice = product.costPrice,
            stock = product.stock,
            unit = product.unit,
            minStockAlert = product.minStockAlert
        )
    }

    suspend fun deleteProduct(product: ProductItem) =
        productDao.deleteProduct(product.id, _activeScopeKey.value)

    suspend fun deleteInventoryItem(
        product: ProductItem,
        scopeKey: String = _activeScopeKey.value
    ): Int = runAtomicDbTransaction {
        val targetScope = scopeKey.trim().ifBlank { _activeScopeKey.value }
        productDao.deleteProductById(product.id, targetScope)
    }

    suspend fun adjustStock(productId: Long, delta: Double, notes: String = "Manual stock adjustment") {
        adjustStockAtomic(productId, delta, notes)
    }

    suspend fun adjustStockAtomic(
        productId: Long,
        delta: Double,
        notes: String = "Manual stock adjustment"
    ): StockAdjustmentResult? = runAtomicDbTransaction {
        val scope = _activeScopeKey.value
        val existing = productDao.getProductById(productId, scope) ?: return@runAtomicDbTransaction null
        if (delta >= 0) {
            if (delta > 0) productDao.incrementStock(productId, delta, scope)
        } else {
            val updated = productDao.decrementStock(productId, -delta, scope)
            if (updated == 0) return@runAtomicDbTransaction null
        }
        val movement = if (delta != 0.0 && stockMovementDao != null) {
            val rawMovement = StockMovementEntity(
                merchantScopeKey = scope,
                productId = productId,
                productName = existing.nameGu,
                movementType = "ADJUSTMENT",
                quantity = kotlin.math.abs(delta),
                unitCost = existing.costPrice,
                referenceId = "ADJ-${System.currentTimeMillis()}",
                notes = "$notes (${if (delta > 0) "+" else "-"}${kotlin.math.abs(delta)})"
            )
            val movId = stockMovementDao.insertStockMovement(rawMovement)
            rawMovement.copy(id = movId)
        } else null
        val freshProduct = productDao.getProductById(productId, scope) ?: existing
        StockAdjustmentResult(product = freshProduct, movement = movement)
    }

    suspend fun insertTransaction(record: TransactionRecord): Long {
        val scope = _activeScopeKey.value
        val safeId = if (record.id > 0L && transactionDao.countOtherScopeById(record.id, scope) > 0) 0L else record.id
        return transactionDao.insertTransaction(record.copy(id = safeId, merchantScopeKey = scope))
    }

    suspend fun markTransactionSynced(localId: Long, cloudId: String, scopeKey: String = _activeScopeKey.value) {
        if (localId <= 0L) return
        transactionDao.markTransactionSynced(localId, cloudId, scopeKey)
    }

    suspend fun getUnsyncedTransactions(scopeKey: String = _activeScopeKey.value): List<TransactionRecord> {
        return transactionDao.getUnsyncedTransactionsByScope(scopeKey)
    }

    suspend fun getScopeSyncStatus(scopeKey: String = _activeScopeKey.value): ScopeSyncStatus {
        val targetScope = scopeKey.trim().ifBlank { DEFAULT_SCOPE_KEY }
        if (targetScope == DEFAULT_SCOPE_KEY || !targetScope.contains("::")) {
            return ScopeSyncStatus(scopeKey = targetScope)
        }
        val unsyncedTxs = transactionDao.getUnsyncedTransactionsByScope(targetScope)
        val allQueue = offlineSyncQueueDao?.getAllByScope(targetScope) ?: emptyList()
        val pendingQueue = allQueue.filter { !it.retryBlocked }
        val blockedCount = allQueue.count { it.retryBlocked }
        val unsyncedTxIds = unsyncedTxs.map { it.id }.toSet()
        val extraQueueOnlyCount = pendingQueue.count { q ->
            !(q.tableName == "transactions" && q.localRecordId > 0L && q.localRecordId in unsyncedTxIds)
        }
        return ScopeSyncStatus(
            scopeKey = targetScope,
            unsyncedTransactionsCount = unsyncedTxs.size,
            pendingQueueCount = pendingQueue.size,
            distinctPendingCount = unsyncedTxs.size + extraQueueOnlyCount,
            blockedQueueCount = blockedCount
        )
    }

    private suspend fun resolveCustomerForPulledTx(
        scopeKey: String,
        incoming: TransactionRecord,
        customersInScope: List<CustomerEntity>
    ): CustomerEntity? {
        if (customersInScope.isEmpty()) return null
        val normName = ContactNormalizer.normalizeNameKey(incoming.customerName)
        if (incoming.partyId != null && incoming.partyId > 0L) {
            customersInScope.firstOrNull { local ->
                local.id == incoming.partyId && (
                    ContactNormalizer.normalizeNameKey(local.name) == normName ||
                        ContactNormalizer.phonesMatch(local.phone, incoming.partyPhone)
                    )
            }?.let { return it }
        }
        if (incoming.partyPhone.isNotBlank()) {
            customersInScope.firstOrNull { ContactNormalizer.phonesMatch(it.phone, incoming.partyPhone) }?.let { return it }
        }
        if (normName.isNotBlank()) {
            customersInScope.firstOrNull { ContactNormalizer.normalizeNameKey(it.name) == normName }?.let { return it }
        }
        return null
    }

    private suspend fun resolveSupplierForPulledTx(
        scopeKey: String,
        incoming: TransactionRecord,
        suppliersInScope: List<SupplierEntity>
    ): SupplierEntity? {
        if (suppliersInScope.isEmpty()) return null
        val normName = ContactNormalizer.normalizeNameKey(incoming.customerName)
        if (incoming.partyId != null && incoming.partyId > 0L) {
            suppliersInScope.firstOrNull { local ->
                local.id == incoming.partyId && (
                    ContactNormalizer.normalizeNameKey(local.name) == normName ||
                        ContactNormalizer.phonesMatch(local.phone, incoming.partyPhone)
                    )
            }?.let { return it }
        }
        if (incoming.partyPhone.isNotBlank()) {
            suppliersInScope.firstOrNull { ContactNormalizer.phonesMatch(it.phone, incoming.partyPhone) }?.let { return it }
        }
        if (normName.isNotBlank()) {
            suppliersInScope.firstOrNull { ContactNormalizer.normalizeNameKey(it.name) == normName }?.let { return it }
        }
        return null
    }

    suspend fun upsertPulledTransactions(
        pulled: List<TransactionRecord>,
        scopeKey: String = _activeScopeKey.value
    ) = runAtomicDbTransaction {
        if (pulled.isEmpty()) return@runAtomicDbTransaction
        val existingInScope = transactionDao.getTransactionListByScope(scopeKey)
        val existingIdsInScope = existingInScope.map { it.id }.toSet()
        val customersInScope = customerDao?.getCustomerListByScope(scopeKey).orEmpty()
        val suppliersInScope = supplierDao?.getSupplierListByScope(scopeKey).orEmpty()
        val toInsert = mutableListOf<TransactionRecord>()
        for (incoming in pulled) {
            val match = existingInScope.firstOrNull { local ->
                (incoming.cloudId.isNotBlank() && local.cloudId == incoming.cloudId) ||
                    (!incoming.sourceDraftUuid.isNullOrBlank() && local.sourceDraftUuid == incoming.sourceDraftUuid) ||
                    (incoming.upiRef.isNotBlank() && local.upiRef == incoming.upiRef && local.timestamp == incoming.timestamp) ||
                    (incoming.cloudId.isBlank() && local.cloudId.isBlank() && incoming.id > 0L && local.id == incoming.id)
            }
            val resolvedPartyPair: Pair<Long?, String> = when (incoming.partyType.uppercase()) {
                "CUSTOMER" -> resolveCustomerForPulledTx(scopeKey, incoming, customersInScope)?.let { it.id to "CUSTOMER" }
                    ?: (incoming.partyId to "CUSTOMER")
                "SUPPLIER" -> resolveSupplierForPulledTx(scopeKey, incoming, suppliersInScope)?.let { it.id to "SUPPLIER" }
                    ?: (incoming.partyId to "SUPPLIER")
                else -> incoming.partyId to incoming.partyType
            }
            if (match != null) {
                // Keep local unsynced mutations intact; refresh synced records in place under existing PK
                val hasPendingQueue = (offlineSyncQueueDao?.countPendingForRecord(scopeKey, "transactions", match.id) ?: 0) > 0
                if (match.isSynced && !hasPendingQueue) {
                    toInsert.add(
                        incoming.copy(
                            id = match.id,
                            merchantScopeKey = scopeKey,
                            isSynced = true,
                            cloudId = incoming.cloudId.ifBlank { match.cloudId },
                            partyId = resolvedPartyPair.first ?: match.partyId,
                            partyType = resolvedPartyPair.second.ifBlank { match.partyType },
                            partyPhone = incoming.partyPhone.ifBlank { match.partyPhone },
                            discountAmount = if (incoming.discountAmount > 0.0) incoming.discountAmount else match.discountAmount,
                            sourceDraftUuid = incoming.sourceDraftUuid ?: match.sourceDraftUuid
                        )
                    )
                }
            } else {
                val safeId = if (
                    incoming.id > 0L &&
                    incoming.id !in existingIdsInScope &&
                    transactionDao.countOtherScopeById(incoming.id, scopeKey) == 0
                ) {
                    incoming.id
                } else {
                    0L // Allocate fresh Room PK so another tenant/device row is never overwritten
                }
                toInsert.add(
                    incoming.copy(
                        id = safeId,
                        merchantScopeKey = scopeKey,
                        isSynced = true,
                        partyId = resolvedPartyPair.first,
                        partyType = resolvedPartyPair.second
                    )
                )
            }
        }
        if (toInsert.isNotEmpty()) {
            transactionDao.insertTransactions(toInsert)
        }
    }

    suspend fun mergePulledProducts(
        pulled: List<ProductItem>,
        scopeKey: String = _activeScopeKey.value
    ) = runAtomicDbTransaction {
        if (pulled.isEmpty()) return@runAtomicDbTransaction
        val existingInScope = productDao.getProductListByScope(scopeKey)
        val existingIds = existingInScope.map { it.id }.toMutableSet()
        val pendingProductDeletes = offlineSyncQueueDao?.getPendingByScope(scopeKey)
            ?.filter { it.tableName == "products" && it.operationType.equals("DELETE", ignoreCase = true) }
            .orEmpty()
        val pendingDeleteProductIds = pendingProductDeletes
            .mapNotNull { it.localRecordId.takeIf { id -> id > 0L } }
            .toSet()
        val pendingDeleteCatalogIds = pendingProductDeletes
            .mapNotNull { item ->
                runCatching {
                    org.json.JSONObject(item.payloadJson)
                        .optString("catalog_item_id", "")
                        .trim()
                        .takeIf { it.isNotBlank() }
                }.getOrNull()
            }
            .toSet()
        for (incoming in pulled) {
            val incomingNormGu = ContactNormalizer.normalizeNameKey(incoming.nameGu)
            val incomingNormEn = ContactNormalizer.normalizeNameKey(incoming.nameEn)
            val incomingCatalogId = incoming.catalogItemId?.trim().orEmpty()
            if ((incoming.id > 0L && incoming.id in pendingDeleteProductIds) ||
                (incomingCatalogId.isNotBlank() && incomingCatalogId in pendingDeleteCatalogIds)
            ) {
                continue
            }
            val match = existingInScope.firstOrNull { local ->
                val sameCatalogId = incomingCatalogId.isNotBlank() &&
                    !local.catalogItemId.isNullOrBlank() &&
                    local.catalogItemId == incomingCatalogId
                val sameIdAndSameName = incoming.id > 0L && local.id == incoming.id && (
                    ContactNormalizer.normalizeNameKey(local.nameGu) == incomingNormGu ||
                        (incomingNormEn.isNotBlank() && ContactNormalizer.normalizeNameKey(local.nameEn) == incomingNormEn)
                    )
                sameCatalogId ||
                    sameIdAndSameName ||
                    (incomingNormGu.isNotBlank() && ContactNormalizer.normalizeNameKey(local.nameGu) == incomingNormGu) ||
                    (incomingNormEn.isNotBlank() && ContactNormalizer.normalizeNameKey(local.nameEn) == incomingNormEn)
            }
            if (match != null) {
                val hasPending = (offlineSyncQueueDao?.countPendingForRecord(scopeKey, "products", match.id) ?: 0) > 0
                if (!hasPending) {
                    val preservedCatalogId = incoming.catalogItemId?.takeIf { it.isNotBlank() } ?: match.catalogItemId
                    productDao.insertProduct(
                        incoming.copy(
                            id = match.id,
                            merchantScopeKey = scopeKey,
                            catalogItemId = preservedCatalogId
                        )
                    )
                }
            } else {
                val safeId = if (
                    incoming.id > 0L &&
                    incoming.id !in existingIds &&
                    productDao.countOtherScopeById(incoming.id, scopeKey) == 0
                ) {
                    incoming.id
                } else {
                    0L
                }
                val newId = productDao.insertProduct(incoming.copy(id = safeId, merchantScopeKey = scopeKey))
                if (newId > 0L) existingIds.add(newId)
            }
        }
    }

    suspend fun mergePulledCustomers(
        pulled: List<CustomerEntity>,
        scopeKey: String = _activeScopeKey.value
    ) = runAtomicDbTransaction {
        val dao = customerDao ?: return@runAtomicDbTransaction
        if (pulled.isEmpty()) return@runAtomicDbTransaction
        val existingInScope = dao.getCustomerListByScope(scopeKey).toMutableList()
        val usedIds = existingInScope.map { it.id }.toMutableSet()
        for (incoming in pulled) {
            val cleanName = incoming.name.trim()
            if (cleanName.isBlank()) continue
            val normName = ContactNormalizer.normalizeNameKey(cleanName)
            val matchIndex = existingInScope.indexOfFirst { local ->
                (incoming.phone.isNotBlank() && ContactNormalizer.phonesMatch(local.phone, incoming.phone)) ||
                    ContactNormalizer.normalizeNameKey(local.name) == normName
            }
            if (matchIndex >= 0) {
                val local = existingInScope[matchIndex]
                val hasPending = (offlineSyncQueueDao?.countPendingForRecord(scopeKey, "customers", local.id) ?: 0) > 0
                if (!hasPending && incoming.updatedAt >= local.updatedAt) {
                    val merged = incoming.copy(
                        id = local.id,
                        merchantScopeKey = scopeKey,
                        name = cleanName
                    )
                    dao.upsertCustomer(merged)
                    existingInScope[matchIndex] = merged
                }
            } else {
                val safeId = if (
                    incoming.id > 0L &&
                    incoming.id !in usedIds &&
                    dao.countOtherScopeById(incoming.id, scopeKey) == 0
                ) {
                    incoming.id
                } else {
                    0L
                }
                val toInsert = incoming.copy(
                    id = safeId,
                    merchantScopeKey = scopeKey,
                    name = cleanName
                )
                val insertedId = dao.upsertCustomer(toInsert)
                val finalId = if (safeId > 0L) safeId else insertedId
                if (finalId > 0L) {
                    usedIds.add(finalId)
                    existingInScope.add(toInsert.copy(id = finalId))
                }
            }
        }
    }

    suspend fun mergePulledSuppliers(
        pulled: List<SupplierEntity>,
        scopeKey: String = _activeScopeKey.value
    ) = runAtomicDbTransaction {
        val dao = supplierDao ?: return@runAtomicDbTransaction
        if (pulled.isEmpty()) return@runAtomicDbTransaction
        val existingInScope = dao.getSupplierListByScope(scopeKey).toMutableList()
        val usedIds = existingInScope.map { it.id }.toMutableSet()
        for (incoming in pulled) {
            val cleanName = incoming.name.trim()
            if (cleanName.isBlank()) continue
            val normName = ContactNormalizer.normalizeNameKey(cleanName)
            val matchIndex = existingInScope.indexOfFirst { local ->
                (incoming.phone.isNotBlank() && ContactNormalizer.phonesMatch(local.phone, incoming.phone)) ||
                    ContactNormalizer.normalizeNameKey(local.name) == normName
            }
            if (matchIndex >= 0) {
                val local = existingInScope[matchIndex]
                val hasPending = (offlineSyncQueueDao?.countPendingForRecord(scopeKey, "suppliers", local.id) ?: 0) > 0
                if (!hasPending && incoming.updatedAt >= local.updatedAt) {
                    val merged = incoming.copy(
                        id = local.id,
                        merchantScopeKey = scopeKey,
                        name = cleanName
                    )
                    dao.upsertSupplier(merged)
                    existingInScope[matchIndex] = merged
                }
            } else {
                val safeId = if (
                    incoming.id > 0L &&
                    incoming.id !in usedIds &&
                    dao.countOtherScopeById(incoming.id, scopeKey) == 0
                ) {
                    incoming.id
                } else {
                    0L
                }
                val toInsert = incoming.copy(
                    id = safeId,
                    merchantScopeKey = scopeKey,
                    name = cleanName
                )
                val insertedId = dao.upsertSupplier(toInsert)
                val finalId = if (safeId > 0L) safeId else insertedId
                if (finalId > 0L) {
                    usedIds.add(finalId)
                    existingInScope.add(toInsert.copy(id = finalId))
                }
            }
        }
    }

    suspend fun upsertPulledStockMovements(
        pulled: List<StockMovementEntity>,
        scopeKey: String = _activeScopeKey.value
    ) = runAtomicDbTransaction {
        val dao = stockMovementDao ?: return@runAtomicDbTransaction
        if (pulled.isEmpty()) return@runAtomicDbTransaction
        val existingInScope = dao.getStockMovementListByScope(scopeKey)
        val existingIds = existingInScope.map { it.id }.toSet()
        val toInsert = mutableListOf<StockMovementEntity>()
        for (incoming in pulled) {
            val duplicate = existingInScope.firstOrNull { local ->
                (incoming.id > 0L && local.id == incoming.id && local.referenceId == incoming.referenceId) ||
                    (incoming.referenceId.isNotBlank() &&
                        local.referenceId == incoming.referenceId &&
                        local.movementType == incoming.movementType &&
                        local.productId == incoming.productId &&
                        local.createdAt == incoming.createdAt)
            }
            if (duplicate != null) continue
            val safeId = if (
                incoming.id > 0L &&
                incoming.id !in existingIds &&
                dao.countOtherScopeById(incoming.id, scopeKey) == 0
            ) {
                incoming.id
            } else {
                0L
            }
            toInsert.add(incoming.copy(id = safeId, merchantScopeKey = scopeKey))
        }
        if (toInsert.isNotEmpty()) {
            dao.insertStockMovements(toInsert)
        }
    }

    suspend fun deleteAllTransactions() {
        transactionDao.deleteSyncedTransactionsByScope(_activeScopeKey.value)
    }

    private suspend fun findDuplicateCustomerInternal(
        dao: CustomerDao,
        scope: String,
        name: String,
        phone: String,
        excludeId: Long
    ): CustomerEntity? {
        val normName = ContactNormalizer.normalizeNameKey(name)
        val all = dao.getCustomerListByScope(scope)
        return all.firstOrNull { other ->
            other.id != excludeId && (
                (normName.isNotBlank() && ContactNormalizer.normalizeNameKey(other.name) == normName) ||
                    ContactNormalizer.phonesMatch(other.phone, phone)
                )
        }
    }

    private suspend fun findDuplicateSupplierInternal(
        dao: SupplierDao,
        scope: String,
        name: String,
        phone: String,
        excludeId: Long
    ): SupplierEntity? {
        val normName = ContactNormalizer.normalizeNameKey(name)
        val all = dao.getSupplierListByScope(scope)
        return all.firstOrNull { other ->
            other.id != excludeId && (
                (normName.isNotBlank() && ContactNormalizer.normalizeNameKey(other.name) == normName) ||
                    ContactNormalizer.phonesMatch(other.phone, phone)
                )
        }
    }

    suspend fun saveDirectoryContactsAtomic(
        name: String,
        phone: String,
        email: String = "",
        address: String = "",
        gstNumber: String = "",
        notes: String = "",
        saveAsCustomer: Boolean,
        saveAsSupplier: Boolean,
        existingCustomerId: Long? = null,
        existingSupplierId: Long? = null,
        isActive: Boolean = true,
        balance: Double? = null
    ): DirectorySaveResult = partyMutationMutex.withLock {
        val cleanName = name.trim()
        require(cleanName.isNotBlank()) { "Party name required" }
        val cleanPhone = phone.trim()
        val cleanEmail = email.trim()
        val cleanAddress = address.trim()
        val cleanGst = gstNumber.trim().uppercase()
        val cleanNotes = notes.trim()
        val scope = _activeScopeKey.value
        val now = System.currentTimeMillis()

        runAtomicDbTransaction {
            var savedCust: CustomerEntity? = null
            var savedSup: SupplierEntity? = null

            if (saveAsCustomer) {
                val cDao = customerDao ?: error("Customer DAO unavailable")
                val targetCustId = existingCustomerId ?: 0L
                val safeCustId = if (targetCustId > 0L && cDao.countOtherScopeById(targetCustId, scope) == 0) targetCustId else 0L
                val dupCust = findDuplicateCustomerInternal(cDao, scope, cleanName, cleanPhone, safeCustId)
                if (dupCust != null) {
                    val field = if (ContactNormalizer.phonesMatch(dupCust.phone, cleanPhone)) "PHONE" else "NAME"
                    throw DuplicatePartyException("Duplicate customer (${dupCust.name})", field)
                }
                val priorCust = if (safeCustId > 0L) cDao.getCustomerById(safeCustId, scope) else null
                val entity = CustomerEntity(
                    id = safeCustId,
                    merchantScopeKey = scope,
                    name = cleanName,
                    phone = cleanPhone,
                    email = cleanEmail,
                    address = cleanAddress,
                    gstNumber = cleanGst,
                    udharBalance = balance ?: (priorCust?.udharBalance ?: 0.0),
                    notes = cleanNotes,
                    isActive = isActive,
                    updatedAt = now
                )
                val insertedId = cDao.upsertCustomer(entity)
                val finalId = if (safeCustId > 0L) safeCustId else insertedId
                savedCust = entity.copy(id = finalId)
            }

            if (saveAsSupplier) {
                val sDao = supplierDao ?: error("Supplier DAO unavailable")
                val targetSupId = existingSupplierId ?: 0L
                val safeSupId = if (targetSupId > 0L && sDao.countOtherScopeById(targetSupId, scope) == 0) targetSupId else 0L
                val dupSup = findDuplicateSupplierInternal(sDao, scope, cleanName, cleanPhone, safeSupId)
                if (dupSup != null) {
                    val field = if (ContactNormalizer.phonesMatch(dupSup.phone, cleanPhone)) "PHONE" else "NAME"
                    throw DuplicatePartyException("Duplicate supplier (${dupSup.name})", field)
                }
                val priorSup = if (safeSupId > 0L) sDao.getSupplierById(safeSupId, scope) else null
                val entity = SupplierEntity(
                    id = safeSupId,
                    merchantScopeKey = scope,
                    name = cleanName,
                    phone = cleanPhone,
                    email = cleanEmail,
                    address = cleanAddress,
                    gstNumber = cleanGst,
                    balanceDue = balance ?: (priorSup?.balanceDue ?: 0.0),
                    notes = cleanNotes,
                    isActive = isActive,
                    updatedAt = now
                )
                val insertedId = sDao.upsertSupplier(entity)
                val finalId = if (safeSupId > 0L) safeSupId else insertedId
                savedSup = entity.copy(id = finalId)
            }

            DirectorySaveResult(customer = savedCust, supplier = savedSup)
        }
    }

    suspend fun saveDirectoryContactsAtomic(
        customer: CustomerEntity? = null,
        supplier: SupplierEntity? = null,
        rejectDuplicates: Boolean = true
    ): DirectorySaveResult = partyMutationMutex.withLock {
        val scope = _activeScopeKey.value
        val now = System.currentTimeMillis()
        runAtomicDbTransaction {
            var savedCust: CustomerEntity? = null
            var savedSup: SupplierEntity? = null

            if (customer != null) {
                val cDao = customerDao ?: error("Customer DAO unavailable")
                val safeCustId = if (customer.id > 0L && cDao.countOtherScopeById(customer.id, scope) == 0) customer.id else 0L
                val cleanName = customer.name.trim()
                val cleanPhone = customer.phone.trim()
                if (rejectDuplicates) {
                    val dupCust = findDuplicateCustomerInternal(cDao, scope, cleanName, cleanPhone, safeCustId)
                    if (dupCust != null) {
                        val field = if (ContactNormalizer.phonesMatch(dupCust.phone, cleanPhone)) "PHONE" else "NAME"
                        throw DuplicatePartyException("Duplicate customer (${dupCust.name})", field)
                    }
                }
                val entity = customer.copy(
                    id = safeCustId,
                    merchantScopeKey = scope,
                    name = cleanName,
                    phone = cleanPhone,
                    gstNumber = customer.gstNumber.trim().uppercase(),
                    updatedAt = now
                )
                val insertedId = cDao.upsertCustomer(entity)
                val finalId = if (safeCustId > 0L) safeCustId else insertedId
                savedCust = entity.copy(id = finalId)
            }

            if (supplier != null) {
                val sDao = supplierDao ?: error("Supplier DAO unavailable")
                val safeSupId = if (supplier.id > 0L && sDao.countOtherScopeById(supplier.id, scope) == 0) supplier.id else 0L
                val cleanName = supplier.name.trim()
                val cleanPhone = supplier.phone.trim()
                if (rejectDuplicates) {
                    val dupSup = findDuplicateSupplierInternal(sDao, scope, cleanName, cleanPhone, safeSupId)
                    if (dupSup != null) {
                        val field = if (ContactNormalizer.phonesMatch(dupSup.phone, cleanPhone)) "PHONE" else "NAME"
                        throw DuplicatePartyException("Duplicate supplier (${dupSup.name})", field)
                    }
                }
                val entity = supplier.copy(
                    id = safeSupId,
                    merchantScopeKey = scope,
                    name = cleanName,
                    phone = cleanPhone,
                    gstNumber = supplier.gstNumber.trim().uppercase(),
                    updatedAt = now
                )
                val insertedId = sDao.upsertSupplier(entity)
                val finalId = if (safeSupId > 0L) safeSupId else insertedId
                savedSup = entity.copy(id = finalId)
            }

            DirectorySaveResult(customer = savedCust, supplier = savedSup)
        }
    }

    suspend fun upsertCustomer(
        customer: CustomerEntity,
        rejectDuplicates: Boolean = true
    ): Long = partyMutationMutex.withLock {
        val scope = _activeScopeKey.value
        val dao = customerDao ?: return@withLock 0L
        runAtomicDbTransaction {
            val safeId = if (customer.id > 0L && dao.countOtherScopeById(customer.id, scope) > 0) 0L else customer.id
            if (rejectDuplicates) {
                val dup = findDuplicateCustomerInternal(dao, scope, customer.name, customer.phone, safeId)
                if (dup != null) {
                    val field = if (ContactNormalizer.phonesMatch(dup.phone, customer.phone)) "PHONE" else "NAME"
                    throw DuplicatePartyException("Duplicate customer (${dup.name})", field)
                }
            }
            val scoped = customer.copy(
                id = safeId,
                name = customer.name.trim(),
                phone = customer.phone.trim(),
                merchantScopeKey = scope,
                updatedAt = System.currentTimeMillis()
            )
            dao.upsertCustomer(scoped)
        }
    }

    suspend fun insertCustomers(customers: List<CustomerEntity>) {
        val scope = _activeScopeKey.value
        mergePulledCustomers(customers, scope)
    }

    suspend fun deleteCustomer(customerId: Long) {
        customerDao?.deleteCustomer(customerId, _activeScopeKey.value)
    }

    suspend fun upsertSupplier(
        supplier: SupplierEntity,
        rejectDuplicates: Boolean = true
    ): Long = partyMutationMutex.withLock {
        val scope = _activeScopeKey.value
        val dao = supplierDao ?: return@withLock 0L
        runAtomicDbTransaction {
            val safeId = if (supplier.id > 0L && dao.countOtherScopeById(supplier.id, scope) > 0) 0L else supplier.id
            if (rejectDuplicates) {
                val dup = findDuplicateSupplierInternal(dao, scope, supplier.name, supplier.phone, safeId)
                if (dup != null) {
                    val field = if (ContactNormalizer.phonesMatch(dup.phone, supplier.phone)) "PHONE" else "NAME"
                    throw DuplicatePartyException("Duplicate supplier (${dup.name})", field)
                }
            }
            val scoped = supplier.copy(
                id = safeId,
                name = supplier.name.trim(),
                phone = supplier.phone.trim(),
                merchantScopeKey = scope,
                updatedAt = System.currentTimeMillis()
            )
            dao.upsertSupplier(scoped)
        }
    }

    suspend fun insertSuppliers(suppliers: List<SupplierEntity>) {
        val scope = _activeScopeKey.value
        mergePulledSuppliers(suppliers, scope)
    }

    suspend fun findCustomerByName(name: String): CustomerEntity? {
        return customerDao?.findCustomerByName(_activeScopeKey.value, name.trim())
    }

    suspend fun getCustomerById(id: Long): CustomerEntity? {
        return customerDao?.getCustomerById(id, _activeScopeKey.value)
    }

    suspend fun findSupplierByName(name: String): SupplierEntity? {
        return supplierDao?.findSupplierByName(_activeScopeKey.value, name.trim())
    }

    suspend fun getSupplierById(id: Long): SupplierEntity? {
        return supplierDao?.getSupplierById(id, _activeScopeKey.value)
    }

    suspend fun deleteSupplier(supplierId: Long) {
        supplierDao?.deleteSupplier(supplierId, _activeScopeKey.value)
    }

    suspend fun insertStockMovements(movements: List<StockMovementEntity>) {
        val scope = _activeScopeKey.value
        stockMovementDao?.insertStockMovements(movements.map { it.copy(merchantScopeKey = scope) })
    }

    suspend fun insertStockMovement(movement: StockMovementEntity): Long {
        val scope = _activeScopeKey.value
        return stockMovementDao?.insertStockMovement(movement.copy(merchantScopeKey = scope)) ?: 0L
    }

    suspend fun enqueueOfflineSync(item: OfflineSyncQueueItem): Long {
        val scope = item.scopeKey.trim()
        if (scope.isBlank() || scope == DEFAULT_SCOPE_KEY || !scope.contains("::")) return 0L
        if (item.authUid.isBlank() || item.merchantId.isBlank()) return 0L
        if (scope.substringAfter("::", "") != item.merchantId.trim()) return 0L
        val activeScope = _activeScopeKey.value
        if (activeScope != DEFAULT_SCOPE_KEY && activeScope != scope) return 0L
        val dao = offlineSyncQueueDao ?: return 0L
        val existing = if (item.localRecordId > 0L) {
            dao.findPendingDuplicate(scope, item.tableName, item.localRecordId, item.operationType)
        } else null
        return if (existing != null) {
            dao.enqueue(
                item.copy(
                    id = existing.id,
                    retryCount = 0,
                    nextRetryAt = 0L,
                    retryBlocked = false,
                    lastError = "",
                    updatedAt = System.currentTimeMillis()
                )
            )
        } else {
            dao.enqueue(item.copy(updatedAt = System.currentTimeMillis()))
        }
    }

    suspend fun getPendingOfflineQueue(scopeKey: String = _activeScopeKey.value): List<OfflineSyncQueueItem> {
        return offlineSyncQueueDao?.getPendingByScope(scopeKey) ?: emptyList()
    }

    suspend fun getAllOfflineQueue(scopeKey: String = _activeScopeKey.value): List<OfflineSyncQueueItem> {
        return offlineSyncQueueDao?.getAllByScope(scopeKey) ?: emptyList()
    }

    suspend fun getDueOfflineQueue(
        scopeKey: String = _activeScopeKey.value,
        nowMillis: Long = System.currentTimeMillis()
    ): List<OfflineSyncQueueItem> {
        return offlineSyncQueueDao?.getDuePendingByScope(scopeKey, nowMillis) ?: emptyList()
    }

    suspend fun scheduleOfflineRetry(
        id: Long,
        scopeKey: String,
        retryCount: Int,
        nextRetryAt: Long,
        error: String
    ) {
        offlineSyncQueueDao?.updateRetryStateByScope(
            id = id,
            scopeKey = scopeKey,
            retryCount = retryCount,
            nextRetryAt = nextRetryAt,
            error = error,
            updatedAt = System.currentTimeMillis()
        )
    }

    suspend fun resetOfflineRetries(scopeKey: String = _activeScopeKey.value) {
        offlineSyncQueueDao?.resetRetryStateByScope(scopeKey, System.currentTimeMillis())
    }

    suspend fun markOfflineItemBlocked(
        id: Long,
        error: String,
        scopeKey: String = _activeScopeKey.value
    ) {
        offlineSyncQueueDao?.markBlockedByScope(id, scopeKey, error, System.currentTimeMillis())
    }

    suspend fun removeOfflineItem(
        id: Long,
        scopeKey: String = _activeScopeKey.value
    ) {
        offlineSyncQueueDao?.deleteByIdAndScope(id, scopeKey)
    }

    suspend fun removeOfflineItemsForRecord(
        scopeKey: String,
        tableName: String,
        localRecordId: Long
    ) {
        if (localRecordId <= 0L) return
        offlineSyncQueueDao?.deleteByRecordAndScope(scopeKey, tableName, localRecordId)
    }

    suspend fun clearScopeData(scopeKey: String) {
        productDao.deleteProductsByScope(scopeKey)
        transactionDao.deleteSyncedTransactionsByScope(scopeKey)
        customerDao?.deleteCustomersByScope(scopeKey)
        supplierDao?.deleteSuppliersByScope(scopeKey)
        stockMovementDao?.deleteStockMovementsByScope(scopeKey)
    }

    /**
     * Zero-Data-Loss Logout:
     * Uses explicitly captured scopeKey to clear synced cached tenant tables from active view
     * and resets active scope to DEFAULT_SCOPE_KEY, while strictly preserving unsynced transactions
     * (isSynced = false) and pending offline_sync_queue items so they flush automatically on re-login.
     */
    suspend fun clearAllSensitiveDataOnLogout(capturedScopeKey: String = _activeScopeKey.value) {
        val targetScope = capturedScopeKey.trim()
            .takeIf { it.isNotBlank() && it != DEFAULT_SCOPE_KEY }
            ?: _activeScopeKey.value
        if (targetScope != DEFAULT_SCOPE_KEY) {
            productDao.deleteProductsByScope(targetScope)
            transactionDao.deleteSyncedTransactionsByScope(targetScope)
            customerDao?.deleteCustomersByScope(targetScope)
            supplierDao?.deleteSuppliersByScope(targetScope)
            stockMovementDao?.deleteStockMovementsByScope(targetScope)
        }
        _activeScopeKey.value = DEFAULT_SCOPE_KEY
    }

    /**
     * Permanent Account Deletion Local Wipe:
     * Invoked ONLY after server-confirmed permanent deletion via `delete_user_account`.
     * Runs [clearAllSensitiveDataOnLogout] and additionally purges all remaining local rows
     * (unsynced transactions, offline queue, drafts, custom catalog, bulk import history)
     * for the permanently deleted account scope.
     */
    suspend fun clearAllDataOnAccountDeletion(capturedScopeKey: String = _activeScopeKey.value) {
        val targetScope = capturedScopeKey.trim()
            .takeIf { it.isNotBlank() && it != DEFAULT_SCOPE_KEY }
            ?: _activeScopeKey.value
        clearAllSensitiveDataOnLogout(targetScope)
        if (targetScope != DEFAULT_SCOPE_KEY) {
            transactionDao.deleteTransactionsByScope(targetScope)
            offlineSyncQueueDao?.deleteByScope(targetScope)
            transactionDraftDao?.getActiveDraftsByScope(targetScope)?.forEach { draft ->
                transactionDraftDao.deleteDraftByIdAndScope(draft.id, targetScope)
            }
            merchantCatalogDao?.deleteAllByScope(targetScope)
            bulkImportHistoryDao?.deleteAllByScope(targetScope)
        }
    }

    private fun isValidTenantScope(scopeKey: String): Boolean {
        val clean = scopeKey.trim()
        return clean.isNotBlank() && clean != DEFAULT_SCOPE_KEY && clean.contains("::")
    }

    suspend fun getActiveDrafts(scopeKey: String = _activeScopeKey.value): List<TransactionDraftEntity> {
        if (!isValidTenantScope(scopeKey)) return emptyList()
        return transactionDraftDao?.getActiveDraftsByScope(scopeKey) ?: emptyList()
    }

    suspend fun getLatestActiveDraft(scopeKey: String = _activeScopeKey.value): TransactionDraftEntity? {
        if (!isValidTenantScope(scopeKey)) return null
        return transactionDraftDao?.getLatestActiveDraftByScope(scopeKey)
    }

    suspend fun getDraftById(
        draftId: Long,
        scopeKey: String = _activeScopeKey.value
    ): TransactionDraftEntity? {
        if (!isValidTenantScope(scopeKey) || draftId <= 0L) return null
        return transactionDraftDao?.getDraftByIdAndScope(draftId, scopeKey)
    }

    suspend fun getDraftByUuid(
        draftUuid: String,
        scopeKey: String = _activeScopeKey.value
    ): TransactionDraftEntity? {
        if (!isValidTenantScope(scopeKey) || draftUuid.isBlank()) return null
        return transactionDraftDao?.getDraftByUuidAndScope(draftUuid.trim(), scopeKey)
    }

    suspend fun getTransactionBySourceDraftUuid(
        draftUuid: String,
        scopeKey: String = _activeScopeKey.value
    ): TransactionRecord? {
        if (!isValidTenantScope(scopeKey) || draftUuid.isBlank()) return null
        return transactionDao.getTransactionBySourceDraftUuidAndScope(draftUuid.trim(), scopeKey)
    }

    suspend fun saveOrUpdateDraft(
        draft: TransactionDraftEntity,
        scopeKey: String = _activeScopeKey.value
    ): TransactionDraftEntity? = saveOrUpdateDraftResult(draft, scopeKey).getOrNull()

    suspend fun saveOrUpdateDraftResult(
        draft: TransactionDraftEntity,
        scopeKey: String = _activeScopeKey.value
    ): Result<TransactionDraftEntity> = draftMutationMutex.withLock {
        val targetScope = scopeKey.trim()
        val dao = transactionDraftDao
            ?: return@withLock Result.failure(IllegalStateException("Draft DAO unavailable"))
        if (!isValidTenantScope(targetScope)) {
            emitDraftAudit(DraftAuditActions.DRAFT_SAVE_FAILED, "FAILURE", draft.draftUuid, targetScope, "Invalid tenant scope")
            return@withLock Result.failure(IllegalStateException("Invalid tenant scope"))
        }

        val simErr = simulateNextDraftSaveError
        if (!simErr.isNullOrBlank()) {
            simulateNextDraftSaveError = null
            emitDraftAudit(DraftAuditActions.DRAFT_SAVE_FAILED, "FAILURE", draft.draftUuid, targetScope, simErr)
            return@withLock Result.failure(SQLiteException(SecurityUtils.redactForLog(simErr)))
        }

        val cleanUuid = draft.draftUuid.trim().ifBlank { java.util.UUID.randomUUID().toString() }
        return@withLock try {
            val existingById = if (draft.id > 0L) dao.getDraftByIdAndScope(draft.id, targetScope) else null
            val existing = existingById ?: dao.getDraftByUuidAndScope(cleanUuid, targetScope)

            if (existing != null) {
                if (existing.status != "DRAFT") {
                    emitDraftAudit(
                        DraftAuditActions.DRAFT_DUPLICATE_CONVERSION_BLOCKED,
                        "DENIED",
                        existing.draftUuid,
                        targetScope,
                        "Cannot overwrite ${existing.status} draft"
                    )
                    return@withLock Result.failure(IllegalStateException("Draft already ${existing.status}"))
                }
                val incomingRev = draft.revision.coerceAtLeast(1L)
                // Race condition protection: never let an older snapshot overwrite a newer revision
                if (incomingRev < existing.revision) {
                    return@withLock Result.success(existing)
                }
                val nextRev = maxOf(incomingRev, existing.revision)
                val now = System.currentTimeMillis()
                val updatedRows = dao.updateDraftByScope(
                    id = existing.id,
                    scopeKey = targetScope,
                    cartJson = draft.cartJson,
                    customerName = draft.customerName,
                    customerPhone = draft.customerPhone,
                    partyId = draft.partyId,
                    partyType = draft.partyType,
                    notes = draft.notes,
                    quickCollectAmount = draft.quickCollectAmount,
                    quickCollectInputText = draft.quickCollectInputText,
                    discountAmount = draft.discountAmount.coerceAtLeast(0.0),
                    paymentMode = draft.paymentMode,
                    transactionType = draft.transactionType,
                    revision = nextRev,
                    updatedAt = now
                )
                if (updatedRows == 0) {
                    val latest = dao.getDraftByIdAndScope(existing.id, targetScope) ?: existing
                    return@withLock Result.success(latest)
                }
                val updatedDraft = existing.copy(
                    cartJson = draft.cartJson,
                    customerName = draft.customerName,
                    customerPhone = draft.customerPhone,
                    partyId = draft.partyId,
                    partyType = draft.partyType,
                    notes = draft.notes,
                    quickCollectAmount = draft.quickCollectAmount,
                    quickCollectInputText = draft.quickCollectInputText,
                    discountAmount = draft.discountAmount.coerceAtLeast(0.0),
                    paymentMode = draft.paymentMode,
                    transactionType = draft.transactionType,
                    revision = nextRev,
                    lastSaveError = "",
                    updatedAt = now
                )
                emitDraftAudit(DraftAuditActions.DRAFT_UPDATED, "SUCCESS", existing.draftUuid, targetScope, "rev=$nextRev")
                Result.success(updatedDraft)
            } else {
                val now = System.currentTimeMillis()
                val toInsert = draft.copy(
                    id = 0L,
                    draftUuid = cleanUuid,
                    merchantScopeKey = targetScope,
                    discountAmount = draft.discountAmount.coerceAtLeast(0.0),
                    status = "DRAFT",
                    convertedTransactionId = null,
                    revision = draft.revision.coerceAtLeast(1L),
                    lastSaveError = "",
                    createdAt = draft.createdAt.takeIf { it > 0L } ?: now,
                    updatedAt = now
                )
                val newId = dao.insertDraftByScope(toInsert)
                val inserted = toInsert.copy(id = newId)
                emitDraftAudit(DraftAuditActions.DRAFT_CREATED, "SUCCESS", cleanUuid, targetScope, "id=$newId")
                Result.success(inserted)
            }
        } catch (t: Throwable) {
            val safeMsg = SecurityUtils.redactForLog(t.message ?: "Draft persistence failed")
            emitDraftAudit(DraftAuditActions.DRAFT_SAVE_FAILED, "FAILURE", cleanUuid, targetScope, safeMsg)
            Result.failure(t)
        }
    }

    suspend fun deleteDraft(
        draftId: Long,
        scopeKey: String = _activeScopeKey.value
    ) = draftMutationMutex.withLock {
        if (!isValidTenantScope(scopeKey) || draftId <= 0L) return@withLock
        val dao = transactionDraftDao ?: return@withLock
        val existing = dao.getDraftByIdAndScope(draftId, scopeKey) ?: return@withLock
        val marked = dao.markDraftDiscardedByScope(draftId, scopeKey, System.currentTimeMillis())
        if (marked > 0) {
            emitDraftAudit(DraftAuditActions.DRAFT_DISCARDED, "SUCCESS", existing.draftUuid, scopeKey, "id=$draftId")
        }
    }

    suspend fun convertDraftToSaleTransaction(
        draftId: Long?,
        draftUuid: String,
        customerName: String,
        amount: Double,
        paymentMode: String,
        cartItems: List<CartItem> = emptyList(),
        notes: String = "",
        discountAmount: Double = 0.0,
        scopeKeyOverride: String? = null,
        customerPhone: String = "",
        partyId: Long? = null,
        extraTaxAmount: Double = 0.0
    ): Pair<TransactionRecord?, Boolean> {
        val (detailed, ok) = convertDraftToSaleTransactionDetailed(
            draftId = draftId,
            draftUuid = draftUuid,
            customerName = customerName,
            amount = amount,
            paymentMode = paymentMode,
            cartItems = cartItems,
            notes = notes,
            discountAmount = discountAmount,
            scopeKeyOverride = scopeKeyOverride,
            customerPhone = customerPhone,
            partyId = partyId,
            extraTaxAmount = extraTaxAmount
        )
        return detailed?.transaction to ok
    }

    suspend fun convertDraftToSaleTransactionDetailed(
        draftId: Long?,
        draftUuid: String,
        customerName: String,
        amount: Double,
        paymentMode: String,
        cartItems: List<CartItem> = emptyList(),
        notes: String = "",
        discountAmount: Double = 0.0,
        scopeKeyOverride: String? = null,
        customerPhone: String = "",
        partyId: Long? = null,
        extraTaxAmount: Double = 0.0
    ): Pair<SaleCompletionResult?, Boolean> = draftMutationMutex.withLock {
        lastConversionErrorCode = null
        val scope = scopeKeyOverride?.trim()?.takeIf { it.isNotBlank() } ?: _activeScopeKey.value
        val dao = transactionDraftDao
        val cleanUuid = draftUuid.trim().ifBlank { java.util.UUID.randomUUID().toString() }

        if (!isValidTenantScope(scope)) {
            lastConversionErrorCode = "CONVERSION_FAILED"
            emitDraftAudit(DraftAuditActions.DRAFT_CONVERSION_FAILED, "FAILURE", cleanUuid, scope, "Invalid tenant scope")
            return@withLock null to false
        }

        return@withLock try {
            val completion = runAtomicDbTransaction {
                val priorTx = transactionDao.getTransactionBySourceDraftUuidAndScope(cleanUuid, scope)
                if (priorTx != null) {
                    throw DuplicateDraftConversionException("Transaction already exists for draftUuid=$cleanUuid")
                }

                val existing = dao?.let {
                    draftId?.takeIf { id -> id > 0L }?.let { id -> it.getDraftByIdAndScope(id, scope) }
                        ?: it.getDraftByUuidAndScope(cleanUuid, scope)
                }

                if (existing != null && existing.status != "DRAFT") {
                    throw DuplicateDraftConversionException("Draft status is ${existing.status}")
                }

                val persistedCart = existing?.let { DraftCartCodec.decodeCart(it.cartJson).values.toList() }.orEmpty()
                val resolvedCart = if (persistedCart.isNotEmpty()) persistedCart else cartItems
                val resolvedDiscount = (existing?.discountAmount ?: discountAmount).coerceAtLeast(0.0)
                val resolvedGross = if (resolvedCart.isNotEmpty()) {
                    resolvedCart.sumOf { it.totalCost }
                } else {
                    maxOf(existing?.quickCollectAmount ?: 0.0, amount)
                }
                val resolvedAmount = (resolvedGross - resolvedDiscount + extraTaxAmount.coerceAtLeast(0.0)).coerceAtLeast(0.0)
                val resolvedCustomer = existing?.customerName?.takeIf { it.isNotBlank() }
                    ?: customerName
                val resolvedPhone = customerPhone.trim().ifBlank { existing?.customerPhone.orEmpty() }
                val resolvedPartyId = partyId ?: existing?.partyId
                val resolvedNotes = existing?.notes?.takeIf { it.isNotBlank() } ?: notes
                val resolvedPaymentMode = existing?.paymentMode?.takeIf { it.isNotBlank() } ?: paymentMode

                val saleResult = executeSaleInsertInsideTransaction(
                    scope = scope,
                    customerName = resolvedCustomer,
                    amount = resolvedAmount,
                    discountAmount = resolvedDiscount,
                    paymentMode = resolvedPaymentMode,
                    cartItems = resolvedCart,
                    notes = resolvedNotes,
                    sourceDraftUuid = cleanUuid,
                    customerPhone = resolvedPhone,
                    partyId = resolvedPartyId
                )

                onAfterTransactionInsertHook?.invoke()

                val now = System.currentTimeMillis()
                if (dao != null) {
                    if (existing != null) {
                        val updated = dao.markDraftConvertedByScope(
                            id = existing.id,
                            scopeKey = scope,
                            txId = saleResult.transaction.id,
                            convertedAt = now
                        )
                        if (updated == 0) {
                            throw IllegalStateException("Conditional draft conversion affected 0 rows")
                        }
                    } else {
                        dao.insertDraftByScope(
                            TransactionDraftEntity(
                                draftUuid = cleanUuid,
                                merchantScopeKey = scope,
                                cartJson = DraftCartCodec.encodeCart(resolvedCart.associateBy { it.product.id }),
                                customerName = resolvedCustomer,
                                customerPhone = saleResult.transaction.partyPhone,
                                partyId = saleResult.transaction.partyId,
                                partyType = saleResult.transaction.partyType,
                                notes = resolvedNotes,
                                quickCollectAmount = resolvedGross,
                                quickCollectInputText = resolvedGross.toInt().toString(),
                                discountAmount = resolvedDiscount,
                                paymentMode = resolvedPaymentMode,
                                transactionType = "SELL",
                                status = "CONVERTED",
                                convertedTransactionId = saleResult.transaction.id,
                                createdAt = now,
                                updatedAt = now
                            )
                        )
                    }
                }
                saleResult
            }
            emitDraftAudit(DraftAuditActions.DRAFT_CONVERTED, "SUCCESS", completion.transaction.id.toString(), scope, "draft=$cleanUuid")
            completion to true
        } catch (dup: DuplicateDraftConversionException) {
            lastConversionErrorCode = "DUPLICATE_DRAFT"
            emitDraftAudit(DraftAuditActions.DRAFT_DUPLICATE_CONVERSION_BLOCKED, "BLOCKED", cleanUuid, scope, dup.message ?: "Duplicate blocked")
            null to false
        } catch (constraint: SQLiteConstraintException) {
            lastConversionErrorCode = "DUPLICATE_DRAFT"
            emitDraftAudit(DraftAuditActions.DRAFT_DUPLICATE_CONVERSION_BLOCKED, "BLOCKED", cleanUuid, scope, constraint.message ?: "Unique constraint blocked")
            null to false
        } catch (missing: ProductNotFoundException) {
            lastConversionErrorCode = "PRODUCT_NOT_FOUND"
            emitDraftAudit(DraftAuditActions.DRAFT_CONVERSION_FAILED, "FAILURE", cleanUuid, scope, missing.message ?: "Product not found")
            null to false
        } catch (lowStock: InsufficientStockException) {
            lastConversionErrorCode = "INSUFFICIENT_STOCK"
            emitDraftAudit(DraftAuditActions.DRAFT_CONVERSION_FAILED, "FAILURE", cleanUuid, scope, lowStock.message ?: "Insufficient stock")
            null to false
        } catch (t: Throwable) {
            lastConversionErrorCode = "CONVERSION_FAILED"
            emitDraftAudit(DraftAuditActions.DRAFT_CONVERSION_FAILED, "FAILURE", cleanUuid, scope, t.message ?: "Conversion failed")
            null to false
        }
    }

    suspend fun convertDraftToUdharTransaction(
        draftId: Long?,
        draftUuid: String,
        customerName: String,
        amount: Double,
        notes: String = "",
        cartItems: List<CartItem> = emptyList(),
        discountAmount: Double = 0.0,
        scopeKeyOverride: String? = null,
        customerPhone: String = "",
        partyId: Long? = null,
        extraTaxAmount: Double = 0.0
    ): Pair<TransactionRecord?, Boolean> {
        val (detailed, ok) = convertDraftToUdharTransactionDetailed(
            draftId = draftId,
            draftUuid = draftUuid,
            customerName = customerName,
            amount = amount,
            notes = notes,
            cartItems = cartItems,
            discountAmount = discountAmount,
            scopeKeyOverride = scopeKeyOverride,
            customerPhone = customerPhone,
            partyId = partyId,
            extraTaxAmount = extraTaxAmount
        )
        return detailed?.transaction to ok
    }

    suspend fun convertDraftToUdharTransactionDetailed(
        draftId: Long?,
        draftUuid: String,
        customerName: String,
        amount: Double,
        notes: String = "",
        cartItems: List<CartItem> = emptyList(),
        discountAmount: Double = 0.0,
        scopeKeyOverride: String? = null,
        customerPhone: String = "",
        partyId: Long? = null,
        extraTaxAmount: Double = 0.0
    ): Pair<SaleCompletionResult?, Boolean> = draftMutationMutex.withLock {
        lastConversionErrorCode = null
        val scope = scopeKeyOverride?.trim()?.takeIf { it.isNotBlank() } ?: _activeScopeKey.value
        val dao = transactionDraftDao
        val cleanUuid = draftUuid.trim().ifBlank { java.util.UUID.randomUUID().toString() }

        if (!isValidTenantScope(scope)) {
            lastConversionErrorCode = "CONVERSION_FAILED"
            emitDraftAudit(DraftAuditActions.DRAFT_CONVERSION_FAILED, "FAILURE", cleanUuid, scope, "Invalid tenant scope")
            return@withLock null to false
        }

        return@withLock try {
            val completion = runAtomicDbTransaction {
                val priorTx = transactionDao.getTransactionBySourceDraftUuidAndScope(cleanUuid, scope)
                if (priorTx != null) {
                    throw DuplicateDraftConversionException("Transaction already exists for draftUuid=$cleanUuid")
                }

                val existing = dao?.let {
                    draftId?.takeIf { id -> id > 0L }?.let { id -> it.getDraftByIdAndScope(id, scope) }
                        ?: it.getDraftByUuidAndScope(cleanUuid, scope)
                }

                if (existing != null && existing.status != "DRAFT") {
                    throw DuplicateDraftConversionException("Draft status is ${existing.status}")
                }

                val persistedCart = existing?.let { DraftCartCodec.decodeCart(it.cartJson).values.toList() }.orEmpty()
                val resolvedCart = if (persistedCart.isNotEmpty()) persistedCart else cartItems
                val resolvedDiscount = (existing?.discountAmount ?: discountAmount).coerceAtLeast(0.0)
                val resolvedGross = if (resolvedCart.isNotEmpty()) {
                    resolvedCart.sumOf { it.totalCost }
                } else {
                    maxOf(existing?.quickCollectAmount ?: 0.0, amount)
                }
                val resolvedAmount = (resolvedGross - resolvedDiscount + extraTaxAmount.coerceAtLeast(0.0)).coerceAtLeast(0.0)
                val resolvedCustomer = existing?.customerName?.takeIf { it.isNotBlank() } ?: customerName
                val resolvedPhone = customerPhone.trim().ifBlank { existing?.customerPhone.orEmpty() }
                val resolvedPartyId = partyId ?: existing?.partyId
                val resolvedNotes = existing?.notes?.takeIf { it.isNotBlank() } ?: notes

                val udharResult = executeUdharInsertInsideTransaction(
                    scope = scope,
                    customerName = resolvedCustomer,
                    amount = resolvedAmount,
                    discountAmount = resolvedDiscount,
                    notes = resolvedNotes,
                    cartItems = resolvedCart,
                    sourceDraftUuid = cleanUuid,
                    customerPhone = resolvedPhone,
                    partyId = resolvedPartyId
                )

                onAfterTransactionInsertHook?.invoke()

                val now = System.currentTimeMillis()
                if (dao != null) {
                    if (existing != null) {
                        val updated = dao.markDraftConvertedByScope(
                            id = existing.id,
                            scopeKey = scope,
                            txId = udharResult.transaction.id,
                            convertedAt = now
                        )
                        if (updated == 0) {
                            throw IllegalStateException("Conditional udhar draft conversion affected 0 rows")
                        }
                    } else {
                        dao.insertDraftByScope(
                            TransactionDraftEntity(
                                draftUuid = cleanUuid,
                                merchantScopeKey = scope,
                                cartJson = DraftCartCodec.encodeCart(resolvedCart.associateBy { it.product.id }),
                                customerName = resolvedCustomer,
                                customerPhone = udharResult.transaction.partyPhone,
                                partyId = udharResult.transaction.partyId,
                                partyType = udharResult.transaction.partyType,
                                notes = resolvedNotes,
                                quickCollectAmount = resolvedGross,
                                quickCollectInputText = resolvedGross.toInt().toString(),
                                discountAmount = resolvedDiscount,
                                paymentMode = "ઉધાર",
                                transactionType = "UDHAR",
                                status = "CONVERTED",
                                convertedTransactionId = udharResult.transaction.id,
                                createdAt = now,
                                updatedAt = now
                            )
                        )
                    }
                }
                udharResult
            }
            emitDraftAudit(DraftAuditActions.DRAFT_CONVERTED, "SUCCESS", completion.transaction.id.toString(), scope, "draft=$cleanUuid")
            completion to true
        } catch (dup: DuplicateDraftConversionException) {
            lastConversionErrorCode = "DUPLICATE_DRAFT"
            emitDraftAudit(DraftAuditActions.DRAFT_DUPLICATE_CONVERSION_BLOCKED, "BLOCKED", cleanUuid, scope, dup.message ?: "Duplicate blocked")
            null to false
        } catch (constraint: SQLiteConstraintException) {
            lastConversionErrorCode = "DUPLICATE_DRAFT"
            emitDraftAudit(DraftAuditActions.DRAFT_DUPLICATE_CONVERSION_BLOCKED, "BLOCKED", cleanUuid, scope, constraint.message ?: "Unique constraint blocked")
            null to false
        } catch (missing: ProductNotFoundException) {
            lastConversionErrorCode = "PRODUCT_NOT_FOUND"
            emitDraftAudit(DraftAuditActions.DRAFT_CONVERSION_FAILED, "FAILURE", cleanUuid, scope, missing.message ?: "Product not found")
            null to false
        } catch (lowStock: InsufficientStockException) {
            lastConversionErrorCode = "INSUFFICIENT_STOCK"
            emitDraftAudit(DraftAuditActions.DRAFT_CONVERSION_FAILED, "FAILURE", cleanUuid, scope, lowStock.message ?: "Insufficient stock")
            null to false
        } catch (t: Throwable) {
            lastConversionErrorCode = "CONVERSION_FAILED"
            emitDraftAudit(DraftAuditActions.DRAFT_CONVERSION_FAILED, "FAILURE", cleanUuid, scope, t.message ?: "Conversion failed")
            null to false
        }
    }

    suspend fun convertDraftToSplitSaleTransactionDetailed(
        draftId: Long?,
        draftUuid: String,
        customerName: String,
        totalAmount: Double,
        paidNowAmount: Double,
        paidMode: String,
        notes: String = "",
        cartItems: List<CartItem> = emptyList(),
        discountAmount: Double = 0.0,
        scopeKeyOverride: String? = null,
        customerPhone: String = "",
        partyId: Long? = null,
        extraTaxAmount: Double = 0.0
    ): Pair<SplitSaleCompletionResult?, Boolean> = draftMutationMutex.withLock {
        lastConversionErrorCode = null
        val scope = scopeKeyOverride?.trim()?.takeIf { it.isNotBlank() } ?: _activeScopeKey.value
        val dao = transactionDraftDao
        val cleanUuid = draftUuid.trim().ifBlank { java.util.UUID.randomUUID().toString() }

        if (!isValidTenantScope(scope)) {
            lastConversionErrorCode = "CONVERSION_FAILED"
            emitDraftAudit(DraftAuditActions.DRAFT_CONVERSION_FAILED, "FAILURE", cleanUuid, scope, "Invalid tenant scope")
            return@withLock null to false
        }

        return@withLock try {
            val completion = runAtomicDbTransaction {
                val priorTx = transactionDao.getTransactionBySourceDraftUuidAndScope(cleanUuid, scope)
                if (priorTx != null) {
                    throw DuplicateDraftConversionException("Transaction already exists for draftUuid=$cleanUuid")
                }

                val existing = dao?.let {
                    draftId?.takeIf { id -> id > 0L }?.let { id -> it.getDraftByIdAndScope(id, scope) }
                        ?: it.getDraftByUuidAndScope(cleanUuid, scope)
                }

                if (existing != null && existing.status != "DRAFT") {
                    throw DuplicateDraftConversionException("Draft status is ${existing.status}")
                }

                val persistedCart = existing?.let { DraftCartCodec.decodeCart(it.cartJson).values.toList() }.orEmpty()
                val resolvedCart = if (persistedCart.isNotEmpty()) persistedCart else cartItems
                val resolvedDiscount = (existing?.discountAmount ?: discountAmount).coerceAtLeast(0.0)
                val resolvedGross = if (resolvedCart.isNotEmpty()) {
                    resolvedCart.sumOf { it.totalCost }
                } else {
                    maxOf(existing?.quickCollectAmount ?: 0.0, totalAmount)
                }
                val resolvedNetTotal = (resolvedGross - resolvedDiscount + extraTaxAmount.coerceAtLeast(0.0)).coerceAtLeast(0.0)
                val resolvedCustomer = customerName.trim().ifBlank { existing?.customerName.orEmpty().trim() }
                val resolvedPhone = customerPhone.trim().ifBlank { existing?.customerPhone.orEmpty() }
                val resolvedPartyId = partyId ?: existing?.partyId
                val resolvedNotes = notes.trim().ifBlank { existing?.notes.orEmpty().trim() }

                val splitResult = executeSplitSaleInsertInsideTransaction(
                    scope = scope,
                    customerName = resolvedCustomer,
                    totalAmount = resolvedNetTotal,
                    paidNowAmount = paidNowAmount,
                    paidMode = paidMode,
                    discountAmount = resolvedDiscount,
                    notes = resolvedNotes,
                    cartItems = resolvedCart,
                    sourceDraftUuid = cleanUuid,
                    customerPhone = resolvedPhone,
                    partyId = resolvedPartyId
                )

                onAfterTransactionInsertHook?.invoke()

                val now = System.currentTimeMillis()
                if (dao != null) {
                    if (existing != null) {
                        val updated = dao.markDraftConvertedByScope(
                            id = existing.id,
                            scopeKey = scope,
                            txId = splitResult.paidTransaction.id,
                            convertedAt = now
                        )
                        if (updated == 0) {
                            throw IllegalStateException("Conditional split draft conversion affected 0 rows")
                        }
                    } else {
                        dao.insertDraftByScope(
                            TransactionDraftEntity(
                                draftUuid = cleanUuid,
                                merchantScopeKey = scope,
                                cartJson = DraftCartCodec.encodeCart(resolvedCart.associateBy { it.product.id }),
                                customerName = splitResult.paidTransaction.customerName,
                                customerPhone = splitResult.paidTransaction.partyPhone,
                                partyId = splitResult.paidTransaction.partyId,
                                partyType = splitResult.paidTransaction.partyType,
                                notes = resolvedNotes,
                                quickCollectAmount = resolvedGross,
                                quickCollectInputText = resolvedGross.toInt().toString(),
                                discountAmount = resolvedDiscount,
                                paymentMode = "${splitResult.paidTransaction.paymentMode}+ઉધાર",
                                transactionType = "SPLIT",
                                status = "CONVERTED",
                                convertedTransactionId = splitResult.paidTransaction.id,
                                createdAt = now,
                                updatedAt = now
                            )
                        )
                    }
                }
                splitResult
            }
            emitDraftAudit(
                DraftAuditActions.DRAFT_CONVERTED,
                "SUCCESS",
                completion.paidTransaction.id.toString(),
                scope,
                "draft=$cleanUuid;splitUdharTxId=${completion.udharTransaction.id}"
            )
            completion to true
        } catch (dup: DuplicateDraftConversionException) {
            lastConversionErrorCode = "DUPLICATE_DRAFT"
            emitDraftAudit(DraftAuditActions.DRAFT_DUPLICATE_CONVERSION_BLOCKED, "BLOCKED", cleanUuid, scope, dup.message ?: "Duplicate blocked")
            null to false
        } catch (constraint: SQLiteConstraintException) {
            lastConversionErrorCode = "DUPLICATE_DRAFT"
            emitDraftAudit(DraftAuditActions.DRAFT_DUPLICATE_CONVERSION_BLOCKED, "BLOCKED", cleanUuid, scope, constraint.message ?: "Unique constraint blocked")
            null to false
        } catch (missing: ProductNotFoundException) {
            lastConversionErrorCode = "PRODUCT_NOT_FOUND"
            emitDraftAudit(DraftAuditActions.DRAFT_CONVERSION_FAILED, "FAILURE", cleanUuid, scope, missing.message ?: "Product not found")
            null to false
        } catch (lowStock: InsufficientStockException) {
            lastConversionErrorCode = "INSUFFICIENT_STOCK"
            emitDraftAudit(DraftAuditActions.DRAFT_CONVERSION_FAILED, "FAILURE", cleanUuid, scope, lowStock.message ?: "Insufficient stock")
            null to false
        } catch (invalid: IllegalArgumentException) {
            lastConversionErrorCode = "INVALID_SPLIT_INPUT"
            emitDraftAudit(DraftAuditActions.DRAFT_CONVERSION_FAILED, "FAILURE", cleanUuid, scope, invalid.message ?: "Invalid split input")
            null to false
        } catch (t: Throwable) {
            lastConversionErrorCode = "CONVERSION_FAILED"
            emitDraftAudit(DraftAuditActions.DRAFT_CONVERSION_FAILED, "FAILURE", cleanUuid, scope, t.message ?: "Conversion failed")
            null to false
        }
    }

    private suspend fun validateAndDeductCartStockInsideTransaction(
        scope: String,
        cartItems: List<CartItem>,
        movementRef: String,
        movementNotes: String
    ): Pair<String, List<StockMovementEntity>> {
        if (cartItems.isEmpty()) return "" to emptyList()
        val requestedByProduct = linkedMapOf<Long, Double>()
        for (item in cartItems) {
            if (item.quantity <= 0.0) {
                throw InsufficientStockException("Invalid quantity for productId=${item.product.id}")
            }
            requestedByProduct[item.product.id] = (requestedByProduct[item.product.id] ?: 0.0) + item.quantity
        }
        for ((productId, totalQty) in requestedByProduct) {
            val dbProduct = productDao.getProductById(productId, scope)
                ?: throw ProductNotFoundException("Product not found in active inventory (id=$productId)")
            if (dbProduct.stock + 1e-6 < totalQty) {
                throw InsufficientStockException(
                    "Insufficient stock for productId=$productId: available=${dbProduct.stock}, requested=$totalQty"
                )
            }
        }

        val summaryBuilder = StringBuilder()
        val createdMovements = mutableListOf<StockMovementEntity>()
        for (item in cartItems) {
            val updatedRows = productDao.decrementStock(item.product.id, item.quantity, scope)
            if (updatedRows == 0) {
                val currentProd = productDao.getProductById(item.product.id, scope)
                if (currentProd == null) {
                    throw ProductNotFoundException("Product not found in active inventory (id=${item.product.id})")
                } else {
                    throw InsufficientStockException(
                        "Insufficient stock for productId=${item.product.id}: available=${currentProd.stock}, requested=${item.quantity}"
                    )
                }
            }
            if (summaryBuilder.isNotEmpty()) summaryBuilder.append("\n")
            summaryBuilder.append(com.MyPay.pos.data.model.BillItemsCodec.formatSaleLine(item))
            if (stockMovementDao != null) {
                val movement = StockMovementEntity(
                    merchantScopeKey = scope,
                    productId = item.product.id,
                    productName = item.product.nameGu,
                    movementType = "SALE",
                    quantity = -item.quantity,
                    unitCost = item.product.costPrice,
                    referenceId = movementRef,
                    notes = movementNotes
                )
                val movId = stockMovementDao.insertStockMovement(movement)
                createdMovements.add(movement.copy(id = movId))
            }
        }
        return summaryBuilder.toString() to createdMovements
    }

    private suspend fun resolveCustomerForSaleInternal(
        scope: String,
        partyId: Long?,
        customerName: String,
        customerPhone: String
    ): CustomerEntity? {
        val dao = customerDao ?: return null
        if (partyId != null && partyId > 0L) {
            dao.getCustomerById(partyId, scope)?.let { return it }
        }
        val cleanName = customerName.trim()
        val allCustomers = dao.getCustomerListByScope(scope)
        if (cleanName.isNotBlank() && !cleanName.startsWith("ગ્રાહક (Walk-in")) {
            val normName = ContactNormalizer.normalizeNameKey(cleanName)
            allCustomers.firstOrNull { ContactNormalizer.normalizeNameKey(it.name) == normName }?.let { return it }
        }
        if (customerPhone.isNotBlank()) {
            allCustomers.firstOrNull { ContactNormalizer.phonesMatch(it.phone, customerPhone) }?.let { return it }
        }
        return null
    }

    private suspend fun executeSaleInsertInsideTransaction(
        scope: String,
        customerName: String,
        amount: Double,
        discountAmount: Double = 0.0,
        paymentMode: String,
        cartItems: List<CartItem> = emptyList(),
        notes: String = "",
        sourceDraftUuid: String? = null,
        customerPhone: String = "",
        partyId: Long? = null
    ): SaleCompletionResult {
        val prefix = if (paymentMode.equals("Cash", ignoreCase = true)) "CSH" else "UPI"
        val ref = prefix + (100000000000L..999999999999L).random()
        val (itemsText, movements) = validateAndDeductCartStockInsideTransaction(
            scope = scope,
            cartItems = cartItems,
            movementRef = ref,
            movementNotes = "POS $paymentMode"
        )

        val matchedCustomer = resolveCustomerForSaleInternal(scope, partyId, customerName, customerPhone)
        val resolvedName = customerName.trim().ifBlank {
            matchedCustomer?.name?.takeIf { it.isNotBlank() } ?: "ગ્રાહક (Walk-in)"
        }
        val resolvedPhone = customerPhone.trim().ifBlank { matchedCustomer?.phone.orEmpty().trim() }
        val resolvedPartyId = matchedCustomer?.id ?: partyId?.takeIf { it > 0L }
        val resolvedPartyType = if (resolvedPartyId != null) "CUSTOMER" else ""

        val baseItems = if (itemsText.isNotEmpty()) itemsText else "વેચાણ રસીદ"
        val cleanNoteText = notes.trim()
        val finalSummary = if (cleanNoteText.isNotBlank()) "$baseItems\nનોંધ: $cleanNoteText" else baseItems
        val now = System.currentTimeMillis()
        val cloudId = buildUniqueCloudId(scope, ref, now)

        val record = TransactionRecord(
            customerName = resolvedName,
            upiRef = ref,
            amount = amount,
            type = "SELL",
            paymentMode = paymentMode,
            timestamp = now,
            itemsSummary = finalSummary,
            entryTitle = "વેચાણ આવક",
            merchantScopeKey = scope,
            isSynced = false,
            cloudId = cloudId,
            discountAmount = discountAmount.coerceAtLeast(0.0),
            sourceDraftUuid = sourceDraftUuid?.trim()?.takeIf { it.isNotBlank() },
            partyId = resolvedPartyId,
            partyType = resolvedPartyType,
            partyPhone = resolvedPhone
        )
        val id = transactionDao.insertTransaction(record)
        return SaleCompletionResult(
            transaction = record.copy(id = id),
            updatedCustomer = matchedCustomer,
            stockMovements = movements
        )
    }

    private suspend fun executeUdharInsertInsideTransaction(
        scope: String,
        customerName: String,
        amount: Double,
        discountAmount: Double = 0.0,
        notes: String = "",
        cartItems: List<CartItem> = emptyList(),
        sourceDraftUuid: String? = null,
        customerPhone: String = "",
        partyId: Long? = null
    ): SaleCompletionResult {
        val ref = "UDH" + (100000000L..999999999L).random()
        val (itemsText, movements) = validateAndDeductCartStockInsideTransaction(
            scope = scope,
            cartItems = cartItems,
            movementRef = ref,
            movementNotes = "Udhar Sale"
        )

        val cleanCustomer = customerName.trim().ifBlank { "ઉધાર ગ્રાહક" }
        val cleanPhone = customerPhone.trim()
        val existingCustomer = resolveCustomerForSaleInternal(scope, partyId, cleanCustomer, cleanPhone)
        val now = System.currentTimeMillis()
        val savedCustomer: CustomerEntity? = if (customerDao != null) {
            if (existingCustomer != null) {
                val updated = existingCustomer.copy(
                    phone = if (cleanPhone.isNotBlank()) cleanPhone else existingCustomer.phone,
                    udharBalance = existingCustomer.udharBalance + amount,
                    updatedAt = now
                )
                customerDao.upsertCustomer(updated)
                updated
            } else {
                val created = CustomerEntity(
                    merchantScopeKey = scope,
                    name = cleanCustomer,
                    phone = cleanPhone,
                    udharBalance = amount,
                    notes = "Auto-created from Udhar sale",
                    updatedAt = now
                )
                val newId = customerDao.upsertCustomer(created)
                created.copy(id = newId)
            }
        } else null

        val resolvedPhone = cleanPhone.ifBlank { savedCustomer?.phone.orEmpty().trim() }
        val baseItems = if (itemsText.isNotEmpty()) itemsText else "ઉધાર વેચાણ બિલ"
        val cleanNoteText = notes.trim()
        val finalSummary = if (cleanNoteText.isNotBlank()) "$baseItems\nનોંધ: $cleanNoteText" else baseItems
        val cloudId = buildUniqueCloudId(scope, ref, now)

        val record = TransactionRecord(
            customerName = savedCustomer?.name ?: cleanCustomer,
            upiRef = ref,
            amount = amount,
            type = "SELL",
            paymentMode = "ઉધાર",
            timestamp = now,
            itemsSummary = finalSummary,
            entryTitle = "ઉધાર વેચાણ",
            merchantScopeKey = scope,
            isSynced = false,
            cloudId = cloudId,
            discountAmount = discountAmount.coerceAtLeast(0.0),
            sourceDraftUuid = sourceDraftUuid?.trim()?.takeIf { it.isNotBlank() },
            partyId = savedCustomer?.id ?: partyId?.takeIf { it > 0L },
            partyType = if (savedCustomer != null || (partyId != null && partyId > 0L)) "CUSTOMER" else "",
            partyPhone = resolvedPhone
        )
        val id = transactionDao.insertTransaction(record)
        return SaleCompletionResult(
            transaction = record.copy(id = id),
            updatedCustomer = savedCustomer,
            stockMovements = movements
        )
    }

    private suspend fun executeSplitSaleInsertInsideTransaction(
        scope: String,
        customerName: String,
        totalAmount: Double,
        paidNowAmount: Double,
        paidMode: String,
        discountAmount: Double = 0.0,
        notes: String = "",
        cartItems: List<CartItem> = emptyList(),
        sourceDraftUuid: String? = null,
        customerPhone: String = "",
        partyId: Long? = null
    ): SplitSaleCompletionResult {
        require(totalAmount > 0.0) { "Total bill amount must be greater than zero" }
        require(paidNowAmount > 0.0 && paidNowAmount < totalAmount) {
            "Paid now amount must be strictly between 0 and total bill amount"
        }
        val remainingUdhar = totalAmount - paidNowAmount
        require(remainingUdhar > 0.0) { "Remaining Udhar amount must be greater than zero" }

        val cleanCustomer = customerName.trim()
        require(cleanCustomer.isNotBlank() && !isGenericWalkInCustomerName(cleanCustomer)) {
            "A named customer (not Walk-in) is required for Split / Udhar payment"
        }

        val normalizedPaidMode = when {
            paidMode.trim().equals("Cash", ignoreCase = true) || paidMode.trim() == "રોકડ" -> "Cash"
            paidMode.trim().equals("UPI", ignoreCase = true) -> "UPI"
            else -> throw IllegalArgumentException("Paid mode must be Cash or UPI")
        }

        val billRef = "SPL" + (100000000L..999999999L).random()
        val (itemsText, movements) = validateAndDeductCartStockInsideTransaction(
            scope = scope,
            cartItems = cartItems,
            movementRef = billRef,
            movementNotes = "POS Split ($normalizedPaidMode + Udhar)"
        )

        val cleanPhone = customerPhone.trim()
        val existingCustomer = resolveCustomerForSaleInternal(scope, partyId, cleanCustomer, cleanPhone)
        val now = System.currentTimeMillis()
        val savedCustomer: CustomerEntity? = if (customerDao != null) {
            if (existingCustomer != null) {
                val updated = existingCustomer.copy(
                    phone = if (cleanPhone.isNotBlank()) cleanPhone else existingCustomer.phone,
                    udharBalance = existingCustomer.udharBalance + remainingUdhar,
                    updatedAt = now
                )
                customerDao.upsertCustomer(updated)
                updated
            } else {
                val created = CustomerEntity(
                    merchantScopeKey = scope,
                    name = cleanCustomer,
                    phone = cleanPhone,
                    udharBalance = remainingUdhar,
                    notes = "Auto-created from Split sale",
                    updatedAt = now
                )
                val newId = customerDao.upsertCustomer(created)
                created.copy(id = newId)
            }
        } else null

        val resolvedPartyId = savedCustomer?.id ?: partyId?.takeIf { it > 0L }
        val resolvedName = savedCustomer?.name ?: cleanCustomer
        val resolvedPhone = cleanPhone.ifBlank { savedCustomer?.phone.orEmpty().trim() }
        val resolvedPartyType = if (resolvedPartyId != null) "CUSTOMER" else ""

        val baseItems = if (itemsText.isNotEmpty()) itemsText else "વેચાણ રસીદ"
        val cleanNoteText = notes.trim()
        val splitMetaTag = "[આંશિક બિલ #${billRef}: કુલ ₹${totalAmount.toInt()} | જમા ₹${paidNowAmount.toInt()} ($normalizedPaidMode) | બાકી ઉધાર ₹${remainingUdhar.toInt()}]"
        val paidSummary = buildString {
            append(baseItems)
            append("\n")
            append(splitMetaTag)
            if (cleanNoteText.isNotBlank()) {
                append("\nનોંધ: ")
                append(cleanNoteText)
            }
        }

        val udharBase = "બિલ #${billRef} ની બાકી ઉધાર રકમ (કુલ બિલ ₹${totalAmount.toInt()}, જમા ₹${paidNowAmount.toInt()})"
        val udharSummary = if (cleanNoteText.isNotBlank()) "$udharBase\nનોંધ: $cleanNoteText" else udharBase

        val paidRef = "${billRef}-P1"
        val udharRef = "${billRef}-P2"
        val paidRecord = TransactionRecord(
            customerName = resolvedName,
            upiRef = paidRef,
            amount = paidNowAmount,
            type = "SELL",
            paymentMode = normalizedPaidMode,
            timestamp = now,
            itemsSummary = paidSummary,
            // Uses "આંશિક ચુકવણી" (without "જમા") so LedgerAccountingEngine classifies this as a settled
            // part-payment sale (₹0 Khatavahi Udhar reduction, +paidNow Rojmel Cash Purant) rather than an old Udhar collection.
            entryTitle = "વેચાણ આવક (આંશિક ચુકવણી)",
            merchantScopeKey = scope,
            isSynced = false,
            cloudId = buildUniqueCloudId(scope, paidRef, now),
            discountAmount = discountAmount.coerceAtLeast(0.0),
            sourceDraftUuid = sourceDraftUuid?.trim()?.takeIf { it.isNotBlank() },
            partyId = resolvedPartyId,
            partyType = resolvedPartyType,
            partyPhone = resolvedPhone
        )
        val udharRecord = TransactionRecord(
            customerName = resolvedName,
            upiRef = udharRef,
            amount = remainingUdhar,
            type = "SELL",
            paymentMode = "ઉધાર",
            timestamp = now,
            itemsSummary = udharSummary,
            entryTitle = "ઉધાર વેચાણ",
            merchantScopeKey = scope,
            isSynced = false,
            cloudId = buildUniqueCloudId(scope, udharRef, now),
            discountAmount = 0.0,
            sourceDraftUuid = null,
            partyId = resolvedPartyId,
            partyType = resolvedPartyType,
            partyPhone = resolvedPhone
        )

        val paidId = transactionDao.insertTransaction(paidRecord)
        val udharId = transactionDao.insertTransaction(udharRecord)
        return SplitSaleCompletionResult(
            paidTransaction = paidRecord.copy(id = paidId),
            udharTransaction = udharRecord.copy(id = udharId),
            updatedCustomer = savedCustomer,
            stockMovements = movements
        )
    }

    suspend fun processSplitBillSaleAtomic(
        customerName: String,
        totalAmount: Double,
        paidNowAmount: Double,
        paidMode: String,
        cartItems: List<CartItem> = emptyList(),
        notes: String = "",
        discountAmount: Double = 0.0,
        customerPhone: String = "",
        partyId: Long? = null,
        scopeKeyOverride: String? = null
    ): SplitSaleCompletionResult = runAtomicDbTransaction {
        val scope = scopeKeyOverride?.trim()?.takeIf { it.isNotBlank() } ?: _activeScopeKey.value
        executeSplitSaleInsertInsideTransaction(
            scope = scope,
            customerName = customerName,
            totalAmount = totalAmount,
            paidNowAmount = paidNowAmount,
            paidMode = paidMode,
            discountAmount = discountAmount,
            notes = notes,
            cartItems = cartItems,
            sourceDraftUuid = null,
            customerPhone = customerPhone,
            partyId = partyId
        )
    }

    // Business transaction: Sale (UPI or Cash)
    suspend fun processSale(
        customerName: String,
        amount: Double,
        paymentMode: String,
        cartItems: List<CartItem> = emptyList(),
        notes: String = "",
        discountAmount: Double = 0.0,
        customerPhone: String = "",
        partyId: Long? = null
    ): TransactionRecord = runAtomicDbTransaction {
        executeSaleInsertInsideTransaction(
            scope = _activeScopeKey.value,
            customerName = customerName,
            amount = amount,
            discountAmount = discountAmount,
            paymentMode = paymentMode,
            cartItems = cartItems,
            notes = notes,
            sourceDraftUuid = null,
            customerPhone = customerPhone,
            partyId = partyId
        ).transaction
    }

    // Business transaction: Udhar Sale (Credit Sale - deducts inventory stock and records Udhar in Daily Book, Khatavahi, Rojmel, and Customer Udhar balance)
    suspend fun processUdharSale(
        customerName: String,
        amount: Double,
        notes: String = "",
        cartItems: List<CartItem> = emptyList(),
        discountAmount: Double = 0.0,
        customerPhone: String = "",
        partyId: Long? = null
    ): TransactionRecord = runAtomicDbTransaction {
        executeUdharInsertInsideTransaction(
            scope = _activeScopeKey.value,
            customerName = customerName,
            amount = amount,
            discountAmount = discountAmount,
            notes = notes,
            cartItems = cartItems,
            sourceDraftUuid = null,
            customerPhone = customerPhone,
            partyId = partyId
        ).transaction
    }

    // Business transaction: Atomic Purchase / Stock-In updating product, stock movement, supplier, and transaction together
    suspend fun processPurchaseWithProduct(
        productName: String,
        category: String,
        costPrice: Double,
        sellPrice: Double,
        quantity: Double,
        unit: String,
        existingProductId: Long? = null,
        supplierName: String = "",
        supplierPhone: String = "",
        notes: String = "",
        supplierId: Long? = null,
        isCreditPurchase: Boolean = false
    ): Pair<TransactionRecord, ProductItem?> {
        val res = processPurchaseAtomic(
            productName = productName,
            category = category,
            costPrice = costPrice,
            sellPrice = sellPrice,
            quantity = quantity,
            unit = unit,
            existingProductId = existingProductId,
            supplierName = supplierName,
            supplierPhone = supplierPhone,
            notes = notes,
            supplierId = supplierId,
            isCreditPurchase = isCreditPurchase
        )
        return res.transaction to res.product
    }

    suspend fun processPurchaseAtomic(
        productName: String,
        category: String,
        costPrice: Double,
        sellPrice: Double,
        quantity: Double,
        unit: String,
        existingProductId: Long? = null,
        supplierName: String = "",
        supplierPhone: String = "",
        notes: String = "",
        supplierId: Long? = null,
        isCreditPurchase: Boolean = false
    ): PurchaseAtomicResult = runAtomicDbTransaction {
        require(quantity > 0.0) { "Purchase quantity must be positive" }
        val scope = _activeScopeKey.value
        val affectedProduct: ProductItem? = if (existingProductId != null && existingProductId > 0) {
            productDao.incrementStock(existingProductId, quantity, scope)
            productDao.getProductById(existingProductId, scope)
        } else {
            val newProd = ProductItem(
                nameGu = productName,
                nameEn = productName,
                category = category,
                sellPrice = sellPrice,
                costPrice = costPrice,
                stock = quantity,
                unit = unit,
                merchantScopeKey = scope
            )
            val newId = productDao.insertProduct(newProd)
            newProd.copy(id = newId)
        }

        val cleanSupplier = supplierName.trim()
        val cleanPhone = supplierPhone.trim()
        val cleanNotes = notes.trim()
        val totalAmount = costPrice * quantity
        val now = System.currentTimeMillis()
        val ref = "BUY" + (100000..999999).random()

        val savedMovement: StockMovementEntity? = if (affectedProduct != null && stockMovementDao != null) {
            val mov = StockMovementEntity(
                merchantScopeKey = scope,
                productId = affectedProduct.id,
                productName = affectedProduct.nameGu,
                movementType = "IN",
                quantity = quantity,
                unitCost = costPrice,
                referenceId = ref,
                notes = if (cleanSupplier.isNotBlank()) "Stock Purchase In ($cleanSupplier)" else "Stock Purchase In"
            )
            val movId = stockMovementDao.insertStockMovement(mov)
            mov.copy(id = movId)
        } else null

        var updatedSupplier: SupplierEntity? = null
        if (supplierDao != null && (supplierId != null && supplierId > 0L || cleanSupplier.isNotBlank() || cleanPhone.isNotBlank())) {
            val allSuppliers = supplierDao.getSupplierListByScope(scope)
            val existingSup = (supplierId?.takeIf { it > 0L }?.let { id -> supplierDao.getSupplierById(id, scope) })
                ?: cleanSupplier.takeIf { it.isNotBlank() }?.let { name ->
                    val norm = ContactNormalizer.normalizeNameKey(name)
                    allSuppliers.firstOrNull { ContactNormalizer.normalizeNameKey(it.name) == norm }
                }
                ?: cleanPhone.takeIf { it.isNotBlank() }?.let { ph ->
                    allSuppliers.firstOrNull { ContactNormalizer.phonesMatch(it.phone, ph) }
                }
            if (existingSup != null) {
                val resolvedPhone = if (cleanPhone.isNotBlank()) cleanPhone else existingSup.phone
                val nextDue = if (isCreditPurchase) existingSup.balanceDue + totalAmount else existingSup.balanceDue
                if (resolvedPhone != existingSup.phone || nextDue != existingSup.balanceDue) {
                    val patched = existingSup.copy(
                        phone = resolvedPhone,
                        balanceDue = nextDue,
                        updatedAt = now
                    )
                    supplierDao.upsertSupplier(patched)
                    updatedSupplier = patched
                } else {
                    updatedSupplier = existingSup
                }
            } else if (cleanSupplier.isNotBlank()) {
                val created = SupplierEntity(
                    merchantScopeKey = scope,
                    name = cleanSupplier,
                    phone = cleanPhone,
                    balanceDue = if (isCreditPurchase) totalAmount else 0.0,
                    notes = "Auto-created from Purchase",
                    updatedAt = now
                )
                val newSupId = supplierDao.upsertSupplier(created)
                updatedSupplier = created.copy(id = newSupId)
            }
        }

        val resolvedPartyName = updatedSupplier?.name?.takeIf { it.isNotBlank() }
            ?: cleanSupplier.ifBlank { "હોલસેલ સપ્લાયર (Wholesale)" }
        val resolvedPhone = cleanPhone.ifBlank { updatedSupplier?.phone.orEmpty().trim() }
        val resolvedPartyId = updatedSupplier?.id ?: supplierId?.takeIf { it > 0L }
        val resolvedPartyType = if (resolvedPartyId != null) "SUPPLIER" else ""

        val cloudId = buildUniqueCloudId(scope, ref, now)
        val baseLine = com.MyPay.pos.data.model.BillItemsCodec.formatPurchaseLine(
            productName = productName,
            quantity = quantity,
            unit = unit,
            costPrice = costPrice
        )
        val finalSummary = if (cleanNotes.isNotBlank()) "$baseLine\nનોંધ: $cleanNotes" else baseLine

        val record = TransactionRecord(
            customerName = resolvedPartyName,
            upiRef = ref,
            amount = totalAmount,
            type = "BUY",
            paymentMode = if (isCreditPurchase) "ઉધાર" else "ખરીદી",
            timestamp = now,
            itemsSummary = finalSummary,
            entryTitle = "માલ ખરીદી",
            merchantScopeKey = scope,
            isSynced = false,
            cloudId = cloudId,
            partyId = resolvedPartyId,
            partyType = resolvedPartyType,
            partyPhone = resolvedPhone
        )
        val id = transactionDao.insertTransaction(record)
        onAfterTransactionInsertHook?.invoke()

        PurchaseAtomicResult(
            transaction = record.copy(id = id),
            product = affectedProduct,
            supplier = updatedSupplier,
            movement = savedMovement
        )
    }

    // Daily Book manual titled entry - atomic balance + party linking + Rojmel & Khatavahi routing
    suspend fun addDailyBookEntry(
        entryTitle: String,
        partyName: String,
        amount: Double,
        routedType: String,
        paymentMode: String,
        notes: String,
        timestamp: Long = System.currentTimeMillis(),
        partyId: Long? = null,
        partyType: String = "",
        partyPhone: String = ""
    ): TransactionRecord {
        return addDailyBookEntryAtomic(
            entryTitle = entryTitle,
            partyName = partyName,
            amount = amount,
            routedType = routedType,
            paymentMode = paymentMode,
            notes = notes,
            timestamp = timestamp,
            partyId = partyId,
            partyType = partyType,
            partyPhone = partyPhone
        ).transaction
    }

    suspend fun addDailyBookEntryAtomic(
        entryTitle: String,
        partyName: String,
        amount: Double,
        routedType: String,
        paymentMode: String,
        notes: String,
        timestamp: Long = System.currentTimeMillis(),
        partyId: Long? = null,
        partyType: String = "",
        partyPhone: String = ""
    ): DailyBookEntryResult = runAtomicDbTransaction {
        val scope = _activeScopeKey.value
        val prefix = if (routedType == "SELL") "DBJ" else "DBU"
        val cleanTitle = entryTitle.trim().ifBlank { if (routedType == "SELL") "વેચાણ આવક" else "દુકાન ખર્ચ" }
        val cleanParty = partyName.trim().ifBlank { cleanTitle }
        val cleanPhone = partyPhone.trim()
        val normTitleLower = cleanTitle.lowercase(java.util.Locale.ROOT)
        val resolvedMode = paymentMode.trim().ifBlank {
            if (normTitleLower.contains("ઉધાર") || normTitleLower.contains("બાકી")) "ઉધાર"
            else "Cash"
        }
        val normPartyKey = ContactNormalizer.normalizeNameKey(cleanParty)
        val hintedType = partyType.trim().uppercase(java.util.Locale.ROOT)
        val now = System.currentTimeMillis()

        var updatedCustomer: CustomerEntity? = null
        var updatedSupplier: SupplierEntity? = null
        var resolvedPartyId: Long? = partyId?.takeIf { it > 0L }
        var resolvedPartyType: String = hintedType
        var resolvedPhone: String = cleanPhone
        var resolvedCustomerName: String = cleanParty

        val isSupplierTitle = LedgerAccountingEngine.isSupplierPurchaseTitle(cleanTitle)
        val prefersSupplier = hintedType == "SUPPLIER" ||
            (hintedType.isBlank() && isSupplierTitle)

        if (prefersSupplier && supplierDao != null) {
            val allSups = supplierDao.getSupplierListByScope(scope)
            val supMatch = (partyId?.takeIf { it > 0L }?.let { supplierDao.getSupplierById(it, scope) })
                ?: allSups.firstOrNull { ContactNormalizer.normalizeNameKey(it.name) == normPartyKey }
                ?: cleanPhone.takeIf { it.isNotBlank() }?.let { ph -> allSups.firstOrNull { ContactNormalizer.phonesMatch(it.phone, ph) } }
            val isSupplierCredit = routedType == "BUY" &&
                (LedgerAccountingEngine.isUdharMode(resolvedMode) || normTitleLower.contains("ઉધાર") || normTitleLower.contains("બાકી"))
            if (supMatch != null) {
                resolvedPartyId = supMatch.id
                resolvedPartyType = "SUPPLIER"
                resolvedCustomerName = supMatch.name
                resolvedPhone = cleanPhone.ifBlank { supMatch.phone }
                val nextDue = when {
                    isSupplierCredit -> supMatch.balanceDue + amount
                    routedType == "BUY" && supMatch.balanceDue > 0.0 -> (supMatch.balanceDue - amount).coerceAtLeast(0.0)
                    else -> supMatch.balanceDue
                }
                if (nextDue != supMatch.balanceDue || resolvedPhone != supMatch.phone) {
                    val savedSup = supMatch.copy(balanceDue = nextDue, phone = resolvedPhone, updatedAt = now)
                    supplierDao.upsertSupplier(savedSup)
                    updatedSupplier = savedSup
                }
            } else if (partyName.trim().isNotBlank()) {
                val createdSup = SupplierEntity(
                    merchantScopeKey = scope,
                    name = partyName.trim(),
                    phone = cleanPhone,
                    balanceDue = if (isSupplierCredit) amount else 0.0,
                    notes = "Auto-created from Daily Book ($cleanTitle)",
                    updatedAt = now
                )
                val newSupId = supplierDao.upsertSupplier(createdSup)
                val savedSup = createdSup.copy(id = newSupId)
                updatedSupplier = savedSup
                resolvedPartyId = newSupId
                resolvedPartyType = "SUPPLIER"
                resolvedCustomerName = savedSup.name
                resolvedPhone = cleanPhone
            }
        } else if (customerDao != null) {
            val allCusts = customerDao.getCustomerListByScope(scope)
            val custMatch = (partyId?.takeIf { it > 0L && (hintedType == "CUSTOMER" || hintedType.isBlank()) }
                ?.let { customerDao.getCustomerById(it, scope) })
                ?: allCusts.firstOrNull { ContactNormalizer.normalizeNameKey(it.name) == normPartyKey }
                ?: cleanPhone.takeIf { it.isNotBlank() }?.let { ph -> allCusts.firstOrNull { ContactNormalizer.phonesMatch(it.phone, ph) } }

            val candidateTx = TransactionRecord(
                customerName = cleanParty,
                upiRef = "",
                amount = amount,
                type = routedType,
                paymentMode = resolvedMode,
                entryTitle = cleanTitle,
                partyType = hintedType
            )
            val isUdharSaleEntry = LedgerAccountingEngine.isCustomerUdharSale(candidateTx)
            val isCollectionEntry = LedgerAccountingEngine.isCustomerCollection(candidateTx)

            if (custMatch != null) {
                resolvedPartyId = custMatch.id
                resolvedPartyType = "CUSTOMER"
                resolvedCustomerName = custMatch.name
                resolvedPhone = cleanPhone.ifBlank { custMatch.phone }
                val nextBalance = when {
                    isCollectionEntry && custMatch.udharBalance > 0.0 ->
                        (custMatch.udharBalance - amount).coerceAtLeast(0.0)
                    isUdharSaleEntry ->
                        custMatch.udharBalance + amount
                    else -> custMatch.udharBalance
                }
                if (nextBalance != custMatch.udharBalance || resolvedPhone != custMatch.phone) {
                    val savedCust = custMatch.copy(udharBalance = nextBalance, phone = resolvedPhone, updatedAt = now)
                    customerDao.upsertCustomer(savedCust)
                    updatedCustomer = savedCust
                }
            } else if (isUdharSaleEntry && partyName.trim().isNotBlank()) {
                val created = CustomerEntity(
                    merchantScopeKey = scope,
                    name = partyName.trim(),
                    phone = cleanPhone,
                    udharBalance = amount,
                    notes = "Auto-created from Daily Book ($cleanTitle)",
                    updatedAt = now
                )
                val newCustId = customerDao.upsertCustomer(created)
                val savedCust = created.copy(id = newCustId)
                updatedCustomer = savedCust
                resolvedPartyId = newCustId
                resolvedPartyType = "CUSTOMER"
                resolvedPhone = cleanPhone
            } else if (hintedType.isBlank() && supplierDao != null) {
                val allSups = supplierDao.getSupplierListByScope(scope)
                val supFallback = allSups.firstOrNull { ContactNormalizer.normalizeNameKey(it.name) == normPartyKey }
                    ?: cleanPhone.takeIf { it.isNotBlank() }?.let { ph -> allSups.firstOrNull { ContactNormalizer.phonesMatch(it.phone, ph) } }
                if (supFallback != null) {
                    resolvedPartyId = supFallback.id
                    resolvedPartyType = "SUPPLIER"
                    resolvedCustomerName = supFallback.name
                    resolvedPhone = cleanPhone.ifBlank { supFallback.phone }
                    val isSupCredit = routedType == "BUY" && LedgerAccountingEngine.isUdharMode(resolvedMode)
                    val nextDue = when {
                        isSupCredit -> supFallback.balanceDue + amount
                        routedType == "BUY" && supFallback.balanceDue > 0.0 -> (supFallback.balanceDue - amount).coerceAtLeast(0.0)
                        else -> supFallback.balanceDue
                    }
                    if (nextDue != supFallback.balanceDue || resolvedPhone != supFallback.phone) {
                        val savedSup = supFallback.copy(balanceDue = nextDue, phone = resolvedPhone, updatedAt = now)
                        supplierDao.upsertSupplier(savedSup)
                        updatedSupplier = savedSup
                    }
                }
            }
        }

        val ref = prefix + (100000..999999).random()
        val cloudId = buildUniqueCloudId(scope, ref, timestamp)
        val record = TransactionRecord(
            customerName = resolvedCustomerName,
            upiRef = ref,
            amount = amount,
            type = routedType,
            paymentMode = resolvedMode,
            timestamp = timestamp,
            itemsSummary = notes.trim().ifBlank { cleanTitle },
            entryTitle = cleanTitle,
            merchantScopeKey = scope,
            isSynced = false,
            cloudId = cloudId,
            partyId = resolvedPartyId,
            partyType = resolvedPartyType,
            partyPhone = resolvedPhone
        )
        val id = transactionDao.insertTransaction(record)
        DailyBookEntryResult(
            transaction = record.copy(id = id),
            updatedCustomer = updatedCustomer,
            updatedSupplier = updatedSupplier
        )
    }

    /**
     * Applies (multiplier = +1.0) or reverses (multiplier = -1.0) a transaction's balance effect
     * on its linked CustomerEntity or SupplierEntity inside an active atomic Room transaction.
     */
    private suspend fun applyPartyBalanceDeltaInsideTransaction(
        scope: String,
        tx: TransactionRecord,
        multiplier: Double,
        now: Long
    ): Pair<CustomerEntity?, SupplierEntity?> {
        val isSupplierTx = tx.partyType.equals("SUPPLIER", ignoreCase = true) ||
            LedgerAccountingEngine.isSupplierUdharPurchase(tx) ||
            LedgerAccountingEngine.isSupplierPayment(tx)

        if (isSupplierTx) {
            val delta = LedgerAccountingEngine.supplierBalanceDelta(tx)
            if (delta == 0.0 || supplierDao == null) return null to null
            val allSuppliers = supplierDao.getSupplierListByScope(scope)
            val matchedSup = (tx.partyId?.takeIf { it > 0L }?.let { supplierDao.getSupplierById(it, scope) })
                ?: tx.customerName.trim().takeIf { it.isNotBlank() }?.let { name ->
                    val norm = ContactNormalizer.normalizeNameKey(name)
                    allSuppliers.firstOrNull { ContactNormalizer.normalizeNameKey(it.name) == norm }
                }
                ?: tx.partyPhone.trim().takeIf { it.isNotBlank() }?.let { ph ->
                    allSuppliers.firstOrNull { ContactNormalizer.phonesMatch(it.phone, ph) }
                }
                ?: return null to null
            val nextDue = (matchedSup.balanceDue + delta * multiplier).coerceAtLeast(0.0)
            if (nextDue == matchedSup.balanceDue) return null to null
            val savedSup = matchedSup.copy(balanceDue = nextDue, updatedAt = now)
            supplierDao.upsertSupplier(savedSup)
            return null to savedSup
        }

        val delta = LedgerAccountingEngine.customerBalanceDelta(tx)
        if (delta == 0.0 || customerDao == null) return null to null
        val matchedCust = resolveCustomerForSaleInternal(
            scope = scope,
            partyId = tx.partyId,
            customerName = tx.customerName,
            customerPhone = tx.partyPhone
        ) ?: return null to null
        val nextBal = (matchedCust.udharBalance + delta * multiplier).coerceAtLeast(0.0)
        if (nextBal == matchedCust.udharBalance) return null to null
        val savedCust = matchedCust.copy(udharBalance = nextBal, updatedAt = now)
        customerDao.upsertCustomer(savedCust)
        return savedCust to null
    }

    /**
     * Atomically deletes a transaction and reverses its udharBalance / balanceDue effect
     * on the linked Customer or Supplier inside a single DB transaction.
     */
    suspend fun deleteTransactionAtomic(
        transactionId: Long,
        scopeKey: String = _activeScopeKey.value
    ): TransactionMutationResult = runAtomicDbTransaction {
        val existing = transactionDao.getTransactionById(transactionId, scopeKey)
            ?: return@runAtomicDbTransaction TransactionMutationResult()
        val now = System.currentTimeMillis()
        val (updatedCust, updatedSup) = applyPartyBalanceDeltaInsideTransaction(
            scope = scopeKey,
            tx = existing,
            multiplier = -1.0,
            now = now
        )
        transactionDao.deleteTransactionById(existing.id, scopeKey)
        TransactionMutationResult(
            transaction = existing,
            affectedCustomers = listOfNotNull(updatedCust),
            affectedSuppliers = listOfNotNull(updatedSup)
        )
    }

    /**
     * Atomically updates a transaction: reverses the old balance effect on the old party,
     * applies the new balance effect on the new party, and updates the transaction row.
     */
    suspend fun updateTransactionAtomic(
        updated: TransactionRecord,
        scopeKey: String = _activeScopeKey.value
    ): TransactionMutationResult = runAtomicDbTransaction {
        val existing = transactionDao.getTransactionById(updated.id, scopeKey)
            ?: return@runAtomicDbTransaction TransactionMutationResult()
        require(updated.type == "SELL" || updated.type == "BUY") {
            "Transaction type must be SELL or BUY"
        }
        require(updated.amount > 0.0) {
            "Transaction amount must be positive"
        }
        val now = System.currentTimeMillis()
        val sanitized = updated.copy(
            merchantScopeKey = scopeKey,
            cloudId = existing.cloudId,
            isSynced = false
        )
        val customersById = LinkedHashMap<Long, CustomerEntity>()
        val suppliersById = LinkedHashMap<Long, SupplierEntity>()

        val (revCust, revSup) = applyPartyBalanceDeltaInsideTransaction(
            scope = scopeKey,
            tx = existing,
            multiplier = -1.0,
            now = now
        )
        revCust?.let { customersById[it.id] = it }
        revSup?.let { suppliersById[it.id] = it }

        val (newCust, newSup) = applyPartyBalanceDeltaInsideTransaction(
            scope = scopeKey,
            tx = sanitized,
            multiplier = 1.0,
            now = now
        )
        newCust?.let { customersById[it.id] = it }
        newSup?.let { suppliersById[it.id] = it }

        transactionDao.updateTransaction(sanitized)
        TransactionMutationResult(
            transaction = sanitized,
            affectedCustomers = customersById.values.toList(),
            affectedSuppliers = suppliersById.values.toList()
        )
    }

    suspend fun seedCategoryProducts(categoryName: String): List<ProductItem> {
        val scope = _activeScopeKey.value
        productDao.deleteProductsByScope(scope)
        val items = com.MyPay.pos.data.model.ShopMasterCatalog
            .templatesForShopCategory(categoryName)
            .map { it.toProductItem() }
        val inserted = mutableListOf<ProductItem>()
        for (item in items) {
            val scoped = item.copy(merchantScopeKey = scope)
            val id = productDao.insertProduct(scoped)
            inserted.add(scoped.copy(id = id))
        }
        return inserted
    }

    // ==================== SINGLE SOURCE OF TRUTH: ITEM LIST & BULK IMPORT ====================

    suspend fun getMerchantCatalogItems(scopeKey: String = _activeScopeKey.value): List<ShopCatalogItem> {
        return merchantCatalogDao?.getCatalogListByScope(scopeKey)?.map { it.toShopCatalogItem() } ?: emptyList()
    }

    suspend fun upsertMerchantCatalogItem(
        item: ShopCatalogItem,
        scopeKey: String = _activeScopeKey.value
    ) = runAtomicDbTransaction {
        val dao = merchantCatalogDao ?: return@runAtomicDbTransaction
        val existing = dao.getByCatalogItemId(scopeKey, item.id.trim())
        val entity = item.toCatalogEntity(scopeKey).copy(id = existing?.id ?: 0L)
        dao.upsertCatalogItem(entity)
        syncCatalogMasterToInventoryInternal(item, scopeKey)
    }

    suspend fun upsertMerchantCatalogItems(
        items: List<ShopCatalogItem>,
        scopeKey: String = _activeScopeKey.value
    ) = runAtomicDbTransaction {
        val dao = merchantCatalogDao ?: return@runAtomicDbTransaction
        if (items.isEmpty()) return@runAtomicDbTransaction
        val existingMap = dao.getCatalogListByScope(scopeKey).associateBy { it.catalogItemId }
        val toSave = items.map { item ->
            val existing = existingMap[item.id.trim()]
            item.toCatalogEntity(scopeKey).copy(id = existing?.id ?: 0L)
        }
        dao.upsertCatalogItems(toSave)
    }

    suspend fun deleteMerchantCatalogItem(
        catalogItemId: String,
        scopeKey: String = _activeScopeKey.value
    ) {
        merchantCatalogDao?.deleteByCatalogItemId(scopeKey, catalogItemId.trim())
    }

    /**
     * Single Source of Truth sync: updates Name, Category, Unit, Secondary Unit, GST, HSN, SKU, Barcode,
     * and Description on any Inventory item linked by stable Product ID (catalogItemId) while preserving live stock.
     */
    suspend fun syncCatalogMasterToInventory(
        updatedCatalogItem: ShopCatalogItem,
        scopeKey: String = _activeScopeKey.value
    ): Int {
        return syncCatalogMasterToInventoryInternal(updatedCatalogItem, scopeKey)
    }

    private suspend fun syncCatalogMasterToInventoryInternal(
        updatedCatalogItem: ShopCatalogItem,
        scopeKey: String
    ): Int {
        val cleanCatalogId = updatedCatalogItem.id.trim()
        if (cleanCatalogId.isBlank()) return 0
        return productDao.syncMasterFieldsByCatalogItemId(
            catalogItemId = cleanCatalogId,
            scopeKey = scopeKey,
            nameGu = updatedCatalogItem.nameGu.trim(),
            nameEn = updatedCatalogItem.nameEn.ifBlank { updatedCatalogItem.nameGu }.trim(),
            category = updatedCatalogItem.category.trim(),
            unit = updatedCatalogItem.unit.trim().ifBlank { "નંગ (Pcs)" },
            secondaryUnit = updatedCatalogItem.secondaryUnit.trim(),
            gstPercent = updatedCatalogItem.gstPercent.coerceIn(0.0, 100.0),
            hsnCode = updatedCatalogItem.hsnCode.trim().uppercase(java.util.Locale.ENGLISH),
            itemCode = updatedCatalogItem.itemCode.trim(),
            barcode = updatedCatalogItem.barcode.trim(),
            description = updatedCatalogItem.description.trim()
        )
    }

    /**
     * Atomically executes a validated Bulk Import into the merchant's Item List ONLY (Rule 1).
     * Never inserts directly into Inventory. Rolls back completely on any failure.
     * Supports idempotent offline queueing for later cloud sync.
     */
    suspend fun executeBulkCatalogImportTransactional(
        preview: BulkImportPreviewResult,
        selectedCategoryKeys: Set<String> = emptySet(),
        allowNewCategories: Boolean = true,
        scopeKey: String = _activeScopeKey.value,
        authUid: String = "",
        merchantId: String = "",
        idempotencyKey: String = "bulk_${java.util.UUID.randomUUID().toString().replace("-", "").take(16)}",
        enqueueOfflineSync: Boolean = true,
        shopType: String = "",
        onProgress: ((Float) -> Unit)? = null
    ): BulkImportExecutionResult {
        val dao = merchantCatalogDao
            ?: return BulkImportExecutionResult(
                success = false,
                idempotencyKey = idempotencyKey,
                fileName = preview.fileName,
                totalRows = preview.totalRows,
                validRows = preview.validItems,
                insertedCount = 0,
                updatedCount = 0,
                skippedCount = 0,
                failedCount = preview.invalidItems,
                newCategoriesAdded = emptyList(),
                importedCatalogItems = emptyList(),
                errorMessage = "Catalog storage is unavailable"
            )

        val now = System.currentTimeMillis()
        val cleanScope = scopeKey.trim().ifBlank { _activeScopeKey.value }
        val cleanShopType = shopType.trim()
        val cleanMerchantId = merchantId.trim().ifBlank {
            cleanScope.substringAfter("::", "").trim()
        }

        val normalizedCategoryFilter = selectedCategoryKeys
            .map { BulkImportValidator.normalizeCategoryKey(it) }
            .filter { it.isNotBlank() }
            .toSet()

        val candidateRows = if (normalizedCategoryFilter.isEmpty()) {
            preview.rows
        } else {
            preview.rows.filter {
                BulkImportValidator.normalizeCategoryKey(it.normalizedCategory) in normalizedCategoryFilter
            }
        }

        val pendingNewCats = candidateRows
            .filter {
                it.isNewCategory &&
                    (it.status == RowValidationStatus.NEW_ITEM || it.status == RowValidationStatus.UPDATE_EXISTING)
            }
            .map { it.normalizedCategory }
            .distinctBy { BulkImportValidator.normalizeCategoryKey(it) }

        if (pendingNewCats.isNotEmpty() && !allowNewCategories) {
            return BulkImportExecutionResult(
                success = false,
                idempotencyKey = idempotencyKey,
                fileName = preview.fileName,
                totalRows = candidateRows.size,
                validRows = candidateRows.count { it.status != RowValidationStatus.INVALID_DATA && it.status != RowValidationStatus.DUPLICATE },
                insertedCount = 0,
                updatedCount = 0,
                skippedCount = 0,
                failedCount = 0,
                newCategoriesAdded = emptyList(),
                importedCatalogItems = emptyList(),
                errorMessage = "Please approve new categories before importing (${pendingNewCats.joinToString(", ")})"
            )
        }

        return try {
            runAtomicDbTransaction {
                // Idempotency replay check: if already imported with this key, return safely without duplicates
                val existingHistory = bulkImportHistoryDao?.getByIdempotencyKey(cleanScope, idempotencyKey)
                if (existingHistory != null) {
                    return@runAtomicDbTransaction BulkImportExecutionResult(
                        success = true,
                        idempotencyKey = idempotencyKey,
                        fileName = existingHistory.fileName,
                        totalRows = existingHistory.totalRows,
                        validRows = existingHistory.validRows,
                        insertedCount = existingHistory.insertedCount,
                        updatedCount = existingHistory.updatedCount,
                        skippedCount = existingHistory.skippedCount,
                        failedCount = existingHistory.failedCount,
                        newCategoriesAdded = emptyList(),
                        importedCatalogItems = emptyList(),
                        historyEntry = existingHistory
                    )
                }

                val existingMap = dao.getCatalogListByScope(cleanScope).associateBy { it.catalogItemId }
                val entitiesToUpsert = ArrayList<MerchantCatalogItemEntity>(candidateRows.size)
                val importedItems = ArrayList<ShopCatalogItem>(candidateRows.size)
                val updatedItemsToSyncInventory = ArrayList<ShopCatalogItem>()

                var insertedCount = 0
                var updatedCount = 0
                var skippedCount = 0
                var failedCount = 0
                var validRowsCount = 0

                val totalSteps = candidateRows.size.coerceAtLeast(1)
                candidateRows.forEachIndexed { idx, row ->
                    when (row.status) {
                        RowValidationStatus.NEW_ITEM -> {
                            validRowsCount++
                            val catalogItem = row.toShopCatalogItem(now).copy(shopType = cleanShopType)
                            val existingRowId = existingMap[catalogItem.id]?.id ?: 0L
                            entitiesToUpsert.add(catalogItem.toCatalogEntity(cleanScope).copy(id = existingRowId))
                            importedItems.add(catalogItem)
                            insertedCount++
                        }
                        RowValidationStatus.UPDATE_EXISTING -> {
                            validRowsCount++
                            val baseItem = row.toShopCatalogItem(now)
                            val resolvedShopType = cleanShopType.ifBlank { existingMap[baseItem.id]?.shopType.orEmpty() }
                            val catalogItem = baseItem.copy(shopType = resolvedShopType)
                            val existingRowId = existingMap[catalogItem.id]?.id ?: 0L
                            entitiesToUpsert.add(catalogItem.toCatalogEntity(cleanScope).copy(id = existingRowId))
                            importedItems.add(catalogItem)
                            updatedItemsToSyncInventory.add(catalogItem)
                            updatedCount++
                        }
                        RowValidationStatus.ALREADY_EXISTS -> {
                            validRowsCount++
                            skippedCount++
                        }
                        RowValidationStatus.DUPLICATE -> {
                            skippedCount++
                        }
                        RowValidationStatus.INVALID_DATA -> {
                            failedCount++
                        }
                    }
                    if (idx % 50 == 0 || idx == candidateRows.lastIndex) {
                        onProgress?.invoke(((idx + 1).toFloat() / totalSteps.toFloat()).coerceIn(0f, 0.85f))
                    }
                }

                // Optional test fault injection BEFORE commit to verify atomic rollback!
                val injectedError = simulateNextBulkImportError
                if (!injectedError.isNullOrBlank()) {
                    simulateNextBulkImportError = null
                    throw IllegalStateException(injectedError)
                }

                if (entitiesToUpsert.isNotEmpty()) {
                    dao.upsertCatalogItems(entitiesToUpsert)
                }

                // Single Source of Truth propagation for updated existing items
                for (updatedItem in updatedItemsToSyncInventory) {
                    syncCatalogMasterToInventoryInternal(updatedItem, cleanScope)
                }

                val shouldQueueSync = enqueueOfflineSync &&
                    offlineSyncQueueDao != null &&
                    cleanMerchantId.isNotBlank() &&
                    entitiesToUpsert.isNotEmpty()

                val history = BulkImportHistoryEntity(
                    merchantScopeKey = cleanScope,
                    merchantId = cleanMerchantId,
                    idempotencyKey = idempotencyKey,
                    fileName = preview.fileName.ifBlank { "manual_import" },
                    sourceType = preview.sourceType.name,
                    totalRows = candidateRows.size,
                    validRows = validRowsCount,
                    insertedCount = insertedCount,
                    updatedCount = updatedCount,
                    skippedCount = skippedCount,
                    failedCount = failedCount,
                    newCategoriesCount = pendingNewCats.size,
                    syncStatus = if (shouldQueueSync) "PENDING_SYNC" else "LOCAL_ONLY",
                    errorSummary = "",
                    importedAt = now
                )
                val historyRowId = bulkImportHistoryDao?.insertHistory(history) ?: 0L

                if (shouldQueueSync) {
                    val itemsJsonArray = org.json.JSONArray()
                    for (item in importedItems) {
                        itemsJsonArray.put(
                            org.json.JSONObject().apply {
                                put("item_id", item.id)
                                put("name_gu", item.nameGu)
                                put("name_en", item.nameEn)
                                put("category", item.category)
                                put("shop_type", item.shopType)
                                put("item_code", item.itemCode)
                                put("barcode", item.barcode)
                                put("hsn_code", item.hsnCode)
                                put("gst_percent", item.gstPercent)
                                put("tax_included", item.taxIncluded)
                                put("unit", item.unit)
                                put("secondary_unit", item.secondaryUnit)
                                put("conversion_rate", item.conversionRate)
                                put("cost_price", item.costPrice)
                                put("sell_price", item.sellPrice)
                                put("default_stock", item.defaultStock)
                                put("min_stock_alert", item.minStockAlert)
                                put("description", item.description)
                                put("updated_at", item.updatedAt)
                            }
                        )
                    }
                    val queuePayload = org.json.JSONObject().apply {
                        put("idempotency_key", idempotencyKey)
                        put("merchant_id", cleanMerchantId)
                        put("file_name", history.fileName)
                        put("source_type", history.sourceType)
                        put("total_rows", history.totalRows)
                        put("valid_rows", history.validRows)
                        put("inserted_count", history.insertedCount)
                        put("updated_count", history.updatedCount)
                        put("skipped_count", history.skippedCount)
                        put("failed_count", history.failedCount)
                        put("new_categories_count", history.newCategoriesCount)
                        put("items", itemsJsonArray)
                    }
                    offlineSyncQueueDao?.enqueue(
                        OfflineSyncQueueItem(
                            authUid = authUid.trim(),
                            merchantId = cleanMerchantId,
                            scopeKey = cleanScope,
                            operationType = "INSERT",
                            tableName = "bulk_import_catalog",
                            localRecordId = historyRowId,
                            payloadJson = queuePayload.toString(),
                            createdAt = now,
                            updatedAt = now
                        )
                    )
                }

                onProgress?.invoke(1f)
                BulkImportExecutionResult(
                    success = true,
                    idempotencyKey = idempotencyKey,
                    fileName = history.fileName,
                    totalRows = candidateRows.size,
                    validRows = validRowsCount,
                    insertedCount = insertedCount,
                    updatedCount = updatedCount,
                    skippedCount = skippedCount,
                    failedCount = failedCount,
                    newCategoriesAdded = pendingNewCats,
                    importedCatalogItems = importedItems,
                    historyEntry = history.copy(id = historyRowId)
                )
            }
        } catch (e: Exception) {
            BulkImportExecutionResult(
                success = false,
                idempotencyKey = idempotencyKey,
                fileName = preview.fileName,
                totalRows = candidateRows.size,
                validRows = 0,
                insertedCount = 0,
                updatedCount = 0,
                skippedCount = 0,
                failedCount = candidateRows.size,
                newCategoriesAdded = emptyList(),
                importedCatalogItems = emptyList(),
                errorMessage = e.message ?: "Bulk import failed and was rolled back"
            )
        }
    }

    /**
     * Adds selected Item List items to Inventory transactionally using stable Product IDs (Rules 3-8 & 10).
     * Verifies merchant scope ownership, prevents duplicate Inventory entries, initializes Opening Stock (or 0),
     * and returns a structured report of added vs skipped items.
     */
    suspend fun addCatalogItemsToInventoryTransactional(
        selectedItems: List<ShopCatalogItem>,
        scopeKey: String = _activeScopeKey.value,
        allowedCatalogIdsForMerchant: Set<String>? = null
    ): InventoryAddReport = runAtomicDbTransaction {
        val cleanScope = scopeKey.trim().ifBlank { _activeScopeKey.value }
        val existingInventory = productDao.getProductListByScope(cleanScope)

        val existingByCatalogId = existingInventory
            .mapNotNull { p -> p.catalogItemId?.takeIf { it.isNotBlank() }?.let { it to p } }
            .toMap()
            .toMutableMap()
        val existingByNameAndCat = existingInventory
            .associateBy {
                "${BulkImportValidator.normalizeCategoryKey(it.category)}::${BulkImportValidator.normalizeItemNameKey(it.nameGu)}"
            }
            .toMutableMap()

        val addedProducts = mutableListOf<ProductItem>()
        val skippedItems = mutableListOf<ShopCatalogItem>()
        var unauthorizedCount = 0
        val now = System.currentTimeMillis()

        for (catalogItem in selectedItems) {
            val stableId = catalogItem.id.trim()
            if (stableId.isBlank() || catalogItem.nameGu.isBlank()) {
                skippedItems.add(catalogItem)
                continue
            }
            // Rule 10: verify item belongs to active merchant's Item List when ownership set is provided
            if (allowedCatalogIdsForMerchant != null && stableId !in allowedCatalogIdsForMerchant) {
                unauthorizedCount++
                skippedItems.add(catalogItem)
                continue
            }

            val compositeKey = "${BulkImportValidator.normalizeCategoryKey(catalogItem.category)}::${BulkImportValidator.normalizeItemNameKey(catalogItem.nameGu)}"
            val alreadyInInventory = existingByCatalogId.containsKey(stableId) ||
                existingByNameAndCat.containsKey(compositeKey)

            if (alreadyInInventory) {
                // Rule 6: Duplicate prevention — skip cleanly
                skippedItems.add(catalogItem)
                continue
            }

            // Rule 5, 7, 8: Map Product ID + master fields + Opening Stock (or 0) + Purchase/Selling Price
            val openingQty = catalogItem.defaultStock.coerceAtLeast(0.0)
            val newProduct = catalogItem.toProductItem(
                stockOverride = openingQty,
                sellPriceOverride = catalogItem.sellPrice.coerceAtLeast(0.0),
                costPriceOverride = catalogItem.costPrice.coerceAtLeast(0.0)
            ).copy(
                merchantScopeKey = cleanScope,
                catalogItemId = stableId,
                openingStock = openingQty
            )

            val insertedId = productDao.insertProduct(newProduct)
            val savedProduct = newProduct.copy(id = insertedId)
            existingByCatalogId[stableId] = savedProduct
            existingByNameAndCat[compositeKey] = savedProduct
            addedProducts.add(savedProduct)

            if (openingQty > 0.0) {
                stockMovementDao?.insertStockMovement(
                    StockMovementEntity(
                        merchantScopeKey = cleanScope,
                        productId = insertedId,
                        productName = savedProduct.nameGu,
                        movementType = "IN",
                        quantity = openingQty,
                        unitCost = savedProduct.costPrice,
                        referenceId = "OPENING_$stableId",
                        notes = "Opening stock initialized from Item List",
                        createdAt = now
                    )
                )
            }
        }

        InventoryAddReport(
            requestedCount = selectedItems.size,
            addedProducts = addedProducts,
            skippedItems = skippedItems,
            unauthorizedCount = unauthorizedCount
        )
    }

    suspend fun getBulkImportHistoryList(scopeKey: String = _activeScopeKey.value): List<BulkImportHistoryEntity> {
        return bulkImportHistoryDao?.getHistoryListByScope(scopeKey) ?: emptyList()
    }

    /**
     * Records a local SQLite audit log row for a merchant batch product creation event.
     * Strictly stamped with the repository's active merchant scope so logs can never
     * cross merchant boundaries.
     */
    suspend fun recordBatchProductAuditLog(
        merchantId: String,
        variantsCreated: Int,
        triggeringScreen: String,
        itemSummary: String = "",
        savedToCustomCatalog: Boolean = false,
        createdAt: Long = System.currentTimeMillis()
    ): Long {
        val dao = batchProductAuditLogDao ?: return 0L
        val activeScope = _activeScopeKey.value.trim()
        if (activeScope.isBlank() || variantsCreated <= 0) return 0L
        val cleanScreen = triggeringScreen.trim().ifBlank { "UNKNOWN" }
        val entry = BatchProductAuditLogEntity(
            merchantScopeKey = activeScope,
            merchantId = merchantId.trim(),
            variantsCreated = variantsCreated,
            triggeringScreen = cleanScreen,
            itemSummary = itemSummary.trim().take(240),
            savedToCustomCatalog = savedToCustomCatalog,
            createdAt = createdAt
        )
        return dao.insertAuditLog(entry)
    }

    /**
     * Returns batch product creation audit logs STRICTLY for the active merchant scope.
     */
    suspend fun getBatchProductAuditLogs(): List<BatchProductAuditLogEntity> {
        val activeScope = _activeScopeKey.value.trim()
        if (activeScope.isBlank()) return emptyList()
        return batchProductAuditLogDao?.getAuditLogsListByScope(activeScope) ?: emptyList()
    }

    suspend fun updateBulkImportHistorySyncStatus(
        scopeKey: String,
        idempotencyKey: String,
        syncStatus: String,
        errorSummary: String = ""
    ) {
        bulkImportHistoryDao?.updateSyncStatusByIdempotencyKey(
            scopeKey = scopeKey,
            idempotencyKey = idempotencyKey,
            syncStatus = syncStatus,
            errorSummary = errorSummary
        )
    }

    suspend fun getProductByCatalogItemId(
        catalogItemId: String,
        scopeKey: String = _activeScopeKey.value
    ): ProductItem? {
        return productDao.getProductByCatalogItemId(catalogItemId, scopeKey)
    }

    companion object {
        fun isGenericWalkInCustomerName(name: String): Boolean {
            val clean = name.trim().lowercase(java.util.Locale.ROOT)
            if (clean.isBlank()) return true
            return clean == "walk-in" ||
                clean == "walkin" ||
                clean == "walk in" ||
                clean == "walk-in customer" ||
                clean == "counter" ||
                clean == "counter customer" ||
                clean == "cash customer" ||
                clean.contains("walk-in") ||
                clean.contains("walkin") ||
                clean.contains("કાઉન્ટર") ||
                clean.contains("વૉક-ઇન") ||
                clean.contains("વોક-ઇન") ||
                clean.contains("વૉક ઇન") ||
                clean.contains("वॉक-इन") ||
                clean.contains("काउंटर")
        }
    }
}
