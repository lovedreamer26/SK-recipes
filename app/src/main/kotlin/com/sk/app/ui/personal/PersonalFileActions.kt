package com.sk.app.ui.personal

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import com.sk.app.personal.PersonalAttachment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

internal class PersonalFileActions(
    val files: (String) -> Unit,
    val image: (String) -> Unit,
    val camera: (String) -> Unit,
    val export: (PersonalAttachment) -> Unit
)

/**
 * Register launchers outside the locked/editor UI branches. An already authorized
 * operation can finish while the editor is hidden, without revealing its contents.
 */
@Composable
internal fun rememberPersonalFileActions(vm: PersonalViewModel): PersonalFileActions {
    val context = LocalContext.current
    var pendingFile by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingImage by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingCamera by rememberSaveable { mutableStateOf<String?>(null) }
    var cameraName by rememberSaveable { mutableStateOf<String?>(null) }
    var exportId by rememberSaveable { mutableStateOf<String?>(null) }
    val cameraDir = remember(context) { File(context.cacheDir, "personal-camera").apply { mkdirs() } }
    val files = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        val id = pendingFile; pendingFile = null
        if (id != null) uris.forEach { vm.attach(id, it) }
    }
    val image = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val id = pendingImage; pendingImage = null
        if (id != null && uri != null) vm.attach(id, uri)
    }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val id = pendingCamera; pendingCamera = null
        val name = cameraName; cameraName = null
        val source = name?.takeIf { it.startsWith("personal-") && it.endsWith(".jpg") && File(it).name == it }?.let { File(cameraDir, it) }
        if (ok && id != null && source != null) vm.run {
            try {
                withContext(Dispatchers.IO) {
                    source.inputStream().use { vm.repository.importStream(id, "Фото_${System.currentTimeMillis()}.jpg", "image/jpeg", it) }
                }
            } finally { source.delete() }
        } else source?.delete()
    }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        val id = exportId; exportId = null
        if (uri != null && id != null) vm.run {
            withContext(Dispatchers.IO) {
                val file = vm.repository.file(id)
                context.contentResolver.openOutputStream(uri, "w")?.use { out -> file.inputStream().use { it.copyTo(out) } }
                    ?: error("Не удалось записать файл")
            }
        }
    }
    fun failure(e: Throwable) { vm.reportError(e.localizedMessage ?: "Действие недоступно") }
    return PersonalFileActions(
        files = { id ->
            pendingFile = id
            runCatching { files.launch(arrayOf("*/*")) }.onFailure { pendingFile = null; failure(it) }
        },
        image = { id ->
            pendingImage = id
            runCatching { image.launch(arrayOf("image/*")) }.onFailure { pendingImage = null; failure(it) }
        },
        camera = { id ->
            runCatching {
                val f = File.createTempFile("personal-", ".jpg", cameraDir)
                pendingCamera = id; cameraName = f.name
                camera.launch(FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", f))
            }.onFailure {
                cameraName?.let { File(cameraDir, it).delete() }; cameraName = null; pendingCamera = null; failure(it)
            }
        },
        export = { attachment ->
            exportId = attachment.id
            runCatching { export.launch(attachment.name) }.onFailure { exportId = null; failure(it) }
        }
    )
}
