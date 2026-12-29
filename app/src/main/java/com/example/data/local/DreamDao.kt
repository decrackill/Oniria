package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.domain.model.SyncStatus
import kotlinx.coroutines.flow.Flow

@Dao
interface DreamDao {

    @Query("SELECT * FROM dreams WHERE deleted = 0 ORDER BY fechaHora DESC, createdAt DESC")
    fun observeActiveDreams(): Flow<List<DreamEntity>>

    @Query("SELECT * FROM dreams ORDER BY fechaHora DESC, createdAt DESC")
    fun observeAllDreamsIncludingDeleted(): Flow<List<DreamEntity>>

    @Query("SELECT * FROM dreams ORDER BY fechaHora DESC, createdAt DESC")
    suspend fun getAllDreamsIncludingDeleted(): List<DreamEntity>

    @Query("SELECT * FROM dreams WHERE deleted = 1 ORDER BY updatedAt DESC")
    fun observeDeletedDreams(): Flow<List<DreamEntity>>

    @Query("SELECT * FROM dreams WHERE id = :id LIMIT 1")
    fun observeDreamById(id: String): Flow<DreamEntity?>

    @Query("SELECT * FROM dreams WHERE id = :id LIMIT 1")
    suspend fun getDreamById(id: String): DreamEntity?

    @Query("SELECT COUNT(*) FROM dreams WHERE syncStatus != :syncedStatus")
    fun observePendingSyncCount(syncedStatus: SyncStatus = SyncStatus.SYNCED): Flow<Int>

    @Query("SELECT * FROM dreams WHERE syncStatus != :syncedStatus")
    suspend fun getPendingSyncDreams(syncedStatus: SyncStatus = SyncStatus.SYNCED): List<DreamEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDream(dream: DreamEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDreams(dreams: List<DreamEntity>)

    @Query("UPDATE dreams SET deleted = 1, updatedAt = :updatedAt, syncStatus = :syncStatus WHERE id = :id")
    suspend fun softDeleteDream(
        id: String,
        updatedAt: Long,
        syncStatus: SyncStatus = SyncStatus.PENDING
    )

    @Query("UPDATE dreams SET deleted = 0, updatedAt = :updatedAt, syncStatus = :syncStatus WHERE id = :id")
    suspend fun restoreDream(
        id: String,
        updatedAt: Long,
        syncStatus: SyncStatus = SyncStatus.PENDING
    )

    @Query("UPDATE dreams SET syncStatus = :syncStatus, updatedAt = :updatedAt WHERE id IN (:ids)")
    suspend fun updateSyncStatus(
        ids: List<String>,
        syncStatus: SyncStatus,
        updatedAt: Long
    )

    @Query("DELETE FROM dreams WHERE id = :id")
    suspend fun hardDeleteDream(id: String)

    @Query("DELETE FROM dreams WHERE deleted = 1")
    suspend fun emptyTrash()
}
