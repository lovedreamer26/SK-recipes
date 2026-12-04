package com.sk.app.data.share

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * Формат обмена между пользователями: кодирование, разбор и защита
 * от чужих сообщений.
 *
 * Код не зависит от Android — проверяется обычным модульным тестом.
 */
class ShareCodecTest {

    private fun shoppingPacket() = SharePacket(
        kind = ShareFormat.KIND_SHOPPING,
        title = "Пятница",
        createdAt = 1_700_000_000_000,
        shopping = ShareShopping(
            name = "Пятница",
            items = listOf(
                ShareItem(
                    name = "Молоко",
                    quantity = "2",
                    unit = "l",
                    note = "сверху",
                    atHome = "0.5",
                    bought = false,
                    packQuantity = "1",
                    packUnit = "l",
                    packPrice = "89.90"
                ),
                ShareItem(
                    name = "Хлеб",
                    quantity = "1",
                    unit = "pcs",
                    bought = true,
                    actualPrice = "45"
                )
            ),
            recipes = listOf(ShareShoppingRecipe(name = "Борщ", servings = 4))
        )
    )

    private fun recipePacket() = SharePacket(
        kind = ShareFormat.KIND_RECIPE,
        title = "Борщ постный",
        createdAt = 1_700_000_000_000,
        recipes = listOf(
            ShareRecipe(
                name = "Борщ постный",
                description = "Классический борщ",
                category = "Супы",
                servings = 4,
                prepMinutes = 20,
                cookMinutes = 60,
                difficulty = "easy",
                tags = listOf("постный"),
                tips = listOf("Свекла должна быть тёмной"),
                ingredients = listOf(
                    ShareIngredient(name = "Свёкла", quantity = "400", unit = "g"),
                    ShareIngredient(name = "Соль", quantity = "0", unit = "taste", toTaste = true)
                ),
                steps = listOf(
                    ShareStep(
                        title = "Отварить свёклу",
                        description = "Варить 40 минут",
                        seconds = 2400,
                        ingredients = listOf(0),
                        timers = listOf(ShareTimer(name = "Варка", seconds = 2400))
                    )
                )
            )
        )
    )

    private fun pricesPacket() = SharePacket(
        kind = ShareFormat.KIND_PRICES,
        title = "Цены на продукты",
        prices = listOf(
            SharePrice(
                name = "Молоко",
                store = "Пятёрочка",
                packQuantity = "1",
                packUnit = "l",
                packPrice = "89.90",
                currency = "RUB"
            )
        )
    )

    // ------------------------------------------------------------- кодирование

    @Test
    fun `список покупок кодируется и разбирается без потерь`() {
        val original = shoppingPacket()
        val decoded = ShareCodec.decodeOrThrow(ShareCodec.encode(original))

        assertEquals(ShareFormat.KIND_SHOPPING, decoded.kind)
        assertEquals("Пятница", decoded.shopping?.name)
        assertEquals(2, decoded.shopping?.items?.size)
        val milk = decoded.shopping!!.items.first()
        assertEquals("Молоко", milk.name)
        assertEquals("2", milk.quantity)
        assertEquals("l", milk.unit)
        assertEquals("сверху", milk.note)
        assertEquals("0.5", milk.atHome)
        assertEquals("89.90", milk.packPrice)
        assertEquals("Борщ", decoded.shopping?.recipes?.first()?.name)
        assertEquals(4, decoded.shopping?.recipes?.first()?.servings)
    }

    @Test
    fun `рецепт кодируется и разбирается без потерь`() {
        val decoded = ShareCodec.decodeOrThrow(ShareCodec.encode(recipePacket()))

        assertEquals(ShareFormat.KIND_RECIPE, decoded.kind)
        val recipe = decoded.recipes.first()
        assertEquals("Борщ постный", recipe.name)
        assertEquals("Супы", recipe.category)
        assertEquals(4, recipe.servings)
        assertEquals(80, recipe.prepMinutes + recipe.cookMinutes)
        assertEquals(2, recipe.ingredients.size)
        assertTrue(recipe.ingredients[1].toTaste)
        assertEquals(1, recipe.steps.size)
        assertEquals(listOf(0), recipe.steps.first().ingredients)
        assertEquals(2400, recipe.steps.first().timers.first().seconds)
    }

    @Test
    fun `цены кодируются и разбираются без потерь`() {
        val decoded = ShareCodec.decodeOrThrow(ShareCodec.encode(pricesPacket()))

        assertEquals(ShareFormat.KIND_PRICES, decoded.kind)
        assertEquals(1, decoded.prices.size)
        assertEquals("Молоко", decoded.prices.first().name)
        assertEquals("Пятёрочка", decoded.prices.first().store)
        assertEquals("89.90", decoded.prices.first().packPrice)
    }

    @Test
    fun `сообщение читается вместе с человекочитаемой частью`() {
        val message = ShareMessage.render(shoppingPacket())
        val decoded = ShareCodec.decodeOrThrow(message)

        assertEquals("Пятница", decoded.shopping?.name)
        assertTrue(message.contains("Список покупок"))
        assertTrue(message.contains("Молоко"))
        assertTrue(message.contains(ShareFormat.MARKER))
    }

    @Test
    fun `перенесённое сообщение разбирается несмотря на переносы строк`() {
        val encoded = ShareCodec.encode(recipePacket())
        val wrapped = encoded.chunked(40).joinToString("\n")
        val decoded = ShareCodec.decodeOrThrow("переписка\n\n$wrapped\n\nспасибо!")

        assertEquals("Борщ постный", decoded.recipes.first().name)
    }

    // --------------------------------------------------------------- разбор

    @Test
    fun `чужой текст не разбирается`() {
        assertNull(ShareCodec.decode("Просто сообщение в мессенджере"))
        try {
            ShareCodec.decodeOrThrow("Просто сообщение в мессенджере")
            fail("Ожидалась ошибка разбора")
        } catch (e: ShareFormatException) {
            assertTrue(e.message!!.contains("SK Recipes"))
        }
    }

    @Test
    fun `пустое сообщение не разбирается`() {
        assertNull(ShareCodec.decode(""))
        assertNull(ShareCodec.decode("   "))
    }

    @Test
    fun `повреждённый код не разбирается`() {
        try {
            ShareCodec.decodeOrThrow("${ShareFormat.MARKER}\nне-код-в-базе64-совсем")
            fail("Ожидалась ошибка разбора")
        } catch (e: ShareFormatException) {
            assertTrue(e.message!!.contains("нет данных"))
        }
    }

    @Test
    fun `текст после кода не мешает разбору`() {
        val encoded = ShareCodec.encode(recipePacket())
        val decoded = ShareCodec.decodeOrThrow("$encoded\nСпасибо, потом попробую!")

        assertEquals("Борщ постный", decoded.recipes.first().name)
    }

    @Test
    fun `латинский хвост после кода не мешает разбору`() {
        val encoded = ShareCodec.encode(recipePacket())
        val decoded = ShareCodec.decodeOrThrow("${encoded}Thanks")

        assertEquals("Борщ постный", decoded.recipes.first().name)
    }

    @Test
    fun `формат новее приложения отклоняется`() {
        val json = """{"format":"sk-share","version":${ShareFormat.VERSION + 1},"kind":"shopping"}"""
        val encoded = "${ShareFormat.MARKER}\n" + java.util.Base64.getEncoder()
            .encodeToString(json.toByteArray(Charsets.UTF_8))
        try {
            ShareCodec.decodeOrThrow(encoded)
            fail("Ожидалась ошибка версии")
        } catch (e: ShareFormatException) {
            assertTrue(e.message!!.contains("новой версией"))
        }
    }

    @Test
    fun `чужой формат отклоняется`() {
        val json = """{"format":"something-else","version":1,"kind":"shopping"}"""
        val encoded = "${ShareFormat.MARKER}\n" + java.util.Base64.getEncoder()
            .encodeToString(json.toByteArray(Charsets.UTF_8))
        try {
            ShareCodec.decodeOrThrow(encoded)
            fail("Ожидалась ошибка формата")
        } catch (e: ShareFormatException) {
            assertTrue(e.message!!.contains("не сообщение SK Recipes"))
        }
    }

    // ------------------------------------------------------------- количества

    @Test
    fun `количество читается как точное десятичное число`() {
        assertEquals("0.5", ShareCodec.parseQuantity("0.5")?.toPlainString())
        assertEquals("1.5", ShareCodec.parseQuantity("1,5")?.toPlainString())
        assertEquals("100", ShareCodec.parseQuantity("100")?.toPlainString())
        assertNull(ShareCodec.parseQuantity("много"))
        assertNull(ShareCodec.parseQuantity(null))
        assertNull(ShareCodec.parseQuantity(""))
    }

    @Test
    fun `количество записывается без потери точности`() {
        assertEquals("0.10", ShareCodec.formatQuantity(java.math.BigDecimal("0.10")))
        assertEquals("12345678901234567890.5", ShareCodec.formatQuantity(java.math.BigDecimal("12345678901234567890.5")))
    }

    // -------------------------------------------------------------- предпросмотр

    @Test
    fun `предпросмотр списка показывает позиции и расходы`() {
        val preview = ShareMessage.preview(shoppingPacket())
        assertTrue(preview.contains("Список покупок «Пятница»"))
        assertTrue(preview.contains("[ ] Молоко"))
        assertTrue(preview.contains("[x] Хлеб"))
        assertTrue(preview.contains("Из рецептов: Борщ"))
    }

    @Test
    fun `предпросмотр рецепта показывает состав и шаги`() {
        val preview = ShareMessage.preview(recipePacket())
        assertTrue(preview.contains("Рецепт «Борщ постный»"))
        assertTrue(preview.contains("Ингредиенты:"))
        assertTrue(preview.contains("Свёкла"))
        assertTrue(preview.contains("по вкусу"))
        assertTrue(preview.contains("Шаги:"))
        assertTrue(preview.contains("Отварить свёклу"))
    }

    @Test
    fun `предпросмотр цен показывает цену и магазин`() {
        val preview = ShareMessage.preview(pricesPacket())
        assertTrue(preview.contains("Цены на продукты (1)"))
        assertTrue(preview.contains("Молоко"))
        assertTrue(preview.contains("Пятёрочка"))
    }

    @Test
    fun `краткое описание определяет тип содержимого`() {
        assertTrue(ShareMessage.summary(shoppingPacket()).contains("Список покупок"))
        assertTrue(ShareMessage.summary(recipePacket()).contains("Борщ постный"))
        assertTrue(ShareMessage.summary(pricesPacket()).contains("Цены на продукты"))
    }

    @Test
    fun `фотография рецепта переносится в сообщении`() {
        val packet = recipePacket().copy(
            recipes = listOf(recipePacket().recipes.first().copy(photo = "aGVsbG8="))
        )
        val decoded = ShareCodec.decodeOrThrow(ShareCodec.encode(packet))
        assertEquals("aGVsbG8=", decoded.recipes.first().photo)
        assertNotNull(decoded.recipes.first().photo)
    }
}
