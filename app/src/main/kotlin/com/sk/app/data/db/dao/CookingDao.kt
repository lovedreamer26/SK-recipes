package com.sk.app.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.sk.app.data.db.entity.ActiveTimerEntity
import com.sk.app.data.db.entity.CookingSessionEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface CookingDao {

    @Query("SELECT * FROM cooking_sessions WHERE isActive = 1 ORDER BY startedAt DESC LIMIT 1")
    fun observeActiveSession(): Flow<CookingSessionEntity?>

    @Query("SELECT * FROM cooking_sessions WHERE isActive = 1 ORDER BY startedAt DESC LIMIT 1")
    suspend fun getActiveSession(): CookingSessionEntity?

    @Query("SELECT * FROM cooking_sessions WHERE id = :id")
    suspend fun getSession(id: Long): CookingSessionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSession(session: CookingSessionEntity): Long

    @Update
    suspend fun updateSession(session: CookingSessionEntity)

    @Query("UPDATE cooking_sessions SET isActive = 0, finishedAt = :timestamp WHERE id = :id")
    suspend fun finishSession(id: Long, timestamp: Long)

    @Query("UPDATE cooking_sessions SET currentStep = :step, completedSteps = :completed WHERE id = :id")
    suspend fun updateProgress(id: Long, step: Int, completed: String)

    @Query("DELETE FROM cooking_sessions WHERE isActive = 0")
    suspend fun clearFinishedSessions()

    // ---------------------------------------------------------------- таймеры

    @Query("SELECT * FROM active_timers ORDER BY state ASC, endsAt ASC")
    fun observeTimers(): Flow<List<ActiveTimerEntity>>

    @Query("SELECT * FROM active_timers WHERE id = :id")
    suspend fun timerById(id: Long): ActiveTimerEntity?

    @Query("SELECT * FROM active_timers WHERE state = 'running' AND endsAt IS NOT NULL")
    suspend fun runningTimers(): List<ActiveTimerEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTimer(timer: ActiveTimerEntity): Long

    @Update
    suspend fun updateTimer(timer: ActiveTimerEntity)

    @Query("DELETE FROM active_timers WHERE id = :id")
    suspend fun deleteTimer(id: Long)

    @Query("DELETE FROM active_timers WHERE state = 'finished'")
    suspend fun clearFinishedTimers()
}
