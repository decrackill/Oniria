package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.domain.model.SyncStatus
import kotlinx.coroutines.flow.Flow

@Dao
interface MeditationSessionDao {
    @Query("SELECT * FROM meditation_sessions WHERE deleted = 0 ORDER BY completedAtMillis DESC")
    fun observeAll(): Flow<List<MeditationSessionEntity>>

    @Query("SELECT COUNT(*) FROM meditation_sessions WHERE syncStatus != 'SYNCED'")
    fun observePendingSyncCount(): Flow<Int>

    @Query("SELECT * FROM meditation_sessions ORDER BY completedAtMillis DESC")
    suspend fun getAllIncludingDeleted(): List<MeditationSessionEntity>

    @Query("SELECT * FROM meditation_sessions WHERE id = :id")
    suspend fun getById(id: String): MeditationSessionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(session: MeditationSessionEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(sessions: List<MeditationSessionEntity>)

    @Query(
        """
        UPDATE meditation_sessions
        SET deleted = 1, updatedAtMillis = :updatedAtMillis, syncStatus = :syncStatus
        WHERE id = :id
        """
    )
    suspend fun softDeleteById(
        id: String,
        updatedAtMillis: Long,
        syncStatus: SyncStatus
    )

    @Query("DELETE FROM meditation_sessions WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM meditation_sessions")
    suspend fun clearAll()
}
