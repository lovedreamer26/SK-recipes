package com.sk.app.data.update

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Состояние проверки обновлений. */
sealed interface UpdateState {
    /** Проверка ещё не выполнялась либо результат неважен. */
    data object Idle : UpdateState

    /** Идёт проверка — показывается только по ручному запросу. */
    data object Checking : UpdateState

    /** Вышла новая версия: приложение предлагает обновиться. */
    data class Available(val release: ReleaseInfo) : UpdateState

    /** Установленная версия самая свежая. */
    data class UpToDate(val version: String) : UpdateState

    /** Проверка не удалась. Показывается только по ручному запросу. */
    data class Failed(val message: String) : UpdateState
}

/**
 * Проверка обновлений приложения.
 *
 * Фоновая проверка идёт при запуске и молчит: если обновлений нет или
 * проверить не удалось, состояние не меняется и пользователь ничего
 * не видит. Ручная проверка из настроек, наоборот, всегда даёт ответ.
 */
class UpdateRepository(
    private val checker: UpdateChecker,
    private val currentVersion: String,
    private val throttleMs: Long = DEFAULT_THROTTLE_MS
) {

    private val _state = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state: StateFlow<UpdateState> = _state.asStateFlow()

    private var lastCheckAt: Long = 0L

    /** Версия установленного приложения. */
    val installedVersion: String get() = currentVersion

    /**
     * Тихую проверку: результат появляется только если вышла новая версия.
     *
     * Повторные проверки в пределах короткого промежутка не выполняются —
     * так приложение не расходует лимит запросов к GitHub.
     */
    suspend fun checkSilently(now: Long = System.currentTimeMillis()) {
        if (now - lastCheckAt < throttleMs) return
        lastCheckAt = now
        val release = checker.latestRelease() ?: return
        if (AppVersion.isNewer(release.version, currentVersion)) {
            _state.value = UpdateState.Available(release)
        }
    }

    /**
     * Ручная проверка: результат показывается пользователю всегда.
     *
     * Найденное ранее обновление не теряется, если сеть в этот раз недоступна.
     */
    suspend fun checkManually(): UpdateState {
        lastCheckAt = System.currentTimeMillis()
        _state.value = UpdateState.Checking
        val release = checker.latestRelease()
        val result = when {
            release == null -> when (val current = _state.value) {
                is UpdateState.Available -> current
                else -> UpdateState.Failed(
                    "Не удалось проверить обновления. Нужен доступ в интернет."
                )
            }
            AppVersion.isNewer(release.version, currentVersion) -> UpdateState.Available(release)
            else -> UpdateState.UpToDate(currentVersion)
        }
        _state.value = result
        return result
    }

    companion object {
        /** Пауза между фоновыми проверками: четыре проверки в час достаточно. */
        const val DEFAULT_THROTTLE_MS = 15 * 60 * 1000L
    }
}
