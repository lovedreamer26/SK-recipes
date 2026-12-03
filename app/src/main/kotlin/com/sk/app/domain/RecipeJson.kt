package com.sk.app.domain

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive

/**
 * Безопасная подготовка ответа ChatGPT к разбору.
 *
 * Модель часто присылает почти правильный JSON с типичными техническими дефектами:
 * лишнее экранирование структурных символов, экранирование всего документа,
 * типографские кавычки, висячие запятые, двойную сериализацию. Все исправления
 * выполняются в контексте разбора: корректный JSON не меняется ни на символ,
 * а законные escape-последовательности и содержимое инструкций не страдают.
 */
object RecipeJson {

    /** Строгий разбор без послаблений — так проверяется настоящий JSON. */
    private val strictJson = Json { isLenient = false; ignoreUnknownKeys = true }

    /**
     * Символы, перед которыми обратный слеш в JSON недопустим.
     * Вне строки слеш перед кавычкой тоже лишний: кавычка открывает строку.
     */
    private const val STRUCTURAL = "[]{},:;\""

    /** Последовательности, разрешённые внутри строки JSON. */
    private const val LEGAL_ESCAPES = "\"\\/bfnrt"

    /** Типографские кавычки, которые модели ставят вместо обычных. */
    private const val OPENING_QUOTES = "«“„‘"

    private const val CLOSING_QUOTES = "»”’"

    /** Допустимые символы Unicode-escape последовательности. */
    private const val HEX_DIGITS = "0123456789abcdefABCDEF"

    /** Результат нормализации: текст и список сделанных исправлений. */
    data class Repair(val text: String, val notes: List<String>) {
        val changed: Boolean get() = notes.isNotEmpty()
    }

    /** Убирает BOM и лишние пробелы по краям. */
    fun clean(text: String): String = text.removePrefix("\uFEFF").trim()

    /** Разбор без послаблений: элемент и текст ошибки. */
    fun tryParse(text: String): Pair<JsonElement?, String?> = try {
        strictJson.parseToJsonElement(text) to null
    } catch (e: Exception) {
        null to (e.message ?: "не удалось разобрать структуру")
    }

    /** Разбор без послаблений; при ошибке возвращается null. */
    fun parseOrNull(text: String): JsonElement? = tryParse(text).first

    /** JSON внутри блока кода ``` … ```. */
    fun fencedBlock(text: String): String? {
        val match = Regex("```[ \\t]*(?:json|JSON)?[ \\t]*\\r?\\n?(.*?)```", RegexOption.DOT_MATCHES_ALL)
            .find(text)
        return match?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotEmpty() }
    }

    /**
     * Распаковывает ответ, пришедший строкой: "{...}".
     * Возвращает null, если двойной сериализации нет.
     */
    fun unwrapSerialized(text: String): String? {
        val trimmed = text.trim()
        if (trimmed.length < 2) return null
        if (!trimmed.startsWith("\"") || !trimmed.endsWith("\"")) return null
        val decoded = parseOrNull(trimmed) as? JsonPrimitive ?: return null
        if (!decoded.isString) return null
        val inner = decoded.content.trim()
        return inner.takeIf { it.startsWith("{") && it.endsWith("}") }
    }

    /**
     * Все сбалансированные JSON-объекты в тексте.
     * Границы ищутся с учётом вложенности объектов и массивов, строк
     * и экранированных кавычек — простое «от первой скобки до последней» не работает.
     */
    fun candidates(text: String): List<String> {
        val result = mutableListOf<String>()
        var index = text.indexOf('{')
        while (index >= 0) {
            val end = matchBrace(text, index)
            if (end > index) {
                val candidate = text.substring(index, end + 1)
                if (candidate !in result) result += candidate
            }
            index = text.indexOf('{', index + 1)
        }
        return result
    }

    /** Граница соответствующей фигурной скобки с учётом строк и escape-последовательностей. */
    private fun matchBrace(text: String, start: Int): Int {
        var depth = 0
        var inString = false
        var i = start
        while (i < text.length) {
            val c = text[i]
            when {
                inString && c == '\\' -> i++
                inString && c == '"' -> inString = false
                !inString && c == '"' -> inString = true
                !inString && c == '{' -> depth++
                !inString && c == '}' -> {
                    depth--
                    if (depth == 0) return i
                }
            }
            i++
        }
        return -1
    }

    /**
     * Ограниченная нормализация распространённых дефектов ответа.
     * Возвращает исправленный текст и описание того, что изменено.
     */
    fun normalize(text: String): Repair {
        val notes = mutableListOf<String>()
        var result = text
        if (looksEscaped(text)) {
            // Весь документ экранирован как строковое значение — распаковываем его.
            result = decodeEscapedDocument(text)
            notes += "Ответ был экранирован целиком — восстановлен автоматически."
        }
        result = fixEscapes(result, notes)
        result = fixQuotes(result, notes)
        result = fixTrailingCommas(result, notes)
        return Repair(result, notes)
    }

    /**
     * Признак того, что документ экранирован целиком.
     * Признак один: первая кавычка в тексте идёт за обратным слешем.
     * Обычный JSON начинается с кавычки без слеша — такой документ не трогаем.
     */
    fun looksEscaped(text: String): Boolean {
        val quote = text.indexOf('"')
        if (quote <= 0) return false
        return text[quote - 1] == '\\'
    }

    /**
     * Распаковка документа, экранированного целиком.
     * Слеши раскрываются по правилам строковых escape-последовательностей:
     * «\\» → «\», «\"» → «"», «\uXXXX» сохраняется.
     */    private fun decodeEscapedDocument(text: String): String {
        val out = StringBuilder(text.length)
        var i = 0
        while (i < text.length) {
            val c = text[i]
            if (c != '\\') {
                out.append(c)
                i++
                continue
            }
            val next = text.getOrNull(i + 1)
            if (next == null) {
                out.append(c)
                i++
                continue
            }
            when (next) {
                '"', '\\', '/' -> {
                    out.append(next)
                    i += 2
                }

                'n' -> {
                    out.append('\n')
                    i += 2
                }

                'r' -> {
                    out.append('\r')
                    i += 2
                }

                't' -> {
                    out.append('\t')
                    i += 2
                }

                'b' -> {
                    out.append('\b')
                    i += 2
                }

                'f' -> {
                    // В Kotlin нет литерала для перевода строки формы — используем код символа.
                    out.append('\u000C')
                    i += 2
                }

                'u' -> {
                    val hex = text.substring(i + 2, minOf(i + 6, text.length))
                    if (hex.length == 4 && hex.all { it in HEX_DIGITS }) {
                        out.append(c).append(next).append(hex)
                        i += 6
                    } else {
                        out.append(next)
                        i += 2
                    }
                }

                else -> {
                    out.append(next)
                    i += 2
                }
            }
        }
        return out.toString()
    }

    /**
     * Убирает недопустимые обратные слеши.
     *
     * Законные escape-последовательности (\" \\ \/ \b \f \n \r \t \uXXXX) сохраняются.
     * Ошибочный слеш перед структурным символом — артефакт экранирования — удаляется.
     * Ошибочный слеш перед обычным символом сохраняется как обычный текст:
     * содержимое инструкций приготовления не должно теряться.
     * Сырые переносы строк внутри строкового значения заменяются на \n.
     */
    private fun fixEscapes(text: String, notes: MutableList<String>): String {
        val out = StringBuilder(text.length)
        var inString = false
        var fixed = 0
        var kept = 0
        var rawBreaks = 0
        var i = 0
        while (i < text.length) {
            val c = text[i]
            if (!inString) {
                if (c == '\\') {
                    val next = text.getOrNull(i + 1)
                    if (next != null) {
                        // Вне строки слеш не имеет смысла и только мешает разбору.
                        fixed++
                        i++
                        continue
                    }
                }
                if (c == '"') inString = true
                out.append(c)
                i++
                continue
            }
            if (c == '\\') {
                val next = text.getOrNull(i + 1)
                if (next == null) {
                    out.append(c)
                    i++
                    continue
                }
                if (next in LEGAL_ESCAPES) {
                    out.append(c).append(next)
                    i += 2
                    continue
                }
                if (next == 'u') {
                    val hex = text.substring(i + 2, minOf(i + 6, text.length))
                    if (hex.length == 4 && hex.all { it in HEX_DIGITS }) {
                        out.append(c).append(next).append(hex)
                        i += 6
                        continue
                    }
                }
                if (next in STRUCTURAL) {
                    // Лишний слеш перед структурным символом — артефакт экранирования.
                    fixed++
                    out.append(next)
                    i += 2
                    continue
                }
                // Слеш перед обычным символом: сохраняем его как текст.
                kept++
                out.append('\\').append('\\').append(next)
                i += 2
                continue
            }
            if (c == '"') {
                inString = false
                out.append(c)
                i++
                continue
            }
            // Сырой перенос внутри строки допустим только как escape-последовательность.
            if (c == '\n' || c == '\r' || c == '\t') {
                rawBreaks++
                out.append('\\').append(
                    when (c) {
                        '\n' -> 'n'
                        '\r' -> 'r'
                        else -> 't'
                    }
                )
                i++
                continue
            }
            out.append(c)
            i++
        }
        if (fixed > 0) notes += "Убрано лишнее экранирование символов: $fixed."
        if (kept > 0) notes += "Ошибочные обратные слеши сохранены как обычный текст: $kept."
        if (rawBreaks > 0) {
            notes += "Сырые переносы в строках заменены на escape-последовательности: $rawBreaks."
        }
        return out.toString()
    }

    /**
     * Заменяет типографские кавычки-разделители на обычные двойные.
     * Кавычки внутри обычной строки («Мама» в описании) остаются нетронутыми:
     * заменяются только те, что стоят вне строки или закрывают строку,
     * открытую типографской кавычкой.
     */
    private fun fixQuotes(text: String, notes: MutableList<String>): String {
        val out = StringBuilder(text.length)
        var inString = false
        var typographic = false
        var replaced = 0
        var i = 0
        while (i < text.length) {
            val c = text[i]
            if (!inString) {
                if (c in OPENING_QUOTES) {
                    out.append('"')
                    replaced++
                    inString = true
                    typographic = true
                    i++
                    continue
                }
                if (c in CLOSING_QUOTES) {
                    out.append('"')
                    replaced++
                    i++
                    continue
                }
                if (c == '"') {
                    inString = true
                    typographic = false
                }
                out.append(c)
                i++
                continue
            }
            if (typographic && c in CLOSING_QUOTES) {
                out.append('"')
                replaced++
                inString = false
                typographic = false
                i++
                continue
            }
            if (c == '"') {
                inString = false
                typographic = false
            }
            out.append(c)
            i++
        }
        if (replaced > 0) notes += "Типографские кавычки заменены на обычные: $replaced."
        return out.toString()
    }

    /** Убирает висячие запятые перед закрывающей скобкой. */
    private fun fixTrailingCommas(text: String, notes: MutableList<String>): String {
        val out = StringBuilder(text.length)
        var inString = false
        var removed = 0
        var i = 0
        while (i < text.length) {
            val c = text[i]
            if (inString) {
                if (c == '\\') {
                    out.append(c)
                    text.getOrNull(i + 1)?.let { out.append(it) }
                    i += 2
                    continue
                }
                if (c == '"') inString = false
                out.append(c)
                i++
                continue
            }
            if (c == '"') {
                inString = true
                out.append(c)
                i++
                continue
            }
            if (c == ',') {
                var j = i + 1
                while (j < text.length && text[j].isWhitespace()) j++
                val next = text.getOrNull(j)
                if (next == '}' || next == ']') {
                    removed++
                    i++
                    continue
                }
            }
            out.append(c)
            i++
        }
        if (removed > 0) notes += "Убраны висячие запятые: $removed."
        return out.toString()
    }
}
