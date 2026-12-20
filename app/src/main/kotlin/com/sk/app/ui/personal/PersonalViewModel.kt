package com.sk.app.ui.personal

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sk.app.personal.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

class PersonalViewModel(val repository: PersonalRepository, val section: PersonalSection) : ViewModel() {
    val entries = repository.observe(section).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val attachments = repository.attachments(section).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    private val _message = MutableStateFlow<String?>(null)
    val message = _message.asStateFlow()
    private val _pending = MutableStateFlow(0)
    val pending = _pending.asStateFlow()
    fun dismissMessage() { _message.value = null }
    fun reportError(message: String) { _message.value = message }
    fun run(action: suspend () -> Unit) {
        _pending.update { it + 1 }
        viewModelScope.launch {
            try { action() } catch(e: CancellationException) { throw e } catch(e: Exception) {
                _message.value = e.localizedMessage ?: "Не удалось выполнить операцию"
            } finally { _pending.update { (it - 1).coerceAtLeast(0) } }
        }
    }
    fun create(area: String, kind: PersonalKind, parent: String?, title: String = "", open: (String) -> Unit = {}) = run {
        open(repository.create(section, area, kind, parent, title).id)
    }
    // Keep at most one waiting draft per entry. A long Room transaction cannot
    // leave hundreds of intermediate keystrokes ahead of the latest text.
    private val drafts = mutableMapOf<String, PersonalEntry>()
    private val saving = mutableSetOf<String>()
    fun save(entry: PersonalEntry) {
        drafts[entry.id] = entry
        if (!saving.add(entry.id)) return
        run {
            try {
                while (true) {
                    val latest = drafts.remove(entry.id) ?: break
                    repository.save(latest)
                }
            } finally { saving.remove(entry.id) }
        }
    }
    fun attach(entryId: String, uri: Uri) = run { repository.importUri(entryId, uri) }
}
