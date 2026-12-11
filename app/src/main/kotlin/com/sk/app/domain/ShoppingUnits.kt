package com.sk.app.domain

import java.math.BigDecimal
import java.math.RoundingMode

/**
 * Единицы измерения для списка покупок.
 *
 * В списке покупок пользователю предлагается короткий набор привычных
 * единиц — вместо свободного ввода. Коды совпадают с [Units], поэтому старые
 * списки, рецепты и продукты читаются без изменений: единица, которой раньше
 * не было в коротком списке, продолжает показываться как прежде.
 */
object ShoppingUnits {

    /** Единица измерения, выбранная по умолчанию. */
    const val DEFAULT_CODE: String = "pcs"

    /**
     * Единица для быстрого выбора.
     *
     * @param code код из [Units];
     * @param title название для выпадающего списка;
     * @param short подпись в позиции списка («2 шт.»);
     * @param allowsFractional допустимы ли дробные количества.
     */
    data class Quick(
        val code: String,
        val title: String,
        val short: String,
        val allowsFractional: Boolean
    )

    /** Шесть единиц, доступных при добавлении позиции. */
    val QUICK: List<Quick> = listOf(
        Quick("pcs", "Штуки", "шт.", false),
        Quick("pack", "Пачки", "пач.", false),
        Quick("kg", "Килограммы", "кг", true),
        Quick("g", "Граммы", "г", true),
        Quick("l", "Литры", "л", true),
        Quick("ml", "Миллилитры", "мл", true)
    )

    private val byCode: Map<String, Quick> = QUICK.associateBy { it.code }

    fun quick(code: String?): Quick? = code?.trim()?.lowercase()?.let { byCode[it] }

    /** Подпись единицы в позиции списка: «шт.», «кг», а для старых единиц — как прежде. */
    fun title(code: String?): String {
        val normalized = code?.trim()?.lowercase()
        return quick(normalized)?.short ?: Units.title(code)
    }

    /** Название единицы с обозначением для выпадающего списка: «Штуки (шт.)». */
    fun fullTitle(code: String?): String {
        val unit = quick(code) ?: return code.orEmpty()
        return "${unit.title} (${unit.short})"
    }

    /** Допустимы ли дробные количества в этой единице. */
    fun allowsFractional(code: String?): Boolean {
        val unit = quick(code) ?: return true
        return unit.allowsFractional
    }

    /**
     * Разбор количества с проверкой единицы.
     *
     * Для штук и пачек допустимо только целое положительное число, для веса и
     * объёма — дробное.
     */
    fun parseQuantity(text: String, code: String?): BigDecimal? {
        val normalized = text.trim().replace(',', '.')
        if (normalized.isEmpty()) return null
        val value = runCatching { BigDecimal(normalized) }.getOrNull() ?: return null
        if (value.signum() <= 0) return null
        if (!allowsFractional(code) && value.stripTrailingZeros().scale() > 0) return null
        return value.setScale(3, RoundingMode.HALF_UP).stripTrailingZeros()
    }

    /** Прибавление количества к запасу: только внутри одного семейства единиц. */
    fun addStock(current: BigDecimal, currentUnit: String?, add: BigDecimal, addUnit: String?): BigDecimal? {
        if (currentUnit.isNullOrBlank()) return add
        if (currentUnit.equals(addUnit, ignoreCase = true)) return current.add(add)
        val converted = Units.convert(add, addUnit, currentUnit) ?: return null
        return current.add(converted)
    }
}
