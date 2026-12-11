package io.github.drcrck.snowpaw.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface SessionDao {
    @Insert
    suspend fun insertSession(session: SessionEntity): Long

    @Update
    suspend fun updateSession(session: SessionEntity)

    @Query("SELECT * FROM sessions WHERE id = :id")
    suspend fun getSession(id: Long): SessionEntity?

    @Query("SELECT * FROM sessions WHERE endTime IS NOT NULL ORDER BY startTime DESC")
    fun observeFinished(): Flow<List<SessionEntity>>

    @Query("SELECT * FROM sessions WHERE endTime IS NOT NULL ORDER BY startTime")
    suspend fun allFinished(): List<SessionEntity>

    @Query("SELECT COUNT(*) FROM sessions WHERE startTime = :startTime")
    suspend fun countByStart(startTime: Long): Int

    @Insert
    suspend fun insertPoints(points: List<TrackPointEntity>)

    @Query("SELECT * FROM sessions WHERE endTime IS NULL ORDER BY startTime DESC")
    suspend fun openSessions(): List<SessionEntity>

    @Query("DELETE FROM sessions WHERE id = :id")
    suspend fun deleteSession(id: Long)

    @Insert
    suspend fun insertPoint(point: TrackPointEntity)

    @Query("SELECT * FROM points WHERE sessionId = :sessionId ORDER BY time")
    suspend fun points(sessionId: Long): List<TrackPointEntity>
}
