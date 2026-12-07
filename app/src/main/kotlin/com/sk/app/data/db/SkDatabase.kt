package com.sk.app.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.sk.app.data.db.dao.CatalogDao
import com.sk.app.data.db.dao.CookingDao
import com.sk.app.data.db.dao.MediaDao
import com.sk.app.data.db.dao.ProductDao
import com.sk.app.data.db.dao.ReceiptDao
import com.sk.app.data.db.dao.RecipeDao
import com.sk.app.data.db.dao.ShoppingDao
import com.sk.app.data.db.entity.ActiveTimerEntity
import com.sk.app.data.db.entity.CatalogEntity
import com.sk.app.data.db.entity.CookingSessionEntity
import com.sk.app.data.db.entity.MediaTitleEntity
import com.sk.app.data.db.entity.ProductAliasEntity
import com.sk.app.data.db.entity.ProductCategoryEntity
import com.sk.app.data.db.entity.ProductEntity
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
import com.sk.app.data.db.entity.UnitFactorEntity

@Database(
    entities = [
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
        MediaTitleEntity::class
    ],
    version = 5,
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
    abstract fun mediaDao(): MediaDao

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

        fun build(context: Context): SkDatabase =
            Room.databaseBuilder(context.applicationContext, SkDatabase::class.java, NAME)
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
                .build()
    }
}
