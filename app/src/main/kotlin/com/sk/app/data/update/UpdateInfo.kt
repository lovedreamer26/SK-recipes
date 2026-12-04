package com.sk.app.data.update

/**
 * Сведения о published-релизе приложения на GitHub.
 */
data class ReleaseInfo(
    /** Версия без префикса «v»: например, 1.2.0 */
    val version: String,
    /** Метка релиза: например, v1.2.0 */
    val tag: String,
    /** Заголовок релиза */
    val title: String,
    /** Страница релиза на GitHub */
    val pageUrl: String,
    /** Прямая ссылка на APK, если в релизе есть вложение */
    val apkUrl: String?,
    /** Размер APK в байтах, если известен */
    val apkSize: Long?,
    /** Дата публикации в формате ISO-8601 */
    val publishedAt: String
)

/**
 * Разбор и сравнение версий.
 *
 * Правила простые и предсказуемые: версия — это числа через точку,
 * сравнение — по частям, недостающие части считаются нулями.
 * Префикс «v» и суффиксы предварительных выпусков (-beta, +build) не влияют
 * на сравнение.
 */
object AppVersion {

    /** Разбирает версию на части: «v1.2.0-beta» → [1, 2, 0]. */
    fun parse(value: String): List<Int> {
        val core = value.trim()
            .removePrefix("v")
            .removePrefix("V")
            .substringBefore('-')
            .substringBefore('+')
        if (core.isEmpty()) return emptyList()
        val result = mutableListOf<Int>()
        for (part in core.split('.')) {
            val digits = part.takeWhile { it.isDigit() }
            if (digits.isEmpty()) break
            val number = digits.toIntOrNull() ?: break
            result += number
        }
        return result
    }

    /**
     * Новее ли [candidate], чем [current].
     *
     * Если разобрать версию не удалось, обновление не предлагается:
     * лучше промолчать, чем показать неверную версию.
     */
    fun isNewer(candidate: String, current: String): Boolean {
        val left = parse(candidate)
        val right = parse(current)
        if (left.isEmpty() || right.isEmpty()) return false
        val size = maxOf(left.size, right.size)
        for (index in 0 until size) {
            val a = left.getOrElse(index) { 0 }
            val b = right.getOrElse(index) { 0 }
            if (a != b) return a > b
        }
        return false
    }
}
