package com.sk.app

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.MediumTest
import com.sk.app.data.PhotoStorage
import com.sk.app.data.backup.BackupPayload
import com.sk.app.data.db.SkDatabase
import com.sk.app.data.import.ImportedProduct
import com.sk.app.data.repo.BackupRepository
import com.sk.app.data.repo.BackupResult
import com.sk.app.data.repo.PurchaseRepository
import com.sk.app.domain.PurchasePrice
import com.sk.app.domain.PurchasePriceKind
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.math.BigDecimal

/**
 * Резервная копия с разделом «Покупки».
 *
 * Проверяется, что в копию попадают каталоги, карточки, цели, сравнения и
 * история, а копия, сделанная до появления раздела, восстанавливается без
 * ошибок.
 */
@RunWith(AndroidJUnit4::class)
@MediumTest
class PurchaseBackupTest {

    private lateinit var db: SkDatabase
    private lateinit var purchases: PurchaseRepository
    private lateinit var backup: BackupRepository
    private lateinit var context: android.content.Context
    private lateinit var tempDir: File

    private val json = Json { prettyPrint = true; ignoreUnknownKeys = true; encodeDefaults = true }

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, SkDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        purchases = PurchaseRepository(db.purchaseDao())
        backup = BackupRepository(context, db, PhotoStorage(context))
        tempDir = File(context.cacheDir, "purchase_backup_test").apply { mkdirs() }
    }

    @After
    fun tearDown() {
        db.close()
    }

    private fun product(title: String, url: String, sku: String, price: String) = ImportedProduct(
        title = title,
        shopName = "Ozon",
        url = url,
        finalUrl = url,
        sku = sku,
        price = PurchasePrice(BigDecimal(price), "RUB", PurchasePriceKind.NORMAL),
        characteristics = mapOf("Мощность" to "150 Вт")
    )

    @Test
    fun разделПокупокПопадаетВКопию() = runBlocking {
        val catalogId = purchases.createCatalog("Техника")
        val itemId = purchases.saveImported(
            product("Кофемолка", "https://www.ozon.ru/product/kofemolka-1234567/", "1234567", "4590"),
            catalogId = catalogId
        )
        purchases.recordPrice(itemId, BigDecimal("4590"), "RUB", PurchasePriceKind.NORMAL)
        val goalId = purchases.createGoal("Кофемолка", BigDecimal("5000"), "RUB")
        purchases.setGoalWinner(goalId, itemId)
        purchases.createComparison("Кофе или чай", goalId, listOf(itemId))
        purchases.addHistory(
            com.sk.app.domain.PurchaseHistoryRecord(
                itemId = itemId,
                title = "Кофемолка",
                shopName = "Ozon",
                actualPrice = BigDecimal("4500"),
                currency = "RUB",
                quantity = 1,
                purchasedAt = 1000
            )
        )

        val payload = backup.buildPayload()

        assertEquals(1, payload.purchaseCatalogs.size)
        assertEquals("Техника", payload.purchaseCatalogs.first().title)
        assertEquals(1, payload.purchaseItems.size)
        assertEquals("Кофемолка", payload.purchaseItems.first().title)
        assertEquals("4590", payload.purchaseItems.first().price)
        assertEquals("Техника", payload.purchaseItems.first().catalogTitle)
        // Цена записывается дважды: при импорте карточки и отдельной записью в историю цен.
        assertEquals(2, payload.purchaseItems.first().priceRecords.size)
        assertEquals(1, payload.purchaseGoals.size)
        assertEquals("Кофемолка", payload.purchaseGoals.first().winnerItemTitle)
        assertEquals(1, payload.purchaseComparisons.size)
        assertEquals(listOf("Кофемолка"), payload.purchaseComparisons.first().itemTitles)
        assertEquals(1, payload.purchaseHistory.size)
        assertEquals("4500", payload.purchaseHistory.first().actualPrice)
    }

    @Test
    fun архивВосстанавливаетРаздел() = runBlocking {
        val catalogId = purchases.createCatalog("Техника")
        purchases.saveImported(
            product("Кофемолка", "https://www.ozon.ru/product/kofemolka-1234567/", "1234567", "4590"),
            catalogId = catalogId
        )
        purchases.createGoal("Кофемолка", BigDecimal("5000"), "RUB")

        val file = File(tempDir, "purchases.skbackup")
        val result = backup.exportTo(file)
        assertTrue(result is BackupResult.Success)

        // Чистим раздел и восстанавливаем из архива.
        db.purchaseDao().clearComparisonItems()
        db.purchaseDao().clearComparisons()
        db.purchaseDao().clearGoals()
        db.purchaseDao().clearHistory()
        db.purchaseDao().clearPriceRecords()
        db.purchaseDao().clearItems()
        db.purchaseDao().clearCatalogs()
        assertEquals(0, purchases.items().size)

        val restored = backup.importFrom(file)
        assertTrue(restored is BackupResult.Success)

        val items = purchases.items()
        assertEquals(1, items.size)
        assertEquals("Кофемолка", items.first().title)
        assertEquals("4590", items.first().price.amount?.toPlainString())
        assertEquals("150 Вт", items.first().characteristics["Мощность"])
        assertEquals(1, purchases.catalogs().size)
        assertEquals(1, purchases.goals().size)
        assertEquals("5000", purchases.goals().first().budget?.toPlainString())
    }

    @Test
    fun копияБезРазделаПокупокВосстанавливается() = runBlocking {
        // Архив, сделанный до появления раздела «Покупки»: полей нет.
        val legacy = BackupPayload()
        val file = File(tempDir, "legacy.skbackup")
        writeLegacyArchive(file, legacy)

        val restored = backup.importFrom(file)
        assertTrue(restored is BackupResult.Success)
        assertEquals(0, purchases.items().size)
    }

    private fun writeLegacyArchive(file: File, payload: BackupPayload) {
        val manifest = com.sk.app.data.backup.BackupManifest(
            format_version = 1,
            app_version = "1.4.0",
            schema_version = 1,
            created_at = 1000,
            counts = emptyMap(),
            files = listOf(BackupRepository.MANIFEST_NAME, BackupRepository.PAYLOAD_NAME)
        )
        java.util.zip.ZipOutputStream(file.outputStream().buffered()).use { zip ->
            zip.putNextEntry(java.util.zip.ZipEntry(BackupRepository.MANIFEST_NAME))
            zip.write(json.encodeToString(com.sk.app.data.backup.BackupManifest.serializer(), manifest).toByteArray())
            zip.closeEntry()
            zip.putNextEntry(java.util.zip.ZipEntry(BackupRepository.PAYLOAD_NAME))
            zip.write(json.encodeToString(BackupPayload.serializer(), payload).toByteArray())
            zip.closeEntry()
        }
    }

    @Test
    fun манифестСчитаетРазделПокупок() = runBlocking {
        purchases.saveImported(
            product("Кофемолка", "https://www.ozon.ru/product/kofemolka-1234567/", "1234567", "4590"),
            catalogId = null
        )

        val file = File(tempDir, "counts.skbackup")
        assertTrue(backup.exportTo(file) is BackupResult.Success)

        val manifest = readManifest(file)
        assertNotNull(manifest)
        assertEquals(1, manifest!!.counts["purchase_items"])
    }

    private fun readManifest(file: File): com.sk.app.data.backup.BackupManifest? {
        java.util.zip.ZipInputStream(file.inputStream().buffered()).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                if (entry.name == BackupRepository.MANIFEST_NAME) {
                    return json.decodeFromString(
                        com.sk.app.data.backup.BackupManifest.serializer(),
                        zip.readBytes().toString(Charsets.UTF_8)
                    )
                }
                entry = zip.nextEntry
            }
        }
        return null
    }
}
