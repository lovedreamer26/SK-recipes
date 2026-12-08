package com.sk.app.data.import

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Разбор настоящей страницы DNS.
 *
 * Фрагменты взяты из сохранённых страниц магазина: JSON-LD `Product`,
 * хлебные крошки и блок коротких характеристик. Разметка меняется — тест
 * показывает, на каких элементах держится разбор.
 */
class DnsRealPagesCheck {

    /** JSON-LD карточки монитора AOC 24G11ZE. */
    private val jsonLd = """
{"@context":"https://schema.org/","@type":"Product","name":"23.8\" Монитор AOC 24G11ZE черный","description":"Монитор AOC 24G11ZE соответствует требованиям опытных геймеров, которым важны высокая четкость передачи изображения без размытия и широкие функциональные возможности. На экране 23.8 дюйма IPS FullHD отображается реалистичное изображение с точностью передачи деталей и оттенков. Отклик 0.3 мс, поддержка технологии Adaptive Sync и частота до 240 Гц помогают избежать искажения при воспроизведении динамичной графики. Из интерфейсов в AOC 24G11ZE имеются один разъем DisplayPort и разъем HDMI, а также выход для подключения наушников. Подставка предоставляет возможность регулировки угла наклона и тем самым позволяет настраивать положение экрана.","sku":"5626405","offers":{"@type":"Offer","url":"https://www.dns-shop.ru/product/5d2ade0821b6d0a4/238-monitor-aoc-24g11ze-cernyj/","availability":"https://schema.org/InStock","price":11599,"priceCurrency":"RUB"},"aggregateRating":{"@type":"AggregateRating","ratingValue":4.68,"worstRating":1,"bestRating":5,"reviewCount":190},"image":["https://c.dns-shop.ru/thumb/st1/fit/300/300/230f2e18cc89af0b9461dc0e24e31dd9/3c519c5472e6065ded17629fa36b3882226b60925d066915e19265b8b80b39d6.png","https://c.dns-shop.ru/thumb/st1/fit/300/300/946a8fea6e03bda46bee58ba1d4bb337/26aed932f319d551067091e226083944521eaafdaa312f034facdea6d7b8a3c1.jpg","https://c.dns-shop.ru/thumb/st1/fit/300/300/68d91a9e7e50c18c31cc58c5292047cc/33c472d729074352563ec19020b85608b62ff9e446c0eaaf65524edd34455235.jpg"],"brand":{"@type":"Brand","name":"AOC"}}
    """.trimIndent()

    /** Хлебные крошки карточки. */
    private val breadcrumb = """
<li itemprop="itemListElement" itemscope="" itemtype="http://schema.org/ListItem" class="breadcrumb-list__item initial-breadcrumb"><a class="ui-link ui-link_black" href="/catalog/" itemprop="item"><span itemprop="name">Каталог</span></a><meta itemprop="position" content="1"></li><li itemprop="itemListElement" itemscope="" itemtype="http://schema.org/ListItem" class="breadcrumb-list__item initial-breadcrumb"><a class="ui-link ui-link_black" href="/catalog/17aa72ab16404e77/pk-noutbuki-periferia/" itemprop="item"><span itemprop="name">ПК, ноутбуки, периферия</span></a><meta itemprop="position" content="2"></li><li itemprop="itemListElement" itemscope="" itemtype="http://schema.org/ListItem" class="breadcrumb-list__item initial-breadcrumb"><a class="ui-link ui-link_black" href="/catalog/17a8921e16404e77/periferia-i-aksessuary/" itemprop="item"><span itemprop="name">Периферия и аксессуары</span></a><meta itemprop="position" content="3"></li><li itemprop="itemListElement" itemscope="" itemtype="http://schema.org/ListItem" class="breadcrumb-list__item initial-breadcrumb"><a class="ui-link ui-link_black" href="/catalog/17a8943716404e77/monitory/" itemprop="item"><span itemprop="name" data-go-back-catalog="17a8943716404e77">Мониторы</span></a><meta itemprop="position" content="4"></li><li itemprop="itemListElement" itemscope="" itemtype="http://schema.org/ListItem" class="breadcrumb-list__item initial-breadcrumb initial-breadcrumb_manufacturer"><a class="ui-link ui-link_black" href="/catalog/17a8943716404e77/monitory/?brand=aoc" itemprop="item" data-commerce-target="PRODUCT_BRAND"><span itemprop="name">AOC</span></a><meta itemprop="position" content="5"></li><li itemprop="itemListElement" itemscope="" itemtype="http://schema.org/ListItem" class="breadcrumb_last breadcrumb-list__item"><span itemprop="item">23.8" Монитор AOC 24G11ZE черный</span><meta itemprop="position" content="6"></li>
    """.trimIndent()

    /** Короткие характеристики карточки. */
    private val specs = listOf(
        """<div class="product-card-top__specs-item">
            <div class="product-card-top__specs-item-title">Диагональ:</div>
            <div class="product-card-top__specs-item-content" title=" 23.8"">23.8"</div>
        </div>""",
        """<div class="product-card-top__specs-item">
            <div class="product-card-top__specs-item-title">Разрешение экрана:</div>
            <div class="product-card-top__specs-item-content" title=" 1920x1080">1920x1080</div>
        </div>""",
        """<div class="product-card-top__specs-item">
            <div class="product-card-top__specs-item-title">Частота обновления экрана:</div>
            <div class="product-card-top__specs-item-content" title=" 240 Гц">240 Гц</div>
        </div>""",
    )

    @Test
    fun карточкаDnsРазбираетсяПоНастоящейРазметке() {
        val product = DnsParser.parse(
            html = """<html><head><script type="application/ld+json">$jsonLd</script></head>
                <body>$breadcrumb$specs</body></html>""".trimIndent(),
            sourceUrl = "https://www.dns-shop.ru/product/5d2ade0821b6d0a4/238-monitor-aoc-24g11ze-cernyj/",
            finalUrl = "https://www.dns-shop.ru/product/5d2ade0821b6d0a4/238-monitor-aoc-24g11ze-cernyj/"
        )

        assertEquals("23.8\" Монитор AOC 24G11ZE черный", product.title)
        assertEquals("11599", product.price.amount?.toPlainString())
        assertEquals("RUB", product.price.currency)
        assertEquals("5626405", product.sku)
        assertEquals("AOC", product.manufacturer)
        assertEquals("Мониторы", product.category)
        assertEquals("В наличии", product.listingStatus)
        assertEquals(4.68, product.rating!!, 0.001)
        assertEquals(190, product.reviewCount)
        assertTrue(product.mainImageUrl!!.startsWith("http"))
        assertTrue(product.description.isNotBlank())
    }

    @Test
    fun короткиеХарактеристикиЧитаютсяИзКарточки() {
        val html = """<html><body>$specs</body></html>"""
        val result = DnsCharacteristicsParser.keySpecs(html)
        assertEquals(3, result.size)
        assertTrue(result.values.any { it.isNotBlank() })
    }

    @Test
    fun товарСнятСПродажиОстаётсяБезЦены() {
        val product = DnsParser.parse(
            html = """<html><body><div class="product-buy__price">Продажи прекращены</div></body></html>""",
            sourceUrl = "https://www.dns-shop.ru/product/40df00aa5f51d9cb/156-noutbuk-machenike-l15-star-seryj/",
            finalUrl = "https://www.dns-shop.ru/product/40df00aa5f51d9cb/156-noutbuk-machenike-l15-star-seryj/"
        )
        assertNull(product.price.amount)
        assertEquals("Продажи прекращены", product.listingStatus)
    }
}
