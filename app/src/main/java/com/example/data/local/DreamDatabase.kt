package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        DreamEntity::class,
        DreamDraftEntity::class,
        MeditationSessionEntity::class,
        RealityCheckLogEntity::class,
        LucidMorningRecordEntity::class,
        SleepSoundEventEntity::class,
        CustomDreamTypeEntity::class
    ],
    version = 10,
    exportSchema = false
)
@TypeConverters(DreamTypeConverters::class)
abstract class DreamDatabase : RoomDatabase() {
    abstract fun dreamDao(): DreamDao
    abstract fun dreamDraftDao(): DreamDraftDao
    abstract fun meditationSessionDao(): MeditationSessionDao
    abstract fun realityCheckDao(): RealityCheckDao
    abstract fun sleepSoundEventDao(): SleepSoundEventDao
    abstract fun customDreamTypeDao(): CustomDreamTypeDao

    companion object {
        @Volatile
        private var INSTANCE: DreamDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `dream_drafts` (
                        `draftKey` TEXT NOT NULL,
                        `dreamId` TEXT NOT NULL,
                        `titulo` TEXT NOT NULL,
                        `relato` TEXT NOT NULL,
                        `fechaHora` INTEGER NOT NULL,
                        `tipo` TEXT NOT NULL,
                        `emociones` TEXT NOT NULL,
                        `intensidad` INTEGER NOT NULL,
                        `claridad` INTEGER NOT NULL,
                        `etiquetas` TEXT NOT NULL,
                        `personas` TEXT NOT NULL,
                        `lugares` TEXT NOT NULL,
                        `calidadSueno` INTEGER NOT NULL,
                        `notas` TEXT NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`draftKey`)
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `meditation_sessions` (
                        `id` TEXT NOT NULL,
                        `mode` TEXT NOT NULL,
                        `soundscape` TEXT NOT NULL,
                        `durationMinutes` INTEGER NOT NULL,
                        `completedSeconds` INTEGER NOT NULL,
                        `startedAtMillis` INTEGER NOT NULL,
                        `completedAtMillis` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE `meditation_sessions` ADD COLUMN `updatedAtMillis` INTEGER NOT NULL DEFAULT 0"
                )
                db.execSQL(
                    "ALTER TABLE `meditation_sessions` ADD COLUMN `deleted` INTEGER NOT NULL DEFAULT 0"
                )
                db.execSQL(
                    "ALTER TABLE `meditation_sessions` ADD COLUMN `syncStatus` TEXT NOT NULL DEFAULT 'PENDING'"
                )
                db.execSQL(
                    "UPDATE `meditation_sessions` SET `updatedAtMillis` = `completedAtMillis` WHERE `updatedAtMillis` = 0"
                )
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `reality_check_logs` (
                        `id` TEXT NOT NULL,
                        `challengeId` TEXT NOT NULL,
                        `challengeText` TEXT NOT NULL,
                        `scheduledAtMillis` INTEGER NOT NULL,
                        `respondedAtMillis` INTEGER NOT NULL,
                        `awareness` TEXT NOT NULL,
                        `completed` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `lucid_morning_records` (
                        `id` TEXT NOT NULL,
                        `nightStartMillis` INTEGER NOT NULL,
                        `recordedAtMillis` INTEGER NOT NULL,
                        `wakeupCount` INTEGER NOT NULL,
                        `recallNotes` TEXT NOT NULL,
                        `summary` TEXT NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE `dreams` ADD COLUMN `customEmotions` TEXT NOT NULL DEFAULT '[]'"
                )
                db.execSQL(
                    "ALTER TABLE `dream_drafts` ADD COLUMN `customEmotions` TEXT NOT NULL DEFAULT '[]'"
                )
            }
        }

        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `sleep_sound_events` (
                        `id` TEXT NOT NULL,
                        `recordedAtMillis` INTEGER NOT NULL,
                        `durationSeconds` INTEGER NOT NULL,
                        `categoryId` TEXT NOT NULL,
                        `yamnetLabel` TEXT NOT NULL,
                        `confidence` REAL NOT NULL,
                        `peakDb` REAL NOT NULL,
                        `audioFilePath` TEXT NOT NULL,
                        `starred` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE `dreams` ADD COLUMN `customType` TEXT NOT NULL DEFAULT ''"
                )
                db.execSQL(
                    "ALTER TABLE `dream_drafts` ADD COLUMN `customType` TEXT NOT NULL DEFAULT ''"
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `custom_dream_types` (
                        `id` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `colorHex` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE `sleep_sound_events` ADD COLUMN `fileSizeBytes` INTEGER NOT NULL DEFAULT 0"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_sleep_sound_events_recordedAtMillis` ON `sleep_sound_events` (`recordedAtMillis`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_sleep_sound_events_categoryId_recordedAtMillis` ON `sleep_sound_events` (`categoryId`, `recordedAtMillis`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_sleep_sound_events_starred_recordedAtMillis` ON `sleep_sound_events` (`starred`, `recordedAtMillis`)"
                )
            }
        }

        val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_dreams_deleted_fechaHora_createdAt` ON `dreams` (`deleted`, `fechaHora`, `createdAt`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_dreams_deleted_updatedAt` ON `dreams` (`deleted`, `updatedAt`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_dreams_syncStatus` ON `dreams` (`syncStatus`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_meditation_sessions_deleted_completedAtMillis` ON `meditation_sessions` (`deleted`, `completedAtMillis`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_meditation_sessions_syncStatus` ON `meditation_sessions` (`syncStatus`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_reality_check_logs_completed_respondedAtMillis` ON `reality_check_logs` (`completed`, `respondedAtMillis`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_lucid_morning_records_recordedAtMillis` ON `lucid_morning_records` (`recordedAtMillis`)"
                )
            }
        }

        fun getInstance(context: Context): DreamDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    DreamDatabase::class.java,
                    "oniria_dreams.db"
                )
                    .addMigrations(
                        MIGRATION_1_2,
                        MIGRATION_2_3,
                        MIGRATION_3_4,
                        MIGRATION_4_5,
                        MIGRATION_5_6,
                        MIGRATION_6_7,
                        MIGRATION_7_8,
                        MIGRATION_8_9,
                        MIGRATION_9_10
                    )
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
