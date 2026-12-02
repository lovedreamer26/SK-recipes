package com.sk.app.data.backup

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupPayloadTest {

    private val json = Json { prettyPrint = true; ignoreUnknownKeys = true; encodeDefaults = true }

    private val payload = BackupPayload(
        categories = listOf(BackupCategory("Супы", isCustom = false, sortOrder = 1)),
        productCategories = listOf(BackupProductCategory("Овощи", isCustom = false)),
        products = listOf(
            BackupProduct(
                name = "Куриное филе",
                categoryName = "Мясо и птица",
                packQuantity = "1000",
                packUnit = "g",
                packPrice = "400",
                currency = "RUB",
                aliases = listOf("курица грудка")
            )
        ),
        recipes = listOf(
            BackupRecipe(
                name = "Паста с курицей",
                categoryName = "Супы",
                tags = listOf("паста"),
                difficulty = "easy",
                prepTimeMinutes = 10,
                cookTimeMinutes = 25,
                baseServings = 4,
                ingredients = listOf(
                    BackupIngredient(
                        name = "Куриное филе",
                        quantity = "500",
                        unit = "g",
                        productName = "Куриное филе"
                    )
                ),
                steps = listOf(
                    BackupStep(
                        orderIndex = 0,
                        title = "Подготовка",
                        description = "Нарезать",
                        ingredientNames = listOf("Куриное филе"),
                        timers = listOf(BackupTimer("Варка", 600, 0))
                    )
                )
            )
        ),
        shoppingLists = listOf(
            BackupShoppingList(
                name = "На неделю",
                items = listOf(
                    BackupShoppingItem(
                        name = "Куриное филе",
                        productName = "Куриное филе",
                        quantityNeeded = "1200",
                        unit = "g",
                        packQuantity = "1000",
                        packUnit = "g",
                        packPrice = "400"
                    )
                )
            )
        ),
        settings = BackupSettings(currency = "RUB", keepScreenOn = true)
    )

    @Test
    fun `содержимое копии сохраняется без потерь`() {
        val text = json.encodeToString(BackupPayload.serializer(), payload)
        val restored = json.decodeFromString(BackupPayload.serializer(), text)

        assertEquals(1, restored.recipes.size)
        assertEquals("Паста с курицей", restored.recipes[0].name)
        assertEquals(500.toString(), restored.recipes[0].ingredients[0].quantity)
        assertEquals("Куриное филе", restored.recipes[0].ingredients[0].productName)
        assertEquals(600, restored.recipes[0].steps[0].timers[0].durationSeconds)
        assertEquals(1, restored.products.size)
        assertEquals(listOf("курица грудка"), restored.products[0].aliases)
        assertEquals("1200", restored.shoppingLists[0].items[0].quantityNeeded)
        assertEquals("RUB", restored.settings.currency)
    }

    @Test
    fun `манифест содержит версию формата и список файлов`() {
        val manifest = BackupManifest(
            format_version = 1,
            app_version = "1.0.0",
            schema_version = 1,
            created_at = 1700000000000,
            counts = mapOf("recipes" to 1, "products" to 1),
            files = listOf("manifest.json", "data/payload.json")
        )
        val text = json.encodeToString(BackupManifest.serializer(), manifest)
        val restored = json.decodeFromString(BackupManifest.serializer(), text)
        assertEquals(1, restored.format_version)
        assertEquals(1, restored.schema_version)
        assertTrue(restored.files.contains("manifest.json"))
        assertEquals(1, restored.counts["recipes"])
    }

    @Test
    fun `неизвестные поля не ломают разбор`() {
        val text = json.encodeToString(BackupPayload.serializer(), payload)
        val extended = text.replaceFirst("{", "{\"unknown_field\": 42,")
        val restored = json.decodeFromString(BackupPayload.serializer(), extended)
        assertEquals(1, restored.recipes.size)
    }
}
