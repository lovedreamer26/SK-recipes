package com.sk.app.ui.receipts

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.sk.app.ui.common.appContainer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@Composable
internal fun ReceiptPhotoPicker(viewModel: ReceiptsViewModel, onCreated: (Long) -> Unit) {
    val context = LocalContext.current
    val storage = appContainer().photoStorage
    val scope = rememberCoroutineScope()
    var choose by rememberSaveable { mutableStateOf(false) }
    var cameraPath by rememberSaveable { mutableStateOf<String?>(null) }
    var photoPath by rememberSaveable { mutableStateOf<String?>(null) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val camera = rememberLauncherForActivityResult(remember {
        object : ActivityResultContracts.TakePicture() {
            override fun createIntent(context: Context, input: Uri): Intent =
                super.createIntent(context, input).apply {
                    clipData = ClipData.newRawUri("Фото чека", input)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
                }
        }
    }) { taken ->
        val file = cameraPath?.let(::File)
        cameraPath = null
        if (taken && file != null && file.length() > 0) {
            photoPath?.let { File(it).delete() }
            photoPath = file.path
            choose = false
        } else {
            file?.delete()
            if (taken) error = "Камера не сохранила снимок. Попробуйте ещё раз."
        }
    }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            busy = true
            scope.launch {
                val path = withContext(Dispatchers.IO) { storage.stageReceiptImage(uri) }
                busy = false
                if (path == null) {
                    error = "Не удалось открыть выбранное фото."
                } else {
                    photoPath?.let { File(it).delete() }
                    photoPath = path
                    choose = false
                }
            }
        }
    }
    fun takePicture() {
        var file: File? = null
        try {
            file = File.createTempFile("camera_", ".jpg", storage.receiptCaptureDirectory())
            cameraPath = file.absolutePath
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            camera.launch(uri)
        } catch (_: Exception) {
            file?.delete()
            cameraPath = null
            error = "Не удалось открыть камеру. Можно выбрать снимок из галереи."
        }
    }

    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        OutlinedButton(onClick = { choose = true; error = null }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Filled.AddPhotoAlternate, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Добавить чек")
        }
        error?.takeIf { photoPath == null }?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    }
    if (choose && photoPath == null && cameraPath == null) {
        AlertDialog(
            onDismissRequest = { if (!busy) choose = false },
            title = { Text("Добавить чек") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { error = null; takePicture() }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                        Text("Сфотографировать чек")
                    }
                    OutlinedButton(
                        onClick = {
                            error = null
                            gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        enabled = !busy, modifier = Modifier.fillMaxWidth()
                    ) { Text("Выбрать из галереи") }
                    error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { choose = false }, enabled = !busy) { Text("Отмена") } }
        )
    }

    val preview = photoPath
    if (preview != null && cameraPath == null) {
        fun discard() {
            File(preview).delete()
            photoPath = null
            error = null
        }
        AlertDialog(
            onDismissRequest = { if (!busy) discard() },
            title = { Text("Предпросмотр чека") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ReceiptPhoto(preview, modifier = Modifier.fillMaxWidth().height(270.dp))
                    OutlinedButton(onClick = { error = null; takePicture() }, enabled = !busy) { Text("Переснять") }
                    error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    busy = true
                    viewModel.addReceipt(Uri.fromFile(File(preview)), onCreated = { id ->
                        discard()
                        busy = false
                        onCreated(id)
                    }, onFailure = {
                        busy = false
                        error = "Не удалось сохранить снимок. Проверьте фото или переснимите его."
                    })
                }, enabled = !busy) { Text(if (busy) "Сохранение…" else "Использовать фото") }
            },
            dismissButton = { TextButton(onClick = { discard() }, enabled = !busy) { Text("Отмена") } }
        )
    }
}

/** Limits preview memory without changing the saved image. */
@Composable
internal fun ReceiptPhoto(path: String, modifier: Modifier = Modifier.fillMaxWidth().height(320.dp)) {
    val bitmap by produceState<Pair<android.graphics.Bitmap?, Boolean>>(null to false, path) {
        value = withContext(Dispatchers.IO) {
            val file = File(path)
            val image = runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    ImageDecoder.decodeBitmap(ImageDecoder.createSource(file)) { decoder, info, _ ->
                        val size = info.size
                        val max = maxOf(size.width, size.height)
                        if (max > 1600) decoder.setTargetSampleSize((max + 1599) / 1600)
                    }
                } else {
                    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeFile(file.path, options)
                    options.inJustDecodeBounds = false
                    options.inSampleSize = ((maxOf(options.outWidth, options.outHeight) + 1599) / 1600).coerceAtLeast(1)
                    BitmapFactory.decodeFile(file.path, options)
                }
            }.getOrNull()
            image to true
        }
    }
    val image = bitmap.first
    if (image != null) {
        Image(image.asImageBitmap(), contentDescription = "Фотография чека",
            contentScale = ContentScale.Fit, modifier = modifier)
    } else if (bitmap.second) Text("Фотография чека не найдена или повреждена")
}

internal fun shareReceiptPhoto(context: Context, path: String): Boolean {
    val file = File(path)
    if (!file.isFile) return false
    return try {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = context.contentResolver.getType(uri)?.takeIf { it.startsWith("image/") } ?: "image/*"
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = ClipData.newRawUri("Фотография чека", uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Поделиться фотографией чека"))
        true
    } catch (_: ActivityNotFoundException) {
        false
    } catch (_: IllegalArgumentException) {
        false
    } catch (_: SecurityException) {
        false
    }
}
