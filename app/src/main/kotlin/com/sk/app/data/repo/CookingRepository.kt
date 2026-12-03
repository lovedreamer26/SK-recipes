package com.sk.app.data.repo

import com.sk.app.data.db.SkDatabase
import com.sk.app.data.db.entity.ActiveTimerEntity
import com.sk.app.data.db.entity.CookingSessionEntity
import com.sk.app.domain.CostCalculator
import com.sk.app.domain.Units
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.coroutines.flow.Flow
import java.math.BigDecimal

@Serializable
data class SnapshotIngredient(
    val name: String,
    val quantity: String,
    val unit: String
)

@Serializable
data class SnapshotTimer(
    val name: String,
    val durationSeconds: Int
)

@Serializable
data class SnapshotStep(
    val order: Int,
    val title: String,
    val description: String,
    val ingredients: List<SnapshotIngredient> = emptyList(),
    val timers: List<SnapshotTimer> = emptyList()
)

@Serializable
data class CookingSnapshot(
    val recipeId: Long,
    val recipeName: String,
    val baseServings: Int,
    val servings: Int,
    val steps: List<SnapshotStep>
)

class CookingRepository(private val db: SkDatabase) {

    private val dao = db.cookingDao()
    private val recipeDao = db.recipeDao()
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    fun observeActiveSession(): Flow<CookingSessionEntity?> = dao.observeActiveSession()

    fun observeTimers(): Flow<List<ActiveTimerEntity>> = dao.observeTimers()

    suspend fun getActiveSession(): CookingSessionEntity? = dao.getActiveSession()

    suspend fun timerById(id: Long) = dao.timerById(id)

    suspend fun runningTimers() = dao.runningTimers()

    /**
     * Старт сеанса приготовления. Шаги сохраняются снимком — изменение рецепта
     * не повреждает уже начатый сеанс.
     */
    suspend fun startSession(recipeId: Long, servings: Int): Long? {
        val recipe = recipeDao.getById(recipeId) ?: return null
        val links = recipeDao.stepLinks(recipeId)
        val scale = CostCalculator.scaleFactor(recipe.recipe.baseServings.coerceAtLeast(1), servings.coerceAtLeast(1))

        val snapshot = CookingSnapshot(
            recipeId = recipeId,
            recipeName = recipe.recipe.name,
            baseServings = recipe.recipe.baseServings,
            servings = servings,
            steps = recipe.steps.map { step ->
                SnapshotStep(
                    order = step.orderIndex,
                    title = step.title,
                    description = step.description,
                    ingredients = links.filter { it.stepId == step.id }.mapNotNull { link ->
                        recipe.ingredients.find { it.id == link.ingredientId }
                    }.map { ing ->
                        SnapshotIngredient(
                            name = ing.name,
                            quantity = ing.quantity.multiply(scale)
                                .setScale(4, java.math.RoundingMode.HALF_UP).stripTrailingZeros().toPlainString(),
                            unit = ing.unit
                        )
                    },
                    timers = recipe.timers.filter { it.stepId == step.id }.map {
                        SnapshotTimer(name = it.name, durationSeconds = it.durationSeconds)
                    }
                )
            }
        )

        return dao.insertSession(
            CookingSessionEntity(
                recipeId = recipeId,
                snapshot = json.encodeToString(snapshot),
                servings = servings,
                currentStep = 0,
                completedSteps = "",
                startedAt = System.currentTimeMillis(),
                isActive = true
            )
        )
    }

    fun decodeSnapshot(session: CookingSessionEntity): CookingSnapshot? =
        runCatching { json.decodeFromString<CookingSnapshot>(session.snapshot) }.getOrNull()

    suspend fun updateProgress(sessionId: Long, currentStep: Int, completedSteps: Set<Int>) {
        dao.updateProgress(sessionId, currentStep, completedSteps.sorted().joinToString(","))
    }

    suspend fun finishSession(sessionId: Long) = dao.finishSession(sessionId, System.currentTimeMillis())

    suspend fun clearFinishedSessions() = dao.clearFinishedSessions()

    // --------------------------------------------------------------- таймеры

    suspend fun createTimer(
        sessionId: Long?,
        name: String,
        durationSeconds: Int,
        now: Long = System.currentTimeMillis()
    ): ActiveTimerEntity {
        val timer = ActiveTimerEntity(
            sessionId = sessionId,
            name = name.trim().ifEmpty { "Таймер" },
            totalSeconds = durationSeconds.coerceAtLeast(1),
            remainingSeconds = durationSeconds.coerceAtLeast(1),
            endsAt = now + durationSeconds.coerceAtLeast(1) * 1000L,
            state = "running",
            createdAt = now
        )
        val id = dao.insertTimer(timer)
        return timer.copy(id = id)
    }

    suspend fun pauseTimer(id: Long, now: Long = System.currentTimeMillis()) {
        val timer = dao.timerById(id) ?: return
        val remaining = remainingSeconds(timer, now)
        dao.updateTimer(
            timer.copy(
                remainingSeconds = remaining,
                endsAt = null,
                state = "paused"
            )
        )
    }

    suspend fun resumeTimer(id: Long, now: Long = System.currentTimeMillis()) {
        val timer = dao.timerById(id) ?: return
        dao.updateTimer(
            timer.copy(
                remainingSeconds = timer.remainingSeconds.coerceAtLeast(1),
                endsAt = now + timer.remainingSeconds.coerceAtLeast(1) * 1000L,
                state = "running"
            )
        )
    }

    suspend fun addTime(id: Long, seconds: Int, now: Long = System.currentTimeMillis()) {
        val timer = dao.timerById(id) ?: return
        val remaining = remainingSeconds(timer, now) + seconds
        dao.updateTimer(
            timer.copy(
                remainingSeconds = remaining.coerceAtLeast(1),
                endsAt = now + remaining.coerceAtLeast(1) * 1000L,
                state = "running"
            )
        )
    }

    suspend fun setDuration(id: Long, seconds: Int, now: Long = System.currentTimeMillis()) {
        val timer = dao.timerById(id) ?: return
        dao.updateTimer(
            timer.copy(
                totalSeconds = seconds.coerceAtLeast(1),
                remainingSeconds = seconds.coerceAtLeast(1),
                endsAt = now + seconds.coerceAtLeast(1) * 1000L,
                state = "running"
            )
        )
    }

    suspend fun renameTimer(id: Long, name: String) {
        val timer = dao.timerById(id) ?: return
        dao.updateTimer(timer.copy(name = name.trim().ifEmpty { "Таймер" }))
    }

    suspend fun stopTimer(id: Long) {
        val timer = dao.timerById(id) ?: return
        dao.updateTimer(timer.copy(state = "finished", endsAt = null, remainingSeconds = 0))
    }

    suspend fun deleteTimer(id: Long) = dao.deleteTimer(id)

    suspend fun clearFinishedTimers() = dao.clearFinishedTimers()

    /** Фактически оставшееся время с учётом системного времени. */
    fun remainingSeconds(timer: ActiveTimerEntity, now: Long = System.currentTimeMillis()): Int =
        com.sk.app.domain.TimerMath.remainingSeconds(timer.toSnapshot(), now)

    private fun ActiveTimerEntity.toSnapshot() = com.sk.app.domain.TimerSnapshot(
        totalSeconds = totalSeconds,
        remainingSeconds = remainingSeconds,
        endsAt = endsAt,
        state = state,
        createdAt = createdAt
    )

    /** Оставшееся время в миллисекундах — для точного отображения обратного отсчёта. */
    fun remainingMillis(timer: ActiveTimerEntity, now: Long = System.currentTimeMillis()): Long {
        if (timer.state != "running") return timer.remainingSeconds * 1000L
        val endsAt = timer.endsAt ?: return timer.remainingSeconds * 1000L
        return (endsAt - now).coerceAtLeast(0)
    }

    fun unitTitle(code: String) = Units.title(code)

    fun quantityText(quantity: BigDecimal) = quantity.stripTrailingZeros().toPlainString()
}
