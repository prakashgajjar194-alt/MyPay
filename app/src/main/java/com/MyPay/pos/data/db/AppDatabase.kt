package com.MyPay.pos.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.room.migration.Migration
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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@Database(
    entities = [
        ProductItem::class,
        TransactionRecord::class,
        CustomerEntity::class,
        SupplierEntity::class,
        StockMovementEntity::class,
        OfflineSyncQueueItem::class,
        TransactionDraftEntity::class,
        MerchantCatalogItemEntity::class,
        BulkImportHistoryEntity::class,
        BatchProductAuditLogEntity::class
    ],
    version = 10,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun productDao(): ProductDao
    abstract fun transactionDao(): TransactionDao
    abstract fun customerDao(): CustomerDao
    abstract fun supplierDao(): SupplierDao
    abstract fun stockMovementDao(): StockMovementDao
    abstract fun offlineSyncQueueDao(): OfflineSyncQueueDao
    abstract fun transactionDraftDao(): TransactionDraftDao
    abstract fun merchantCatalogDao(): MerchantCatalogDao
    abstract fun bulkImportHistoryDao(): BulkImportHistoryDao
    abstract fun batchProductAuditLogDao(): BatchProductAuditLogDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        private fun hasColumn(db: SupportSQLiteDatabase, tableName: String, columnName: String): Boolean {
            db.query("PRAGMA table_info(`$tableName`)").use { cursor ->
                val nameIdx = cursor.getColumnIndex("name")
                while (cursor.moveToNext()) {
                    if (nameIdx >= 0 && cursor.getString(nameIdx).equals(columnName, ignoreCase = true)) {
                        return true
                    }
                }
            }
            return false
        }

        private fun addColumnIfMissing(
            db: SupportSQLiteDatabase,
            tableName: String,
            columnName: String,
            columnDefinition: String
        ) {
            if (!hasColumn(db, tableName, columnName)) {
                db.execSQL("ALTER TABLE `$tableName` ADD COLUMN `$columnName` $columnDefinition")
            }
        }

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                addColumnIfMissing(db, "transactions", "entryTitle", "TEXT NOT NULL DEFAULT 'વેચાણ આવક'")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                addColumnIfMissing(db, "products", "merchantScopeKey", "TEXT NOT NULL DEFAULT 'unscoped'")
                addColumnIfMissing(db, "transactions", "merchantScopeKey", "TEXT NOT NULL DEFAULT 'unscoped'")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `customers` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `merchantScopeKey` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `phone` TEXT NOT NULL,
                        `email` TEXT NOT NULL,
                        `address` TEXT NOT NULL,
                        `gstNumber` TEXT NOT NULL,
                        `udharBalance` REAL NOT NULL,
                        `notes` TEXT NOT NULL,
                        `isActive` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `suppliers` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `merchantScopeKey` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `phone` TEXT NOT NULL,
                        `email` TEXT NOT NULL,
                        `address` TEXT NOT NULL,
                        `gstNumber` TEXT NOT NULL,
                        `balanceDue` REAL NOT NULL,
                        `notes` TEXT NOT NULL,
                        `isActive` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `stock_movements` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `merchantScopeKey` TEXT NOT NULL,
                        `productId` INTEGER NOT NULL,
                        `productName` TEXT NOT NULL,
                        `movementType` TEXT NOT NULL,
                        `quantity` REAL NOT NULL,
                        `unitCost` REAL NOT NULL,
                        `referenceId` TEXT NOT NULL,
                        `notes` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `offline_sync_queue` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `authUid` TEXT NOT NULL,
                        `merchantId` TEXT NOT NULL,
                        `scopeKey` TEXT NOT NULL,
                        `operationType` TEXT NOT NULL,
                        `tableName` TEXT NOT NULL,
                        `localRecordId` INTEGER NOT NULL,
                        `payloadJson` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `retryBlocked` INTEGER NOT NULL,
                        `lastError` TEXT NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                addColumnIfMissing(db, "transactions", "isSynced", "INTEGER NOT NULL DEFAULT 1")
                addColumnIfMissing(db, "transactions", "cloudId", "TEXT NOT NULL DEFAULT ''")
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `transaction_drafts` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `draftUuid` TEXT NOT NULL,
                        `merchantScopeKey` TEXT NOT NULL,
                        `cartJson` TEXT NOT NULL,
                        `customerName` TEXT NOT NULL,
                        `notes` TEXT NOT NULL,
                        `quickCollectAmount` REAL NOT NULL,
                        `quickCollectInputText` TEXT NOT NULL,
                        `paymentMode` TEXT NOT NULL,
                        `transactionType` TEXT NOT NULL,
                        `status` TEXT NOT NULL,
                        `convertedTransactionId` INTEGER,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                addColumnIfMissing(db, "transactions", "discountAmount", "REAL NOT NULL DEFAULT 0.0")
                addColumnIfMissing(db, "transactions", "sourceDraftUuid", "TEXT")
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_transactions_merchantScopeKey_sourceDraftUuid` ON `transactions` (`merchantScopeKey`, `sourceDraftUuid`)"
                )

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `transaction_drafts` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `draftUuid` TEXT NOT NULL,
                        `merchantScopeKey` TEXT NOT NULL,
                        `cartJson` TEXT NOT NULL,
                        `customerName` TEXT NOT NULL,
                        `notes` TEXT NOT NULL,
                        `quickCollectAmount` REAL NOT NULL,
                        `quickCollectInputText` TEXT NOT NULL,
                        `discountAmount` REAL NOT NULL DEFAULT 0.0,
                        `paymentMode` TEXT NOT NULL,
                        `transactionType` TEXT NOT NULL,
                        `status` TEXT NOT NULL,
                        `convertedTransactionId` INTEGER,
                        `revision` INTEGER NOT NULL DEFAULT 1,
                        `lastSaveError` TEXT NOT NULL DEFAULT '',
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                addColumnIfMissing(db, "transaction_drafts", "discountAmount", "REAL NOT NULL DEFAULT 0.0")
                addColumnIfMissing(db, "transaction_drafts", "revision", "INTEGER NOT NULL DEFAULT 1")
                addColumnIfMissing(db, "transaction_drafts", "lastSaveError", "TEXT NOT NULL DEFAULT ''")
                // Deduplicate any pre-existing v5 draft rows with the same (merchantScopeKey, draftUuid) before creating UNIQUE index
                db.execSQL(
                    """
                    DELETE FROM `transaction_drafts`
                    WHERE `id` NOT IN (
                        SELECT MAX(`id`)
                        FROM `transaction_drafts`
                        GROUP BY `merchantScopeKey`, `draftUuid`
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_transaction_drafts_merchantScopeKey_draftUuid` ON `transaction_drafts` (`merchantScopeKey`, `draftUuid`)"
                )
            }
        }

        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                addColumnIfMissing(db, "transactions", "partyId", "INTEGER")
                addColumnIfMissing(db, "transactions", "partyType", "TEXT NOT NULL DEFAULT ''")
                addColumnIfMissing(db, "transactions", "partyPhone", "TEXT NOT NULL DEFAULT ''")
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_transactions_merchantScopeKey_partyId` ON `transactions` (`merchantScopeKey`, `partyId`)"
                )

                addColumnIfMissing(db, "transaction_drafts", "customerPhone", "TEXT NOT NULL DEFAULT ''")
                addColumnIfMissing(db, "transaction_drafts", "partyId", "INTEGER")
                addColumnIfMissing(db, "transaction_drafts", "partyType", "TEXT NOT NULL DEFAULT ''")

                addColumnIfMissing(db, "offline_sync_queue", "retryCount", "INTEGER NOT NULL DEFAULT 0")
                addColumnIfMissing(db, "offline_sync_queue", "nextRetryAt", "INTEGER NOT NULL DEFAULT 0")
                addColumnIfMissing(db, "offline_sync_queue", "updatedAt", "INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Non-destructive column additions on products (preserves all existing inventory rows)
                addColumnIfMissing(db, "products", "catalogItemId", "TEXT")
                addColumnIfMissing(db, "products", "itemCode", "TEXT NOT NULL DEFAULT ''")
                addColumnIfMissing(db, "products", "barcode", "TEXT NOT NULL DEFAULT ''")
                addColumnIfMissing(db, "products", "secondaryUnit", "TEXT NOT NULL DEFAULT ''")
                addColumnIfMissing(db, "products", "openingStock", "REAL NOT NULL DEFAULT 0.0")
                addColumnIfMissing(db, "products", "gstPercent", "REAL NOT NULL DEFAULT 0.0")
                addColumnIfMissing(db, "products", "hsnCode", "TEXT NOT NULL DEFAULT ''")
                addColumnIfMissing(db, "products", "description", "TEXT NOT NULL DEFAULT ''")
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_products_merchantScopeKey_catalogItemId` ON `products` (`merchantScopeKey`, `catalogItemId`)"
                )

                // Single Source of Truth Room table for merchant Item List catalog
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `merchant_catalog_items` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `merchantScopeKey` TEXT NOT NULL,
                        `catalogItemId` TEXT NOT NULL,
                        `nameGu` TEXT NOT NULL,
                        `nameEn` TEXT NOT NULL,
                        `category` TEXT NOT NULL,
                        `itemCode` TEXT NOT NULL,
                        `barcode` TEXT NOT NULL,
                        `hsnCode` TEXT NOT NULL,
                        `gstPercent` REAL NOT NULL,
                        `taxIncluded` INTEGER NOT NULL,
                        `unit` TEXT NOT NULL,
                        `secondaryUnit` TEXT NOT NULL,
                        `conversionRate` REAL NOT NULL,
                        `costPrice` REAL NOT NULL,
                        `sellPrice` REAL NOT NULL,
                        `defaultStock` REAL NOT NULL,
                        `minStockAlert` REAL NOT NULL,
                        `description` TEXT NOT NULL,
                        `openingStockDateMillis` INTEGER NOT NULL,
                        `photoUri` TEXT NOT NULL,
                        `isCustom` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_merchant_catalog_items_merchantScopeKey_catalogItemId` ON `merchant_catalog_items` (`merchantScopeKey`, `catalogItemId`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_merchant_catalog_items_merchantScopeKey_category` ON `merchant_catalog_items` (`merchantScopeKey`, `category`)"
                )

                // Bulk Import Audit & Sync History table
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `bulk_import_history` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `merchantScopeKey` TEXT NOT NULL,
                        `merchantId` TEXT NOT NULL,
                        `idempotencyKey` TEXT NOT NULL,
                        `fileName` TEXT NOT NULL,
                        `sourceType` TEXT NOT NULL,
                        `totalRows` INTEGER NOT NULL,
                        `validRows` INTEGER NOT NULL,
                        `insertedCount` INTEGER NOT NULL,
                        `updatedCount` INTEGER NOT NULL,
                        `skippedCount` INTEGER NOT NULL,
                        `failedCount` INTEGER NOT NULL,
                        `newCategoriesCount` INTEGER NOT NULL,
                        `syncStatus` TEXT NOT NULL,
                        `errorSummary` TEXT NOT NULL,
                        `importedAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_bulk_import_history_merchantScopeKey_idempotencyKey` ON `bulk_import_history` (`merchantScopeKey`, `idempotencyKey`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_bulk_import_history_merchantScopeKey_importedAt` ON `bulk_import_history` (`merchantScopeKey`, `importedAt`)"
                )
            }
        }

        val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                addColumnIfMissing(db, "merchant_catalog_items", "shopType", "TEXT NOT NULL DEFAULT ''")
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_merchant_catalog_items_merchantScopeKey_shopType` ON `merchant_catalog_items` (`merchantScopeKey`, `shopType`)"
                )
            }
        }

        val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `batch_product_audit_logs` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `merchantScopeKey` TEXT NOT NULL,
                        `merchantId` TEXT NOT NULL,
                        `variantsCreated` INTEGER NOT NULL,
                        `triggeringScreen` TEXT NOT NULL,
                        `itemSummary` TEXT NOT NULL,
                        `savedToCustomCatalog` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_batch_product_audit_logs_merchantScopeKey_createdAt` ON `batch_product_audit_logs` (`merchantScopeKey`, `createdAt`)"
                )
            }
        }

        fun getDatabase(context: Context, scope: CoroutineScope): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "vyapar_pos_database"
                )
                .addMigrations(
                    MIGRATION_1_2,
                    MIGRATION_2_3,
                    MIGRATION_3_4,
                    MIGRATION_4_5,
                    MIGRATION_5_6,
                    MIGRATION_6_7,
                    MIGRATION_7_8,
                    MIGRATION_8_9,
                    MIGRATION_9_10
                )
                .addCallback(DatabaseCallback(scope))
                .build()
                INSTANCE = instance
                instance
            }
        }

        private class DatabaseCallback(
            private val scope: CoroutineScope
        ) : RoomDatabase.Callback() {
            override fun onCreate(db: SupportSQLiteDatabase) {
                super.onCreate(db)
                INSTANCE?.let { database ->
                    scope.launch(Dispatchers.IO) {
                        populateInitialData(database.productDao(), database.transactionDao())
                    }
                }
            }

            private suspend fun populateInitialData(
                productDao: ProductDao,
                transactionDao: TransactionDao
            ) {
                val initialProducts = listOf(
                    ProductItem(
                        nameGu = "ખાંડ (Sugar)",
                        nameEn = "Sugar",
                        category = "કરિયાણું",
                        sellPrice = 44.0,
                        costPrice = 38.0,
                        stock = 45.0,
                        unit = "kg",
                        minStockAlert = 5.0
                    ),
                    ProductItem(
                        nameGu = "સીંગતેલ ડબ્બો (Groundnut Oil)",
                        nameEn = "Groundnut Oil 15kg",
                        category = "તેલ",
                        sellPrice = 2450.0,
                        costPrice = 2280.0,
                        stock = 12.0,
                        unit = "ડબ્બો",
                        minStockAlert = 3.0
                    ),
                    ProductItem(
                        nameGu = "ઘઉં નો લોટ (Wheat Flour)",
                        nameEn = "Wheat Flour Chakki",
                        category = "કરિયાણું",
                        sellPrice = 38.0,
                        costPrice = 32.0,
                        stock = 80.0,
                        unit = "kg",
                        minStockAlert = 10.0
                    ),
                    ProductItem(
                        nameGu = "તુવેર દાળ દેશી (Tuver Dal)",
                        nameEn = "Tuver Dal Desi",
                        category = "કઠોળ",
                        sellPrice = 165.0,
                        costPrice = 145.0,
                        stock = 4.0, // Low stock triggers warning
                        unit = "kg",
                        minStockAlert = 5.0
                    ),
                    ProductItem(
                        nameGu = "બાસમતી ચોખા (Basmati Rice)",
                        nameEn = "Basmati Rice Royal",
                        category = "કરિયાણું",
                        sellPrice = 110.0,
                        costPrice = 92.0,
                        stock = 25.0,
                        unit = "kg",
                        minStockAlert = 5.0
                    ),
                    ProductItem(
                        nameGu = "ટાટા નમક (Tata Salt)",
                        nameEn = "Tata Salt 1kg",
                        category = "કરિયાણું",
                        sellPrice = 28.0,
                        costPrice = 24.0,
                        stock = 3.0, // Low stock triggers warning
                        unit = "packet",
                        minStockAlert = 5.0
                    ),
                    ProductItem(
                        nameGu = "હળદર પાવડર (Turmeric Powder)",
                        nameEn = "Turmeric Powder 500g",
                        category = "મસાલા",
                        sellPrice = 120.0,
                        costPrice = 98.0,
                        stock = 18.0,
                        unit = "packet",
                        minStockAlert = 4.0
                    ),
                    ProductItem(
                        nameGu = "અમૂલ તાઝા દૂધ (Amul Taaza)",
                        nameEn = "Amul Taaza 500ml",
                        category = "ડેરી",
                        sellPrice = 27.0,
                        costPrice = 25.0,
                        stock = 20.0,
                        unit = "packet",
                        minStockAlert = 5.0
                    )
                )
                productDao.insertProducts(initialProducts)

                // Add sample real-world transactions for realistic store day start
                val now = System.currentTimeMillis()
                val initialTransactions = listOf(
                    TransactionRecord(
                        customerName = "રમેશભાઈ પટેલ",
                        upiRef = "UPI402918",
                        amount = 450.0,
                        type = "SELL",
                        paymentMode = "GPay",
                        timestamp = now - 1000 * 60 * 35,
                        itemsSummary = "ખાંડ 5 કિલો, ચોખા 2 કિલો",
                        entryTitle = "વેચાણ આવક"
                    ),
                    TransactionRecord(
                        customerName = "ભાવેશભાઈ શાહ",
                        upiRef = "UPI881290",
                        amount = 1250.0,
                        type = "SELL",
                        paymentMode = "PhonePe",
                        timestamp = now - 1000 * 60 * 65,
                        itemsSummary = "સીંગતેલ 5 લીટર, લોટ 10 કિલો",
                        entryTitle = "ઉઘરાણી જમા"
                    ),
                    TransactionRecord(
                        customerName = "પટેલ ટ્રેડર્સ (હોલસેલ)",
                        upiRef = "BUY104512",
                        amount = 850.0,
                        type = "BUY",
                        paymentMode = "ખરીદી",
                        timestamp = now - 1000 * 60 * 85,
                        itemsSummary = "મસાલા & કઠોળ સ્ટોક ઇન",
                        entryTitle = "માલ ખરીદી"
                    ),
                    TransactionRecord(
                        customerName = "દિનેશભાઈ સોની",
                        upiRef = "CASH001",
                        amount = 385.0,
                        type = "SELL",
                        paymentMode = "Cash",
                        timestamp = now - 1000 * 60 * 110,
                        itemsSummary = "તુવેર દાળ 2 કિલો, મસાલા",
                        entryTitle = "વેચાણ આવક"
                    ),
                    TransactionRecord(
                        customerName = "દુકાન લાઈટ બિલ / ચા-પાણી",
                        upiRef = "EXP209411",
                        amount = 240.0,
                        type = "BUY",
                        paymentMode = "Cash",
                        timestamp = now - 1000 * 60 * 140,
                        itemsSummary = "દૈનિક દુકાન ખર્ચ નોંધ",
                        entryTitle = "દુકાન ખર્ચ"
                    )
                )
                for (tx in initialTransactions) {
                    transactionDao.insertTransaction(tx)
                }
            }
        }
    }
}
