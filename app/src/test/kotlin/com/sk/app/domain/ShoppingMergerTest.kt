package com.sk.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal

class ShoppingMergerTest {

    /** Сценарий 21: одинаковые продукты из двух рецептов объединяются. */
    @Test
    fun `одинаковые продукты объединяются`() {
        val existing = listOf(
            MergeItem(productId = 1, name = "Куриное филе", quantity = BigDecimal("500"), unit = "g"),
            MergeItem(productId = 2, name = "Лук", quantity = BigDecimal("200"), unit = "g")
        )
        val incoming = listOf(
            MergeItem(productId = 1, name = "Куриное филе", quantity = BigDecimal("700"), unit = "g"),
            MergeItem(productId = 2, name = "Лук", quantity = BigDecimal("300"), unit = "g")
        )
        val merged = ShoppingMerger.merge(existing, incoming)
        assertEquals(2, merged.size)
        assertEquals(0, merged[0].quantity.compareTo(BigDecimal("1200")))
        assertEquals(0, merged[1].quantity.compareTo(BigDecimal("500")))
    }

    @Test
    fun `количество переводится в единицу существующей позиции`() {
        val existing = listOf(MergeItem(productId = 1, name = "Рис", quantity = BigDecimal("1"), unit = "kg"))
        val incoming = listOf(MergeItem(productId = 1, name = "Рис", quantity = BigDecimal("500"), unit = "g"))
        val merged = ShoppingMerger.merge(existing, incoming)
        assertEquals(1, merged.size)
        assertEquals(0, merged[0].quantity.compareTo(BigDecimal("1.5")))
    }

    @Test
    fun `несовместимые единицы не объединяются`() {
        val existing = listOf(MergeItem(productId = 1, name = "Вода", quantity = BigDecimal("500"), unit = "ml"))
        val incoming = listOf(MergeItem(productId = 1, name = "Вода", quantity = BigDecimal("200"), unit = "g"))
        val merged = ShoppingMerger.merge(existing, incoming)
        assertEquals(2, merged.size)
    }

    @Test
    fun `позиции без продукта объединяются по названию`() {
        val existing = listOf(MergeItem(productId = null, name = "Соль", quantity = BigDecimal("5"), unit = "g"))
        val incoming = listOf(MergeItem(productId = null, name = "  соль ", quantity = BigDecimal("3"), unit = "g"))
        val merged = ShoppingMerger.merge(existing, incoming)
        assertEquals(1, merged.size)
        assertEquals(0, merged[0].quantity.compareTo(BigDecimal("8")))
    }

    @Test
    fun `разные продукты не объединяются`() {
        val existing = listOf(MergeItem(productId = 1, name = "Сахар", quantity = BigDecimal("100"), unit = "g"))
        val incoming = listOf(MergeItem(productId = 2, name = "Соль", quantity = BigDecimal("100"), unit = "g"))
        val merged = ShoppingMerger.merge(existing, incoming)
        assertEquals(2, merged.size)
    }

    @Test
    fun `имеющееся дома уменьшает необходимое к покупке`() {
        assertEquals(0, ShoppingMerger.toBuy(BigDecimal("1200"), BigDecimal("300")).compareTo(BigDecimal("900")))
        assertEquals(0, ShoppingMerger.toBuy(BigDecimal("100"), BigDecimal("300")).compareTo(BigDecimal.ZERO))
    }
}

class ProductMatcherTest {

    private fun product(id: Long, name: String, aliases: List<String> = emptyList()) =
        ProductCandidate(id = id, name = name, packUnit = "g", aliases = aliases, hasPrice = true)

    @Test
    fun `регистр и пробелы не влияют на сопоставление`() {
        val result = ProductMatcher.match("  КУРИНОЕ  филе ", listOf(product(1, "Куриное филе")))
        assertTrue(result is MatchResult.Single)
    }

    @Test
    fun `разница е и ё не влияет на сопоставление`() {
        val result = ProductMatcher.match("свекла", listOf(product(1, "Свёкла")))
        assertTrue(result is MatchResult.Single)
    }

    @Test
    fun `альтернативное название используется для сопоставления`() {
        val result = ProductMatcher.match("курица грудка", listOf(product(1, "Куриное филе", listOf("курица грудка"))))
        assertTrue(result is MatchResult.Single)
    }

    @Test
    fun `несколько совпадений требуют выбора`() {
        val result = ProductMatcher.match("молоко 3", listOf(product(1, "Молоко"), product(2, "Молоко 3,2%")))
        assertTrue(result is MatchResult.Multiple)
    }

    @Test
    fun `отсутствие совпадений возвращает none`() {
        val result = ProductMatcher.match("драконий фрукт", listOf(product(1, "Молоко")))
        assertTrue(result is MatchResult.None)
    }

    @Test
    fun `нормализация убирает пунктуацию`() {
        assertEquals("куриное филе", ProductMatcher.normalize("Куриное, филе!"))
    }
}

class TimerMathTest {

    private fun running(endsAt: Long, remaining: Int = 600) = TimerSnapshot(
        totalSeconds = 600,
        remainingSeconds = remaining,
        endsAt = endsAt,
        state = TimerSnapshot.RUNNING
    )

    @Test
    fun `остаток считается по абсолютному времени окончания`() {
        val now = 1_000_000L
        val timer = running(now + 300_000L)
        assertEquals(300, TimerMath.remainingSeconds(timer, now))
        assertEquals(300_000L, TimerMath.remainingMillis(timer, now))
    }

    @Test
    fun `после перезапуска процесса остаток восстанавливается`() {
        val now = 5_000_000L
        val timer = running(now + 60_000L)
        val later = now + 20_000L
        assertEquals(40, TimerMath.remainingSeconds(timer, later))
    }

    @Test
    fun `пауза фиксирует остаток`() {
        val now = 1_000_000L
        val timer = running(now + 120_000L)
        val paused = TimerMath.paused(timer, now)
        assertEquals(TimerSnapshot.PAUSED, paused.state)
        assertEquals(120, paused.remainingSeconds)
        assertEquals(null, paused.endsAt)
        assertEquals(120, TimerMath.remainingSeconds(paused, now + 60_000L))
    }

    @Test
    fun `возобновление пересчитывает время окончания`() {
        val now = 1_000_000L
        val timer = TimerSnapshot(600, 90, null, TimerSnapshot.PAUSED)
        val resumed = TimerMath.resumed(timer, now)
        assertEquals(now + 90_000L, resumed.endsAt)
        assertEquals(90, TimerMath.remainingSeconds(resumed, now))
    }

    @Test
    fun `добавление времени увеличивает остаток`() {
        val now = 1_000_000L
        val timer = running(now + 60_000L)
        val updated = TimerMath.withAddedTime(timer, 30, now)
        assertEquals(90, TimerMath.remainingSeconds(updated, now))
    }

    @Test
    fun `таймер считается завершённым после срабатывания`() {
        val now = 1_000_000L
        val timer = running(now - 1L)
        assertTrue(TimerMath.isDue(timer.endsAt, now))
        val finished = TimerMath.finished(timer)
        assertEquals(TimerSnapshot.FINISHED, finished.state)
        assertEquals(0, finished.remainingSeconds)
    }
}
