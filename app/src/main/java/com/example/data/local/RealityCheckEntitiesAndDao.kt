package com.example.data.local

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import com.example.domain.model.LucidMorningRecord
import com.example.domain.model.RealityCheckAwareness
import com.example.domain.model.RealityCheckLog
import kotlinx.coroutines.flow.Flow

@Entity(
    tableName = "reality_check_logs",
    indices = [Index(value = ["completed", "respondedAtMillis"])]
)
data class RealityCheckLogEntity(
    @PrimaryKey
    val id: String,
    val challengeId: String,
    val challengeText: String,
    val scheduledAtMillis: Long,
    val respondedAtMillis: Long,
    val awareness: String,
    val completed: Boolean
) {
    fun toDomain(): RealityCheckLog {
        val parsedAwareness = RealityCheckAwareness.entries.firstOrNull {
            it.name.equals(awareness, ignoreCase = true)
        } ?: RealityCheckAwareness.ATTENTIVE
        return RealityCheckLog(
            id = id,
            challengeId = challengeId,
            challengeText = challengeText,
            scheduledAtMillis = scheduledAtMillis,
            respondedAtMillis = respondedAtMillis,
            awareness = parsedAwareness,
            completed = completed
        )
    }

    companion object {
        fun fromDomain(log: RealityCheckLog): RealityCheckLogEntity = RealityCheckLogEntity(
            id = log.id,
            challengeId = log.challengeId,
            challengeText = log.challengeText,
            scheduledAtMillis = log.scheduledAtMillis,
            respondedAtMillis = log.respondedAtMillis,
            awareness = log.awareness.name,
            completed = log.completed
        )
    }
}

@Entity(
    tableName = "lucid_morning_records",
    indices = [Index(value = ["recordedAtMillis"])]
)
data class LucidMorningRecordEntity(
    @PrimaryKey
    val id: String,
    val nightStartMillis: Long,
    val recordedAtMillis: Long,
    val wakeupCount: Int,
    val recallNotes: String,
    val summary: String
) {
    fun toDomain(): LucidMorningRecord = LucidMorningRecord(
        id = id,
        nightStartMillis = nightStartMillis,
        recordedAtMillis = recordedAtMillis,
        wakeupCount = wakeupCount,
        recallNotes = recallNotes,
        summary = summary
    )

    companion object {
        fun fromDomain(record: LucidMorningRecord): LucidMorningRecordEntity = LucidMorningRecordEntity(
            id = record.id,
            nightStartMillis = record.nightStartMillis,
            recordedAtMillis = record.recordedAtMillis,
            wakeupCount = record.wakeupCount,
            recallNotes = record.recallNotes,
            summary = record.summary
        )
    }
}

@Dao
interface RealityCheckDao {

    @Query("SELECT * FROM reality_check_logs WHERE completed = 1 ORDER BY respondedAtMillis DESC")
    fun observeCompletedLogs(): Flow<List<RealityCheckLogEntity>>

    @Query("SELECT * FROM reality_check_logs ORDER BY respondedAtMillis DESC")
    suspend fun getAllLogs(): List<RealityCheckLogEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLog(log: RealityCheckLogEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertLogsIfMissing(logs: List<RealityCheckLogEntity>)

    @Query("SELECT * FROM lucid_morning_records ORDER BY recordedAtMillis DESC")
    fun observeMorningRecords(): Flow<List<LucidMorningRecordEntity>>

    @Query("SELECT * FROM lucid_morning_records ORDER BY recordedAtMillis DESC")
    suspend fun getAllMorningRecords(): List<LucidMorningRecordEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMorningRecord(record: LucidMorningRecordEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertMorningRecordsIfMissing(records: List<LucidMorningRecordEntity>)
}
