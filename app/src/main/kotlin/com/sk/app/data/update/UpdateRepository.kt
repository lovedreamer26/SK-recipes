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
 * Фоновая проверка идёт при запуске и молчит: если новой версии нет или
 * проверить не удалось, состояние не меняется и пользователь ничего
 * не видит. Ручная проверка из настроек, наоборот, всегда даёт ответ —
 * и называет настоящую причину отказа, а не всегда «нет интернета».
 */
class UpdateRepository(
    private val source: ReleaseSource,
    private val currentVersion: String,
    private val throttleMs: Long = DEFAULT_THROTTLE_MS
) {

    private val _state = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state: StateFlow<UpdateState> = _state.asStateFlow()

    private var lastCheckAt: Long = 0L

    /** Пауза после отказа по лимиту: дальше пробовать бессмысленно. */
    private var cooldownUntil: Long = 0L

    /** Последний успешно найденный релиз — переживает неудачные проверки. */
    private var lastKnownRelease: ReleaseInfo? = null

    /** Версия установленного приложения. */
    val installedVersion: String get() = currentVersion

    /**
     * Тихую проверку: результат появляется только если вышла новая версия.
     *
     * Повторные проверки в пределах короткого промежутка не выполняются —
     * так приложение не расходует лимит запросов к GitHub.
     */
    suspend fun checkSilently(now: Long = System.currentTimeMillis()) {
        if (now < cooldownUntil) return
        if (now - lastCheckAt < throttleMs) return
        lastCheckAt = now
        when (val result = source.check()) {
            is UpdateCheckResult.Found -> {
                lastKnownRelease = result.release
                if (AppVersion.isNewer(result.release.version, currentVersion)) {
                    _state.value = UpdateState.Available(result.release)
                }
            }
            is UpdateCheckResult.RateLimited -> {
                cooldownUntil = now + RATE_LIMIT_COOLDOWN_MS
                rememberKnownRelease()
            }
            else -> Unit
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
        val result = when (val check = source.check()) {
            is UpdateCheckResult.Found -> {
                lastKnownRelease = check.release
                if (AppVersion.isNewer(check.release.version, currentVersion)) {
                    UpdateState.Available(check.release)
                } else {
                    UpdateState.UpToDate(currentVersion)
                }
            }
            is UpdateCheckResult.RateLimited -> {
                cooldownUntil = System.currentTimeMillis() + RATE_LIMIT_COOLDOWN_MS
                knownReleaseState() ?: UpdateState.Failed(MESSAGE_RATE_LIMIT)
            }
            is UpdateCheckResult.NoRelease -> {
                knownReleaseState() ?: UpdateState.Failed(MESSAGE_NO_RELEASE)
            }
            is UpdateCheckResult.NoNetwork -> {
                knownReleaseState() ?: UpdateState.Failed(MESSAGE_NO_NETWORK)
            }
            is UpdateCheckResult.Unexpected -> {
                knownReleaseState() ?: UpdateState.Failed(MESSAGE_UNEXPECTED)
            }
        }
        _state.value = result
        return result
    }

    /**
     * Состояние по последнему найденному релизу: найденное обновление
     * не должно пропадать из-за временной ошибки сети или лимита запросов.
     */
    private fun knownReleaseState(): UpdateState? {
        val known = lastKnownRelease ?: return null
        return if (AppVersion.isNewer(known.version, currentVersion)) UpdateState.Available(known) else null
    }

    /** Тихое обновление состояния по сохранённому релизу. */
    private fun rememberKnownRelease() {
        val state = knownReleaseState() ?: return
        _state.value = state
    }

    companion object {
        /** Пауза между фоновыми проверками: четыре проверки в час достаточно. */
        const val DEFAULT_THROTTLE_MS = 15 * 60 * 1000L

        /** Пауза после отказа по лимиту запросов GitHub. */
        const val RATE_LIMIT_COOLDOWN_MS = 30 * 60 * 1000L

        const val MESSAGE_NO_NETWORK = "Нет доступа в интернет."
        const val MESSAGE_RATE_LIMIT =
            "GitHub временно ограничил число запросов. Попробуйте позже."
        const val MESSAGE_NO_RELEASE = "На GitHub пока нет опубликованных версий."
        const val MESSAGE_UNEXPECTED = "Не удалось проверить обновления."
    }
}
