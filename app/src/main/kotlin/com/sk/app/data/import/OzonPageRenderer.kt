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
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.coroutines.resume

/**
 * Загрузка страницы магазина настоящим браузерным движком.
 *
 * Ozon отдаёт обычному HTTP-клиенту проверочную страницу, поэтому карточка
 * читается только так, как её видит браузер: движок выполняет скрипты
 * страницы и отдаёт готовый документ.
 *
 * Никаких обходов защиты: страница открывается как обычная публичная
 * карточка товара.
 */
class OzonPageRenderer(private val context: Context) {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    /** Мобильный браузерный User-Agent. */
    private val mobileAgent = "Mozilla/5.0 (Linux; Android 13; SM-S721B) AppleWebKit/537.36 " +
        "(KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

    /** Десктопный User-Agent: для карточек, которые мобильная версия отдаёт облегчённо. */
    private val desktopAgent = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
        "(KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

    /**
     * Открывает страницу и возвращает отрисованный документ.
     *
     * @param url адрес карточки товара.
     * @param desktop использовать десктопный User-Agent.
     */
    suspend fun render(url: String, desktop: Boolean = false, timeoutMs: Long = 35_000): RenderedPage {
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
        // Динамические блоки Ozon дорисовываются после загрузки каркаса.
        delay(2500)

        val html = evaluate(webView, HTML_SCRIPT)
        val hints = evaluate(webView, HINTS_SCRIPT).let { parseObject(it) }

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
        withTimeoutOrNull(15_000) {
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

    private fun parseObject(value: String): JsonObject? {
        if (value.isBlank()) return null
        return runCatching { json.parseToJsonElement(value).jsonObject }.getOrNull()
    }

    /** Отрисованная страница товара. */
    data class RenderedPage(
        val html: String,
        val pageText: String,
        val hints: JsonObject?,
        val finalUrl: String,
        val failed: Boolean
    ) {
        /** Заголовок из облегчённой карточки «товар отсутствует». */
        val liteTitle: String? get() = hints.stringValue("liteTitle")

        /** Цена, увиденная на странице. */
        val priceText: String? get() = hints.stringValue("priceText")

        /** Фотографии со страницы. */
        val images: List<String> get() = hints.stringList("images")

        /** Фотографии из галереи карточки. */
        val galleryImages: List<String> get() = hints.stringList("galleryImages")

        /** Фотографии из «облегчённой» карточки. */
        val liteImages: List<String> get() = hints.stringList("liteImages")
    }

    companion object {
        /** Документ страницы целиком. */
        private const val HTML_SCRIPT = "(function(){try{return document.documentElement.outerHTML;}" +
            "catch(e){return '';}})()"

        /**
         * Подсказки из отрисованной страницы: видимый текст, цена, фотографии и
         * название товара из «облегчённой» карточки.
         */
        private const val HINTS_SCRIPT = "(function(){try{" +
            "function isOzonImage(s){if(!s||s.indexOf('http')!==0)return false;" +
            "if(!(s.indexOf('ozone.ru')>=0||s.indexOf('ozon.ru')>=0))return false;" +
            "return s.toLowerCase().indexOf('logo')<0;}" +
            "var text=document.body?document.body.innerText:'';" +
            "var priceText='';var p=document.querySelector('[data-widget*=\"Price\"]')||" +
            "document.querySelector('[class*=\"tsPrice\"]');" +
            "if(p){priceText=(p.innerText||p.textContent||'').slice(0,120);}" +
            "var liteTitle='';var lite=document.querySelector('[data-widget=\"webOutOfStock\"]');" +
            "var liteImages=[];var galleryImages=[];var images=[];" +
            "if(lite){var spans=lite.querySelectorAll('span');" +
            "for(var i=0;i<spans.length;i++){var t=(spans[i].innerText||'').trim();" +
            "if(t.length>12 && t.length<400 && t.indexOf('₽')<0){liteTitle=t;break;}}}" +
            "var gal=document.querySelector('[data-widget*=\"webGallery\"]');" +
            "if(gal){var gi=gal.querySelectorAll('img');" +
            "for(var g=0;g<gi.length && galleryImages.length<12;g++){" +
            "var gs=gi[g].currentSrc||gi[g].src||'';if(isOzonImage(gs)){galleryImages.push(gs);}}}" +
            "if(lite){var li=lite.querySelectorAll('img');" +
            "for(var l=0;l<li.length && liteImages.length<6;l++){" +
            "var ls=li[l].currentSrc||li[l].src||'';if(isOzonImage(ls)){liteImages.push(ls);}}}" +
            "var is=document.querySelectorAll('img');" +
            "for(var j=0;j<is.length && images.length<24;j++){" +
            "var s=is[j].currentSrc||is[j].src||'';if(isOzonImage(s)){images.push(s);}}" +
            "return JSON.stringify({text:text.slice(0,6000),priceText:priceText,liteTitle:liteTitle," +
            "images:images,galleryImages:galleryImages,liteImages:liteImages});" +
            "}catch(e){return JSON.stringify({text:''});}})()"
    }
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
