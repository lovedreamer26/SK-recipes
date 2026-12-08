/*
 * Устаревший экран: раздел «Досуг» заменён на «Что посмотреть?» 2.0
 * (см. ui/leisure/watch). Этот файл оставлен как запасной вариант прежней
 * коллекции: маршрут снят, экран не открывается из навигации.
 */package com.sk.app.ui.leisure

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Movie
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
import com.sk.app.ui.home.SectionAccents

/**
 * Инструмент раздела «Досуг».
 *
 * Список инструментов вынесен в данные: новый инструмент добавляется
 * одной записью, главный экран для этого менять не нужно.
 */
data class LeisureTool(
    val route: String,
    val title: String,
    val description: String,
    val icon: ImageVector,
    val accent: Color
)

/** Раздел «Досуг»: список инструментов. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LeisureScreen(
    tools: List<LeisureTool>,
    onOpenTool: (LeisureTool) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text("Досуг") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад")
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            items(tools, key = { it.route }) { tool ->
                ToolCard(tool = tool, onClick = { onOpenTool(tool) })
            }
        }
    }
}

@Composable
private fun ToolCard(tool: LeisureTool, onClick: () -> Unit) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .semantics { contentDescription = "Открыть инструмент ${tool.title}" },
        shape = RoundedCornerShape(20.dp),
        color = tool.accent.copy(alpha = 0.10f)
    ) {
        Row(
            modifier = Modifier.padding(18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .background(tool.accent.copy(alpha = 0.18f), RoundedCornerShape(16.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = tool.icon,
                    contentDescription = null,
                    tint = tool.accent,
                    modifier = Modifier.size(28.dp)
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = tool.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = tool.description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/** Инструменты раздела «Досуг». */
fun defaultLeisureTools(watchlistRoute: String): List<LeisureTool> = listOf(
    LeisureTool(
        route = watchlistRoute,
        title = "Что посмотреть?",
        description = "Личная коллекция фильмов, сериалов и аниме: история, планы и оценки",
        icon = Icons.Filled.Movie,
        accent = SectionAccents.Leisure
    )
)
