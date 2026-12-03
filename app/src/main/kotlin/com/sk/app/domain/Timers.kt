package com.sk.app.domain

/**
 * Состояние таймера, независимое от способа хранения.
 * Отсчёт ведётся по абсолютному времени окончания, поэтому корректно
 * продолжается после сворачивания приложения, блокировки экрана
 * и перезапуска процесса.
 */
data class TimerSnapshot(
    val totalSeconds: Int,
    val remainingSeconds: Int,
    /** Момент фактического окончания (epoch millis). null — таймер на паузе. */
    val endsAt: Long?,
    val state: String,
    val createdAt: Long = 0
) {
    companion object {
        const val RUNNING = "running"
        const val PAUSED = "paused"
        const val FINISHED = "finished"
    }
}

object TimerMath {

    /**
     * Остаток времени в секундах на момент now.
     * Округление вверх: только что запущенный таймер показывает полную длительность,
     * а не на секунду меньше.
     */
    fun remainingSeconds(timer: TimerSnapshot, now: Long): Int {
        if (timer.state != TimerSnapshot.RUNNING) return timer.remainingSeconds.coerceAtLeast(0)
        val endsAt = timer.endsAt ?: return timer.remainingSeconds.coerceAtLeast(0)
        val millis = (endsAt - now).coerceAtLeast(0L)
        return ((millis + 999) / 1000L).toInt()
    }

    /** Остаток времени в миллисекундах — для плавного отсчёта в интерфейсе. */
    fun remainingMillis(timer: TimerSnapshot, now: Long): Long {
        if (timer.state != TimerSnapshot.RUNNING) return timer.remainingSeconds.coerceAtLeast(0) * 1000L
        val endsAt = timer.endsAt ?: return timer.remainingSeconds.coerceAtLeast(0) * 1000L
        return (endsAt - now).coerceAtLeast(0L)
    }

    /** Наступило ли время окончания. */
    fun isDue(endsAt: Long?, now: Long): Boolean = endsAt != null && endsAt <= now

    /** Пауза: остаток фиксируется, абсолютное время сбрасывается. */
    fun paused(timer: TimerSnapshot, now: Long): TimerSnapshot =
        timer.copy(remainingSeconds = remainingSeconds(timer, now), endsAt = null, state = TimerSnapshot.PAUSED)

    /** Продолжение: абсолютное время снова задаётся от текущего момента. */
    fun resumed(timer: TimerSnapshot, now: Long): TimerSnapshot {
        val rest = timer.remainingSeconds.coerceAtLeast(1)
        return timer.copy(remainingSeconds = rest, endsAt = now + rest * 1000L, state = TimerSnapshot.RUNNING)
    }

    /** Добавление времени к активному таймеру. */
    fun withAddedTime(timer: TimerSnapshot, seconds: Int, now: Long): TimerSnapshot {
        val rest = (remainingSeconds(timer, now) + seconds).coerceAtLeast(1)
        return timer.copy(remainingSeconds = rest, endsAt = now + rest * 1000L, state = TimerSnapshot.RUNNING)
    }

    /** Новая длительность. */
    fun withDuration(timer: TimerSnapshot, seconds: Int, now: Long): TimerSnapshot {
        val rest = seconds.coerceAtLeast(1)
        return timer.copy(
            totalSeconds = rest,
            remainingSeconds = rest,
            endsAt = now + rest * 1000L,
            state = TimerSnapshot.RUNNING
        )
    }

    fun finished(timer: TimerSnapshot): TimerSnapshot =
        timer.copy(state = TimerSnapshot.FINISHED, endsAt = null, remainingSeconds = 0)
}
