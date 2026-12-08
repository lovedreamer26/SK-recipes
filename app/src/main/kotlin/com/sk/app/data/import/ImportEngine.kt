package com.sk.app.data.import

import android.util.Log
import com.sk.app.domain.Marketplace
import com.sk.app.domain.PurchaseLink
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

/**
 * Движок импорта товаров.
 *
 * Состав по ТЗ п. 7:
 *
 * - Link Resolver — выделяет ссылку из текста и приводит её к рабочему виду;
 * - Marketplace Detector — определяет площадку;
 * - Marketplace Adapter — получает данные о товаре (см. [MarketplaceAdapter]);
 * - Product Parser — разбирает страницу (см. [OzonParser]);
 * - Image Downloader — сохраняет фотографии локально;
 * - Product Validator — проверяет обязательные поля;
 * - Duplicate Detector — ищет уже сохранённую карточку;
 * - Local Storage — сохраняет результат (см. репозиторий покупок).
 *
 * Движок не делает фоновых запросов: каждый импорт запускается пользователем.
 */
class ImportEngine(
    private val registry: MarketplaceRegistry,
    private val duplicates: suspend () -> List<DuplicateCandidate> = { emptyList() }
) {

    /**
     * Импорт товара по ссылке или по тексту, в котором ссылка есть.
     *
     * @param rawInput ссылка либо сообщение из меню «Поделиться».
     */
    suspend fun import(rawInput: String): ImportResult {
        val url = PurchaseLink.extractUrl(rawInput)
            ?: return ImportResult.data("В сообщении не найдено ссылки на товар.")

        val marketplace = PurchaseLink.detect(url)
            ?: return ImportResult.unsupported("Магазин не поддерживается: ${hostOf(url)}")

        val adapter = registry.adapterFor(marketplace)
            ?: return ImportResult.unsupported("Магазин не поддерживается: ${marketplace.title}")

        return runAdapter(adapter, url)
    }

    /** Повторное получение данных по сохранённой ссылке. */
    suspend fun refresh(url: String): ImportResult {
        val marketplace = PurchaseLink.detect(url)
            ?: return ImportResult.unsupported("Магазин не поддерживается: ${hostOf(url)}")
        val adapter = registry.adapterFor(marketplace)
            ?: return ImportResult.unsupported("Магазин не поддерживается: ${marketplace.title}")
        return runAdapter(adapter, url)
    }

    private suspend fun runAdapter(adapter: MarketplaceAdapter, url: String): ImportResult {
        val product = try {
            adapter.fetch(url)
        } catch (error: UnknownHostException) {
            return ImportResult.network("Нет соединения: не удалось найти адрес магазина.")
        } catch (error: SocketTimeoutException) {
            return ImportResult.network("Магазин не отвечает. Попробуйте позже.")
        } catch (error: RateLimitException) {
            return ImportResult.rateLimited(
                error.message ?: "Площадка временно ограничивает количество запросов."
            )
        } catch (error: ImportException) {
            return ImportResult.data(error.message ?: "Не удалось получить данные о товаре.")
        } catch (error: IOException) {
            Log.w(TAG, "Ошибка импорта $url", error)
            return ImportResult.network(error.message ?: "Ошибка соединения с магазином.")
        } catch (error: Throwable) {
            Log.w(TAG, "Ошибка импорта $url", error)
            return ImportResult.data(error.message ?: "Не удалось получить данные о товаре.")
        }

        if (product.title.isBlank() && product.price.amount == null) {
            return ImportResult.unavailable("Не удалось получить данные о товаре.")
        }

        val duplicate = runCatching { findDuplicate(product) }.getOrNull()
        val result = when (val validation = ProductValidator.validate(product)) {
            is ValidationResult.Complete -> ImportResult.success(product)
            is ValidationResult.Partial -> ImportResult.partial(product, validation.missing)
        }
        return result.copy(duplicate = duplicate)
    }

    private suspend fun findDuplicate(product: ImportedProduct): DuplicateCandidate? =
        DuplicateDetector.find(duplicates(), product)

    private fun hostOf(url: String): String =
        runCatching { java.net.URI(url).host }.getOrNull() ?: url

    companion object {
        private const val TAG = "ImportEngine"
    }
}
