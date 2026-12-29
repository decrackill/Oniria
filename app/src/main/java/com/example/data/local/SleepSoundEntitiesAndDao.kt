package com.example.data.local

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import com.example.domain.model.SleepSoundCategory
import com.example.domain.model.SleepSoundEvent
import kotlinx.coroutines.flow.Flow

@Entity(
    tableName = "sleep_sound_events",
    indices = [
        Index(value = ["recordedAtMillis"]),
        Index(value = ["categoryId", "recordedAtMillis"]),
        Index(value = ["starred", "recordedAtMillis"])
    ]
)
data class SleepSoundEventEntity(
    @PrimaryKey val id: String,
    val recordedAtMillis: Long,
    val durationSeconds: Int,
    val categoryId: String,
    val yamnetLabel: String,
    val confidence: Float,
    val peakDb: Float,
    val audioFilePath: String,
    val starred: Boolean,
    val fileSizeBytes: Long = 0L
) {
    fun toDomain(): SleepSoundEvent = SleepSoundEvent(
        id = id,
        recordedAtMillis = recordedAtMillis,
        durationSeconds = durationSeconds,
        category = SleepSoundCategory.fromId(categoryId),
        yamnetLabel = yamnetLabel,
        confidence = confidence,
        peakDb = peakDb,
        audioFilePath = audioFilePath,
        starred = starred,
        fileSizeBytes = fileSizeBytes
    )

    companion object {
        fun fromDomain(event: SleepSoundEvent): SleepSoundEventEntity = SleepSoundEventEntity(
            id = event.id,
            recordedAtMillis = event.recordedAtMillis,
            durationSeconds = event.durationSeconds,
            categoryId = event.category.id,
            yamnetLabel = event.yamnetLabel,
            confidence = event.confidence,
            peakDb = event.peakDb,
            audioFilePath = event.audioFilePath,
            starred = event.starred,
            fileSizeBytes = event.fileSizeBytes.coerceAtLeast(0L)
        )
    }
}

data class SleepSoundAggregateRow(
    val totalCount: Int = 0,
    val starredCount: Int = 0,
    val totalBytes: Long = 0L
)

data class SleepSoundCategoryCountRow(
    val categoryId: String,
    val count: Int
)

data class SleepSoundHourCountRow(
    val hourOfDay: Int,
    val count: Int
)

@Dao
interface SleepSoundEventDao {
    @Query("SELECT * FROM sleep_sound_events ORDER BY recordedAtMillis DESC")
    fun observeAll(): Flow<List<SleepSoundEventEntity>>

    @Query("SELECT * FROM sleep_sound_events ORDER BY recordedAtMillis DESC")
    suspend fun getAll(): List<SleepSoundEventEntity>

    @Query("SELECT audioFilePath FROM sleep_sound_events WHERE audioFilePath != ''")
    suspend fun getAllFilePaths(): List<String>

    @Query("SELECT id FROM sleep_sound_events")
    suspend fun getAllIds(): List<String>

    @Query(
        """
        SELECT 
            COUNT(*) AS totalCount,
            COALESCE(SUM(CASE WHEN starred = 1 THEN 1 ELSE 0 END), 0) AS starredCount,
            COALESCE(SUM(fileSizeBytes), 0) AS totalBytes
        FROM sleep_sound_events
        """
    )
    fun observeSummaryTotals(): Flow<SleepSoundAggregateRow>

    @Query(
        """
        SELECT categoryId, COUNT(*) AS count
        FROM sleep_sound_events
        GROUP BY categoryId
        """
    )
    fun observeCountsByCategory(): Flow<List<SleepSoundCategoryCountRow>>

    @Query(
        """
        SELECT 
            CAST(strftime('%H', recordedAtMillis / 1000, 'unixepoch', 'localtime') AS INTEGER) AS hourOfDay,
            COUNT(*) AS count
        FROM sleep_sound_events
        GROUP BY hourOfDay
        ORDER BY hourOfDay ASC
        """
    )
    fun observeCountsByHour(): Flow<List<SleepSoundHourCountRow>>

    @Query(
        """
        SELECT COUNT(*) FROM sleep_sound_events
        WHERE (:categoryId IS NULL OR categoryId = :categoryId)
          AND (:starredOnly = 0 OR starred = 1)
        """
    )
    fun observeFilteredCount(categoryId: String?, starredOnly: Boolean): Flow<Int>

    @Query(
        """
        SELECT * FROM sleep_sound_events
        WHERE (:categoryId IS NULL OR categoryId = :categoryId)
          AND (:starredOnly = 0 OR starred = 1)
        ORDER BY recordedAtMillis DESC
        LIMIT :limit OFFSET :offset
        """
    )
    suspend fun getEventsPage(
        categoryId: String?,
        starredOnly: Boolean,
        limit: Int,
        offset: Int
    ): List<SleepSoundEventEntity>

    @Query(
        """
        SELECT * FROM sleep_sound_events
        WHERE starred = 0
          AND (:nightEndedAtMillis <= 0 OR recordedAtMillis <= :nightEndedAtMillis)
        ORDER BY recordedAtMillis DESC
        LIMIT :limit
        """
    )
    suspend fun getPendingWakeupPreview(
        nightEndedAtMillis: Long,
        limit: Int
    ): List<SleepSoundEventEntity>

    @Query(
        """
        SELECT EXISTS(
            SELECT 1 FROM sleep_sound_events
            WHERE starred = 0 AND recordedAtMillis <= :maxTimestampMillis
        )
        """
    )
    suspend fun hasUnstarredUpTo(maxTimestampMillis: Long): Boolean

    @Query(
        """
        SELECT EXISTS(
            SELECT 1 FROM sleep_sound_events
            WHERE starred = 0 AND recordedAtMillis < :cutoffMillis
        )
        """
    )
    suspend fun hasExpiredUnstarred(cutoffMillis: Long): Boolean

    @Query("SELECT COALESCE(SUM(fileSizeBytes), 0) FROM sleep_sound_events")
    suspend fun getTotalStoredBytes(): Long

    @Query("SELECT COUNT(*) FROM sleep_sound_events")
    suspend fun getTotalCount(): Int

    @Query("SELECT COUNT(*) FROM sleep_sound_events WHERE recordedAtMillis >= :sinceMillis")
    suspend fun getCountSince(sinceMillis: Long): Int

    @Query("SELECT * FROM sleep_sound_events WHERE starred = 0 ORDER BY recordedAtMillis ASC")
    suspend fun getAllUnstarredOrderedAsc(): List<SleepSoundEventEntity>

    @Query("SELECT * FROM sleep_sound_events WHERE id IN (:ids)")
    suspend fun getByIds(ids: List<String>): List<SleepSoundEventEntity>

    @Query("SELECT * FROM sleep_sound_events WHERE fileSizeBytes = 0 AND audioFilePath != '' LIMIT :limit")
    suspend fun getEventsMissingFileSize(limit: Int): List<SleepSoundEventEntity>

    @Query("UPDATE sleep_sound_events SET fileSizeBytes = :sizeBytes WHERE id = :id")
    suspend fun updateFileSize(id: String, sizeBytes: Long)

    @Query("SELECT * FROM sleep_sound_events WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): SleepSoundEventEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: SleepSoundEventEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<SleepSoundEventEntity>)

    @Query("UPDATE sleep_sound_events SET starred = :starred WHERE id = :id")
    suspend fun setStarred(id: String, starred: Boolean)

    @Query("DELETE FROM sleep_sound_events WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM sleep_sound_events WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<String>)

    @Query("DELETE FROM sleep_sound_events")
    suspend fun deleteAll()
}
