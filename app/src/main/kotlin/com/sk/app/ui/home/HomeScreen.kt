package com.sk.app.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Kitchen
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Work
import com.sk.app.ui.nav.Routes
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/**
 * Тематический раздел приложения.
 *
 * Раздел без маршрута — заготовка: он показывается, но не открывается.
 */
data class AppSection(
    val route: String?,
    val title: String,
    val description: String,
    val icon: ImageVector,
    val accent: Color,
    val enabled: Boolean = true,
    val badge: String? = null
)

/** Акцентные цвета разделов. */
object SectionAccents {
    val Kitchen = Color(0xFFE07B39)
    val Finance = Color(0xFF2E9E6B)
    val Leisure = Color(0xFF7A5AF8)
    val Purchases = Color(0xFF00897B)
    val Notes = Color(0xFF557F8A)
    val Games = Color(0xFF9669A8)
    val Work = Color(0xFF8A7650)
}

/**
 * Главный экран приложения.
 *
 * Приложение стало набором тематических разделов: кухня, финансы (в
 * разработке) и досуг. Переход между разделами происходит внутри одного
 * приложения.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    sections: List<AppSection>,
    onOpenSection: (AppSection) -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text("SK") },
                actions = {
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Filled.Settings, contentDescription = "Настройки")
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Text(
                    text = "Выберите раздел",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 2.dp)
                )
            }
            items(sections, key = { it.title }) { section ->
                SectionCard(section = section, onClick = { onOpenSection(section) })
            }
        }
    }
}

/** Карточка тематического раздела. */
@Composable
private fun SectionCard(section: AppSection, onClick: () -> Unit) {
    val shape = RoundedCornerShape(22.dp)
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (section.enabled) Modifier.clickable(onClick = onClick) else Modifier)
            .semantics { contentDescription = "Открыть раздел ${section.title}" },
        shape = shape,
        color = section.accent.copy(alpha = 0.10f),
        tonalElevation = 0.dp
    ) {
        Row(
            modifier = Modifier.padding(18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .background(section.accent.copy(alpha = 0.18f), RoundedCornerShape(18.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = section.icon,
                    contentDescription = null,
                    tint = section.accent,
                    modifier = Modifier.size(30.dp)
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = section.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = section.description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (section.badge != null) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = section.accent.copy(alpha = 0.18f)
                    ) {
                        Text(
                            text = section.badge,
                            style = MaterialTheme.typography.labelSmall,
                            color = section.accent,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }
            if (section.enabled) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = section.accent
                )
            }
        }
    }
}

/** Разделы приложения. */
fun defaultSections(
    kitchenRoute: String,
    leisureRoute: String,
    purchasesRoute: String,
    financeRoute: String
): List<AppSection> = listOf(
    AppSection(
        route = kitchenRoute,
        title = "Кухня",
        description = "Рецепты, каталоги, продукты, цены, списки покупок, таймеры и чеки",
        icon = Icons.Filled.Kitchen,
        accent = SectionAccents.Kitchen
    ),
    AppSection(
        route = purchasesRoute,
        title = "Покупки",
        description = "Планирование покупок, импорт товаров по ссылке, сравнение и история цен",
        icon = Icons.Filled.ShoppingCart,
        accent = SectionAccents.Purchases
    ),
    AppSection(
        route = financeRoute,
        title = "Финансы",
        description = "Кошелёк, доходы, расходы, обязательные платежи, бюджет и статистика",
        icon = Icons.Filled.Payments,
        accent = SectionAccents.Finance
    ),
    AppSection(
        route = leisureRoute,
        title = "Что посмотреть?",
        description = "Фильмы и сериалы, рейтинги IMDb и личные списки просмотра",
        icon = Icons.Filled.Movie,
        accent = SectionAccents.Leisure
    ),
    AppSection(Routes.PERSONAL_NOTES, "Заметник", "Дневник, заметки, задачи, цели и книги", Icons.Filled.EditNote, SectionAccents.Notes),
    AppSection(Routes.PERSONAL_GAMES, "Игры", "Библиотека и личный игровой архив", Icons.Filled.SportsEsports, SectionAccents.Games),
    AppSection(Routes.PERSONAL_WORK, "Работа", "Рабочие пространства и материалы", Icons.Filled.Work, SectionAccents.Work)
)
