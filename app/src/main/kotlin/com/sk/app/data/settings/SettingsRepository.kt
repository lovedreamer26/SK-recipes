package com.sk.app.data.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

enum class ThemeMode { LIGHT, DARK, SYSTEM }

enum class RecipeViewMode { CARDS, COMPACT }

/** Режим показа каталогов: сетка карточек или список. */
enum class CatalogViewMode { GRID, LIST }

enum class RecipeSort(val title: String) {
    NAME("По названию"),
    CREATED("По дате добавления"),
    UPDATED("По дате изменения"),
    TOTAL_COST("По стоимости блюда"),
    PORTION_COST("По стоимости порции"),
    TIME("По времени приготовления"),
    SERVINGS("По количеству порций")
}

/** Режим показа коллекции «Что посмотреть?»: сетка карточек или список. */
enum class MediaViewMode { GRID, LIST }

/** Режим показа списка покупок: карточки или компактный список. */
enum class PurchaseViewMode { CARDS, LIST }

@kotlinx.serialization.Serializable
data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val recipeViewMode: RecipeViewMode = RecipeViewMode.CARDS,
    val catalogViewMode: CatalogViewMode = CatalogViewMode.GRID,
    val sortField: RecipeSort = RecipeSort.NAME,
    val sortAscending: Boolean = true,
    /** Режим показа коллекции «Что посмотреть?». */
    val mediaViewMode: MediaViewMode = MediaViewMode.GRID,
    /** Сортировка коллекции «Что посмотреть?». */
    val mediaSort: com.sk.app.domain.MediaSort = com.sk.app.domain.MediaSort.NAME,
    val mediaSortAscending: Boolean = true,
    /** Режим показа списка покупок. */
    val purchaseViewMode: PurchaseViewMode = PurchaseViewMode.CARDS,
    /** Валюта по умолчанию для новых карточек покупок. */
    val purchaseCurrency: String = "RUB",
    val currency: String = "RUB",
    val customCurrency: String = "",
    val keepScreenOn: Boolean = true,
    val timerSound: Boolean = true,
    val timerVibration: Boolean = true,
    val timerNotifications: Boolean = true,
    val quickAddSmallSeconds: Int = 30,
    val quickAddMediumSeconds: Int = 60,
    val quickAddLargeSeconds: Int = 300
) {
    /** Активная валюта: пользовательская имеет приоритет, если заполнена. */
    val activeCurrency: String
        get() = customCurrency.trim().takeIf { it.isNotEmpty() } ?: currency
}

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "sk_settings")

class SettingsRepository(context: Context) {

    private val store = context.applicationContext.dataStore

    val settings: Flow<AppSettings> = store.data.map { prefs ->
        AppSettings(
            themeMode = runCatching { ThemeMode.valueOf(prefs[KEY_THEME] ?: ThemeMode.SYSTEM.name) }
                .getOrDefault(ThemeMode.SYSTEM),
            recipeViewMode = runCatching { RecipeViewMode.valueOf(prefs[KEY_VIEW] ?: RecipeViewMode.CARDS.name) }
                .getOrDefault(RecipeViewMode.CARDS),
            catalogViewMode = runCatching { CatalogViewMode.valueOf(prefs[KEY_CATALOG_VIEW] ?: CatalogViewMode.GRID.name) }
                .getOrDefault(CatalogViewMode.GRID),
            sortField = runCatching { RecipeSort.valueOf(prefs[KEY_SORT] ?: RecipeSort.NAME.name) }
                .getOrDefault(RecipeSort.NAME),
            sortAscending = prefs[KEY_SORT_ASC] ?: true,
            mediaViewMode = runCatching { MediaViewMode.valueOf(prefs[KEY_MEDIA_VIEW] ?: MediaViewMode.GRID.name) }
                .getOrDefault(MediaViewMode.GRID),
            mediaSort = runCatching {
                com.sk.app.domain.MediaSort.valueOf(prefs[KEY_MEDIA_SORT] ?: com.sk.app.domain.MediaSort.NAME.name)
            }.getOrDefault(com.sk.app.domain.MediaSort.NAME),
            mediaSortAscending = prefs[KEY_MEDIA_SORT_ASC] ?: true,
            purchaseViewMode = runCatching {
                PurchaseViewMode.valueOf(prefs[KEY_PURCHASE_VIEW] ?: PurchaseViewMode.CARDS.name)
            }.getOrDefault(PurchaseViewMode.CARDS),
            purchaseCurrency = prefs[KEY_PURCHASE_CURRENCY] ?: "RUB",
            currency = prefs[KEY_CURRENCY] ?: "RUB",
            customCurrency = prefs[KEY_CUSTOM_CURRENCY] ?: "",
            keepScreenOn = prefs[KEY_KEEP_SCREEN] ?: true,
            timerSound = prefs[KEY_TIMER_SOUND] ?: true,
            timerVibration = prefs[KEY_TIMER_VIBRATION] ?: true,
            timerNotifications = prefs[KEY_TIMER_NOTIFICATIONS] ?: true,
            quickAddSmallSeconds = prefs[KEY_QUICK_SMALL] ?: 30,
            quickAddMediumSeconds = prefs[KEY_QUICK_MEDIUM] ?: 60,
            quickAddLargeSeconds = prefs[KEY_QUICK_LARGE] ?: 300
        )
    }

    suspend fun setThemeMode(mode: ThemeMode) = store.edit { it[KEY_THEME] = mode.name }

    suspend fun setViewMode(mode: RecipeViewMode) = store.edit { it[KEY_VIEW] = mode.name }

    suspend fun setCatalogViewMode(mode: CatalogViewMode) =
        store.edit { it[KEY_CATALOG_VIEW] = mode.name }

    suspend fun setSort(field: RecipeSort, ascending: Boolean) = store.edit {
        it[KEY_SORT] = field.name
        it[KEY_SORT_ASC] = ascending
    }

    suspend fun setMediaViewMode(mode: MediaViewMode) = store.edit { it[KEY_MEDIA_VIEW] = mode.name }

    suspend fun setMediaSort(field: com.sk.app.domain.MediaSort, ascending: Boolean) = store.edit {
        it[KEY_MEDIA_SORT] = field.name
        it[KEY_MEDIA_SORT_ASC] = ascending
    }

    suspend fun setPurchaseViewMode(mode: PurchaseViewMode) =
        store.edit { it[KEY_PURCHASE_VIEW] = mode.name }

    suspend fun setPurchaseCurrency(code: String) = store.edit { it[KEY_PURCHASE_CURRENCY] = code }

    suspend fun setCurrency(code: String) = store.edit { it[KEY_CURRENCY] = code }

    suspend fun setCustomCurrency(code: String) = store.edit { it[KEY_CUSTOM_CURRENCY] = code }

    suspend fun setKeepScreenOn(value: Boolean) = store.edit { it[KEY_KEEP_SCREEN] = value }

    suspend fun setTimerSound(value: Boolean) = store.edit { it[KEY_TIMER_SOUND] = value }

    suspend fun setTimerVibration(value: Boolean) = store.edit { it[KEY_TIMER_VIBRATION] = value }

    suspend fun setTimerNotifications(value: Boolean) = store.edit { it[KEY_TIMER_NOTIFICATIONS] = value }

    suspend fun setQuickAdds(small: Int, medium: Int, large: Int) = store.edit {
        it[KEY_QUICK_SMALL] = small
        it[KEY_QUICK_MEDIUM] = medium
        it[KEY_QUICK_LARGE] = large
    }

    /** Снимок текущих настроек — используется при экспорте резервной копии. */
    suspend fun snapshot(): AppSettings = settings.first()

    /** Восстановление настроек из резервной копии. */
    suspend fun restore(settings: AppSettings) {
        store.edit { prefs ->
            prefs[KEY_THEME] = settings.themeMode.name
            prefs[KEY_VIEW] = settings.recipeViewMode.name
            prefs[KEY_CATALOG_VIEW] = settings.catalogViewMode.name
            prefs[KEY_SORT] = settings.sortField.name
            prefs[KEY_SORT_ASC] = settings.sortAscending
            prefs[KEY_MEDIA_VIEW] = settings.mediaViewMode.name
            prefs[KEY_MEDIA_SORT] = settings.mediaSort.name
            prefs[KEY_MEDIA_SORT_ASC] = settings.mediaSortAscending
            prefs[KEY_PURCHASE_VIEW] = settings.purchaseViewMode.name
            prefs[KEY_PURCHASE_CURRENCY] = settings.purchaseCurrency
            prefs[KEY_CURRENCY] = settings.currency
            prefs[KEY_CUSTOM_CURRENCY] = settings.customCurrency
            prefs[KEY_KEEP_SCREEN] = settings.keepScreenOn
            prefs[KEY_TIMER_SOUND] = settings.timerSound
            prefs[KEY_TIMER_VIBRATION] = settings.timerVibration
            prefs[KEY_TIMER_NOTIFICATIONS] = settings.timerNotifications
            prefs[KEY_QUICK_SMALL] = settings.quickAddSmallSeconds
            prefs[KEY_QUICK_MEDIUM] = settings.quickAddMediumSeconds
            prefs[KEY_QUICK_LARGE] = settings.quickAddLargeSeconds
        }
    }

    private companion object {
        val KEY_THEME = stringPreferencesKey("theme_mode")
        val KEY_VIEW = stringPreferencesKey("view_mode")
        val KEY_CATALOG_VIEW = stringPreferencesKey("catalog_view_mode")
        val KEY_SORT = stringPreferencesKey("sort_field")
        val KEY_SORT_ASC = booleanPreferencesKey("sort_ascending")
        val KEY_MEDIA_VIEW = stringPreferencesKey("media_view_mode")
        val KEY_MEDIA_SORT = stringPreferencesKey("media_sort_field")
        val KEY_MEDIA_SORT_ASC = booleanPreferencesKey("media_sort_ascending")
        val KEY_PURCHASE_VIEW = stringPreferencesKey("purchase_view_mode")
        val KEY_PURCHASE_CURRENCY = stringPreferencesKey("purchase_currency")
        val KEY_CURRENCY = stringPreferencesKey("currency")
        val KEY_CUSTOM_CURRENCY = stringPreferencesKey("custom_currency")
        val KEY_KEEP_SCREEN = booleanPreferencesKey("keep_screen_on")
        val KEY_TIMER_SOUND = booleanPreferencesKey("timer_sound")
        val KEY_TIMER_VIBRATION = booleanPreferencesKey("timer_vibration")
        val KEY_TIMER_NOTIFICATIONS = booleanPreferencesKey("timer_notifications")
        val KEY_QUICK_SMALL = intPreferencesKey("quick_small")
        val KEY_QUICK_MEDIUM = intPreferencesKey("quick_medium")
        val KEY_QUICK_LARGE = intPreferencesKey("quick_large")
    }
}
