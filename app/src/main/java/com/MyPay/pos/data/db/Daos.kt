package com.MyPay.pos.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.MyPay.pos.data.model.BatchProductAuditLogEntity
import com.MyPay.pos.data.model.BulkImportHistoryEntity
import com.MyPay.pos.data.model.CustomerEntity
import com.MyPay.pos.data.model.MerchantCatalogItemEntity
import com.MyPay.pos.data.model.OfflineSyncQueueItem
import com.MyPay.pos.data.model.ProductItem
import com.MyPay.pos.data.model.StockMovementEntity
import com.MyPay.pos.data.model.SupplierEntity
import com.MyPay.pos.data.model.TransactionDraftEntity
import com.MyPay.pos.data.model.TransactionRecord
import kotlinx.coroutines.flow.Flow

@Dao
interface ProductDao {
    @Query("SELECT * FROM products WHERE merchantScopeKey = :scopeKey ORDER BY nameGu ASC")
    fun getProductsByScope(scopeKey: String): Flow<List<ProductItem>>

    @Query("SELECT * FROM products WHERE merchantScopeKey = :scopeKey ORDER BY nameGu ASC")
    suspend fun getProductListByScope(scopeKey: String): List<ProductItem>

    @Query("SELECT * FROM products WHERE merchantScopeKey = :scopeKey AND stock <= minStockAlert ORDER BY stock ASC")
    fun getLowStockProductsByScope(scopeKey: String): Flow<List<ProductItem>>

    @Query("SELECT * FROM products WHERE id = :id AND merchantScopeKey = :scopeKey LIMIT 1")
    suspend fun getProductById(id: Long, scopeKey: String): ProductItem?

    @Query("SELECT COUNT(*) FROM products WHERE id = :id AND merchantScopeKey <> :scopeKey")
    suspend fun countOtherScopeById(id: Long, scopeKey: String): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProduct(product: ProductItem): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProducts(products: List<ProductItem>)

    @Query(
        "UPDATE products SET nameGu = :nameGu, nameEn = :nameEn, category = :category, " +
            "sellPrice = :sellPrice, costPrice = :costPrice, stock = :stock, unit = :unit, " +
            "minStockAlert = :minStockAlert WHERE id = :id AND merchantScopeKey = :scopeKey"
    )
    suspend fun updateProductByScope(
        id: Long,
        scopeKey: String,
        nameGu: String,
        nameEn: String,
        category: String,
        sellPrice: Double,
        costPrice: Double,
        stock: Double,
        unit: String,
        minStockAlert: Double
    ): Int

    @Query("UPDATE products SET stock = stock + :qty WHERE id = :id AND merchantScopeKey = :scopeKey")
    suspend fun incrementStock(id: Long, qty: Double, scopeKey: String)

    @Query("UPDATE products SET stock = MAX(0.0, ROUND(stock - :qty, 4)) WHERE id = :id AND merchantScopeKey = :scopeKey AND (stock + 0.000001) >= :qty")
    suspend fun decrementStock(id: Long, qty: Double, scopeKey: String): Int

    @Query("SELECT * FROM products WHERE catalogItemId = :catalogItemId AND merchantScopeKey = :scopeKey LIMIT 1")
    suspend fun getProductByCatalogItemId(catalogItemId: String, scopeKey: String): ProductItem?

    @Query(
        "UPDATE products SET nameGu = :nameGu, nameEn = :nameEn, category = :category, " +
            "unit = :unit, secondaryUnit = :secondaryUnit, gstPercent = :gstPercent, " +
            "hsnCode = :hsnCode, itemCode = :itemCode, barcode = :barcode, description = :description " +
            "WHERE catalogItemId = :catalogItemId AND merchantScopeKey = :scopeKey"
    )
    suspend fun syncMasterFieldsByCatalogItemId(
        catalogItemId: String,
        scopeKey: String,
        nameGu: String,
        nameEn: String,
        category: String,
        unit: String,
        secondaryUnit: String,
        gstPercent: Double,
        hsnCode: String,
        itemCode: String,
        barcode: String,
        description: String
    ): Int

    @Query("DELETE FROM products WHERE id = :id AND merchantScopeKey = :scopeKey")
    suspend fun deleteProduct(id: Long, scopeKey: String)

    @Query("DELETE FROM products WHERE id = :id AND merchantScopeKey = :scopeKey")
    suspend fun deleteProductById(id: Long, scopeKey: String): Int

    @Query("DELETE FROM products WHERE merchantScopeKey = :scopeKey")
    suspend fun deleteProductsByScope(scopeKey: String)
}

@Dao
interface TransactionDao {
    @Query("SELECT * FROM transactions WHERE merchantScopeKey = :scopeKey ORDER BY timestamp DESC")
    fun getTransactionsByScope(scopeKey: String): Flow<List<TransactionRecord>>

    @Query("SELECT * FROM transactions WHERE merchantScopeKey = :scopeKey ORDER BY timestamp DESC")
    suspend fun getTransactionListByScope(scopeKey: String): List<TransactionRecord>

    @Query("SELECT * FROM transactions WHERE merchantScopeKey = :scopeKey AND isSynced = 1 ORDER BY timestamp DESC")
    fun getSyncedTransactionsByScope(scopeKey: String): Flow<List<TransactionRecord>>

    @Query("SELECT * FROM transactions WHERE merchantScopeKey = :scopeKey AND isSynced = 0 ORDER BY timestamp DESC")
    suspend fun getUnsyncedTransactionsByScope(scopeKey: String): List<TransactionRecord>

    @Query("SELECT * FROM transactions WHERE merchantScopeKey = :scopeKey AND sourceDraftUuid = :sourceDraftUuid LIMIT 1")
    suspend fun getTransactionBySourceDraftUuidAndScope(sourceDraftUuid: String, scopeKey: String): TransactionRecord?

    @Query("SELECT * FROM transactions WHERE merchantScopeKey = :scopeKey AND cloudId = :cloudId LIMIT 1")
    suspend fun getTransactionByCloudIdAndScope(cloudId: String, scopeKey: String): TransactionRecord?

    @Query("SELECT COUNT(*) FROM transactions WHERE id = :id AND merchantScopeKey <> :scopeKey")
    suspend fun countOtherScopeById(id: Long, scopeKey: String): Int

    @Query("UPDATE transactions SET isSynced = 1, cloudId = CASE WHEN :cloudId <> '' THEN :cloudId ELSE cloudId END WHERE id = :id AND merchantScopeKey = :scopeKey")
    suspend fun markTransactionSynced(id: Long, cloudId: String, scopeKey: String)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertTransaction(transaction: TransactionRecord): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTransactions(transactions: List<TransactionRecord>)

    @Query("SELECT SUM(amount) FROM transactions WHERE merchantScopeKey = :scopeKey AND type = 'SELL'")
    fun getTotalSalesByScope(scopeKey: String): Flow<Double?>

    @Query("SELECT SUM(amount) FROM transactions WHERE merchantScopeKey = :scopeKey AND type = 'BUY'")
    fun getTotalPurchasesByScope(scopeKey: String): Flow<Double?>

    @Query("SELECT COUNT(*) FROM transactions WHERE merchantScopeKey = :scopeKey")
    fun getTransactionCountByScope(scopeKey: String): Flow<Int>

    @Query("SELECT * FROM transactions WHERE id = :id AND merchantScopeKey = :scopeKey LIMIT 1")
    suspend fun getTransactionById(id: Long, scopeKey: String): TransactionRecord?

    @Update
    suspend fun updateTransaction(transaction: TransactionRecord): Int

    @Query("DELETE FROM transactions WHERE id = :id AND merchantScopeKey = :scopeKey")
    suspend fun deleteTransactionById(id: Long, scopeKey: String): Int

    @Query("DELETE FROM transactions WHERE merchantScopeKey = :scopeKey AND isSynced = 1")
    suspend fun deleteSyncedTransactionsByScope(scopeKey: String)

    @Query("DELETE FROM transactions WHERE merchantScopeKey = :scopeKey")
    suspend fun deleteTransactionsByScope(scopeKey: String)
}

@Dao
interface CustomerDao {
    @Query("SELECT * FROM customers WHERE merchantScopeKey = :scopeKey ORDER BY isActive DESC, name ASC")
    fun getCustomersByScope(scopeKey: String): Flow<List<CustomerEntity>>

    @Query("SELECT * FROM customers WHERE merchantScopeKey = :scopeKey ORDER BY isActive DESC, name ASC")
    suspend fun getCustomerListByScope(scopeKey: String): List<CustomerEntity>

    @Query("SELECT * FROM customers WHERE id = :id AND merchantScopeKey = :scopeKey LIMIT 1")
    suspend fun getCustomerById(id: Long, scopeKey: String): CustomerEntity?

    @Query("SELECT * FROM customers WHERE merchantScopeKey = :scopeKey AND LOWER(TRIM(name)) = LOWER(TRIM(:name)) LIMIT 1")
    suspend fun findCustomerByName(scopeKey: String, name: String): CustomerEntity?

    @Query("SELECT COUNT(*) FROM customers WHERE id = :id AND merchantScopeKey <> :scopeKey")
    suspend fun countOtherScopeById(id: Long, scopeKey: String): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCustomer(customer: CustomerEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCustomers(customers: List<CustomerEntity>)

    @Query("DELETE FROM customers WHERE id = :id AND merchantScopeKey = :scopeKey")
    suspend fun deleteCustomer(id: Long, scopeKey: String)

    @Query("DELETE FROM customers WHERE merchantScopeKey = :scopeKey")
    suspend fun deleteCustomersByScope(scopeKey: String)
}

@Dao
interface SupplierDao {
    @Query("SELECT * FROM suppliers WHERE merchantScopeKey = :scopeKey ORDER BY isActive DESC, name ASC")
    fun getSuppliersByScope(scopeKey: String): Flow<List<SupplierEntity>>

    @Query("SELECT * FROM suppliers WHERE merchantScopeKey = :scopeKey ORDER BY isActive DESC, name ASC")
    suspend fun getSupplierListByScope(scopeKey: String): List<SupplierEntity>

    @Query("SELECT * FROM suppliers WHERE id = :id AND merchantScopeKey = :scopeKey LIMIT 1")
    suspend fun getSupplierById(id: Long, scopeKey: String): SupplierEntity?

    @Query("SELECT * FROM suppliers WHERE merchantScopeKey = :scopeKey AND LOWER(TRIM(name)) = LOWER(TRIM(:name)) LIMIT 1")
    suspend fun findSupplierByName(scopeKey: String, name: String): SupplierEntity?

    @Query("SELECT COUNT(*) FROM suppliers WHERE id = :id AND merchantScopeKey <> :scopeKey")
    suspend fun countOtherScopeById(id: Long, scopeKey: String): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSupplier(supplier: SupplierEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSuppliers(suppliers: List<SupplierEntity>)

    @Query("DELETE FROM suppliers WHERE id = :id AND merchantScopeKey = :scopeKey")
    suspend fun deleteSupplier(id: Long, scopeKey: String)

    @Query("DELETE FROM suppliers WHERE merchantScopeKey = :scopeKey")
    suspend fun deleteSuppliersByScope(scopeKey: String)
}

@Dao
interface StockMovementDao {
    @Query("SELECT * FROM stock_movements WHERE merchantScopeKey = :scopeKey ORDER BY createdAt DESC LIMIT 250")
    fun getStockMovementsByScope(scopeKey: String): Flow<List<StockMovementEntity>>

    @Query("SELECT * FROM stock_movements WHERE merchantScopeKey = :scopeKey ORDER BY createdAt DESC LIMIT 250")
    suspend fun getStockMovementListByScope(scopeKey: String): List<StockMovementEntity>

    @Query("SELECT COUNT(*) FROM stock_movements WHERE id = :id AND merchantScopeKey <> :scopeKey")
    suspend fun countOtherScopeById(id: Long, scopeKey: String): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertStockMovement(movement: StockMovementEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertStockMovements(movements: List<StockMovementEntity>)

    @Query("DELETE FROM stock_movements WHERE merchantScopeKey = :scopeKey")
    suspend fun deleteStockMovementsByScope(scopeKey: String)
}

@Dao
interface OfflineSyncQueueDao {
    @Query("SELECT * FROM offline_sync_queue WHERE scopeKey = :scopeKey AND retryBlocked = 0 ORDER BY createdAt ASC")
    suspend fun getPendingByScope(scopeKey: String): List<OfflineSyncQueueItem>

    @Query("SELECT * FROM offline_sync_queue WHERE scopeKey = :scopeKey ORDER BY createdAt ASC")
    suspend fun getAllByScope(scopeKey: String): List<OfflineSyncQueueItem>

    @Query("SELECT * FROM offline_sync_queue WHERE scopeKey = :scopeKey AND retryBlocked = 0 AND nextRetryAt <= :now ORDER BY createdAt ASC")
    suspend fun getDuePendingByScope(scopeKey: String, now: Long): List<OfflineSyncQueueItem>

    @Query("SELECT * FROM offline_sync_queue WHERE scopeKey = :scopeKey AND tableName = :tableName AND localRecordId = :localRecordId AND operationType = :operationType AND retryBlocked = 0 LIMIT 1")
    suspend fun findPendingDuplicate(
        scopeKey: String,
        tableName: String,
        localRecordId: Long,
        operationType: String
    ): OfflineSyncQueueItem?

    @Query("SELECT COUNT(*) FROM offline_sync_queue WHERE scopeKey = :scopeKey AND tableName = :tableName AND localRecordId = :localRecordId AND retryBlocked = 0")
    suspend fun countPendingForRecord(scopeKey: String, tableName: String, localRecordId: Long): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun enqueue(item: OfflineSyncQueueItem): Long

    @Query("UPDATE offline_sync_queue SET retryBlocked = 1, lastError = :error, updatedAt = :updatedAt WHERE id = :id AND scopeKey = :scopeKey")
    suspend fun markBlockedByScope(id: Long, scopeKey: String, error: String, updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE offline_sync_queue SET retryCount = :retryCount, nextRetryAt = :nextRetryAt, lastError = :error, updatedAt = :updatedAt WHERE id = :id AND scopeKey = :scopeKey")
    suspend fun updateRetryStateByScope(
        id: Long,
        scopeKey: String,
        retryCount: Int,
        nextRetryAt: Long,
        error: String,
        updatedAt: Long
    )

    @Query("UPDATE offline_sync_queue SET retryBlocked = 0, retryCount = 0, nextRetryAt = 0, lastError = '', updatedAt = :now WHERE scopeKey = :scopeKey")
    suspend fun resetRetryStateByScope(scopeKey: String, now: Long = System.currentTimeMillis())

    @Query("DELETE FROM offline_sync_queue WHERE id = :id AND scopeKey = :scopeKey")
    suspend fun deleteByIdAndScope(id: Long, scopeKey: String)

    @Query("DELETE FROM offline_sync_queue WHERE scopeKey = :scopeKey AND tableName = :tableName AND localRecordId = :localRecordId")
    suspend fun deleteByRecordAndScope(scopeKey: String, tableName: String, localRecordId: Long)

    @Query("DELETE FROM offline_sync_queue WHERE scopeKey = :scopeKey")
    suspend fun deleteByScope(scopeKey: String)
}

@Dao
interface TransactionDraftDao {
    @Query("SELECT * FROM transaction_drafts WHERE merchantScopeKey = :scopeKey AND status = 'DRAFT' ORDER BY updatedAt DESC")
    fun observeActiveDraftsByScope(scopeKey: String): Flow<List<TransactionDraftEntity>>

    @Query("SELECT * FROM transaction_drafts WHERE merchantScopeKey = :scopeKey AND status = 'DRAFT' ORDER BY updatedAt DESC")
    suspend fun getActiveDraftsByScope(scopeKey: String): List<TransactionDraftEntity>

    @Query("SELECT * FROM transaction_drafts WHERE merchantScopeKey = :scopeKey AND status = 'DRAFT' ORDER BY updatedAt DESC LIMIT 1")
    suspend fun getLatestActiveDraftByScope(scopeKey: String): TransactionDraftEntity?

    @Query("SELECT * FROM transaction_drafts WHERE id = :id AND merchantScopeKey = :scopeKey LIMIT 1")
    suspend fun getDraftByIdAndScope(id: Long, scopeKey: String): TransactionDraftEntity?

    @Query("SELECT * FROM transaction_drafts WHERE draftUuid = :draftUuid AND merchantScopeKey = :scopeKey LIMIT 1")
    suspend fun getDraftByUuidAndScope(draftUuid: String, scopeKey: String): TransactionDraftEntity?

    @Query("SELECT COUNT(*) FROM transaction_drafts WHERE id = :id AND merchantScopeKey <> :scopeKey")
    suspend fun countOtherScopeById(id: Long, scopeKey: String): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertDraftByScope(draft: TransactionDraftEntity): Long

    @Query(
        "UPDATE transaction_drafts SET cartJson = :cartJson, customerName = :customerName, " +
            "customerPhone = :customerPhone, partyId = :partyId, partyType = :partyType, " +
            "notes = :notes, " +
            "quickCollectAmount = :quickCollectAmount, quickCollectInputText = :quickCollectInputText, " +
            "discountAmount = :discountAmount, paymentMode = :paymentMode, transactionType = :transactionType, " +
            "revision = :revision, lastSaveError = '', updatedAt = :updatedAt " +
            "WHERE id = :id AND merchantScopeKey = :scopeKey AND status = 'DRAFT' AND revision <= :revision"
    )
    suspend fun updateDraftByScope(
        id: Long,
        scopeKey: String,
        cartJson: String,
        customerName: String,
        customerPhone: String,
        partyId: Long?,
        partyType: String,
        notes: String,
        quickCollectAmount: Double,
        quickCollectInputText: String,
        discountAmount: Double,
        paymentMode: String,
        transactionType: String,
        revision: Long,
        updatedAt: Long
    ): Int

    @Query(
        "UPDATE transaction_drafts SET status = 'CONVERTED', convertedTransactionId = :txId, updatedAt = :convertedAt " +
            "WHERE id = :id AND merchantScopeKey = :scopeKey AND status = 'DRAFT'"
    )
    suspend fun markDraftConvertedByScope(
        id: Long,
        scopeKey: String,
        txId: Long,
        convertedAt: Long
    ): Int

    @Query(
        "UPDATE transaction_drafts SET status = 'DISCARDED', updatedAt = :discardedAt " +
            "WHERE id = :id AND merchantScopeKey = :scopeKey AND status = 'DRAFT'"
    )
    suspend fun markDraftDiscardedByScope(
        id: Long,
        scopeKey: String,
        discardedAt: Long
    ): Int

    @Query("DELETE FROM transaction_drafts WHERE id = :id AND merchantScopeKey = :scopeKey")
    suspend fun deleteDraftByIdAndScope(id: Long, scopeKey: String)
}

@Dao
interface MerchantCatalogDao {
    @Query("SELECT * FROM merchant_catalog_items WHERE merchantScopeKey = :scopeKey ORDER BY category ASC, nameGu ASC")
    fun observeCatalogByScope(scopeKey: String): Flow<List<MerchantCatalogItemEntity>>

    @Query("SELECT * FROM merchant_catalog_items WHERE merchantScopeKey = :scopeKey ORDER BY category ASC, nameGu ASC")
    suspend fun getCatalogListByScope(scopeKey: String): List<MerchantCatalogItemEntity>

    @Query("SELECT * FROM merchant_catalog_items WHERE merchantScopeKey = :scopeKey AND catalogItemId = :catalogItemId LIMIT 1")
    suspend fun getByCatalogItemId(scopeKey: String, catalogItemId: String): MerchantCatalogItemEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCatalogItem(item: MerchantCatalogItemEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCatalogItems(items: List<MerchantCatalogItemEntity>)

    @Query("DELETE FROM merchant_catalog_items WHERE merchantScopeKey = :scopeKey AND catalogItemId = :catalogItemId")
    suspend fun deleteByCatalogItemId(scopeKey: String, catalogItemId: String)

    @Query("DELETE FROM merchant_catalog_items WHERE merchantScopeKey = :scopeKey")
    suspend fun deleteAllByScope(scopeKey: String)
}

@Dao
interface BulkImportHistoryDao {
    @Query("SELECT * FROM bulk_import_history WHERE merchantScopeKey = :scopeKey ORDER BY importedAt DESC LIMIT 100")
    fun observeHistoryByScope(scopeKey: String): Flow<List<BulkImportHistoryEntity>>

    @Query("SELECT * FROM bulk_import_history WHERE merchantScopeKey = :scopeKey ORDER BY importedAt DESC LIMIT 100")
    suspend fun getHistoryListByScope(scopeKey: String): List<BulkImportHistoryEntity>

    @Query("SELECT * FROM bulk_import_history WHERE merchantScopeKey = :scopeKey AND idempotencyKey = :idempotencyKey LIMIT 1")
    suspend fun getByIdempotencyKey(scopeKey: String, idempotencyKey: String): BulkImportHistoryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHistory(entry: BulkImportHistoryEntity): Long

    @Query(
        "UPDATE bulk_import_history SET syncStatus = :syncStatus, errorSummary = :errorSummary " +
            "WHERE merchantScopeKey = :scopeKey AND idempotencyKey = :idempotencyKey"
    )
    suspend fun updateSyncStatusByIdempotencyKey(
        scopeKey: String,
        idempotencyKey: String,
        syncStatus: String,
        errorSummary: String
    ): Int

    @Query("DELETE FROM bulk_import_history WHERE merchantScopeKey = :scopeKey")
    suspend fun deleteAllByScope(scopeKey: String)
}

@Dao
interface BatchProductAuditLogDao {
    @Query("SELECT * FROM batch_product_audit_logs WHERE merchantScopeKey = :scopeKey ORDER BY createdAt DESC, id DESC LIMIT 200")
    fun observeAuditLogsByScope(scopeKey: String): Flow<List<BatchProductAuditLogEntity>>

    @Query("SELECT * FROM batch_product_audit_logs WHERE merchantScopeKey = :scopeKey ORDER BY createdAt DESC, id DESC LIMIT 200")
    suspend fun getAuditLogsListByScope(scopeKey: String): List<BatchProductAuditLogEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAuditLog(entry: BatchProductAuditLogEntity): Long

    @Query("DELETE FROM batch_product_audit_logs WHERE merchantScopeKey = :scopeKey")
    suspend fun deleteAuditLogsByScope(scopeKey: String)
}

