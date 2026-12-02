package com.sk.app.ui.cooking

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sk.app.AppContainer
import com.sk.app.data.db.entity.ActiveTimerEntity
import com.sk.app.data.repo.CookingSnapshot
import com.sk.app.data.repo.SnapshotStep
import com.sk.app.data.repo.SnapshotTimer
import com.sk.app.domain.Units
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class CookingUiState(
    val sessionId: Long? = null,
    val snapshot: CookingSnapshot? = null,
    val currentStep: Int = 0,
    val completedSteps: Set<Int> = emptySet(),
    val servings: Int = 1,
    val timers: List<ActiveTimerEntity> = emptyList(),
    val keepScreenOn: Boolean = true,
    val isActive: Boolean = false
)

class CookingViewModel(
    private val container: AppContainer,
    private val recipeId: Long?
) : ViewModel() {

    private val localState = MutableStateFlow(LocalState())

    private data class LocalState(
        val currentStep: Int = 0,
        val completedSteps: Set<Int> = emptySet(),
        val sessionId: Long? = null
    )

    val state: StateFlow<CookingUiState> = combine(
        container.cooking.observeActiveSession(),
        container.cooking.observeTimers(),
        container.settings.settings,
        localState
    ) { session, timers, settings, local ->
        val snapshot = session?.let { container.cooking.decodeSnapshot(it) }
        CookingUiState(
            sessionId = session?.id ?: local.sessionId,
            snapshot = snapshot,
            currentStep = local.currentStep,
            completedSteps = local.completedSteps,
            servings = session?.servings ?: snapshot?.servings ?: 1,
            timers = timers,
            keepScreenOn = settings.keepScreenOn,
            isActive = session != null
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CookingUiState())

    /** Старт сеанса: снимок шагов сохраняется, дальнейшие правки рецепта его не затронут. */
    fun startSession(recipeId: Long, servings: Int, onStarted: () -> Unit = {}) {
        viewModelScope.launch {
            val id = container.cooking.startSession(recipeId, servings)
            if (id != null) {
                localState.value = LocalState(sessionId = id)
                onStarted()
            }
        }
    }

    /** Возобновление сохранённого сеанса. */
    fun resumeSession() {
        viewModelScope.launch {
            val session = container.cooking.getActiveSession() ?: return@launch
            val completed = session.completedSteps.split(",")
                .mapNotNull { it.trim().toIntOrNull() }
                .toSet()
            localState.value = LocalState(
                currentStep = session.currentStep,
                completedSteps = completed,
                sessionId = session.id
            )
        }
    }

    fun goToStep(index: Int) {
        val steps = state.value.snapshot?.steps ?: return
        val target = index.coerceIn(0, steps.lastIndex)
        localState.value = localState.value.copy(currentStep = target)
        persistProgress()
    }

    fun nextStep() {
        val steps = state.value.snapshot?.steps ?: return
        if (localState.value.currentStep < steps.lastIndex) {
            localState.value = localState.value.copy(currentStep = localState.value.currentStep + 1)
            persistProgress()
        }
    }

    fun previousStep() {
        if (localState.value.currentStep > 0) {
            localState.value = localState.value.copy(currentStep = localState.value.currentStep - 1)
            persistProgress()
        }
    }

    fun toggleStepDone(index: Int) {
        val completed = localState.value.completedSteps.toMutableSet()
        if (!completed.add(index)) completed.remove(index)
        localState.value = localState.value.copy(completedSteps = completed)
        persistProgress()
    }

    fun markAllDone() {
        val steps = state.value.snapshot?.steps ?: return
        localState.value = localState.value.copy(completedSteps = steps.indices.toSet())
        persistProgress()
    }

    private fun persistProgress() {
        val sessionId = localState.value.sessionId ?: state.value.sessionId ?: return
        viewModelScope.launch {
            container.cooking.updateProgress(sessionId, localState.value.currentStep, localState.value.completedSteps)
        }
    }

    fun finishSession() {
        val sessionId = localState.value.sessionId ?: state.value.sessionId
        viewModelScope.launch {
            sessionId?.let { container.cooking.finishSession(it) }
            localState.value = LocalState()
        }
    }

    // --------------------------------------------------------------- таймеры

    fun startTimer(template: SnapshotTimer, sessionId: Long?, onCreated: (ActiveTimerEntity) -> Unit = {}) {
        viewModelScope.launch {
            val timer = container.cooking.createTimer(sessionId, template.name, template.durationSeconds)
            com.sk.app.cooking.TimerScheduler.schedule(
                container.appContext,
                timer.id,
                timer.endsAt ?: System.currentTimeMillis()
            )
            onCreated(timer)
        }
    }

    fun createCustomTimer(name: String, minutes: Int, sessionId: Long?, onCreated: (ActiveTimerEntity) -> Unit = {}) {
        viewModelScope.launch {
            val timer = container.cooking.createTimer(sessionId, name, minutes * 60)
            com.sk.app.cooking.TimerScheduler.schedule(
                container.appContext,
                timer.id,
                timer.endsAt ?: System.currentTimeMillis()
            )
            onCreated(timer)
        }
    }

    fun pauseTimer(id: Long) {
        viewModelScope.launch {
            container.cooking.pauseTimer(id)
            com.sk.app.cooking.TimerScheduler.cancel(container.appContext, id)
        }
    }

    fun resumeTimer(id: Long) {
        viewModelScope.launch {
            container.cooking.resumeTimer(id)
            val timer = container.cooking.timerById(id)
            timer?.endsAt?.let {
                com.sk.app.cooking.TimerScheduler.schedule(container.appContext, id, it)
            }
        }
    }

    fun stopTimer(id: Long) {
        viewModelScope.launch {
            container.cooking.stopTimer(id)
            com.sk.app.cooking.TimerScheduler.cancel(container.appContext, id)
        }
    }

    fun addTime(id: Long, seconds: Int) {
        viewModelScope.launch {
            container.cooking.addTime(id, seconds)
            val timer = container.cooking.timerById(id)
            timer?.endsAt?.let {
                com.sk.app.cooking.TimerScheduler.schedule(container.appContext, id, it)
            }
        }
    }

    fun setDuration(id: Long, seconds: Int) {
        viewModelScope.launch {
            container.cooking.setDuration(id, seconds)
            val timer = container.cooking.timerById(id)
            timer?.endsAt?.let {
                com.sk.app.cooking.TimerScheduler.schedule(container.appContext, id, it)
            }
        }
    }

    fun renameTimer(id: Long, name: String) {
        viewModelScope.launch { container.cooking.renameTimer(id, name) }
    }

    fun deleteTimer(id: Long) {
        viewModelScope.launch {
            container.cooking.deleteTimer(id)
            com.sk.app.cooking.TimerScheduler.cancel(container.appContext, id)
        }
    }

    fun remainingSeconds(timer: ActiveTimerEntity): Int = container.cooking.remainingSeconds(timer)

    fun remainingMillis(timer: ActiveTimerEntity): Long = container.cooking.remainingMillis(timer)

    fun unitTitle(code: String) = Units.title(code)

    fun steps(): List<SnapshotStep> = state.value.snapshot?.steps.orEmpty()

    fun stepTimers(step: SnapshotStep): List<SnapshotTimer> = step.timers
}

