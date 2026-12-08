package com.sk.app.ui.purchases

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sk.app.domain.Marketplace
import com.sk.app.domain.PurchaseItem
import com.sk.app.domain.PurchasePriority
import com.sk.app.domain.PurchaseStatus
import java.io.File

/** Цвет приоритета. */
fun priorityColor(priority: PurchasePriority): Color = when (priority) {
    PurchasePriority.URGENT -> Color(0xFFD64545)
    PurchasePriority.HIGH -> Color(0xFFE08A2E)
    PurchasePriority.MEDIUM -> Color(0xFF3E7BD6)
    PurchasePriority.LOW -> Color(0xFF6E7A8A)
}

/**
 * Цвет площадки.
 *
 * Свои цвета нужны, чтобы карточки разных магазинов различались сразу:
 * Ozon, DNS и Авито.
 */
fun marketplaceColor(marketplace: Marketplace?): Color = when (marketplace) {
    Marketplace.OZON -> Color(0xFF005BFF)
    Marketplace.DNS -> Color(0xFFE8620D)
    Marketplace.AVITO -> Color(0xFF00A0F2)
    else -> Color(0xFF6E7A8A)
}

/** Значок площадки: Ozon, DNS или Авито. */
@Composable
fun MarketplaceBadge(marketplace: String, modifier: Modifier = Modifier) {
    val market = Marketplace.fromId(marketplace) ?: return
    val color = marketplaceColor(market)
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        color = color.copy(alpha = 0.16f)
    ) {
        Text(
            text = market.title,
            style = MaterialTheme.typography.labelSmall,
            color = color,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

/** Значок статуса покупки. */
@Composable
fun StatusBadge(status: PurchaseStatus, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.secondaryContainer
    ) {
        Text(
            text = status.title,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

/** Значок приоритета. */
@Composable
fun PriorityBadge(priority: PurchasePriority, modifier: Modifier = Modifier) {
    val color = priorityColor(priority)
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        color = color.copy(alpha = 0.16f)
    ) {
        Text(
            text = priority.title,
            style = MaterialTheme.typography.labelSmall,
            color = color,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

/**
 * Фотография товара по прямой ссылке.
 *
 * Используется в предпросмотре импорта: до сохранения карточки фотография
 * ещё не лежит локально, но показать её до нажатия «Сохранить» полезно.
 */
@Composable
fun PurchaseRemotePhoto(url: String?, modifier: Modifier = Modifier) {
    val bitmap by produceState<android.graphics.Bitmap?>(initialValue = null, url) {
        value = url?.takeIf { it.startsWith("http") }?.let { link ->
            runCatching {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    val connection = java.net.URL(link).openConnection() as java.net.HttpURLConnection
                    connection.connectTimeout = 10_000
                    connection.readTimeout = 15_000
                    connection.inputStream.use { stream ->
                        android.graphics.BitmapFactory.decodeStream(
                            stream,
                            null,
                            android.graphics.BitmapFactory.Options().apply { inSampleSize = 4 }
                        )
                    }
                }
            }.getOrNull()
        }
    }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center
    ) {
        val image = bitmap
        if (image != null) {
            Image(
                bitmap = image.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Icon(
                imageVector = Icons.Filled.Image,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(26.dp)
            )
        }
    }
}

/** Фотография товара из локального хранилища. */
@Composable
fun PurchasePhoto(path: String?, modifier: Modifier = Modifier) {    val bitmap by produceState<android.graphics.Bitmap?>(initialValue = null, path) {
        value = path?.takeIf { File(it).exists() }?.let {
            runCatching {
                android.graphics.BitmapFactory.decodeFile(
                    it,
                    android.graphics.BitmapFactory.Options().apply { inSampleSize = 4 }
                )
            }.getOrNull()
        }
    }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center
    ) {
        val image = bitmap
        if (image != null) {
            Image(
                bitmap = image.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Icon(
                imageVector = Icons.Filled.Image,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(26.dp)
            )
        }
    }
}

/** Карточка товара: фотография, название, магазин, цена, статус и приоритет. */
@Composable
fun PurchaseItemCard(
    item: PurchaseItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.Top
            ) {
                PurchasePhoto(
                    path = item.mainPhotoPath,
                    modifier = Modifier.size(72.dp)
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (item.shopName.isNotBlank()) {
                        Text(
                            text = item.shopName,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        text = item.price.formatPrice(),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                if (item.isFavorite) {
                    Icon(
                        imageVector = Icons.Filled.Favorite,
                        contentDescription = "В избранном",
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                MarketplaceBadge(marketplace = item.marketplace)
                StatusBadge(status = item.status)
                PriorityBadge(priority = item.priority)
                if (item.rating != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.Star,
                            contentDescription = null,
                            tint = Color(0xFFE0A800),
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = " ${item.rating}" + (item.reviewCount?.let { " ($it)" } ?: ""),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

/** Компактная строка товара. */
@Composable
fun PurchaseItemRow(
    item: PurchaseItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        PurchasePhoto(
            path = item.mainPhotoPath,
            modifier = Modifier.size(46.dp)
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = item.title,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = buildString {
                    append(item.price.formatPrice())
                    if (item.shopName.isNotBlank()) append(" · ${item.shopName}")
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Column(horizontalAlignment = Alignment.End) {
            MarketplaceBadge(marketplace = item.marketplace)
            Spacer8()
            PriorityBadge(priority = item.priority)
            Spacer8()
            StatusBadge(status = item.status)
        }
    }
}

/** Отступ между элементами. */
@Composable
private fun Spacer8() {
    Box(modifier = Modifier.height(4.dp).width(1.dp))
}

/** Заголовок раздела на экране. */
@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        modifier = modifier.padding(top = 6.dp, bottom = 2.dp)
    )
}

/** Поле «показывать в одну колонку». */
@Composable
fun EmptyState(text: String, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 28.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
