package com.sk.app

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.sk.app.data.import.AvitoAdapter
import com.sk.app.data.import.AvitoPageRenderer
import com.sk.app.data.import.DnsAdapter
import com.sk.app.data.import.DnsPageRenderer
import com.sk.app.data.import.ImportEngine
import com.sk.app.data.import.ImportStatus
import com.sk.app.data.import.MarketplaceRegistry
import com.sk.app.data.import.OzonAdapter
import com.sk.app.data.import.OzonPageRenderer
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Живая проверка импорта на настоящих карточках DNS и Авито.
 *
 * Тест работает с настоящими страницами магазинов: движок импорта читает
 * карточку так же, как это делает приложение, — браузерным движком.
 *
 * Между запросами делается пауза: площадки ограничивают частоту обращений, и
 * это ограничение нужно уважать, а не обходить.
 *
 * Отчёт складывается в файл рядом с данными приложения: его можно забрать
 * с устройства и приложить к отчёту об испытаниях.
 */
@RunWith(AndroidJUnit4::class)
class PurchaseLiveImportTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    private fun engine(): ImportEngine = ImportEngine(
        registry = MarketplaceRegistry(
            listOf(
                OzonAdapter(OzonPageRenderer(context)),
                DnsAdapter(DnsPageRenderer(context)),
                AvitoAdapter(AvitoPageRenderer(context))
            )
        )
    )

    /** Пауза между обращениями к площадке: ограничения площадок — их правила. */
    private fun pauseMs(shop: String): Long =
        when (shop) {
            "dns" -> 30_000L
            "avito" -> 8_000L
            else -> 6_000L
        }

    @Test
    fun импортНастоящихКарточекDnsИАвито() = runBlocking {
        val all = readUrls()
        assertTrue("Список ссылок для проверки пуст", all.isNotEmpty())

        // Проверять можно одну площадку за раз: аргумент запуска `-e shop dns`.
        val only = InstrumentationRegistry.getArguments().getString("shop")
        val limit = InstrumentationRegistry.getArguments().getString("limit")?.toIntOrNull()
        val selected = if (only.isNullOrBlank()) all else all.filter { it.first == only.lowercase() }
        val urls = if (limit != null && limit > 0) selected.take(limit) else selected
        assertTrue("Список ссылок для проверки пуст", urls.isNotEmpty())

        val engine = engine()
        val report = JSONArray()

        for ((shop, url) in urls) {
            val started = System.currentTimeMillis()
            val result = engine.import(url)
            val draft = result.draft
            val status = result.status

            val entry = JSONObject()
            entry.put("shop", shop)
            entry.put("url", url)
            entry.put("status", status.javaClass.simpleName)
            entry.put("source", draft?.source.orEmpty())
            entry.put("message", result.message)
            entry.put("title", draft?.title.orEmpty())
            entry.put("shopName", draft?.shopName.orEmpty())
            entry.put("price", draft?.price?.amount?.toPlainString() ?: "")
            entry.put("currency", draft?.price?.currency.orEmpty())
            entry.put("sku", draft?.sku ?: "")
            entry.put("hasImage", !draft?.mainImageUrl.isNullOrBlank())
            entry.put("imageCount", draft?.extraImageUrls?.size ?: 0)
            entry.put("description", (draft?.description?.length ?: 0) > 0)
            entry.put("characteristics", draft?.characteristics?.size ?: 0)
            entry.put("category", draft?.category ?: "")
            entry.put("manufacturer", draft?.manufacturer ?: "")
            entry.put("warranty", draft?.warranty ?: "")
            entry.put("model", draft?.model ?: "")
            entry.put("listingStatus", draft?.listingStatus ?: "")
            entry.put("priceRegion", draft?.priceRegion ?: "")
            entry.put("condition", draft?.condition ?: "")
            entry.put("city", draft?.city ?: "")
            entry.put("sellerType", draft?.sellerType ?: "")
            entry.put("sellerName", draft?.sellerName ?: "")
            entry.put("publishedAt", draft?.publishedAt ?: 0)
            entry.put("delivery", draft?.delivery ?: "")
            entry.put("rating", draft?.rating ?: 0)
            entry.put("reviewCount", draft?.reviewCount ?: 0)
            entry.put("ms", System.currentTimeMillis() - started)
            report.put(entry)

            val ok = status is ImportStatus.Success
            android.util.Log.i(
                "SKLIVE",
                "[$shop] ok=$ok price=${entry.opt("price")} chars=${entry.opt("characteristics")} " +
                    "title=${entry.opt("title").toString().take(60)}"
            )

            writeReport(report, shop)
            kotlinx.coroutines.delay(pauseMs(shop))
        }

        writeReport(report, only ?: "all")
    }

    /**
     * Диагностика: сырая страница, которую видит приложение.
     *
     * Файл нужен для сравнения с сохранённой страницей эксперимента — по
     * нему видно, чем отличается разметка.
     */
    @Test
    fun dumpRawPage() = runBlocking {
        val urls = readUrls()
        val url = urls.first { it.first == "avito" }.second
        val page = AvitoPageRenderer(context).render(url, desktop = false)
        val dir = context.getExternalFilesDir(null) ?: context.filesDir
        File(dir, "raw_avito.html").writeText(page.html)
        File(dir, "raw_avito_text.txt").writeText(page.pageText)
        File(dir, "raw_avito_hints.json").writeText(page.hints?.toString().orEmpty())
        android.util.Log.i(
            "SKLIVE",
            "raw page: html=${page.html.length} text=${page.pageText.length} " +
                "initialData=${page.html.contains("__initialData__")} " +
                "hints=${page.hints?.keys?.joinToString(",")}"
        )
        Unit
    }

    private fun readUrls(): List<Pair<String, String>> {
        val assets = InstrumentationRegistry.getInstrumentation().context.assets
        val text = assets.open("import_urls.txt").bufferedReader().use { it.readText() }
        return text.lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") }
            .mapNotNull { line ->
                val parts = line.split("|", limit = 2)
                if (parts.size == 2) parts[0].trim().lowercase() to parts[1].trim() else null
            }
    }

    private fun writeReport(report: JSONArray, shop: String) {
        val dir = context.getExternalFilesDir(null) ?: context.filesDir
        File(dir, "import_report.json").writeText(report.toString(2))
        // Отдельный файл на площадку: прогоны разных площадок не затирают друг друга.
        File(dir, "import_report_$shop.json").writeText(report.toString(2))
    }
}
