package com.sk.app.data.catalog

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

/**
 * Формат архива каталога: разбор, проверки и безопасность.
 *
 * Код не зависит от Android — проверяется обычным модульным тестом.
 */
class CatalogArchiveTest {

    private fun manifestJson(
        format: String = CatalogArchiveFormat.FORMAT,
        version: Int = CatalogArchiveFormat.VERSION,
        name: String = "Тестовый каталог"
    ) = """{"format":"$format","version":$version,"name":"$name","recipeCount":1}"""

    private fun catalogJson(
        id: String = "test-catalog",
        name: String = "Тестовый каталог",
        recipes: String = """
            [{"id":"r-1","name":"Омлет","servings":2,
              "ingredients":[{"name":"Яйца","quantity":"3","unit":"pcs"}],
              "steps":[{"title":"Взбить","description":"Взбить яйца","seconds":60,"ingredients":[0],
                        "timers":[{"name":"Взбивание","seconds":60}]}]}]
        """.trimIndent()
    ) = """{"catalog":{"id":"$id","name":"$name","description":"Описание","type":"imported",
              "sourceCatalogId":"$id","sourceVersion":1},"recipes":$recipes}"""

    /** Минимальный корректный заголовок WEBP — достаточно для проверки сигнатуры. */
    private fun webpBytes(): ByteArray = ByteArray(12).also {
        it[0] = 'R'.code.toByte(); it[1] = 'I'.code.toByte()
        it[2] = 'F'.code.toByte(); it[3] = 'F'.code.toByte()
        it[8] = 'W'.code.toByte(); it[9] = 'E'.code.toByte()
        it[10] = 'B'.code.toByte(); it[11] = 'P'.code.toByte()
    }

    private fun zipOf(vararg entries: Pair<String, ByteArray>): ByteArray {
        val out = ByteArrayOutputStream()
        java.util.zip.ZipOutputStream(out).use { zip ->
            entries.forEach { (name, bytes) ->
                zip.putNextEntry(java.util.zip.ZipEntry(name))
                zip.write(bytes)
                zip.closeEntry()
            }
        }
        return out.toByteArray()
    }

    // ------------------------------------------------------------- разбор

    @Test
    fun `корректный архив читается`() {
        val bytes = zipOf(
            "manifest.json" to manifestJson().toByteArray(),
            "catalog.json" to catalogJson().toByteArray()
        )
        val content = CatalogArchiveIO.read(ByteArrayInputStream(bytes))
        assertEquals("Тестовый каталог", content.catalog.name)
        assertEquals(1, content.recipes.size)
        assertEquals("Омлет", content.recipes.first().name)
        assertEquals("3", content.recipes.first().ingredients.first().quantity)
        assertEquals(1, content.recipes.first().steps.first().timers.size)
    }

    @Test
    fun `чужой формат отклоняется`() {
        try {
            CatalogArchiveCodec.parseManifest(manifestJson(format = "something-else"))
            fail("Ожидалась ошибка формата")
        } catch (e: CatalogArchiveException) {
            assertTrue(e.message!!.contains("sk-catalog"))
        }
    }

    @Test
    fun `формат новее приложения отклоняется`() {
        try {
            CatalogArchiveCodec.parseManifest(manifestJson(version = CatalogArchiveFormat.VERSION + 1))
            fail("Ожидалась ошибка версии")
        } catch (e: CatalogArchiveException) {
            assertTrue(e.message!!.contains("новой версией"))
        }
    }

    @Test
    fun `битый манифест отклоняется`() {
        try {
            CatalogArchiveCodec.parseManifest("{не json")
            fail("Ожидалась ошибка разбора")
        } catch (e: CatalogArchiveException) {
            assertTrue(e.message!!.contains("повреждён"))
        }
    }

    @Test
    fun `каталог без названия отклоняется`() {
        try {
            CatalogArchiveCodec.parseCatalog(catalogJson(name = ""))
            fail("Ожидалась ошибка названия")
        } catch (e: CatalogArchiveException) {
            assertTrue(e.message!!.contains("название"))
        }
    }

    @Test
    fun `неверное количество ингредиента отклоняется`() {
        val json = catalogJson(
            recipes = """[{"id":"r-1","name":"Омлет","ingredients":[{"name":"Яйца","quantity":"много","unit":"pcs"}]}]"""
        )
        try {
            CatalogArchiveCodec.parseCatalog(json)
            fail("Ожидалась ошибка количества")
        } catch (e: CatalogArchiveException) {
            assertTrue(e.message!!.contains("количество"))
        }
    }

    @Test
    fun `повторяющиеся идентификаторы рецептов отклоняются`() {
        val json = catalogJson(
            recipes = """[{"id":"r-1","name":"Омлет"},{"id":"r-1","name":"Блинчики"}]"""
        )
        try {
            CatalogArchiveCodec.parseCatalog(json)
            fail("Ожидалась ошибка дублей")
        } catch (e: CatalogArchiveException) {
            assertTrue(e.message!!.contains("повторяются"))
        }
    }

    @Test
    fun `рецепт без идентификатора отклоняется`() {
        val json = catalogJson(recipes = """[{"id":"","name":"Омлет"}]""")
        try {
            CatalogArchiveCodec.parseCatalog(json)
            fail("Ожидалась ошибка идентификатора")
        } catch (e: CatalogArchiveException) {
            assertTrue(e.message!!.contains("идентификатор"))
        }
    }

    @Test
    fun `количество читается как точное десятичное число`() {
        assertEquals("0.5", CatalogArchiveCodec.parseQuantity("0.5")?.toPlainString())
        assertEquals("1.5", CatalogArchiveCodec.parseQuantity("1,5")?.toPlainString())
        assertNull(CatalogArchiveCodec.parseQuantity("много"))
    }

    // ------------------------------------------------------------ безопасность

    @Test
    fun `выход за пределы каталога запрещён`() {
        assertNull(CatalogArchiveIO.normalizeEntryName("../secret.txt"))
        assertNull(CatalogArchiveIO.normalizeEntryName("photos/../../secret.txt"))
        assertNull(CatalogArchiveIO.normalizeEntryName("/absolute/path.txt"))
        assertNull(CatalogArchiveIO.normalizeEntryName("C:/windows/system32.txt"))
        assertNull(CatalogArchiveIO.normalizeEntryName("photos\\win.jpg"))
        assertNull(CatalogArchiveIO.normalizeEntryName("other/file.txt"))
    }

    @Test
    fun `разрешённые имена принимаются`() {
        assertEquals("manifest.json", CatalogArchiveIO.normalizeEntryName("manifest.json"))
        assertEquals("catalog.json", CatalogArchiveIO.normalizeEntryName("catalog.json"))
        assertEquals("photos/a.webp", CatalogArchiveIO.normalizeEntryName("photos/a.webp"))
    }

    @Test
    fun `архив без манифеста отклоняется`() {
        val bytes = zipOf("catalog.json" to catalogJson().toByteArray())
        try {
            CatalogArchiveIO.read(ByteArrayInputStream(bytes))
            fail("Ожидалась ошибка манифеста")
        } catch (e: CatalogArchiveException) {
            assertTrue(e.message!!.contains("манифест"))
        }
    }

    @Test
    fun `файл не является изображением отклоняется`() {
        val bytes = zipOf(
            "manifest.json" to manifestJson().toByteArray(),
            "catalog.json" to catalogJson().toByteArray(),
            "photos/bad.webp" to "это не картинка".toByteArray()
        )
        try {
            CatalogArchiveIO.read(ByteArrayInputStream(bytes))
            fail("Ожидалась ошибка изображения")
        } catch (e: CatalogArchiveException) {
            assertTrue(e.message!!.contains("изображением"))
        }
    }

    @Test
    fun `сигнатуры изображений распознаются`() {
        val webp = ByteArray(12).also {
            it[0] = 'R'.code.toByte(); it[1] = 'I'.code.toByte()
            it[2] = 'F'.code.toByte(); it[3] = 'F'.code.toByte()
            it[8] = 'W'.code.toByte(); it[9] = 'E'.code.toByte()
            it[10] = 'B'.code.toByte(); it[11] = 'P'.code.toByte()
        }
        val jpeg = ByteArray(12).also {
            it[0] = 0xFF.toByte(); it[1] = 0xD8.toByte(); it[2] = 0xFF.toByte()
        }
        val png = ByteArray(12).also {
            it[0] = 0x89.toByte(); it[1] = 'P'.code.toByte()
            it[2] = 'N'.code.toByte(); it[3] = 'G'.code.toByte()
        }
        assertTrue(CatalogArchiveIO.looksLikeImage(webp))
        assertTrue(CatalogArchiveIO.looksLikeImage(jpeg))
        assertTrue(CatalogArchiveIO.looksLikeImage(png))
        assertTrue(!CatalogArchiveIO.looksLikeImage("текст".toByteArray()))
    }

    // ------------------------------------------------------- запись и чтение

    @Test
    fun `архив пишется и читается без потерь`() {
        val recipes = listOf(
            ArchiveRecipe(
                id = "r-1",
                name = "Омлет",
                description = "Быстро и вкусно",
                photo = "photos/r-1.webp",
                servings = 2,
                prepMinutes = 5,
                cookMinutes = 10,
                tags = listOf("завтрак"),
                ingredients = listOf(ArchiveIngredient("Яйца", "3", "pcs")),
                steps = listOf(
                    ArchiveStep(
                        title = "Взбить",
                        description = "Взбить яйца с солью",
                        seconds = 60,
                        ingredients = listOf(0),
                        timers = listOf(ArchiveTimer("Взбивание", 60))
                    )
                )
            )
        )
        val catalog = ArchiveCatalog(
            id = "test-catalog",
            name = "Тестовый каталог",
            description = "Описание",
            cover = "photos/cover.webp",
            sourceCatalogId = "test-catalog",
            sourceVersion = 1
        )
        val manifest = ArchiveManifest(name = "Тестовый каталог", recipeCount = 1)

        val out = ByteArrayOutputStream()
        CatalogArchiveIO.writeTo(
            out,
            manifest,
            catalog,
            recipes,
            mapOf(
                "photos/r-1.webp" to webpBytes(),
                "photos/cover.webp" to webpBytes()
            )
        )

        val content = CatalogArchiveIO.read(ByteArrayInputStream(out.toByteArray()))
        assertEquals(1, content.recipes.size)
        assertEquals("Омлет", content.recipes.first().name)
        assertEquals("photos/r-1.webp", content.recipes.first().photo)
        assertNotNull(content.photoOf(content.recipes.first()))
        assertEquals(2, content.photos.size)
        assertEquals("photos/cover.webp", content.catalog.cover)
    }
}
