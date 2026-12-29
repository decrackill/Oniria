package com.example

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.DreamDatabase
import com.example.data.local.DreamJsonSerializer
import com.example.data.remote.HttpDreamRemoteDataSource
import com.example.data.repository.OfflineFirstDreamRepository
import com.example.domain.model.CustomDreamType
import com.example.domain.model.Dream
import com.example.domain.model.DreamType
import com.example.ui.list.DreamFilterState
import com.example.ui.list.DreamListViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DreamTypesAndMigrationTest {

    @Test
    fun `dream type catalog includes all 16 built-in types`() {
        assertEquals(16, DreamType.entries.size)
        val names = DreamType.entries.map { it.name }.toSet()
        assertTrue(names.containsAll(listOf("NORMAL", "LUCIDO", "PESADILLA", "RECURRENTE")))
        assertTrue(
            names.containsAll(
                listOf(
                    "RARO",
                    "VIVIDO",
                    "VUELO",
                    "FALSO_DESPERTAR",
                    "PARALISIS",
                    "PROFETICO",
                    "NOSTALGICO",
                    "EROTICO",
                    "INFANCIA",
                    "DIFUNTOS",
                    "ANSIEDAD",
                    "FRAGMENTADO"
                )
            )
        )
    }

    @Test
    fun `room migration 7 to 8 preserves existing dreams and drafts and creates custom_dream_types`() {
        runBlocking {
        val context: Context = ApplicationProvider.getApplicationContext()
        val dbName = "migration_7_8_test.db"
        context.deleteDatabase(dbName)

        // Build schema v7 directly
        val v7Callback = object : SupportSQLiteOpenHelper.Callback(7) {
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
                        `customEmotions` TEXT NOT NULL DEFAULT '[]',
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
                    CREATE TABLE IF NOT EXISTS `dream_drafts` (
                        `draftKey` TEXT NOT NULL,
                        `dreamId` TEXT NOT NULL,
                        `titulo` TEXT NOT NULL,
                        `relato` TEXT NOT NULL,
                        `fechaHora` INTEGER NOT NULL,
                        `tipo` TEXT NOT NULL,
                        `emociones` TEXT NOT NULL,
                        `customEmotions` TEXT NOT NULL DEFAULT '[]',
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
                db.execSQL(
                    """
                    INSERT INTO dreams (
                        id, titulo, relato, fechaHora, tipo, emociones, customEmotions,
                        intensidad, claridad, etiquetas, personas, lugares, calidadSueno,
                        notas, createdAt, updatedAt, deleted, syncStatus
                    ) VALUES (
                        'legacy-1', 'Vuelo antiguo', 'Volaba sobre el mar', 1700000000000, 'VUELO', '[]', '[]',
                        4, 5, '[]', '[]', '[]', 4, '', 1700000000000, 1700000000000, 0, 'SYNCED'
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO dream_drafts (
                        draftKey, dreamId, titulo, relato, fechaHora, tipo, emociones, customEmotions,
                        intensidad, claridad, etiquetas, personas, lugares, calidadSueno, notas, updatedAt
                    ) VALUES (
                        'new_dream', '', 'Borrador v7', 'Texto', 1700000000000, 'NORMAL', '[]', '[]',
                        3, 3, '[]', '[]', '[]', 3, '', 1700000000000
                    )
                    """.trimIndent()
                )
            }

            override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
        }

        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(v7Callback)
                .build()
        )
        helper.writableDatabase.close()

        // Apply MIGRATION_7_8 directly on SQLite file and verify columns + data
        val rawDb = SQLiteDatabase.openDatabase(
            context.getDatabasePath(dbName).path,
            null,
            SQLiteDatabase.OPEN_READWRITE
        )
        val supportDb = androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory()
            .create(
                SupportSQLiteOpenHelper.Configuration.builder(context)
                    .name(dbName)
                    .callback(object : SupportSQLiteOpenHelper.Callback(8) {
                        override fun onCreate(db: SupportSQLiteDatabase) = Unit
                        override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {
                            if (oldVersion == 7 && newVersion == 8) {
                                DreamDatabase.MIGRATION_7_8.migrate(db)
                            }
                        }
                    })
                    .build()
            )
        rawDb.close()

        val migrated = supportDb.writableDatabase
        migrated.query("SELECT id, tipo, customType FROM dreams WHERE id = 'legacy-1'").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("VUELO", c.getString(1))
            assertEquals("", c.getString(2))
        }
        migrated.query("SELECT draftKey, customType FROM dream_drafts WHERE draftKey = 'new_dream'").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("", c.getString(1))
        }
        migrated.execSQL(
            "INSERT INTO custom_dream_types (id, name, colorHex, createdAt) VALUES ('ct1', 'Viaje astral', '#7ED6DF', 12345)"
        )
        migrated.query("SELECT name, colorHex FROM custom_dream_types WHERE id = 'ct1'").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("Viaje astral", c.getString(0))
            assertEquals("#7ED6DF", c.getString(1))
        }
        supportDb.close()
        context.deleteDatabase(dbName)
        }
    }

    @Test
    fun `custom dream type CRUD propagates rename to dreams and exports-imports JSON cleanly`() {
        runBlocking {
        val context: Context = ApplicationProvider.getApplicationContext()
        val db = Room.inMemoryDatabaseBuilder(context, DreamDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val repo = OfflineFirstDreamRepository(
            dreamDao = db.dreamDao(),
            dreamDraftDao = db.dreamDraftDao(),
            remoteDataSource = HttpDreamRemoteDataSource(),
            customDreamTypeDao = db.customDreamTypeDao()
        )

        val created = CustomDreamType(
            id = "custom-1",
            name = "Místico",
            colorHex = "#7ED6DF",
            createdAt = 1000L
        )
        repo.saveCustomDreamType(created)
        repo.saveDream(
            Dream(
                id = "d-custom",
                titulo = "Luz violeta",
                relato = "Un templo antiguo",
                tipo = DreamType.NORMAL,
                customType = "Místico"
            )
        )

        repo.updateCustomDreamType(
            id = created.id,
            newName = "Espiritual",
            newColorHex = "#F4C97A"
        )

        val loadedDream = repo.getDreamById("d-custom")
        assertNotNull(loadedDream)
        assertEquals("Espiritual", loadedDream?.customType)
        assertEquals("Espiritual", loadedDream?.effectiveTypeLabel())
        assertEquals(CustomDreamType.keyForName("Espiritual"), loadedDream?.effectiveTypeKey())

        // JSON export/import round-trip (v2 with customDreamTypes)
        val allTypes = repo.observeCustomDreamTypes().first()
        val json = DreamJsonSerializer.exportToJson(listOf(loadedDream!!), allTypes)
        val importedDreams = DreamJsonSerializer.importFromJson(json).getOrThrow()
        val importedTypes = DreamJsonSerializer.parseCustomDreamTypesFromJson(json)
        assertEquals("Espiritual", importedDreams.single().customType)
        assertEquals(1, importedTypes.size)
        assertEquals("#F4C97A", importedTypes.single().colorHex)

        // Legacy JSON without customType still imports cleanly
        val legacyJson = """{"version":1,"dreams":[{"id":"old-1","titulo":"Antiguo","relato":"R","tipo":"RARO"}]}"""
        val legacyDream = DreamJsonSerializer.importFromJson(legacyJson).getOrThrow().single()
        assertEquals(DreamType.RARO, legacyDream.tipo)
        assertEquals("", legacyDream.customType)

        // Delete custom type
        repo.deleteCustomDreamType("custom-1")
        assertTrue(repo.getCustomDreamTypes().isEmpty())
        db.close()
        }
    }

    @Test
    fun `filterDreams distinguishes custom types from built-in types`() {
        val builtIn = Dream(
            id = "b1",
            titulo = "Vuelo alto",
            relato = "Sobre montañas",
            tipo = DreamType.VUELO
        )
        val custom = Dream(
            id = "c1",
            titulo = "Portal estelar",
            relato = "Conocimiento profundo",
            tipo = DreamType.NORMAL,
            customType = "Cósmico"
        )
        val all = listOf(builtIn, custom)

        val onlyVuelo = DreamListViewModel.filterDreams(
            dreams = all,
            filters = DreamFilterState(selectedType = DreamType.VUELO)
        )
        assertEquals(listOf("b1"), onlyVuelo.map { it.id })

        val onlyNormal = DreamListViewModel.filterDreams(
            dreams = all,
            filters = DreamFilterState(selectedType = DreamType.NORMAL)
        )
        // Custom-typed dream must NOT leak into NORMAL filter
        assertTrue(onlyNormal.isEmpty())

        val onlyCosmic = DreamListViewModel.filterDreams(
            dreams = all,
            filters = DreamFilterState(selectedCustomType = "Cósmico")
        )
        assertEquals(listOf("c1"), onlyCosmic.map { it.id })
        assertFalse(onlyCosmic[0].effectiveTypeLabel().isBlank())
    }
}
