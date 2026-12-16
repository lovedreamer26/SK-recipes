package com.sk.app.data.db

import android.content.Context
import com.sk.app.data.db.entity.MediaDiaryDao
import com.sk.app.data.db.entity.LibraryImportDao
import com.sk.app.data.db.entity.LibraryImportSession
import com.sk.app.data.db.entity.LibraryImportItem
import com.sk.app.data.db.entity.LibraryPreferenceSettings
import com.sk.app.data.db.entity.MediaDiaryProfile
import com.sk.app.data.db.entity.WatchHistoryEntry
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.sk.app.data.db.dao.CatalogDao
import com.sk.app.data.db.dao.CookingDao
import com.sk.app.data.db.dao.FinanceBudgetDao
import com.sk.app.data.db.dao.FinanceDao
import com.sk.app.data.db.dao.FinancePaymentDao
import com.sk.app.data.db.dao.MediaDao
import com.sk.app.data.db.dao.MediaEpisodeDao
import com.sk.app.data.db.dao.MediaFranchiseDao
import com.sk.app.data.db.dao.MediaListDao
import com.sk.app.data.db.dao.OmdbCacheDao
import com.sk.app.data.db.dao.ProductDao
import com.sk.app.data.db.dao.PurchaseDao
import com.sk.app.data.db.dao.ReceiptDao
import com.sk.app.data.db.dao.RecipeDao
import com.sk.app.data.db.dao.ShoppingDao
import com.sk.app.data.db.dao.TmdbCacheDao
import com.sk.app.data.db.entity.ActiveTimerEntity
import com.sk.app.data.db.entity.CatalogEntity
import com.sk.app.data.db.entity.CookingSessionEntity
import com.sk.app.data.db.entity.FinanceBudgetItemEntity
import com.sk.app.data.db.entity.FinanceBudgetPlanEntity
import com.sk.app.data.db.entity.FinanceExpenseCategoryEntity
import com.sk.app.data.db.entity.FinanceIncomeSourceEntity
import com.sk.app.data.db.entity.FinancePaymentInstanceEntity
import com.sk.app.data.db.entity.FinanceRecurringPaymentEntity
import com.sk.app.data.db.entity.FinanceSettingsEntity
import com.sk.app.data.db.entity.FinanceTransactionEntity
import com.sk.app.data.db.entity.FinanceWalletEntity
import com.sk.app.data.db.entity.FinanceWalletSourceEntity
import com.sk.app.data.db.entity.MediaEpisodeEntity
import com.sk.app.data.db.entity.MediaFranchiseEntity
import com.sk.app.data.db.entity.MediaFranchiseItemEntity
import com.sk.app.data.db.entity.MediaListEntity
import com.sk.app.data.db.entity.MediaListItemEntity
import com.sk.app.data.db.entity.MediaTitleEntity
import com.sk.app.data.db.entity.OmdbCacheEntity
import com.sk.app.data.db.entity.ProductAliasEntity
import com.sk.app.data.db.entity.ProductCategoryEntity
import com.sk.app.data.db.entity.ProductEntity
import com.sk.app.data.db.entity.PurchaseCatalogEntity
import com.sk.app.data.db.entity.PurchaseComparisonEntity
import com.sk.app.data.db.entity.PurchaseComparisonItemEntity
import com.sk.app.data.db.entity.PurchaseGoalEntity
import com.sk.app.data.db.entity.PurchaseHistoryEntity
import com.sk.app.data.db.entity.PurchaseItemEntity
import com.sk.app.data.db.entity.PurchasePriceRecordEntity
import com.sk.app.data.db.entity.ReceiptEntity
import com.sk.app.data.db.entity.ReceiptItemEntity
import com.sk.app.data.db.entity.RecipeCatalogEntity
import com.sk.app.data.db.entity.RecipeCategoryEntity
import com.sk.app.data.db.entity.RecipeEntity
import com.sk.app.data.db.entity.RecipeExternalIdEntity
import com.sk.app.data.db.entity.RecipeIngredientEntity
import com.sk.app.data.db.entity.RecipeStepEntity
import com.sk.app.data.db.entity.RecipeStepIngredientEntity
import com.sk.app.data.db.entity.RecipeTimerEntity
import com.sk.app.data.db.entity.ShoppingListEntity
import com.sk.app.data.db.entity.ShoppingListItemEntity
import com.sk.app.data.db.entity.ShoppingListRecipeEntity
import com.sk.app.data.db.entity.ShoppingListSequenceEntity
import com.sk.app.data.db.entity.TmdbCacheEntity
import com.sk.app.data.db.entity.UnitFactorEntity

@Database(
    entities = [
        com.sk.app.finance.sync.SyncQueueItem::class,
        RecipeEntity::class,
        RecipeIngredientEntity::class,
        RecipeStepEntity::class,
        RecipeStepIngredientEntity::class,
        RecipeTimerEntity::class,
        RecipeCategoryEntity::class,
        ProductEntity::class,
        ProductAliasEntity::class,
        ProductCategoryEntity::class,
        ShoppingListEntity::class,
        ShoppingListItemEntity::class,
        ShoppingListRecipeEntity::class,
        CookingSessionEntity::class,
        ActiveTimerEntity::class,
        UnitFactorEntity::class,
        CatalogEntity::class,
        RecipeCatalogEntity::class,
        RecipeExternalIdEntity::class,
        ReceiptEntity::class,
        ReceiptItemEntity::class,
        MediaTitleEntity::class,
        LibraryImportSession::class,
        LibraryImportItem::class,
        LibraryPreferenceSettings::class,
        PurchaseCatalogEntity::class,
        PurchaseItemEntity::class,
        PurchasePriceRecordEntity::class,
        PurchaseHistoryEntity::class,
        PurchaseGoalEntity::class,
        PurchaseComparisonEntity::class,
        PurchaseComparisonItemEntity::class,
        MediaListEntity::class,
        MediaListItemEntity::class,
        MediaEpisodeEntity::class,
        MediaFranchiseEntity::class,
        MediaFranchiseItemEntity::class,
        TmdbCacheEntity::class,
        OmdbCacheEntity::class,
        FinanceWalletEntity::class,
        FinanceTransactionEntity::class,
        FinanceExpenseCategoryEntity::class,
        FinanceIncomeSourceEntity::class,
        FinanceRecurringPaymentEntity::class,
        FinancePaymentInstanceEntity::class,
        FinanceBudgetPlanEntity::class,
        FinanceBudgetItemEntity::class,
        FinanceSettingsEntity::class,
        FinanceWalletSourceEntity::class,
        MediaDiaryProfile::class,
        WatchHistoryEntry::class,
        ShoppingListSequenceEntity::class
    ],
    version = 15,
    exportSchema = true
)
@TypeConverters(Converters::class)
abstract class SkDatabase : RoomDatabase() {

    abstract fun recipeDao(): RecipeDao
    abstract fun productDao(): ProductDao
    abstract fun shoppingDao(): ShoppingDao
    abstract fun cookingDao(): CookingDao
    abstract fun catalogDao(): CatalogDao
    abstract fun receiptDao(): ReceiptDao
    abstract fun mediaDiaryDao(): MediaDiaryDao
    abstract fun libraryImportDao(): LibraryImportDao
    abstract fun mediaDao(): MediaDao
    abstract fun mediaListDao(): MediaListDao
    abstract fun mediaEpisodeDao(): MediaEpisodeDao
    abstract fun mediaFranchiseDao(): MediaFranchiseDao
    abstract fun tmdbCacheDao(): TmdbCacheDao
    abstract fun omdbCacheDao(): OmdbCacheDao
    abstract fun purchaseDao(): PurchaseDao
    abstract fun financeDao(): FinanceDao
    abstract fun financePaymentDao(): FinancePaymentDao
    abstract fun financeBudgetDao(): FinanceBudgetDao

    companion object {
        private const val NAME = "sk.db"

        /**
         * Переход к системе каталогов.
         *
         * Разрушительным не является: прежние таблицы рецептов и продуктов не трогаются,
         * добавляются только таблицы каталогов и связей. Данные переносятся один раз —
         * системный каталог «Избранное», каталог «Мои блюда» и все прежние рецепты
         * переезжают в «Мои блюда», отмеченные как избранные — в «Избранное».
         */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `catalogs` (" +
                        "`id` TEXT NOT NULL, `name` TEXT NOT NULL, `description` TEXT NOT NULL, " +
                        "`coverPath` TEXT, `type` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, " +
                        "`updatedAt` INTEGER NOT NULL, `sortOrder` INTEGER NOT NULL, " +
                        "`sourceCatalogId` TEXT, `sourceVersion` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`id`))"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_catalogs_sortOrder` ON `catalogs` (`sortOrder`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_catalogs_sourceCatalogId` ON `catalogs` (`sourceCatalogId`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_catalogs_type` ON `catalogs` (`type`)"
                )

                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `recipe_catalogs` (" +
                        "`catalogId` TEXT NOT NULL, `recipeId` INTEGER NOT NULL, " +
                        "`addedAt` INTEGER NOT NULL, `sortOrder` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`catalogId`, `recipeId`), " +
                        "FOREIGN KEY(`catalogId`) REFERENCES `catalogs`(`id`) " +
                        "ON UPDATE NO ACTION ON DELETE CASCADE, " +
                        "FOREIGN KEY(`recipeId`) REFERENCES `recipes`(`id`) " +
                        "ON UPDATE NO ACTION ON DELETE CASCADE)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_recipe_catalogs_catalogId` ON `recipe_catalogs` (`catalogId`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_recipe_catalogs_recipeId` ON `recipe_catalogs` (`recipeId`)"
                )

                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `recipe_external_ids` (" +
                        "`recipeId` INTEGER NOT NULL, `externalId` TEXT NOT NULL, " +
                        "`sourceCatalogId` TEXT, PRIMARY KEY(`recipeId`), " +
                        "FOREIGN KEY(`recipeId`) REFERENCES `recipes`(`id`) " +
                        "ON UPDATE NO ACTION ON DELETE CASCADE)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_recipe_external_ids_recipeId` ON `recipe_external_ids` (`recipeId`)"
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_recipe_external_ids_externalId` ON `recipe_external_ids` (`externalId`)"
                )

                // ---- перенос данных прежней библиотеки в каталоги
                val now = "CAST(strftime('%s','now') AS INTEGER) * 1000"
                db.execSQL(
                    "INSERT OR IGNORE INTO `catalogs` " +
                        "(`id`,`name`,`description`,`coverPath`,`type`,`createdAt`,`updatedAt`,`sortOrder`,`sourceCatalogId`,`sourceVersion`) " +
                        "VALUES ('favorites','Избранное','Системный каталог с избранными рецептами',NULL,'system'," +
                        "$now,$now,-1000,NULL,0)"
                )
                db.execSQL(
                    "INSERT OR IGNORE INTO `catalogs` " +
                        "(`id`,`name`,`description`,`coverPath`,`type`,`createdAt`,`updatedAt`,`sortOrder`,`sourceCatalogId`,`sourceVersion`) " +
                        "VALUES ('my-dishes','Мои блюда','Личные рецепты и всё, что создано вручную',NULL,'user'," +
                        "$now,$now,-999,NULL,0)"
                )
                db.execSQL(
                    "INSERT OR IGNORE INTO `recipe_catalogs` (`catalogId`,`recipeId`,`addedAt`,`sortOrder`) " +
                        "SELECT 'my-dishes', id, createdAt, 0 FROM recipes"
                )
                db.execSQL(
                    "INSERT OR IGNORE INTO `recipe_catalogs` (`catalogId`,`recipeId`,`addedAt`,`sortOrder`) " +
                        "SELECT 'favorites', id, createdAt, 0 FROM recipes WHERE isFavorite = 1"
                )
            }
        }

        /**
         * Переход к разделу «Чеки».
         *
         * Разрушительным не является: прежние таблицы не трогаются,
         * добавляются только таблицы чеков и их позиций.
         */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `receipts` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`photoPath` TEXT, `store` TEXT NOT NULL, `purchasedAt` INTEGER, " +
                        "`total` TEXT, `currency` TEXT NOT NULL, `note` TEXT NOT NULL, " +
                        "`isRecognized` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_receipts_createdAt` ON `receipts` (`createdAt`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_receipts_store` ON `receipts` (`store`)"
                )

                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `receipt_items` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`receiptId` INTEGER NOT NULL, `productId` INTEGER, `name` TEXT NOT NULL, " +
                        "`quantity` TEXT NOT NULL, `unit` TEXT NOT NULL, " +
                        "`packQuantity` TEXT NOT NULL, `packUnit` TEXT NOT NULL, " +
                        "`price` TEXT NOT NULL, `isNewProduct` INTEGER NOT NULL, `sortOrder` INTEGER NOT NULL, " +
                        "FOREIGN KEY(`receiptId`) REFERENCES `receipts`(`id`) " +
                        "ON UPDATE NO ACTION ON DELETE CASCADE, " +
                        "FOREIGN KEY(`productId`) REFERENCES `products`(`id`) " +
                        "ON UPDATE NO ACTION ON DELETE SET NULL)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_receipt_items_receiptId` ON `receipt_items` (`receiptId`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_receipt_items_productId` ON `receipt_items` (`productId`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_receipt_items_name` ON `receipt_items` (`name`)"
                )
            }
        }

        /**
         * Переход к пустому каталогу продуктов.
         *
         * Категории продуктов больше не заданы заранее: они появляются из чеков
         * и создаются самим пользователем. Продукты, родившиеся из ингредиентов
         * рецептов (без цены, категории, магазина и других правок), удаляются:
         * каталог наполняется чеками и вручную. Ингредиенты рецептов при этом
         * остаются на месте — просто без связи с продуктом.
         *
         * Ссылки снимаются вручную: во время перехода внешние ключи ещё не
         * включены, поэтому SQLite не выполнит `ON DELETE SET NULL` сам.
         */
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Категории, заданные приложением: продукты теряют ссылку на них.
                db.execSQL(
                    "UPDATE `products` SET `categoryId` = NULL WHERE `categoryId` IN " +
                        "(SELECT `id` FROM `product_categories` WHERE `isCustom` = 0)"
                )
                db.execSQL("DELETE FROM `product_categories` WHERE `isCustom` = 0")

                // Продукты, родившиеся из ингредиентов рецептов. Список
                // собирается отдельно: условие отбора ссылается на ингредиенты,
                // и после снятия ссылок оно перестало бы выполняться.
                db.execSQL(
                    "CREATE TEMPORARY TABLE IF NOT EXISTS `sk_removed_products` " +
                        "(`id` INTEGER PRIMARY KEY)"
                )
                db.execSQL("DELETE FROM `sk_removed_products`")
                db.execSQL(
                    "INSERT INTO `sk_removed_products` (`id`) SELECT `id` FROM `products` WHERE " +
                        "`packPrice` IS NULL AND `categoryId` IS NULL " +
                        "AND (`manufacturer` IS NULL OR `manufacturer` = '') " +
                        "AND (`store` IS NULL OR `store` = '') " +
                        "AND `notes` = '' AND `packQuantity` = '1' " +
                        "AND EXISTS (SELECT 1 FROM `recipe_ingredients` i " +
                        "WHERE i.`productId` = `products`.`id`) " +
                        "AND NOT EXISTS (SELECT 1 FROM `receipt_items` r " +
                        "WHERE r.`productId` = `products`.`id`)"
                )
                db.execSQL(
                    "DELETE FROM `product_aliases` WHERE `productId` IN " +
                        "(SELECT `id` FROM `sk_removed_products`)"
                )
                db.execSQL(
                    "UPDATE `recipe_ingredients` SET `productId` = NULL WHERE `productId` IN " +
                        "(SELECT `id` FROM `sk_removed_products`)"
                )
                db.execSQL(
                    "UPDATE `shopping_list_items` SET `productId` = NULL WHERE `productId` IN " +
                        "(SELECT `id` FROM `sk_removed_products`)"
                )
                db.execSQL(
                    "UPDATE `receipt_items` SET `productId` = NULL WHERE `productId` IN " +
                        "(SELECT `id` FROM `sk_removed_products`)"
                )
                db.execSQL(
                    "DELETE FROM `products` WHERE `id` IN (SELECT `id` FROM `sk_removed_products`)"
                )
                db.execSQL("DROP TABLE `sk_removed_products`")
            }
        }

        /**
         * Переход к разделу «Досуг»: коллекция произведений «Что посмотреть?».
         *
         * Переход неразрушающий: прежние таблицы кухни не трогаются,
         * добавляется одна таблица с тайтлами.
         */
        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `media_titles` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`title` TEXT NOT NULL, `originalTitle` TEXT, " +
                        "`type` TEXT NOT NULL, `year` INTEGER, " +
                        "`genres` TEXT NOT NULL, `description` TEXT NOT NULL, " +
                        "`reason` TEXT NOT NULL, `status` TEXT NOT NULL, " +
                        "`rating` INTEGER, `comment` TEXT NOT NULL, " +
                        "`currentSeason` INTEGER, `currentEpisode` INTEGER, " +
                        "`totalEpisodes` INTEGER, `posterPath` TEXT, " +
                        "`isFavorite` INTEGER NOT NULL, `addedAt` INTEGER NOT NULL, " +
                        "`startedAt` INTEGER, `finishedAt` INTEGER, `updatedAt` INTEGER NOT NULL)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_media_titles_title` ON `media_titles` (`title`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_media_titles_status` ON `media_titles` (`status`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_media_titles_year` ON `media_titles` (`year`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_media_titles_addedAt` ON `media_titles` (`addedAt`)"
                )
            }
        }

        /**
         * Переход к разделу «Покупки».
         *
         * Переход неразрушающий: прежние таблицы кухни, чеков и досуга не
         * трогаются, добавляются только таблицы покупок.
         */
        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `purchase_catalogs` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `title` TEXT NOT NULL, " +
                        "`iconKey` TEXT NOT NULL, `colorArgb` INTEGER NOT NULL, " +
                        "`position` INTEGER NOT NULL, `isBuiltIn` INTEGER NOT NULL, " +
                        "`createdAt` INTEGER NOT NULL)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_purchase_catalogs_position` ON `purchase_catalogs` (`position`)"
                )

                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `purchase_items` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `title` TEXT NOT NULL, " +
                        "`shopName` TEXT NOT NULL, `marketplace` TEXT NOT NULL, " +
                        "`url` TEXT NOT NULL, `normalizedUrl` TEXT NOT NULL, `sku` TEXT, " +
                        "`priceAmount` TEXT, `priceCurrency` TEXT NOT NULL, " +
                        "`discountAmount` TEXT, `discountCurrency` TEXT NOT NULL, " +
                        "`cardAmount` TEXT, `cardCurrency` TEXT NOT NULL, " +
                        "`mainPhotoPath` TEXT, `extraPhotoPaths` TEXT NOT NULL, " +
                        "`description` TEXT NOT NULL, `characteristics` TEXT NOT NULL, " +
                        "`category` TEXT, `manufacturer` TEXT, `sellerName` TEXT, " +
                        "`rating` REAL, `reviewCount` INTEGER, " +
                        "`importedAt` INTEGER NOT NULL, `lastFetchedAt` INTEGER NOT NULL, " +
                        "`catalogId` INTEGER, `status` TEXT NOT NULL, `priority` TEXT NOT NULL, " +
                        "`plannedDate` INTEGER, `plannedBudget` TEXT, `desiredPrice` TEXT, " +
                        "`quantity` INTEGER NOT NULL, `comment` TEXT NOT NULL, " +
                        "`addedAt` INTEGER NOT NULL, `isFavorite` INTEGER NOT NULL, " +
                        "`pros` TEXT NOT NULL, `cons` TEXT NOT NULL, " +
                        "`recommendationReason` TEXT NOT NULL, `source` TEXT NOT NULL)"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_purchase_items_catalogId` ON `purchase_items` (`catalogId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_purchase_items_status` ON `purchase_items` (`status`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_purchase_items_priority` ON `purchase_items` (`priority`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_purchase_items_shopName` ON `purchase_items` (`shopName`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_purchase_items_addedAt` ON `purchase_items` (`addedAt`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_purchase_items_normalizedUrl` ON `purchase_items` (`normalizedUrl`)")

                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `purchase_price_records` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `itemId` INTEGER NOT NULL, " +
                        "`amount` TEXT, `currency` TEXT NOT NULL, `recordedAt` INTEGER NOT NULL, " +
                        "`kind` TEXT NOT NULL)"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_purchase_price_records_itemId` ON `purchase_price_records` (`itemId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_purchase_price_records_recordedAt` ON `purchase_price_records` (`recordedAt`)")

                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `purchase_history` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `itemId` INTEGER, " +
                        "`title` TEXT NOT NULL, `shopName` TEXT NOT NULL, `actualAmount` TEXT, " +
                        "`currency` TEXT NOT NULL, `quantity` INTEGER NOT NULL, " +
                        "`purchasedAt` INTEGER NOT NULL, `comment` TEXT NOT NULL)"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_purchase_history_purchasedAt` ON `purchase_history` (`purchasedAt`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_purchase_history_itemId` ON `purchase_history` (`itemId`)")

                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `purchase_goals` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `title` TEXT NOT NULL, " +
                        "`budget` TEXT, `currency` TEXT NOT NULL, `note` TEXT NOT NULL, " +
                        "`createdAt` INTEGER NOT NULL, `closedAt` INTEGER, `winnerItemId` INTEGER)"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_purchase_goals_createdAt` ON `purchase_goals` (`createdAt`)")

                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `purchase_comparisons` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `title` TEXT NOT NULL, " +
                        "`goalId` INTEGER, `winnerItemId` INTEGER, `createdAt` INTEGER NOT NULL)"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_purchase_comparisons_goalId` ON `purchase_comparisons` (`goalId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_purchase_comparisons_createdAt` ON `purchase_comparisons` (`createdAt`)")

                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `purchase_comparison_items` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `comparisonId` INTEGER NOT NULL, " +
                        "`itemId` INTEGER NOT NULL, `pros` TEXT NOT NULL, `cons` TEXT NOT NULL)"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_purchase_comparison_items_comparisonId` ON `purchase_comparison_items` (`comparisonId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_purchase_comparison_items_itemId` ON `purchase_comparison_items` (`itemId`)")
            }
        }

        /**
         * Переход к поддержке DNS и Авито.
         *
         * Переход неразрушающий: прежние таблицы кухни, чеков, досуга и покупок
         * не трогаются. В таблицу товаров добавляются только площадко-специфичные
         * поля — гарантия, модель, состояние, город, продавец, дата публикации,
         * доставка и наличие. Все поля необязательные, поэтому прежние карточки
         * остаются читаемыми без изменений.
         */
        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `purchase_items` ADD COLUMN `warranty` TEXT")
                db.execSQL("ALTER TABLE `purchase_items` ADD COLUMN `model` TEXT")
                db.execSQL("ALTER TABLE `purchase_items` ADD COLUMN `listingStatus` TEXT")
                db.execSQL("ALTER TABLE `purchase_items` ADD COLUMN `priceRegion` TEXT")
                db.execSQL("ALTER TABLE `purchase_items` ADD COLUMN `condition` TEXT")
                db.execSQL("ALTER TABLE `purchase_items` ADD COLUMN `city` TEXT")
                db.execSQL("ALTER TABLE `purchase_items` ADD COLUMN `sellerType` TEXT")
                db.execSQL("ALTER TABLE `purchase_items` ADD COLUMN `publishedAt` INTEGER")
                db.execSQL("ALTER TABLE `purchase_items` ADD COLUMN `delivery` TEXT")
            }
        }

        /**
         * Переход к «Что посмотреть?» 2.0: связь с TMDB и новые таблицы.
         *
         * Переход неразрушающий: прежние таблицы кухни, чеков, досуга и покупок
         * не трогаются, прежние карточки произведений остаются читаемыми как есть.
         * В `media_titles` добавляются только необязательные поля TMDB, а рядом
         * появляются таблицы подборок, отметок об эпизодах, кинофраншиз и кэша.
         */
        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `media_titles` ADD COLUMN `tmdbId` INTEGER")
                db.execSQL("ALTER TABLE `media_titles` ADD COLUMN `tmdbType` TEXT")
                db.execSQL("ALTER TABLE `media_titles` ADD COLUMN `backdropPath` TEXT")
                db.execSQL("ALTER TABLE `media_titles` ADD COLUMN `tmdbPosterPath` TEXT")
                db.execSQL("ALTER TABLE `media_titles` ADD COLUMN `voteAverage` REAL")
                db.execSQL("ALTER TABLE `media_titles` ADD COLUMN `voteCount` INTEGER")
                db.execSQL("ALTER TABLE `media_titles` ADD COLUMN `runtime` INTEGER")
                db.execSQL("ALTER TABLE `media_titles` ADD COLUMN `originalLanguage` TEXT")
                db.execSQL("ALTER TABLE `media_titles` ADD COLUMN `tmdbStatus` TEXT")
                db.execSQL("ALTER TABLE `media_titles` ADD COLUMN `collectionId` INTEGER")
                db.execSQL("ALTER TABLE `media_titles` ADD COLUMN `collectionName` TEXT")
                db.execSQL("ALTER TABLE `media_titles` ADD COLUMN `lastSyncedAt` INTEGER")
                db.execSQL("ALTER TABLE `media_titles` ADD COLUMN `matchCandidates` TEXT")
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_media_titles_tmdbId` ON `media_titles` (`tmdbId`)"
                )

                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `media_lists` (" +
                        "`id` TEXT NOT NULL, `name` TEXT NOT NULL, `description` TEXT NOT NULL, " +
                        "`coverPath` TEXT, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, " +
                        "`sortOrder` INTEGER NOT NULL, `isFavorite` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`id`))"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_media_lists_sortOrder` ON `media_lists` (`sortOrder`)"
                )

                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `media_list_items` (" +
                        "`listId` TEXT NOT NULL, `titleId` INTEGER NOT NULL, " +
                        "`sortOrder` INTEGER NOT NULL, `addedAt` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`listId`, `titleId`), " +
                        "FOREIGN KEY(`listId`) REFERENCES `media_lists`(`id`) " +
                        "ON UPDATE NO ACTION ON DELETE CASCADE, " +
                        "FOREIGN KEY(`titleId`) REFERENCES `media_titles`(`id`) " +
                        "ON UPDATE NO ACTION ON DELETE CASCADE)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_media_list_items_titleId` ON `media_list_items` (`titleId`)"
                )

                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `media_episodes` (" +
                        "`titleId` INTEGER NOT NULL, `seasonNumber` INTEGER NOT NULL, " +
                        "`episodeNumber` INTEGER NOT NULL, `watchedAt` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`titleId`, `seasonNumber`, `episodeNumber`), " +
                        "FOREIGN KEY(`titleId`) REFERENCES `media_titles`(`id`) " +
                        "ON UPDATE NO ACTION ON DELETE CASCADE)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_media_episodes_titleId` ON `media_episodes` (`titleId`)"
                )

                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `media_franchises` (" +
                        "`id` INTEGER NOT NULL, `name` TEXT NOT NULL, `overview` TEXT NOT NULL, " +
                        "`posterPath` TEXT, `backdropPath` TEXT, " +
                        "`addedAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, " +
                        "`sortOrder` INTEGER NOT NULL, PRIMARY KEY(`id`))"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_media_franchises_sortOrder` ON `media_franchises` (`sortOrder`)"
                )

                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `media_franchise_items` (" +
                        "`franchiseId` INTEGER NOT NULL, `titleId` INTEGER NOT NULL, " +
                        "`sortOrder` INTEGER NOT NULL, PRIMARY KEY(`franchiseId`, `titleId`), " +
                        "FOREIGN KEY(`franchiseId`) REFERENCES `media_franchises`(`id`) " +
                        "ON UPDATE NO ACTION ON DELETE CASCADE, " +
                        "FOREIGN KEY(`titleId`) REFERENCES `media_titles`(`id`) " +
                        "ON UPDATE NO ACTION ON DELETE CASCADE)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_media_franchise_items_titleId` ON `media_franchise_items` (`titleId`)"
                )

                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `tmdb_cache` (" +
                        "`cacheKey` TEXT NOT NULL, `kind` TEXT NOT NULL, `payload` TEXT NOT NULL, " +
                        "`fetchedAt` INTEGER NOT NULL, PRIMARY KEY(`cacheKey`))"
                )
            }
        }

        /**
         * Переход к разделу «Что посмотреть?» на базе кино OMDb.
         *
         * Переход неразрушающий: прежние карточки, статусы, оценки, комментарии,
         * избранное, подборки и прогресс просмотра остаются на месте. В
         * `media_titles` добавляются только необязательные поля OMDb, а рядом
         * появляется таблица кэша ответов. Данные TMDB не удаляются: связь с
         * этой базой отключается в интерфейсе, но остаётся в базе.
         */
        val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `media_titles` ADD COLUMN `imdbId` TEXT")
                db.execSQL("ALTER TABLE `media_titles` ADD COLUMN `imdbRating` REAL")
                db.execSQL("ALTER TABLE `media_titles` ADD COLUMN `imdbVotes` TEXT")
                db.execSQL("ALTER TABLE `media_titles` ADD COLUMN `metascore` TEXT")
                db.execSQL("ALTER TABLE `media_titles` ADD COLUMN `rottenTomatoes` TEXT")
                db.execSQL("ALTER TABLE `media_titles` ADD COLUMN `rated` TEXT")
                db.execSQL("ALTER TABLE `media_titles` ADD COLUMN `released` TEXT")
                db.execSQL("ALTER TABLE `media_titles` ADD COLUMN `director` TEXT")
                db.execSQL("ALTER TABLE `media_titles` ADD COLUMN `actors` TEXT")
                db.execSQL("ALTER TABLE `media_titles` ADD COLUMN `imdbUrl` TEXT")
                db.execSQL("ALTER TABLE `media_titles` ADD COLUMN `omdbPosterUrl` TEXT")
                db.execSQL("ALTER TABLE `media_titles` ADD COLUMN `omdbType` TEXT")
                db.execSQL("ALTER TABLE `media_titles` ADD COLUMN `omdbSyncedAt` INTEGER")
                db.execSQL("ALTER TABLE `media_titles` ADD COLUMN `omdbCandidates` TEXT")
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_media_titles_imdbId` ON `media_titles` (`imdbId`)"
                )

                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `omdb_cache` (" +
                        "`cacheKey` TEXT NOT NULL, `kind` TEXT NOT NULL, `payload` TEXT NOT NULL, " +
                        "`fetchedAt` INTEGER NOT NULL, PRIMARY KEY(`cacheKey`))"
                )
            }
        }

        /**
         * Переход к разделу «Финансы».
         *
         * Переход неразрушающий: прежние таблицы кухни, чеков, досуга и покупок
         * сохраняются как есть, добавлены только таблицы финансового модуля
         * и один необязательный столбец в списке покупок — ссылка на созданный
         * из покупки расход.
         *
         * Денежные суммы хранятся в целых мин. единицах валюты, поэтому
         * никакие прежние данные не пересчитываются и не округляются.
         */
        val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Ссылка из списка покупок на созданный расход.
                db.execSQL("ALTER TABLE `shopping_list_items` ADD COLUMN `financeTransactionId` INTEGER")

                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `finance_wallet` (" +
                        "`id` INTEGER NOT NULL, `initialBalanceMinor` INTEGER NOT NULL, " +
                        "`initialBalanceDate` INTEGER NOT NULL, " +
                        "`createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`id`))"
                )

                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `finance_expense_categories` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, " +
                        "`iconKey` TEXT NOT NULL, `colorArgb` INTEGER NOT NULL, " +
                        "`isBuiltIn` INTEGER NOT NULL, `isArchived` INTEGER NOT NULL, " +
                        "`sortOrder` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, " +
                        "`updatedAt` INTEGER NOT NULL)"
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_finance_expense_categories_name` " +
                        "ON `finance_expense_categories` (`name`)"
                )

                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `finance_income_sources` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, " +
                        "`isArchived` INTEGER NOT NULL, `sortOrder` INTEGER NOT NULL, " +
                        "`createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL)"
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_finance_income_sources_name` " +
                        "ON `finance_income_sources` (`name`)"
                )

                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `finance_transactions` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `type` TEXT NOT NULL, " +
                        "`amountMinor` INTEGER NOT NULL, `date` INTEGER NOT NULL, " +
                        "`categoryId` INTEGER, `incomeSourceId` INTEGER, " +
                        "`comment` TEXT NOT NULL, `origin` TEXT NOT NULL, `originId` TEXT, " +
                        "`currency` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, " +
                        "FOREIGN KEY(`categoryId`) REFERENCES `finance_expense_categories`(`id`) " +
                        "ON UPDATE NO ACTION ON DELETE SET NULL, " +
                        "FOREIGN KEY(`incomeSourceId`) REFERENCES `finance_income_sources`(`id`) " +
                        "ON UPDATE NO ACTION ON DELETE SET NULL)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_finance_transactions_date` " +
                        "ON `finance_transactions` (`date`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_finance_transactions_type` " +
                        "ON `finance_transactions` (`type`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_finance_transactions_categoryId` " +
                        "ON `finance_transactions` (`categoryId`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_finance_transactions_incomeSourceId` " +
                        "ON `finance_transactions` (`incomeSourceId`)"
                )
                // Один источник не может породить две операции: защита от
                // повторного переноса покупки и от повторной оплаты платежа.
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_finance_transactions_origin_originId` " +
                        "ON `finance_transactions` (`origin`, `originId`)"
                )

                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `finance_recurring_payments` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, " +
                        "`amountMinor` INTEGER NOT NULL, `categoryId` INTEGER, " +
                        "`startDate` INTEGER NOT NULL, `dayOfMonth` INTEGER NOT NULL, " +
                        "`dayOfWeek` INTEGER NOT NULL, `period` TEXT NOT NULL, " +
                        "`comment` TEXT NOT NULL, `remindDaysBefore` INTEGER NOT NULL, " +
                        "`remindEnabled` INTEGER NOT NULL, `isActive` INTEGER NOT NULL, " +
                        "`createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, " +
                        "FOREIGN KEY(`categoryId`) REFERENCES `finance_expense_categories`(`id`) " +
                        "ON UPDATE NO ACTION ON DELETE SET NULL)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_finance_recurring_payments_isActive` " +
                        "ON `finance_recurring_payments` (`isActive`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_finance_recurring_payments_categoryId` " +
                        "ON `finance_recurring_payments` (`categoryId`)"
                )

                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `finance_payment_instances` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `templateId` INTEGER, " +
                        "`name` TEXT NOT NULL, `amountMinor` INTEGER NOT NULL, `categoryId` INTEGER, " +
                        "`dueDate` INTEGER NOT NULL, `status` TEXT NOT NULL, `paidAt` INTEGER, " +
                        "`comment` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, " +
                        "FOREIGN KEY(`templateId`) REFERENCES `finance_recurring_payments`(`id`) " +
                        "ON UPDATE NO ACTION ON DELETE CASCADE, " +
                        "FOREIGN KEY(`categoryId`) REFERENCES `finance_expense_categories`(`id`) " +
                        "ON UPDATE NO ACTION ON DELETE SET NULL)"
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_finance_payment_instances_templateId_dueDate` " +
                        "ON `finance_payment_instances` (`templateId`, `dueDate`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_finance_payment_instances_dueDate` " +
                        "ON `finance_payment_instances` (`dueDate`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_finance_payment_instances_status` " +
                        "ON `finance_payment_instances` (`status`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_finance_payment_instances_categoryId` " +
                        "ON `finance_payment_instances` (`categoryId`)"
                )

                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `finance_budget_plans` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, " +
                        "`description` TEXT NOT NULL, `startDate` INTEGER NOT NULL, " +
                        "`endDate` INTEGER NOT NULL, `initialAmountMinor` INTEGER NOT NULL, " +
                        "`importedWalletBalanceMinor` INTEGER, `importedWalletAt` INTEGER, " +
                        "`expectedIncomeMinor` INTEGER NOT NULL, `isArchived` INTEGER NOT NULL, " +
                        "`createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL)"
                )

                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `finance_budget_items` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `planId` INTEGER NOT NULL, " +
                        "`name` TEXT NOT NULL, `categoryId` INTEGER, `plannedMinor` INTEGER NOT NULL, " +
                        "`linkedPaymentInstanceId` INTEGER, `isDeferred` INTEGER NOT NULL, " +
                        "`sortOrder` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, " +
                        "`updatedAt` INTEGER NOT NULL, " +
                        "FOREIGN KEY(`planId`) REFERENCES `finance_budget_plans`(`id`) " +
                        "ON UPDATE NO ACTION ON DELETE CASCADE, " +
                        "FOREIGN KEY(`categoryId`) REFERENCES `finance_expense_categories`(`id`) " +
                        "ON UPDATE NO ACTION ON DELETE SET NULL)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_finance_budget_items_planId` " +
                        "ON `finance_budget_items` (`planId`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_finance_budget_items_categoryId` " +
                        "ON `finance_budget_items` (`categoryId`)"
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_finance_budget_items_planId_linkedPaymentInstanceId` " +
                        "ON `finance_budget_items` (`planId`, `linkedPaymentInstanceId`)"
                )

                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `finance_settings` (" +
                        "`id` INTEGER NOT NULL, `currency` TEXT NOT NULL, " +
                        "`notificationsEnabled` INTEGER NOT NULL, `remindDaysBefore` INTEGER NOT NULL, " +
                        "`createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`id`))"
                )
            }
        }

        /**
         * Переход к источникам кошелька.
         *
         * Переход неразрушающий: прежние операции остаются в обычном кошельке
         * (ссылка на источник пустая), деньги не пересчитываются и не
         * округляются. Появляется справочник источников и необязательная
         * ссылка на источник в каждой операции.
         */
        val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `finance_wallet_sources` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`name` TEXT NOT NULL, `kind` TEXT NOT NULL, " +
                        "`sortOrder` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, " +
                        "`updatedAt` INTEGER NOT NULL)"
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_finance_wallet_sources_name` " +
                        "ON `finance_wallet_sources` (`name`)"
                )

                // Ссылка операции на источник кошелька. Прежние операции
                // остаются в обычном кошельке — ссылка пустая.
                db.execSQL("ALTER TABLE `finance_transactions` ADD COLUMN `walletSourceId` INTEGER")
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_finance_transactions_walletSourceId` " +
                        "ON `finance_transactions` (`walletSourceId`)"
                )
            }
        }

        /**
         * Переход к простым спискам покупок.
         *
         * Переход неразрушающий: прежние списки, позиции и единицы измерения
         * остаются как есть. Появляется номер автоназванного списка и счётчик
         * нумерации, отметка переноса покупки в запас продукта и сам запас у
         * продукта.
         */
        val MIGRATION_11_12 = object : Migration(11, 12) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Номер автоназванного списка: у прежних списков его нет,
                // они остаются названными пользователем.
                db.execSQL("ALTER TABLE `shopping_lists` ADD COLUMN `autoNumber` INTEGER")

                // Счётчик автоназваний: номера удалённых списков не выдаются
                // заново, нумерация не сбивается после перезапуска.
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `shopping_list_sequence` (" +
                        "`id` INTEGER PRIMARY KEY NOT NULL, `value` INTEGER NOT NULL)"
                )

                // Отметка переноса покупки в запас продукта.
                db.execSQL(
                    "ALTER TABLE `shopping_list_items` ADD COLUMN `movedToStock` INTEGER NOT NULL DEFAULT 0"
                )

                // Фактический запас продукта: по умолчанию его нет.
                db.execSQL(
                    "ALTER TABLE `products` ADD COLUMN `stockQuantity` TEXT NOT NULL DEFAULT '0'"
                )
                db.execSQL("ALTER TABLE `products` ADD COLUMN `stockUnit` TEXT NOT NULL DEFAULT ''")
            }
        }

        val MIGRATION_12_13 = object : Migration(12, 13) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `media_diary_profiles` (`mediaId` INTEGER NOT NULL, `priority` INTEGER NOT NULL, `note` TEXT NOT NULL, `links` TEXT NOT NULL, PRIMARY KEY(`mediaId`), FOREIGN KEY(`mediaId`) REFERENCES `media_titles`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)")
                db.execSQL("CREATE TABLE IF NOT EXISTS `watch_history` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `mediaId` INTEGER NOT NULL, `watchedAt` INTEGER, `isRewatch` INTEGER NOT NULL, `rating` INTEGER, `durationMinutes` INTEGER, `impressions` TEXT NOT NULL, `review` TEXT NOT NULL, `rewatchPreference` TEXT, FOREIGN KEY(`mediaId`) REFERENCES `media_titles`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_watch_history_mediaId` ON `watch_history` (`mediaId`)")
                db.execSQL("INSERT INTO watch_history (mediaId, watchedAt, isRewatch, rating, durationMinutes, impressions, review) " +
                    "SELECT id, NULLIF(finishedAt, 0), 0, rating, CASE WHEN type = 'movie' AND runtime > 0 THEN runtime END, '[]', comment " +
                    "FROM media_titles WHERE status = 'watched'")
            }
        }

        val MIGRATION_13_14 = object : Migration(13, 14) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE media_titles ADD COLUMN preferenceTier TEXT")
                db.execSQL("ALTER TABLE media_titles ADD COLUMN mediaCategory TEXT")
                db.execSQL("ALTER TABLE media_titles ADD COLUMN importedRewatchCount INTEGER")
                db.execSQL("CREATE TABLE library_import_sessions (id TEXT NOT NULL PRIMARY KEY, name TEXT NOT NULL, createdAt INTEGER NOT NULL, state TEXT NOT NULL, rejected INTEGER NOT NULL, message TEXT, resumeAt INTEGER)")
                db.execSQL("CREATE TABLE library_import_items (sessionId TEXT NOT NULL, position INTEGER NOT NULL, input TEXT NOT NULL, state TEXT NOT NULL, matches TEXT, choice TEXT, message TEXT, mediaId INTEGER, before TEXT, after TEXT, watchId INTEGER, PRIMARY KEY(sessionId, position), FOREIGN KEY(sessionId) REFERENCES library_import_sessions(id) ON UPDATE NO ACTION ON DELETE CASCADE)")
                db.execSQL("CREATE INDEX index_library_import_items_sessionId_state_position ON library_import_items(sessionId, state, position)")
                db.execSQL("CREATE TABLE library_preferences_settings (id INTEGER NOT NULL PRIMARY KEY, assignment TEXT NOT NULL, exportOptions TEXT NOT NULL)")
            }
        }

        val MIGRATION_14_15 = object : Migration(14, 15) {
            override fun migrate(db: SupportSQLiteDatabase) = com.sk.app.finance.sync.SyncSchema.migrate(db)
        }

        fun build(context: Context): SkDatabase =
            Room.databaseBuilder(context.applicationContext, SkDatabase::class.java, NAME)
                .addMigrations(
                    MIGRATION_1_2,
                    MIGRATION_2_3,
                    MIGRATION_3_4,
                    MIGRATION_4_5,
                    MIGRATION_5_6,
                    MIGRATION_6_7,
                    MIGRATION_7_8,
                    MIGRATION_8_9,
                    MIGRATION_9_10,
                    MIGRATION_10_11,
                    MIGRATION_11_12,
                    MIGRATION_12_13,
                    MIGRATION_13_14, MIGRATION_14_15
                )
                .addCallback(com.sk.app.finance.sync.SyncSchema)
                .build()
    }
}
