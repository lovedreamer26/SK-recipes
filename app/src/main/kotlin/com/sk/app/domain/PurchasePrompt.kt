package com.sk.app.domain

/**
 * Промты помощника ChatGPT по покупкам.
 *
 * Работают по тому же принципу, что и помощники кухни и досуга: API не
 * подключается, приложение готовит текст, пользователь копирует его в
 * ChatGPT и возвращает ответ.
 *
 * Технический промт пользователю не показывается.
 */
object PurchasePrompt {

    /** Сценарий помощи. */
    enum class Scenario(val title: String, val hint: String) {
        BUDGET("Подобрать товар под бюджет", "Что купить и сколько можно потратить"),
        COMPARE("Сравнить сохранённые товары", "Разобрать варианты, которые уже есть в разделе"),
        CHEAPER("Найти более дешёвые альтернативы", "Поиск вариантов дешевле выбранного"),
        WORTH_IT("Оценить целесообразность покупки", "Стоит ли вообще покупать"),
        SPECS("Проанализировать характеристики", "Разбор параметров товара"),
        REQUIREMENTS("Помочь с требованиями", "Что важно в будущей покупке")
    }

    /** Требования пользователя к покупке. */
    data class Requirements(
        val what: String = "",
        val maxBudget: String = "",
        val requiredSpecs: String = "",
        val preferredBrands: String = "",
        val unwantedBrands: String = "",
        val notes: String = ""
    )

    /** Товар, сохранённый в разделе: его данные попадают в промт. */
    data class ItemData(
        val title: String,
        val url: String = "",
        val shop: String = "",
        /** Площадка: Ozon, DNS или Авито. */
        val marketplace: String = "",
        val price: String = "",
        val priceDate: String = "",
        /** Состояние товара: новое или бывшее в употреблении. */
        val condition: String = "",
        /** Гарантия производителя. */
        val warranty: String = "",
        /** Продавец: имя или тип. */
        val seller: String = "",
        val characteristics: Map<String, String> = emptyMap(),
        val comment: String = ""
    )

    /**
     * Сборка промта.
     *
     * @param scenario сценарий.
     * @param requirements требования пользователя.
     * @param items сохранённые карточки — для сценариев сравнения.
     */
    fun build(
        scenario: Scenario,
        requirements: Requirements = Requirements(),
        items: List<ItemData> = emptyList()
    ): String = buildString {
        appendLine(PurchaseJson.MARKER)
        appendLine()
        appendLine("Задача: ${scenario.title}.")
        appendLine()

        appendLine("Требования покупателя:")
        appendLine("- Что необходимо купить: ${requirements.what.ifBlank { "не указано" }}")
        appendLine("- Максимальный бюджет: ${requirements.maxBudget.ifBlank { "не указан" }}")
        appendLine("- Обязательные характеристики: ${requirements.requiredSpecs.ifBlank { "не указаны" }}")
        appendLine("- Предпочтительные бренды: ${requirements.preferredBrands.ifBlank { "не указаны" }}")
        appendLine("- Нежелательные бренды: ${requirements.unwantedBrands.ifBlank { "не указаны" }}")
        appendLine("- Дополнительные пожелания: ${requirements.notes.ifBlank { "нет" }}")
        appendLine()

        if (items.isNotEmpty()) {
            appendLine("Сохранённые в SK карточки:")
            items.forEach { item ->
                appendLine("- ${item.title}")
                if (item.marketplace.isNotBlank()) appendLine("  Площадка: ${item.marketplace}")
                if (item.shop.isNotBlank()) appendLine("  Магазин: ${item.shop}")
                if (item.price.isNotBlank()) {
                    appendLine("  Цена: ${item.price}${if (item.priceDate.isNotBlank()) " (получена ${item.priceDate})" else ""}")
                }
                if (item.condition.isNotBlank()) appendLine("  Состояние: ${item.condition}")
                if (item.warranty.isNotBlank()) appendLine("  Гарантия: ${item.warranty}")
                if (item.seller.isNotBlank()) appendLine("  Продавец: ${item.seller}")
                if (item.url.isNotBlank()) appendLine("  Ссылка: ${item.url}")
                if (item.characteristics.isNotEmpty()) {
                    appendLine("  Характеристики: ${item.characteristics.entries.joinToString(", ") { "${it.key} — ${it.value}" }}")
                }
                if (item.comment.isNotBlank()) appendLine("  Комментарий покупателя: ${item.comment}")
            }
            appendLine()
        }

        appendLine("Ответь по-человечески, без JSON. Для каждого варианта укажи:")
        appendLine("- название товара;")
        appendLine("- преимущества;")
        appendLine("- недостатки;")
        appendLine("- соответствие требованиям;")
        appendLine("- ориентировочную стоимость;")
        appendLine("- причину рекомендации;")
        appendLine("- ссылку на товар, если она точно известна.")
        appendLine()
        appendLine("Не выдумывай ссылки, цены и характеристики: если данных нет, напиши «нет данных».")
        appendLine()
        appendLine(
            "Если понадобится машинный ответ для импорта в SK, скажи об этом отдельно — " +
                "я дам JSON по схеме sk-purchase."
        )
    }

    /**
     * Промт второго этапа: структурированный ответ для импорта в SK.
     *
     * @param titles названия товаров, которые нужно оформить.
     */
    fun buildStructured(titles: List<String>): String = buildString {
        appendLine(PurchaseJson.MARKER)
        appendLine()
        appendLine("Дай структурированный ответ для импорта в SK по схеме sk-purchase.")
        if (titles.isNotEmpty()) {
            appendLine("Товары: ${titles.joinToString(", ")}.")
        }
        appendLine()
        appendLine("Формат ответа — только JSON без пояснений:")
        appendLine(
            "{\"schema_version\": 1, \"items\": [{\"title\": \"…\", \"url\": \"…\", \"shop\": \"…\", " +
                "\"price\": 0, \"currency\": \"RUB\", \"characteristics\": {\"Ключ\": \"Значение\"}, " +
                "\"pros\": [\"…\"], \"cons\": [\"…\"], \"reason\": \"…\"}]}"
        )
        appendLine()
        appendLine("Если товаров несколько — перечисли их все в массиве items.")
        appendLine("Не выдумывай ссылки, цены и характеристики: неизвестные значения оставляй пустыми.")
    }
}
