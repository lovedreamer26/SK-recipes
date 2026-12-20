package com.sk.app

import android.app.Application
import android.content.Context
import com.sk.app.data.db.SkDatabase
import com.sk.app.data.repo.CatalogRepository
import com.sk.app.data.repo.CookingRepository
import com.sk.app.data.repo.ProductRepository
import com.sk.app.data.repo.RecipeRepository
import com.sk.app.data.repo.ShoppingRepository
import com.sk.app.data.settings.SettingsRepository
import com.sk.app.cooking.Notifications
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Контейнер зависимостей — приложение однопроцессное, внедрение через него. */
class AppContainer(context: Context) {

    val appContext: Context = context.applicationContext

    val database: SkDatabase = SkDatabase.build(context)

    val personal by lazy { com.sk.app.personal.PersonalRepository(appContext, com.sk.app.personal.PersonalDatabase.build(appContext)) }

    val photoStorage = com.sk.app.data.PhotoStorage(context)

    val settings = SettingsRepository(context)
    val recipes = RecipeRepository(database)
    val products = ProductRepository(database)

    /**
     * Раздел «Финансы»: кошелёк, единый журнал операций и всё, что на него
     * опирается — доходы, расходы, обязательные платежи, планы бюджета и
     * статистика.
     *
     * Средства считаются из журнала операций, поэтому расход всегда виден
     * и в кошельке, и в статистике. Синхронизация подключается отдельно.
     */
    val sync = com.sk.app.finance.sync.SyncEngine(appContext, database)
    val finance = com.sk.app.data.repo.FinanceRepository(database)
    val financePayments = com.sk.app.data.repo.FinancePaymentRepository(database)
    val financeBudgets = com.sk.app.data.repo.FinanceBudgetRepository(database, finance)

    /** Экспорт и импорт раздела «Финансы» отдельным файлом. */
    val financeTransfer = com.sk.app.data.repo.FinanceTransfer(database)

    /**
     * Список покупок кухни.
     *
     * Связан с разделом «Финансы»: купленную позицию можно перенести в
     * расходы одной операцией.
     */
    val shopping = ShoppingRepository(database, finance)
    val cooking = CookingRepository(database)
    val catalogs = CatalogRepository(database)
    val receipts = com.sk.app.data.repo.ReceiptRepository(database)

    /**
     * Раздел «Досуг»: коллекция произведений «Что посмотреть?».
     *
     * Данные полностью локальные: одна таблица и постеры в приватном
     * каталоге приложения.
     */
    val sharedMovie = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)
    val media = com.sk.app.data.repo.MediaRepository(database, photoStorage)

    /**
     * Раздел «Что посмотреть?» 2.0: подборки и кинофраншизы.
     *
     * Подборки — личные наборы с обложкой, описанием и своим порядком карточек.
     * Франшизы — коллекции TMDB, собранные из частей одного цикла.
     */
    val mediaLists = com.sk.app.data.repo.MediaListRepository(database)
    val mediaFranchises = com.sk.app.data.repo.MediaFranchiseRepository(database)

    /**
     * База TMDB: поиск, карточки, сезоны, похожие и франшизы.
     *
     * Ключ принадлежит пользователю и хранится отдельно от остальных настроек:
     * он не попадает ни в резервную копию, ни в экспорт коллекции. Пока ключа
     * нет, приложение работает офлайн — на локальной коллекции.
     */
    val tmdbSettings = com.sk.app.data.tmdb.TmdbSettingsStore(context)
    val tmdbClient = com.sk.app.data.tmdb.TmdbClient(
        keyProvider = { tmdbSettings.settings.first().apiKey },
        languageProvider = { tmdbSettings.settings.first().language }
    )
    val tmdb = com.sk.app.data.repo.TmdbRepository(database, tmdbClient, tmdbSettings)

    /** Постеры и фоны TMDB: скачиваются один раз и хранятся локально. */
    val tmdbImages = com.sk.app.data.tmdb.TmdbImageStore(context)

    /**
     * База кино OMDb: единственный активный внешний источник раздела
     * «Что посмотреть?».
     *
     * Ключ принадлежит пользователю и хранится отдельно от остальных настроек:
     * он не попадает ни в резервную копию, ни в экспорт коллекции. Пока ключа
     * нет, приложение работает офлайн — на локальной коллекции.
     */
    val omdbSettings = com.sk.app.data.omdb.OmdbSettingsStore(context)
    val omdbClient = com.sk.app.data.omdb.OmdbClient(
        keyProvider = { omdbSettings.settings.first().apiKey }
    )
    val omdb = com.sk.app.data.repo.OmdbRepository(database, omdbClient, omdbSettings)
    val movieSearch = com.sk.app.data.repo.LocalizedMovieSearch(database.omdbCacheDao(), omdb)
    val libraryImport = com.sk.app.data.repo.LibraryImportRepository(database, movieSearch)

    /** Постеры OMDb: скачиваются один раз и хранятся локально. */
    val omdbImages = com.sk.app.data.omdb.OmdbImageStore(context)

    /**
     * Обогащение карточек данными базы кино OMDb.
     *
     * После импорта рекомендаций каждое произведение ищется в базе: при
     * однозначном совпадении карточка заполняется, при неоднозначном —
     * пользователь выбирает, при отсутствии — остаётся локальной.
     */
    val mediaEnricher = com.sk.app.data.repo.MediaOmdbEnricher(media, omdb)

    /**
     * Обогащение карточек данными TMDB — прежняя интеграция.
     *
     * Связь с TMDB отключена в интерфейсе, но сам модуль и данные в базе
     * сохранены: удалять их нельзя, пока не подтверждена сохранность данных.
     */
    val mediaTmdbEnricher = com.sk.app.data.repo.MediaTmdbEnricher(media, tmdb)

    /**
     * Раздел «Чеки»: фото чека, распознавание через ChatGPT и запись цен.
     *
     * Планировщик решает, что произойдёт с каждой позицией чека, а импортёр
     * записывает это в базу: создаёт недостающие продукты и обновляет цены.
     */
    val receiptPlanner = com.sk.app.data.receipts.ReceiptPlanner(products)
    val receiptImporter = com.sk.app.data.receipts.ReceiptImporter(products)
    val receiptPrompts = com.sk.app.data.receipts.ReceiptPromptBuilder(receipts, products)
    val catalogTransfer = com.sk.app.data.catalog.CatalogTransfer(
        db = database,
        catalogs = catalogs,
        recipes = recipes,
        products = products,
        photoStorage = photoStorage
    )
    /**
     * Раздел «Покупки»: планирование покупок и импорт товаров по ссылке.
     *
     * Данные полностью локальные: карточки, каталоги, цели, сравнения и
     * история цен лежат в собственных таблицах, фотографии — в приватном
     * каталоге приложения.
     */
    val purchases = com.sk.app.data.repo.PurchaseRepository(database.purchaseDao())

    /**
     * Движок импорта товаров.
     *
     * Поддержаны Ozon, DNS и Авито: карточка каждой из них читается
     * браузерным движком, потому что обычный запрос к магазину возвращает
     * проверочную страницу или отказ. У каждой площадки свой адаптер, но
     * интерфейс раздела «Покупки» общий.
     */
    val imageDownloader = com.sk.app.data.import.ImageDownloader(photoStorage)

    val importEngine = com.sk.app.data.import.ImportEngine(
        registry = com.sk.app.data.import.MarketplaceRegistry(
            listOf(
                com.sk.app.data.import.OzonAdapter(com.sk.app.data.import.OzonPageRenderer(appContext)),
                com.sk.app.data.import.DnsAdapter(com.sk.app.data.import.DnsPageRenderer(appContext)),
                com.sk.app.data.import.AvitoAdapter(com.sk.app.data.import.AvitoPageRenderer(appContext))
            )
        ),
        duplicates = { purchases.duplicateCandidates() }
    )

    /** Ссылка, полученная из меню «Поделиться» для раздела «Покупки». */
    val purchaseShareSession = com.sk.app.ui.purchases.PurchaseShareSession()

    val backup by lazy { com.sk.app.data.repo.BackupRepository(
        context, database, photoStorage, catalogs, com.sk.app.personal.PersonalBackup(appContext, personal)
    ) }

    /**
     * Обмен содержимым между пользователями.
     *
     * Сборщик готовит сообщение для отправки, импортёр — принимает чужое
     * сообщение и переносит содержимое в базу получателя.
     */
    val shareBuilder = com.sk.app.data.share.ShareBuilder(
        shopping = shopping,
        recipes = recipes,
        products = products,
        photoStorage = photoStorage
    )
    val shareImporter = com.sk.app.data.share.ShareImporter(
        db = database,
        shopping = shopping,
        recipes = recipes,
        products = products,
        catalogs = catalogs,
        transfer = catalogTransfer,
        photoStorage = photoStorage
    )

    /** Сообщение, полученное из мессенджера. */
    val shareSession = com.sk.app.ui.share.ShareSession()

    /**
     * Проверка обновлений на GitHub.
     *
     * Один запрос
     * к публичному API GitHub, чтобы узнать, не вышла ли новая версия.
     * Обмен финансовыми данными управляется отдельно.
     */
    val updates = com.sk.app.data.update.UpdateRepository(
        source = com.sk.app.data.update.UpdateChecker(),
        currentVersion = BuildConfig.VERSION_NAME
    )

    /** Общее состояние сеанса импорта из ChatGPT. */
    val chatGptSession = com.sk.app.ui.create.ChatGptSession(context)
}

class SkApplication : Application() {

    val recoveryState = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        if (!container.backup.recoveryPending) {
            startServices()
        } else {
            recoveryState.value = "Завершаем восстановление данных…"
            CoroutineScope(SupervisorJob() + Dispatchers.Main).launch {
                try {
                    container.backup.recoverInterruptedImport()
                } catch (_: Exception) {
                    recoveryState.value = "Не удалось завершить восстановление. Освободите место и перезапустите SK. Не удаляйте приложение."
                    return@launch
                }
                startServices()
                recoveryState.value = null
            }
        }
    }

    private fun startServices() {
        container.sync.start()
        Notifications.createChannel(this)
        // Канал напоминаний об обязательных платежах и ежедневная проверка сроков.
        com.sk.app.finance.FinanceNotifications.createChannel(this)
        com.sk.app.finance.FinancePaymentScheduler.schedule(this)
        // Предустановленные категории рецептов появляются при первом запуске.
        // Категории продуктов не задаются: они появляются из чеков и из
        // настроек — по мере реального использования приложения.
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            container.recipes.seedCategoriesIfEmpty()
            // Системные каталоги «Избранное» и «Мои блюда» и перенос прежней
            // библиотеки в каталоги. Операция идемпотентна: повторный запуск
            // не создаёт ни новых каталогов, ни дублей рецептов.
            container.catalogs.bootstrapCatalogs()
            // Стандартные категории расходов раздела «Финансы». Операция
            // идемпотентна: повторный запуск не создаёт ни новых категорий,
            // ни дублей.
            container.finance.seedCategoriesIfEmpty()
            // Тихое обновление: если новой версии нет — ничего не происходит.
            container.updates.checkSilently()
        }
    }
}
