package com.sk.app.ui.receipts

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sk.app.domain.Money
import com.sk.app.ui.common.EmptyState
import com.sk.app.ui.common.skViewModel
import com.sk.app.ui.create.openChatGpt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Раздел «Чеки»: загруженные фотографии чеков и скриншоты заказов.
 *
 * Здесь же — кнопка распознавания чека через ChatGPT: приложение готовит
 * промт, копирует его в буфер и открывает чат.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReceiptsScreen(
    onOpenReceipt: (Long) -> Unit
) {
    val viewModel = skViewModel { ReceiptsViewModel(it) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var deleteTarget by remember { mutableStateOf<ReceiptUi?>(null) }
    var pendingPick by remember { mutableStateOf(false) }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.addReceipt(uri) { id -> onOpenReceipt(id) }
        } else if (pendingPick) {
            scope.launch { snackbar.showSnackbar("Чек не добавлен: фотография не выбрана") }
        }
        pendingPick = false
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Чеки") }
            )
        },
        snackbarHost = { SnackbarHost(snackbar) }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            OutlinedButton(
                onClick = {
                    pendingPick = true
                    photoPicker.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)
            ) {
                Icon(
                    Icons.Filled.AddPhotoAlternate,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text("Загрузить фото чека", style = MaterialTheme.typography.labelLarge)
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (state.items.isEmpty()) {
                    item {
                        EmptyState(
                            title = "Чеков пока нет",
                            message = "Загрузите фотографию чека из магазина или скриншот " +
                                "заказа из интернет-магазина, а затем распознайте его через ChatGPT.",
                            icon = Icons.AutoMirrored.Filled.ReceiptLong
                        )
                    }
                }
                items(state.items, key = { it.id }) { receipt ->
                    ReceiptCard(
                        receipt = receipt,
                        onOpen = { onOpenReceipt(receipt.id) },
                        onRecognize = {
                            scope.launch {
                                val prompt = viewModel.buildPrompt(receipt.id)
                                clipboard.setText(AnnotatedString(prompt))
                                snackbar.showSnackbar(
                                    "Промт скопирован — вставьте его в чат и прикрепите фото чека"
                                )
                                delay(1200)
                                openChatGpt(context)
                            }
                        },
                        onDelete = { deleteTarget = receipt }
                    )
                }
                item { Spacer(Modifier.height(24.dp)) }
            }
        }
    }

    deleteTarget?.let { receipt ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("Удалить чек?") },
            text = {
                Text("Фотография чека и его позиции будут удалены. Цены продуктов останутся.")
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.deleteReceipt(receipt.id)
                    deleteTarget = null
                }) { Text("Удалить") }
            },
            dismissButton = { TextButton(onClick = { deleteTarget = null }) { Text("Отмена") } }
        )
    }
}

/** Карточка чека в списке: фото, магазин, сумма и действия. */
@Composable
private fun ReceiptCard(
    receipt: ReceiptUi,
    onOpen: () -> Unit,
    onRecognize: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ReceiptThumbnail(receipt.photoPath)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = receipt.store.ifBlank { "Чек без магазина" },
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = receipt.purchasedAt?.let { formatDate(it) } ?: "дата не распознана",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = if (receipt.total != null) {
                            Money.format(receipt.total, receipt.currency)
                        } else {
                            "сумма не распознана"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Medium
                    )
                    if (receipt.isRecognized) {
                        Text(
                            text = "· позиций: ${receipt.itemCount}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                IconButton(onClick = onRecognize) {
                    Icon(
                        Icons.AutoMirrored.Filled.OpenInNew,
                        contentDescription = "Опознать чек через ChatGPT"
                    )
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Filled.Delete, contentDescription = "Удалить чек")
                }
            }
        }
    }
}

/** Миниатюра фотографии чека. */
@Composable
private fun ReceiptThumbnail(path: String?) {
    val bitmap = remember(path) {
        path?.takeIf { java.io.File(it).exists() }?.let {
            runCatching {
                android.graphics.BitmapFactory.decodeFile(
                    it,
                    android.graphics.BitmapFactory.Options().apply { inSampleSize = 4 }
                )
            }.getOrNull()
        }
    }
    Box(
        modifier = Modifier
            .size(64.dp)
            .clip(RoundedCornerShape(12.dp)),
        contentAlignment = Alignment.Center
    ) {
        if (bitmap != null) {
            androidx.compose.foundation.Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = "Фото чека",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Icon(
                Icons.AutoMirrored.Filled.ReceiptLong,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(28.dp)
            )
        }
    }
}

/** Дата чека в понятном виде. */
internal fun formatDate(millis: Long): String =
    SimpleDateFormat("d MMMM yyyy", Locale("ru")).format(Date(millis))
