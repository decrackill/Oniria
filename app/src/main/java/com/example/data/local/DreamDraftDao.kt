package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface DreamDraftDao {
    @Query("SELECT * FROM dream_drafts WHERE draftKey = :draftKey LIMIT 1")
    suspend fun getDraft(draftKey: String): DreamDraftEntity?

    @Query("SELECT * FROM dream_drafts WHERE draftKey = :draftKey LIMIT 1")
    fun observeDraft(draftKey: String): Flow<DreamDraftEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDraft(draft: DreamDraftEntity)

    @Query("DELETE FROM dream_drafts WHERE draftKey = :draftKey")
    suspend fun deleteDraft(draftKey: String)
}
