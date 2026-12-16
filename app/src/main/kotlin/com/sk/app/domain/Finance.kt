package com.sk.app.domain

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale

/**
 * Раздел «Финансы»: тип операции единого журнала.
 *
 * Доход и расход — фактические операции, они попадают в статистику.
 * Корректировка меняет баланс, но доходом не считается.
 */
enum class FinanceTransactionType(val key: String, val title: String) {
    INCOME("income", "Доход"),
    EXPENSE("expense", "Расход"),
    ADJUSTMENT("adjustment", "Корректировка");

    companion object {
        fun fromKey(key: String): FinanceTransactionType =
            entries.firstOrNull { it.key == key } ?: INCOME
    }
}

/**
 * Вид источника кошелька: наличные, карта, электронный кошелёк, банк.
 *
 * Вид влияет только на иконку — никаких особенностей в расчётах.
 */
enum class FinanceWalletSourceKind(val key: String, val title: String) {
    CASH("cash", "Наличные"),
    CARD("card", "Карта"),
    ELECTRONIC("electronic", "Электронный кошелёк"),
    BANK("bank", "Банк"),
    OTHER("other", "Другое");

    companion object {
        fun fromKey(key: String): FinanceWalletSourceKind =
            entries.firstOrNull { it.key == key } ?: OTHER
    }
}

/** Происхождение операции — по нему видно, откуда взялась запись. */
enum class FinanceTransactionOrigin(val key: String, val title: String) {
    MANUAL("manual", "Вручную"),
    PAYMENT("payment", "Обязательный платёж"),
    KITCHEN("kitchen", "Список покупок"),
    IMPORT("import", "Импорт");

    companion object {
        fun fromKey(key: String): FinanceTransactionOrigin =
            entries.firstOrNull { it.key == key } ?: MANUAL
    }
}

/** Статус конкретного платежа. */
enum class FinancePaymentStatus(val key: String, val title: String) {
    PENDING("pending", "Ожидает оплаты"),
    PAID("paid", "Оплачен"),
    SKIPPED("skipped", "Пропущен");

    companion object {
        fun fromKey(key: String): FinancePaymentStatus =
            entries.firstOrNull { it.key == key } ?: PENDING
    }
}

/**
 * Периодичность регулярного платежа.
 *
 * ONCE — разовый платёж: из него создаётся ровно один экземпляр.
 */
enum class FinancePaymentPeriod(val key: String, val title: String) {
    WEEKLY("weekly", "Еженедельно"),
    MONTHLY("monthly", "Ежемесячно"),
    YEARLY("yearly", "Ежегодно"),
    ONCE("once", "Разово");

    companion object {
        fun fromKey(key: String): FinancePaymentPeriod =
            entries.firstOrNull { it.key == key } ?: MONTHLY
    }
}

/** Период статистики. */
enum class FinanceStatisticsPeriod(val key: String, val title: String) {
    MONTH("month", "Текущий месяц"),
    PREVIOUS_MONTH("previous_month", "Предыдущий месяц"),
    QUARTER("quarter", "Квартал"),
    HALF_YEAR("half_year", "Полгода"),
    YEAR("year", "Год"),
    ALL("all", "Всё время"),
    CUSTOM("custom", "Произвольный период")
}

/** Сортировка списка операций. */
enum class FinanceSortOrder(val key: String, val title: String) {
    DATE_DESC("date_desc", "Сначала новые"),
    DATE_ASC("date_asc", "Сначала старые"),
    AMOUNT_DESC("amount_desc", "По убыванию суммы"),
    AMOUNT_ASC("amount_asc", "По возрастанию суммы")
}

/**
 * Статус платежа, как его видит пользователь.
 *
 * Хранится только «оплачен» и «пропущен», а остальное выводится из срока
 * оплаты: срок прошёл — платёж просрочен, срок сегодня — платить нужно
 * сегодня.
 */
enum class FinancePaymentDisplayStatus(val title: String) {
    PENDING("Ожидает оплаты"),
    TODAY("Сегодня"),
    OVERDUE("Просрочен"),
    PAID("Оплачен"),
    SKIPPED("Пропущен")
}

/** Режим периода в разделе «Финансы»: месяц или год. */
enum class FinancePeriodMode(val key: String, val title: String) {
    MONTH("month", "Месяц"),
    YEAR("year", "Год")
}

/**
 * Статус обязательного платежа для интерфейса.
 */
object FinancePaymentStatusResolver {

    fun resolve(
        status: String,
        dueDate: Long,
        today: LocalDate = FinancePeriod.today()
    ): FinancePaymentDisplayStatus {
        val stored = FinancePaymentStatus.fromKey(status)
        if (stored == FinancePaymentStatus.PAID) return FinancePaymentDisplayStatus.PAID
        if (stored == FinancePaymentStatus.SKIPPED) return FinancePaymentDisplayStatus.SKIPPED
        val due = FinancePeriod.toLocalDate(dueDate)
        return when {
            due.isBefore(today) -> FinancePaymentDisplayStatus.OVERDUE
            due == today -> FinancePaymentDisplayStatus.TODAY
            else -> FinancePaymentDisplayStatus.PENDING
        }
    }
}

/**
 * Календарные помощники раздела «Финансы».
 *
 * Неделя начинается с понедельника — так же, как в календаре доходов.
 */
object FinancePeriod {

    val zone: ZoneId = ZoneId.systemDefault()

    fun today(): LocalDate = LocalDate.now(zone)

    fun nowMillis(): Long = System.currentTimeMillis()

    fun toMillis(date: LocalDate): Long =
        date.atStartOfDay(zone).toInstant().toEpochMilli()

    fun toMillis(dateTime: LocalDateTime): Long =
        dateTime.atZone(zone).toInstant().toEpochMilli()

    fun toLocalDate(millis: Long): LocalDate =
        Instant.ofEpochMilli(millis).atZone(zone).toLocalDate()

    fun toLocalDateTime(millis: Long): LocalDateTime =
        Instant.ofEpochMilli(millis).atZone(zone).toLocalDateTime()

    fun startOfDay(date: LocalDate): Long = toMillis(date)

    fun startOfMonth(date: LocalDate): Long = toMillis(date.withDayOfMonth(1))

    fun endOfMonth(date: LocalDate): Long =
        toMillis(date.withDayOfMonth(date.lengthOfMonth()).plusDays(1)) - 1

    fun monthStart(month: YearMonth): Long = toMillis(month.atDay(1))

    fun monthEnd(month: YearMonth): Long =
        toMillis(month.atEndOfMonth().plusDays(1)) - 1

    fun yearStart(year: Int): Long = toMillis(LocalDate.of(year, 1, 1))

    fun yearEnd(year: Int): Long = toMillis(LocalDate.of(year, 12, 31).plusDays(1)) - 1

    fun quarterStart(date: LocalDate): Long {
        val firstMonth = ((date.monthValue - 1) / 3) * 3 + 1
        return toMillis(LocalDate.of(date.year, firstMonth, 1))
    }

    fun quarterEnd(date: LocalDate): Long {
        val firstMonth = ((date.monthValue - 1) / 3) * 3 + 1
        val lastMonth = firstMonth + 2
        return toMillis(LocalDate.of(date.year, lastMonth, 1).withDayOfMonth(
            LocalDate.of(date.year, lastMonth, 1).lengthOfMonth()
        ).plusDays(1)) - 1
    }

    fun halfYearStart(date: LocalDate): Long {
        val firstMonth = if (date.monthValue <= 6) 1 else 7
        return toMillis(LocalDate.of(date.year, firstMonth, 1))
    }

    fun halfYearEnd(date: LocalDate): Long {
        val lastMonth = if (date.monthValue <= 6) 6 else 12
        val lastDay = LocalDate.of(date.year, lastMonth, 1).lengthOfMonth()
        return toMillis(LocalDate.of(date.year, lastMonth, lastDay).plusDays(1)) - 1
    }

    /** Границы периода статистики. */
    fun range(period: FinanceStatisticsPeriod, anchor: LocalDate = today()): LongRange {
        return when (period) {
            FinanceStatisticsPeriod.MONTH -> startOfMonth(anchor)..endOfMonth(anchor)
            FinanceStatisticsPeriod.PREVIOUS_MONTH -> {
                val prev = anchor.minusMonths(1)
                startOfMonth(prev)..endOfMonth(prev)
            }
            FinanceStatisticsPeriod.QUARTER -> quarterStart(anchor)..quarterEnd(anchor)
            FinanceStatisticsPeriod.HALF_YEAR -> halfYearStart(anchor)..halfYearEnd(anchor)
            FinanceStatisticsPeriod.YEAR -> yearStart(anchor.year)..yearEnd(anchor.year)
            FinanceStatisticsPeriod.ALL -> Long.MIN_VALUE..Long.MAX_VALUE
            FinanceStatisticsPeriod.CUSTOM -> 0L..Long.MAX_VALUE
        }
    }

    /** Предыдущий период такой же длины — для сравнения показателей. */
    fun previousRange(period: FinanceStatisticsPeriod, anchor: LocalDate = today()): LongRange? =
        when (period) {
            FinanceStatisticsPeriod.MONTH -> range(FinanceStatisticsPeriod.PREVIOUS_MONTH, anchor)
            FinanceStatisticsPeriod.PREVIOUS_MONTH -> {
                val prev = anchor.minusMonths(2)
                startOfMonth(prev)..endOfMonth(prev)
            }
            FinanceStatisticsPeriod.QUARTER -> {
                val prev = anchor.minusMonths(3)
                quarterStart(prev)..quarterEnd(prev)
            }
            FinanceStatisticsPeriod.HALF_YEAR -> {
                val prev = anchor.minusMonths(6)
                halfYearStart(prev)..halfYearEnd(prev)
            }
            FinanceStatisticsPeriod.YEAR -> yearStart(anchor.year - 1)..yearEnd(anchor.year - 1)
            FinanceStatisticsPeriod.ALL -> null
            FinanceStatisticsPeriod.CUSTOM -> null
        }

    /** Название месяца со склонением: «Декабрь 2026». */
    fun monthTitle(month: YearMonth): String {
        val name = month.month.getDisplayName(TextStyle.FULL, Locale("ru"))
        val title = name.replaceFirstChar { it.uppercase(Locale("ru")) }
        return "$title ${month.year}"
    }

    fun monthTitle(date: LocalDate): String = monthTitle(YearMonth.from(date))

    /** «Декабрь 2026» → «дек. 2026» — короткая подпись. */
    fun monthShort(month: YearMonth): String {
        val name = month.month.getDisplayName(TextStyle.SHORT, Locale("ru"))
        return "${name.replaceFirstChar { it.uppercase(Locale("ru")) }} ${month.year}"
    }

    /** «15 декабря 2026» */
    fun dayTitle(date: LocalDate): String {
        val name = date.month.getDisplayName(TextStyle.FULL, Locale("ru"))
        return "${date.dayOfMonth} ${name.replaceFirstChar { it.uppercase(Locale("ru")) }} ${date.year}"
    }

    /** «15 декабря» — без года. */
    fun dayTitleShort(date: LocalDate): String {
        val name = date.month.getDisplayName(TextStyle.FULL, Locale("ru"))
        return "${date.dayOfMonth} ${name.replaceFirstChar { it.uppercase(Locale("ru")) }}"
    }

    /** «11 декабря 2026, 14:05» */
    fun dateTimeTitle(millis: Long): String {
        val dateTime = toLocalDateTime(millis)
        val name = dateTime.month.getDisplayName(TextStyle.FULL, Locale("ru"))
        val month = name.replaceFirstChar { it.uppercase(Locale("ru")) }
        return "${dateTime.dayOfMonth} $month ${dateTime.year}, " +
            String.format(Locale.US, "%02d:%02d", dateTime.hour, dateTime.minute)
    }

    fun transactionTitle(date: Long, createdAt: Long): String {
        if (createdAt <= 0L) return dateShort(date)
        val stamp = toLocalDateTime(createdAt)
        val time = String.format(Locale.US, "%02d:%02d", stamp.hour, stamp.minute)
        return if (stamp.toLocalDate() == toLocalDate(date)) {
            "${dateShort(date)} · $time"
        } else {
            "${dateShort(date)} · внесено ${dateShort(createdAt)} в $time"
        }
    }

    /** Короткая дата: «11.12.2026». */
    fun dateShort(millis: Long): String {
        val date = toLocalDate(millis)
        return String.format(Locale.US, "%02d.%02d.%04d", date.dayOfMonth, date.monthValue, date.year)
    }

    /** Понедельник недели, в которую попала дата. */
    fun startOfWeek(date: LocalDate): LocalDate =
        date.minusDays((date.dayOfWeek.value - 1).toLong())

    /** Повторяемость платежа: сдвиг на месяц с сохранением дня месяца. */
    fun nextMonth(date: LocalDate, dayOfMonth: Int): LocalDate {
        val target = YearMonth.from(date).plusMonths(1)
        val day = dayOfMonth.coerceIn(1, target.lengthOfMonth())
        return target.atDay(day)
    }
}
