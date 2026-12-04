package com.sk.app.ui.share

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sk.app.AppContainer
import com.sk.app.data.share.ShareCodec
import com.sk.app.data.share.ShareFormatException
import com.sk.app.data.share.ShareImportResult
import com.sk.app.data.share.ShareMessage
import com.sk.app.data.share.SharePacket
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Состояние экрана получения содержимого из сообщения. */
data class ShareImportUiState(
    val text: String = "",
    /** Разобранное содержимое — предпросмотр перед импортом. */
    val packet: SharePacket? = null,
    val error: String? = null,
    val isImporting: Boolean = false,
    val imported: ShareImportResult? = null
)

class ShareImportViewModel(private val container: AppContainer) : ViewModel() {

    private val _state = MutableStateFlow(ShareImportUiState())
    val state: StateFlow<ShareImportUiState> = _state.asStateFlow()

    /** Текст, пришедший из мессенджера: подхватывается при открытии экрана. */
    fun takeIncomingText(): String? = container.shareSession.takePendingText()

    fun setText(value: String) {
        _state.value = _state.value.copy(text = value, packet = null, error = null)
    }

    /** Вставка из буфера обмена. */
    fun pasteFromClipboard(context: Context) {
        val text = ShareActions.readClipboard(context)
        if (text.isNullOrBlank()) {
            _state.value = _state.value.copy(error = "В буфере обмена нет текста")
            return
        }
        _state.value = _state.value.copy(text = text, packet = null, error = null)
        parse()
    }

    /** Разбор сообщения: показываем, что именно будет импортировано. */
    fun parse() {
        val text = _state.value.text
        if (text.isBlank()) {
            _state.value = _state.value.copy(error = "Вставьте сообщение с данными SK Recipes", packet = null)
            return
        }
        val packet = try {
            ShareCodec.decodeOrThrow(text)
        } catch (e: ShareFormatException) {
            _state.value = _state.value.copy(error = e.message, packet = null)
            return
        }
        _state.value = _state.value.copy(packet = packet, error = null)
    }

    /** Импорт разобранного сообщения. */
    fun import(onDone: (ShareImportResult) -> Unit) {
        val packet = _state.value.packet ?: return
        if (_state.value.isImporting) return
        _state.value = _state.value.copy(isImporting = true, error = null)
        viewModelScope.launch {
            val result = container.shareImporter.import(packet)
            _state.value = _state.value.copy(isImporting = false, imported = result)
            if (result.isSuccess) onDone(result) else {
                _state.value = _state.value.copy(error = result.error)
            }
        }
    }

    /** Человекочитаемое содержимое сообщения — для предпросмотра. */
    fun preview(packet: SharePacket): String = ShareMessage.preview(packet)
}
