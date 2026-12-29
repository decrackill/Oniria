package com.example.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.domain.model.AmbientSoundscape
import com.example.domain.model.MeditationMode
import com.example.domain.model.MeditationSessionRecord
import com.example.domain.model.SyncStatus

@Entity(
    tableName = "meditation_sessions",
    indices = [
        Index(value = ["deleted", "completedAtMillis"]),
        Index(value = ["syncStatus"])
    ]
)
data class MeditationSessionEntity(
    @PrimaryKey
    val id: String,
    val mode: String,
    val soundscape: String,
    val durationMinutes: Int,
    val completedSeconds: Int,
    val startedAtMillis: Long,
    val completedAtMillis: Long,
    val updatedAtMillis: Long = completedAtMillis,
    val deleted: Boolean = false,
    val syncStatus: SyncStatus = SyncStatus.PENDING
) {
    fun toDomain(): MeditationSessionRecord {
        return MeditationSessionRecord(
            id = id,
            mode = runCatching { MeditationMode.valueOf(mode) }
                .getOrDefault(MeditationMode.BREATHING_4_6),
            soundscape = runCatching { AmbientSoundscape.valueOf(soundscape) }
                .getOrDefault(AmbientSoundscape.SOFT_RAIN),
            durationMinutes = durationMinutes,
            completedSeconds = completedSeconds,
            startedAtMillis = startedAtMillis,
            completedAtMillis = completedAtMillis,
            updatedAtMillis = updatedAtMillis,
            deleted = deleted,
            syncStatus = syncStatus
        )
    }

    companion object {
        fun fromDomain(record: MeditationSessionRecord): MeditationSessionEntity {
            return MeditationSessionEntity(
                id = record.id,
                mode = record.mode.name,
                soundscape = record.soundscape.name,
                durationMinutes = record.durationMinutes,
                completedSeconds = record.completedSeconds,
                startedAtMillis = record.startedAtMillis,
                completedAtMillis = record.completedAtMillis,
                updatedAtMillis = record.updatedAtMillis,
                deleted = record.deleted,
                syncStatus = record.syncStatus
            )
        }
    }
}
