package com.sk.app.domain

import java.util.Locale

/** Продукт-кандидат для привязки ингредиента. */
data class ProductCandidate(
    val id: Long,
    val name: String,
    val packUnit: String,
    val aliases: List<String> = emptyList(),
    val hasPrice: Boolean = false
)

/** Результат подбора продукта для ингредиента. */
sealed interface MatchResult {
    /** Единственное совпадение — можно предложить привязку автоматически. */
    data class Single(val product: ProductCandidate) : MatchResult

    /** Несколько совпадений — нужен выбор пользователя. */
    data class Multiple(val products: List<ProductCandidate>) : MatchResult

    /** Совпадений нет — можно предложить создать продукт. */
    data object None : MatchResult
}

object ProductMatcher {

    /** Нормализация: регистр, «ё»/«е», лишние пробелы и пунктуация. */
    fun normalize(text: String): String = text
        .lowercase(Locale.ROOT)
        .replace('ё', 'е')
        .replace('Ё', 'Е')
        .replace("[^\\p{L}\\p{Nd}]".toRegex(), " ")
        .split(' ')
        .filter { it.isNotBlank() }
        .joinToString(" ")

    private fun tokens(text: String): Set<String> =
        normalize(text).split(' ').filter { it.length > 2 }.toSet()

    private fun similarity(a: String, b: String): Int {
        val na = normalize(a)
        val nb = normalize(b)
        if (na.isEmpty() || nb.isEmpty()) return 0
        if (na == nb) return 100
        val ta = tokens(a)
        val tb = tokens(b)
        if (ta.isEmpty() || tb.isEmpty()) return 0
        val overlap = ta.intersect(tb).size
        if (overlap == 0) return 0
        val union = ta.union(tb).size
        var score = (overlap * 100) / union
        // Совпадение по основе слова (стебель/основание) — грубое, но полезное правило.
        val stemOverlap = ta.count { t -> tb.any { it.startsWith(t) || t.startsWith(it) } }
        if (stemOverlap > 0 && stemOverlap >= ta.size) score = maxOf(score, 70)
        return score
    }

    /**
     * Подбор продукта для ингредиента.
     * Сначала точное совпадение (название или альтернативное название),
     * затем — нечёткое совпадение по токенам.
     */
    fun match(ingredientName: String, products: List<ProductCandidate>): MatchResult {
        if (products.isEmpty()) return MatchResult.None
        val norm = normalize(ingredientName)
        if (norm.isBlank()) return MatchResult.None

        val exact = products.filter { candidate ->
            normalize(candidate.name) == norm || candidate.aliases.any { normalize(it) == norm }
        }
        if (exact.size == 1) return MatchResult.Single(exact.first())
        if (exact.size > 1) return MatchResult.Multiple(exact)

        val scored = products
            .map { it to similarity(ingredientName, it.name) }
            .filter { it.second >= 70 }
            .sortedByDescending { it.second }
            .map { it.first }
        if (scored.isEmpty()) {
            val aliasScored = products
                .map { candidate ->
                    val best = candidate.aliases.maxOfOrNull { similarity(ingredientName, it) } ?: 0
                    candidate to best
                }
                .filter { it.second >= 80 }
                .sortedByDescending { it.second }
                .map { it.first }
            return if (aliasScored.isEmpty()) MatchResult.None else MatchResult.Multiple(aliasScored)
        }
        if (scored.size == 1) return MatchResult.Single(scored.first())
        // Несколько близких продуктов — показываем варианты, но сортируем по убыванию совпадения.
        return MatchResult.Multiple(scored)
    }
}
