package com.sk.app.domain

import java.math.BigDecimal
import java.math.RoundingMode

/**
 * Семейство единиц измерения. Преобразования допускаются только внутри одного семейства,
 * поэтому масса никогда не переводится в объём, а «штука» — в «упаковку».
 */
enum class UnitFamily {
    MASS,     // масса, базовая единица — г
    VOLUME,   // объём и кулинарные меры, базовая единица — мл
    PIECE,    // штуки
    PACK,     // упаковки
    BUNCH,    // пучки
    CLOVE,    // зубчики
    TASTE     // «по вкусу» — без автоматической стоимости и без пересчёта
}

data class MeasurementUnit(
    val code: String,
    val title: String,
    val family: UnitFamily,
    /** Множитель к базовой единице семейства. */
    val factorToBase: BigDecimal,
    val isBase: Boolean = false
)

object Units {

    val ALL: List<MeasurementUnit> = listOf(
        MeasurementUnit("mg", "мг", UnitFamily.MASS, BigDecimal("0.001")),
        MeasurementUnit("g", "г", UnitFamily.MASS, BigDecimal("1"), isBase = true),
        MeasurementUnit("kg", "кг", UnitFamily.MASS, BigDecimal("1000")),
        MeasurementUnit("ml", "мл", UnitFamily.VOLUME, BigDecimal("1"), isBase = true),
        MeasurementUnit("l", "л", UnitFamily.VOLUME, BigDecimal("1000")),
        MeasurementUnit("tsp", "ч.л.", UnitFamily.VOLUME, BigDecimal("5")),
        MeasurementUnit("tbsp", "ст.л.", UnitFamily.VOLUME, BigDecimal("15")),
        MeasurementUnit("cup", "стакан", UnitFamily.VOLUME, BigDecimal("200")),
        MeasurementUnit("pinch", "щепотка", UnitFamily.VOLUME, BigDecimal("0.3")),
        MeasurementUnit("pcs", "шт", UnitFamily.PIECE, BigDecimal("1"), isBase = true),
        MeasurementUnit("pack", "уп.", UnitFamily.PACK, BigDecimal("1"), isBase = true),
        MeasurementUnit("bunch", "пучок", UnitFamily.BUNCH, BigDecimal("1"), isBase = true),
        MeasurementUnit("clove", "зубчик", UnitFamily.CLOVE, BigDecimal("1"), isBase = true),
        MeasurementUnit("taste", "по вкусу", UnitFamily.TASTE, BigDecimal("1"))
    )

    /** Единицы, доступные пользователю при выборе в рецепте. */
    val SELECTABLE: List<MeasurementUnit> = ALL.filter { it.family != UnitFamily.TASTE }

    private val byCode: Map<String, MeasurementUnit> = ALL.associateBy { it.code }

    fun byCode(code: String?): MeasurementUnit? =
        code?.trim()?.lowercase()?.let { byCode[it] }

    fun title(code: String?): String = byCode(code)?.title ?: code.orEmpty()

    fun isValid(code: String?): Boolean = byCode(code) != null

    fun factor(unit: MeasurementUnit, overrides: Map<String, BigDecimal>): BigDecimal =
        overrides[unit.code] ?: unit.factorToBase

    /** Есть ли смысл в пересчёте между единицами. */
    fun compatible(fromCode: String?, toCode: String?): Boolean {
        val from = byCode(fromCode) ?: return false
        val to = byCode(toCode) ?: return false
        if (from.family == UnitFamily.TASTE || to.family == UnitFamily.TASTE) return false
        return from.family == to.family
    }

    /**
     * Пересчёт количества между совместимыми единицами.
     * Возвращает null, если единицы несовместимы (например, г → мл).
     */
    fun convert(
        quantity: BigDecimal,
        fromCode: String?,
        toCode: String?,
        overrides: Map<String, BigDecimal> = emptyMap()
    ): BigDecimal? {
        val from = byCode(fromCode) ?: return null
        val to = byCode(toCode) ?: return null
        if (!compatible(from.code, to.code)) return null
        val f = factor(from, overrides)
        val t = factor(to, overrides)
        if (t.signum() == 0) return null
        return quantity.multiply(f).divide(t, 6, RoundingMode.HALF_UP).stripTrailingZeros()
    }

    /** Базовая единица семейства — в неё удобно приводить суммы для объединения позиций. */
    fun baseUnitOf(family: UnitFamily): String = when (family) {
        UnitFamily.MASS -> "g"
        UnitFamily.VOLUME -> "ml"
        UnitFamily.PIECE -> "pcs"
        UnitFamily.PACK -> "pack"
        UnitFamily.BUNCH -> "bunch"
        UnitFamily.CLOVE -> "clove"
        UnitFamily.TASTE -> "taste"
    }
}
