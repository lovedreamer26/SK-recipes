package com.sk.app.data.import

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.webkit.CookieManager
import android.webkit.WebView
import android.webkit.WebViewClient
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.coroutines.resume

/**
 * Загрузка страницы магазина настоящим браузерным движком.
 *
 * Ozon, DNS и Авито отдают обычному HTTP-клиенту проверочную страницу или
 * отказ, поэтому карточка читается только так, как её видит браузер: движок
 * выполняет скрипты страницы и отдаёт готовый документ.
 *
 * Никаких обходов защиты: страница открывается как обычная публичная
 * карточка товара. Если площадка ограничивает частоту запросов, это
 * ограничение учитывается паузой и повтором, а не обходом.
 *
 * Разница между площадками — только в подсказках, которые собираются из
 * отрисованной страницы: [hintsScript] у каждой своей.
 */
abstract class BrowserPageRenderer(private val context: Context) {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    /** Мобильный браузерный User-Agent. */
    protected open val mobileAgent: String = DEFAULT_MOBILE_AGENT

    /** Десктопный User-Agent: для страниц, которые мобильная версия отдаёт облегчённо. */
    protected open val desktopAgent: String = DEFAULT_DESKTOP_AGENT

    /** Пауза после загрузки: время, которое странице нужно на дорисовку блоков. */
    protected open val settleDelayMs: Long = 2_500L

    /** Скрипт, собирающий подсказки из отрисованной страницы. */
    protected abstract val hintsScript: String

    /**
     * Открывает страницу и возвращает отрисованный документ.
     *
     * @param url адрес карточки товара.
     * @param desktop использовать десктопный User-Agent.
     */
    suspend fun render(
        url: String,
        desktop: Boolean = false,
        timeoutMs: Long = 35_000
    ): RenderedPage {
        val userAgent = if (desktop) desktopAgent else mobileAgent
        val loaded = CompletableDeferred<Unit>()
        var finalUrl = url
        var failed = false
        val viewHolder = CompletableDeferred<WebView>()

        withContext(Dispatchers.Main) {
            try {
                CookieManager.getInstance().setAcceptCookie(true)
                val webView = WebView(context)
                webView.settings.apply {
                    javaScriptEnabled = true
                    domStorageEnabled = true
                    loadWithOverviewMode = true
                    useWideViewPort = true
                    userAgentString = userAgent
                }
                webView.webViewClient = object : WebViewClient() {
                    override fun onPageFinished(view: WebView, finishedUrl: String) {
                        finalUrl = finishedUrl
                        loaded.complete(Unit)
                    }

                    @Suppress("OVERRIDE_DEPRECATION")
                    override fun onReceivedError(
                        view: WebView?,
                        errorCode: Int,
                        description: String?,
                        failingUrl: String?
                    ) {
                        failed = true
                        loaded.complete(Unit)
                    }
                }
                webView.loadUrl(
                    url,
                    mapOf(
                        "User-Agent" to userAgent,
                        "Accept-Language" to "ru-RU,ru;q=0.9"
                    )
                )
                viewHolder.complete(webView)
            } catch (error: Throwable) {
                loaded.complete(Unit)
                viewHolder.completeExceptionally(error)
            }
        }

        val webView = viewHolder.await()
        withTimeoutOrNull(timeoutMs) { loaded.await() }
        // Динамические блоки страницы дорисовываются после загрузки каркаса.
        delay(settleDelayMs)

        val html = evaluate(webView, HTML_SCRIPT)
        val hints = evaluate(webView, hintsScript).let { parseObject(it) }

        withContext(Dispatchers.Main) {
            runCatching {
                webView.stopLoading()
                webView.destroy()
            }
        }

        return RenderedPage(
            html = decodeString(html),
            pageText = hints.stringValue("text").orEmpty(),
            hints = hints,
            finalUrl = finalUrl,
            failed = failed
        )
    }

    private suspend fun evaluate(webView: WebView, script: String): String =
        withTimeoutOrNull(25_000) {
            suspendCancellableCoroutine { continuation ->
                mainHandler.post {
                    webView.evaluateJavascript(script) { value ->
                        continuation.resume(value.orEmpty())
                    }
                }
            }
        }.orEmpty()

    private fun decodeString(value: String): String {
        if (value.isBlank()) return ""
        return runCatching { json.parseToJsonElement(value).jsonPrimitive.content }.getOrDefault("")
    }

    /**
     * Разбор объекта подсказок.
     *
     * Скрипт возвращает `JSON.stringify(...)`, а движок отдаёт это значение
     * строкой: объект лежит внутри строки и разбирается вторым шагом.
     */
    private fun parseObject(value: String): JsonObject? {
        if (value.isBlank()) return null
        val element = runCatching { json.parseToJsonElement(value) }.getOrNull() ?: return null
        if (element is JsonPrimitive) {
            val inner = runCatching { json.parseToJsonElement(element.content) }.getOrNull()
            return inner as? JsonObject
        }
        return element as? JsonObject
    }

    companion object {
        /** Документ страницы целиком. */
        const val HTML_SCRIPT = "(function(){try{return document.documentElement.outerHTML;}" +
            "catch(e){return '';}})()"

        const val DEFAULT_MOBILE_AGENT =
            "Mozilla/5.0 (Linux; Android 13; SM-S721B) AppleWebKit/537.36 " +
                "(KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

        const val DEFAULT_DESKTOP_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
                "(KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
    }
}

/** Отрисованная страница товара. */
data class RenderedPage(
    val html: String,
    val pageText: String,
    val hints: JsonObject?,
    val finalUrl: String,
    val failed: Boolean
) {
    /** Заголовок из «облегчённой» карточки «товар отсутствует» (Ozon). */
    val liteTitle: String? get() = hints.stringValue("liteTitle")

    /** Цена, увиденная на странице. */
    val priceText: String? get() = hints.stringValue("priceText")

    /** Фотографии со страницы. */
    val images: List<String> get() = hints.stringList("images")

    /** Фотографии из галереи карточки (Ozon). */
    val galleryImages: List<String> get() = hints.stringList("galleryImages")

    /** Фотографии из «облегчённой» карточки (Ozon). */
    val liteImages: List<String> get() = hints.stringList("liteImages")

    /** Подсказка со строковым значением. */
    fun hint(key: String): String? = hints.stringValue(key)

    /** Подсказка со списком строк. */
    fun hintList(key: String): List<String> = hints.stringList(key)

    /** Вложенный объект подсказок. */
    fun hintObject(key: String): JsonObject? = hints?.get(key) as? JsonObject

    /** Мета-теги страницы: имя или свойство — значение. */
    fun metaTags(): Map<String, String> = hintObject("metas")
        ?.entries
        ?.mapNotNull { (key, value) ->
            val content = (value as? kotlinx.serialization.json.JsonPrimitive)?.content ?: return@mapNotNull null
            key to content
        }
        ?.toMap()
        .orEmpty()
}

/** Строковое поле объекта подсказок. */
private fun JsonObject?.stringValue(key: String): String? =
    this?.get(key)?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }

/** Список строк в поле объекта подсказок. */
private fun JsonObject?.stringList(key: String): List<String> {
    val element: JsonElement = this?.get(key) ?: return emptyList()
    return runCatching {
        element.jsonArray.map { it.jsonPrimitive.content }.filter { it.startsWith("http") }
    }.getOrDefault(emptyList())
}
