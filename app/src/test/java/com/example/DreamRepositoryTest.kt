package com.example

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.DreamDatabase
import com.example.data.local.DreamJsonSerializer
import com.example.data.remote.ConnectionTestResult
import com.example.data.remote.DreamRemoteDataSource
import com.example.data.remote.HttpDreamRemoteDataSource
import com.example.data.repository.OfflineFirstDreamRepository
import com.example.domain.model.Dream
import com.example.domain.model.DreamDraft
import com.example.domain.model.DreamEmotion
import com.example.domain.model.DreamType
import com.example.domain.model.SyncResult
import com.example.domain.model.SyncStatus
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DreamRepositoryTest {

    private lateinit var context: Context
    private lateinit var database: DreamDatabase
    private lateinit var repository: OfflineFirstDreamRepository

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, DreamDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = OfflineFirstDreamRepository(
            dreamDao = database.dreamDao(),
            dreamDraftDao = database.dreamDraftDao(),
            remoteDataSource = HttpDreamRemoteDataSource()
        )
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `save dream persists all fields and marks pending sync`() = runTest {
        val dream = Dream(
            titulo = "Vuelo sobre la ciudad nocturna",
            relato = "Despegaba desde la terraza mirando las luces del puerto.",
            tipo = DreamType.LUCIDO,
            emociones = listOf(DreamEmotion.ASOMBRO, DreamEmotion.EUFORIA, DreamEmotion.PAZ),
            intensidad = 5,
            claridad = 4,
            etiquetas = listOf("volar", "noche"),
            personas = listOf("Clara"),
            lugares = listOf("Puerto", "Azotea"),
            calidadSueno = 5,
            notas = "Me di cuenta al mirar el reloj dos veces."
        )

        repository.saveDream(dream)

        val stored = repository.getDreamById(dream.id)
        assertNotNull(stored)
        stored!!
        assertEquals(dream.id, stored.id)
        assertEquals("Vuelo sobre la ciudad nocturna", stored.titulo)
        assertEquals(DreamType.LUCIDO, stored.tipo)
        assertEquals(3, stored.emociones.size)
        assertEquals(5, stored.intensidad)
        assertEquals(4, stored.claridad)
        assertEquals(5, stored.calidadSueno)
        assertEquals(listOf("volar", "noche"), stored.etiquetas)
        assertEquals(listOf("Clara"), stored.personas)
        assertEquals(listOf("Puerto", "Azotea"), stored.lugares)
        assertFalse(stored.deleted)
        assertEquals(SyncStatus.PENDING, stored.syncStatus)
    }

    @Test
    fun `soft delete hides from active list and restore brings it back`() = runTest {
        val dream = Dream(
            titulo = "Bosque de cristal",
            relato = "Caminaba entre árboles transparentes."
        )
        repository.saveDream(dream)
        assertEquals(1, repository.observeDreams(includeDeleted = false).first().size)

        repository.softDeleteDream(dream.id)
        assertEquals(0, repository.observeDreams(includeDeleted = false).first().size)
        assertEquals(1, repository.observeDeletedDreams().first().size)
        assertTrue(repository.getDreamById(dream.id)?.deleted == true)

        repository.restoreDream(dream.id)
        assertEquals(1, repository.observeDreams(includeDeleted = false).first().size)
        assertEquals(0, repository.observeDeletedDreams().first().size)
    }

    @Test
    fun `syncWithRemote returns NotConfigured when URLs blank and resolves conflicts by highest updatedAt`() = runTest {
        val dreamLocalNewer = Dream(titulo = "Marea tranquila", relato = "Versión local más reciente.")
        val dreamRemoteNewer = Dream(titulo = "Tormenta lejana", relato = "Versión local antigua.")
        repository.saveDream(dreamLocalNewer)
        repository.saveDream(dreamRemoteNewer)

        val savedLocalNewer = repository.getDreamById(dreamLocalNewer.id)!!
        val savedRemoteNewer = repository.getDreamById(dreamRemoteNewer.id)!!

        val offlineResult = repository.syncWithRemote(primaryUrl = "", altUrl = "", token = "tok")
        assertTrue(offlineResult is SyncResult.NotConfigured)

        var pushedCount = 0
        val fakeRemote = object : DreamRemoteDataSource {
            override suspend fun syncDreams(
                dreams: List<Dream>,
                primaryUrl: String,
                altUrl: String,
                token: String
            ): Result<List<Dream>> {
                pushedCount = dreams.size
                val serverMerged = listOf(
                    savedLocalNewer.copy(
                        titulo = "Título viejo del servidor",
                        updatedAt = savedLocalNewer.updatedAt - 5_000L
                    ),
                    savedRemoteNewer.copy(
                        titulo = "Tormenta actualizada en servidor",
                        deleted = true,
                        updatedAt = savedRemoteNewer.updatedAt + 10_000L
                    ),
                    Dream(
                        id = "remote-only-1",
                        titulo = "Sueño desde otro dispositivo",
                        relato = "Sincronizado",
                        createdAt = 1_700_000_000_000L,
                        updatedAt = 1_700_000_000_000L
                    )
                )
                return Result.success(serverMerged)
            }

            override suspend fun testConnection(
                primaryUrl: String,
                altUrl: String,
                token: String
            ): ConnectionTestResult = ConnectionTestResult.Connected(primaryUrl)

            override suspend fun transcribeAudio(
                audioFile: java.io.File,
                primaryUrl: String,
                altUrl: String,
                token: String
            ): Result<String> = Result.success("")
        }
        val syncRepo = OfflineFirstDreamRepository(
            database.dreamDao(),
            database.dreamDraftDao(),
            fakeRemote
        )
        val successResult = syncRepo.syncWithRemote(
            primaryUrl = "https://api.example.com",
            altUrl = "",
            token = "secret"
        )
        assertTrue(successResult is SyncResult.Success)
        assertEquals(2, pushedCount)
        val success = successResult as SyncResult.Success
        assertEquals(2, success.syncedCount)
        assertEquals(2, success.pulledCount)

        // Local newer wins over older remote
        val resolvedLocal = syncRepo.getDreamById(dreamLocalNewer.id)!!
        assertEquals("Marea tranquila", resolvedLocal.titulo)
        assertEquals(SyncStatus.PENDING, resolvedLocal.syncStatus)

        // Remote newer wins (including deleted = true tombstone)
        val resolvedRemote = syncRepo.getDreamById(dreamRemoteNewer.id)!!
        assertEquals("Tormenta actualizada en servidor", resolvedRemote.titulo)
        assertTrue(resolvedRemote.deleted)
        assertEquals(SyncStatus.SYNCED, resolvedRemote.syncStatus)

        // Remote-only inserted
        assertEquals("Sueño desde otro dispositivo", syncRepo.getDreamById("remote-only-1")?.titulo)
    }

    @Test
    fun `drafts are saved, recovered, and deleted`() = runTest {
        val draft = DreamDraft(
            draftKey = DreamDraft.KEY_NEW,
            dreamId = "draft-uuid-1",
            titulo = "Tren submarino",
            relato = "Ventanas bajo el mar",
            etiquetas = listOf("agua", "tren")
        )
        repository.saveDraft(draft)

        val loaded = repository.getDraft(DreamDraft.KEY_NEW)
        assertNotNull(loaded)
        assertEquals("Tren submarino", loaded?.titulo)
        assertEquals(listOf("agua", "tren"), loaded?.etiquetas)

        repository.deleteDraft(DreamDraft.KEY_NEW)
        assertNull(repository.getDraft(DreamDraft.KEY_NEW))
    }

    @Test
    fun `used suggestions rank by frequency across active dreams`() = runTest {
        repository.saveDream(
            Dream(
                titulo = "Uno",
                relato = "Relato 1",
                etiquetas = listOf("volar", "agua"),
                personas = listOf("Elena"),
                lugares = listOf("Playa")
            )
        )
        repository.saveDream(
            Dream(
                titulo = "Dos",
                relato = "Relato 2",
                etiquetas = listOf("agua", "noche"),
                personas = listOf("Elena", "Mateo"),
                lugares = listOf("Playa", "Bosque")
            )
        )

        val suggestions = repository.observeUsedSuggestions().first()
        assertEquals("agua", suggestions.tags.first())
        assertEquals("Elena", suggestions.people.first())
        assertEquals("Playa", suggestions.places.first())
    }

    @Test
    fun `importFromJson avoids duplicating by id and updates newer entries`() = runTest {
        val original = Dream(
            id = "uuid-fixed-1",
            titulo = "Puente flotante",
            relato = "Versión original",
            updatedAt = 1000L
        )
        repository.saveDream(original)
        val savedOriginal = repository.getDreamById("uuid-fixed-1")!!

        // Export and re-import identical dream -> skipped, no duplicate
        val exportedJson = DreamJsonSerializer.exportToJson(listOf(savedOriginal))
        val firstImport = repository.importFromJson(exportedJson).getOrThrow()
        assertEquals(0, firstImport.insertedCount)
        assertEquals(0, firstImport.updatedCount)
        assertEquals(1, firstImport.skippedCount)
        assertEquals(1, repository.observeDreams(includeDeleted = true).first().size)

        // Import newer edit for same id + a brand new id
        val newerExisting = savedOriginal.copy(
            titulo = "Puente flotante editado",
            updatedAt = savedOriginal.updatedAt + 5000L
        )
        val brandNew = Dream(
            id = "uuid-fixed-2",
            titulo = "Faro en la niebla",
            relato = "Luz cálida"
        )
        val mixedJson = DreamJsonSerializer.exportToJson(listOf(newerExisting, brandNew, brandNew))
        val secondImport = repository.importFromJson(mixedJson).getOrThrow()
        assertEquals(1, secondImport.insertedCount)
        assertEquals(1, secondImport.updatedCount)
        assertEquals(0, secondImport.skippedCount)

        val all = repository.observeDreams(includeDeleted = true).first()
        assertEquals(2, all.size)
        assertEquals("Puente flotante editado", repository.getDreamById("uuid-fixed-1")?.titulo)
    }

    @Test
    fun `room migration 1 to 2 preserves dreams and adds dream_drafts table`() = runTest {
        val dbName = "migration_test_oniria.db"
        context.deleteDatabase(dbName)

        // Create a v1 schema database manually
        val config = SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(dbName)
            .callback(object : SupportSQLiteOpenHelper.Callback(1) {
                override fun onCreate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `dreams` (
                            `id` TEXT NOT NULL,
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
                            `createdAt` INTEGER NOT NULL,
                            `updatedAt` INTEGER NOT NULL,
                            `deleted` INTEGER NOT NULL,
                            `syncStatus` TEXT NOT NULL,
                            PRIMARY KEY(`id`)
                        )
                        """.trimIndent()
                    )
                    db.execSQL(
                        """
                        INSERT INTO `dreams` VALUES (
                            'legacy-uuid-1', 'Sueño v1', 'Guardado antes de migrar',
                            1700000000000, 'NORMAL', '["PAZ"]', 3, 4,
                            '["calma"]', '[]', '["Casa"]', 4, '',
                            1700000000000, 1700000000000, 0, 'PENDING'
                        )
                        """.trimIndent()
                    )
                }

                override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
            })
            .build()

        val v1Helper = FrameworkSQLiteOpenHelperFactory().create(config)
        v1Helper.writableDatabase.close()
        v1Helper.close()

        val migratedDb = Room.databaseBuilder(context, DreamDatabase::class.java, dbName)
            .addMigrations(
                DreamDatabase.MIGRATION_1_2,
                DreamDatabase.MIGRATION_2_3,
                DreamDatabase.MIGRATION_3_4,
                DreamDatabase.MIGRATION_4_5,
                DreamDatabase.MIGRATION_5_6,
                DreamDatabase.MIGRATION_6_7,
                DreamDatabase.MIGRATION_7_8,
                DreamDatabase.MIGRATION_8_9,
                DreamDatabase.MIGRATION_9_10
            )
            .allowMainThreadQueries()
            .build()

        try {
            val migratedDream = migratedDb.dreamDao().getDreamById("legacy-uuid-1")
            assertNotNull(migratedDream)
            assertEquals("Sueño v1", migratedDream?.titulo)

            migratedDb.dreamDraftDao().upsertDraft(
                DreamDraft(
                    draftKey = DreamDraft.KEY_NEW,
                    dreamId = "new-1",
                    titulo = "Borrador post-migración"
                ).let {
                    com.example.data.local.DreamDraftEntity(
                        draftKey = it.draftKey,
                        dreamId = it.dreamId,
                        titulo = it.titulo,
                        relato = it.relato,
                        fechaHora = it.fechaHora,
                        tipo = it.tipo,
                        emociones = it.emociones,
                        intensidad = it.intensidad,
                        claridad = it.claridad,
                        etiquetas = it.etiquetas,
                        personas = it.personas,
                        lugares = it.lugares,
                        calidadSueno = it.calidadSueno,
                        notas = it.notas,
                        updatedAt = it.updatedAt
                    )
                }
            )
            assertEquals("Borrador post-migración", migratedDb.dreamDraftDao().getDraft(DreamDraft.KEY_NEW)?.titulo)
        } finally {
            migratedDb.close()
            context.deleteDatabase(dbName)
        }
    }
}
