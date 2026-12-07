package com.sk.app.data.receipts

import com.sk.app.data.repo.ProductRepository
import com.sk.app.data.repo.ReceiptRepository
import com.sk.app.domain.ReceiptPrompt

/**
 * Подготовка промта распознавания чека.
 *
 * В промт попадают названия продуктов, которые уже есть в базе: если ChatGPT
 * назовёт товар так же, приложение обновит цену существующего продукта,
 * а не создаст дубль.
 */
class ReceiptPromptBuilder(
    private val receipts: ReceiptRepository,
    private val products: ProductRepository
) {

    /** Промт для указанного чека. */
    suspend fun build(receiptId: Long): String {
        val receipt = receipts.getReceipt(receiptId)
        return build(receipt?.store.orEmpty())
    }

    /** Промт с подсказкой по магазину и списком продуктов. */
    suspend fun build(store: String): String {
        val names = products.allProducts()
            .map { it.product.name }
            .filter { it.isNotBlank() }
            .take(MAX_PRODUCTS)
        return ReceiptPrompt.buildPrompt(store = store, existingProducts = names)
    }

    private companion object {
        /**
         * Больше этого числа названий в промт не помещается:
         * промт и так не должен быть длинным.
         */
        const val MAX_PRODUCTS = 60
    }
}
