package com.example

import android.app.Application
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import com.example.data.local.DreamDatabase
import com.example.data.local.DreamJsonSerializer
import com.example.data.preferences.LucidNightRepository
import com.example.data.preferences.SettingsRepository
import com.example.data.preferences.SuggestionPreferencesRepository
import com.example.data.remote.HttpDreamRemoteDataSource
import com.example.data.repository.OfflineFirstDreamRepository
import com.example.domain.model.Dream
import com.example.domain.model.DreamAlias
import com.example.domain.model.DreamDraft
import com.example.domain.model.DreamEmotion
import com.example.domain.model.DreamNarrativeSuggester
import com.example.domain.model.DreamStatisticsCalculator
import com.example.domain.model.DreamSuggestions
import com.example.domain.model.DreamType
import com.example.domain.model.EmotionFamily
import com.example.domain.model.SuggestionFeedback
import com.example.domain.model.SuggestionSource
import com.example.domain.model.SuggestionTargetCategory
import com.example.ui.editor.DreamEditorScreen
import com.example.ui.editor.DreamEditorViewModel
import com.example.ui.list.DreamFilterState
import com.example.ui.list.DreamListViewModel
import com.example.ui.settings.SettingsViewModel
import com.example.ui.theme.OniriaTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import java.time.Duration
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class NarrativeSuggestionsAndEmotionsTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var app: Application
    private lateinit var database: DreamDatabase
    private lateinit var dreamRepository: OfflineFirstDreamRepository
    private lateinit var settingsRepository: SettingsRepository
    private lateinit var suggestionPrefsRepository: SuggestionPreferencesRepository

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(app, DreamDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        dreamRepository = OfflineFirstDreamRepository(
            dreamDao = database.dreamDao(),
            dreamDraftDao = database.dreamDraftDao(),
            remoteDataSource = HttpDreamRemoteDataSource()
        )
        settingsRepository = SettingsRepository(app)
        suggestionPrefsRepository = SuggestionPreferencesRepository(app)
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `narrative suggester prioritizes used history, aliases, spanish dictionary, kinship, and capitalized words offline`() {
        val relato = "Caminaba el lunes con sofia por la cafeteria y me encontré a mi mami. " +
            "De pronto caía por un abismo y luego volaba sobre el mar mientras me perseguían hasta un armario. " +
            "También aparecieron mi hermana, mi tío, mi ex y mi jefe. " +
            "Hablé con Rodrigo en Sevilla sobre unos exámenes con una serpiente."

        val result = DreamNarrativeSuggester.analyze(
            relato = relato,
            usedSuggestions = DreamSuggestions(
                tags = listOf("misterio"),
                people = listOf("Sofía"),
                places = listOf("Cafetería")
            ),
            savedCustomEmotions = emptyList(),
            aliases = SuggestionPreferencesRepository.defaultAliases(),
            feedbackMap = emptyMap(),
            currentTags = emptyList(),
            currentPeople = emptyList(),
            currentPlaces = emptyList(),
            currentEmotions = emptyList(),
            currentCustomEmotions = emptyList(),
            currentDreamType = DreamType.NORMAL,
            dismissedIds = emptySet()
        )

        val chips = result.chipSuggestions

        // 1. Used history matched case/accent-insensitively
        val sofia = chips.firstOrNull { it.label == "Sofía" }
        val cafeteria = chips.firstOrNull { it.label == "Cafetería" }
        assertNotNull(sofia)
        assertNotNull(cafeteria)
        assertEquals(SuggestionSource.USED_HISTORY, sofia?.source)
        assertEquals(SuggestionTargetCategory.PERSON, sofia?.category)
        assertEquals(SuggestionSource.USED_HISTORY, cafeteria?.source)
        assertEquals(SuggestionTargetCategory.PLACE, cafeteria?.category)

        // 2. Alias ("mami" -> Persona "Mamá")
        val mama = chips.firstOrNull { it.label == "Mamá" }
        assertNotNull(mama)
        assertEquals(SuggestionSource.ALIAS, mama?.source)
        assertEquals(SuggestionTargetCategory.PERSON, mama?.category)

        // 3. Dictionary symbol variants & conjugations
        val labels = chips.map { it.label }
        assertTrue(labels.contains("caída"))
        assertTrue(labels.contains("vuelo"))
        assertTrue(labels.contains("mar"))
        assertTrue(labels.contains("persecución"))
        assertTrue(labels.contains("clóset"))
        assertTrue(labels.contains("examen"))
        assertTrue(labels.contains("animal"))

        // Kinship detection
        assertTrue(labels.contains("Hermana"))
        assertTrue(labels.contains("Tío"))
        assertTrue(labels.contains("Ex"))
        assertTrue(labels.contains("Jefe"))

        // 4. Mid-sentence capitalized words require confirmation; sentence-start "Caminaba" and day "lunes" are excluded
        val rodrigo = chips.firstOrNull { it.label == "Rodrigo" }
        val sevilla = chips.firstOrNull { it.label == "Sevilla" }
        assertNotNull(rodrigo)
        assertNotNull(sevilla)
        assertTrue(rodrigo!!.requiresConfirmation)
        assertTrue(sevilla!!.requiresConfirmation)
        assertFalse(labels.contains("Caminaba"))

        // Verify strict priority ordering (USED_HISTORY before ALIAS before DICTIONARY before KINSHIP before CAPITALIZED_ENTITY)
        val idxSofia = chips.indexOfFirst { it.label == "Sofía" }
        val idxMama = chips.indexOfFirst { it.label == "Mamá" }
        val idxCaida = chips.indexOfFirst { it.label == "caída" }
        val idxHermana = chips.indexOfFirst { it.label == "Hermana" }
        val idxRodrigo = chips.indexOfFirst { it.label == "Rodrigo" }
        assertTrue(idxSofia < idxMama)
        assertTrue(idxMama < idxCaida)
        assertTrue(idxCaida < idxHermana)
        assertTrue(idxHermana < idxRodrigo)
    }

    @Test
    fun `narrative suggester detects lucidity, nightmare, emotions, and respects dismissal`() {
        val lucidRelato = "En medio de la calle me di cuenta de que soñaba y me alegré muchísimo."
        val lucidAnalysis = DreamNarrativeSuggester.analyze(
            relato = lucidRelato,
            usedSuggestions = DreamSuggestions(),
            savedCustomEmotions = listOf("Despertar interior"),
            aliases = emptyList(),
            feedbackMap = emptyMap(),
            currentTags = emptyList(),
            currentPeople = emptyList(),
            currentPlaces = emptyList(),
            currentEmotions = emptyList(),
            currentCustomEmotions = emptyList(),
            currentDreamType = DreamType.NORMAL,
            dismissedIds = emptySet()
        )
        assertEquals(DreamType.LUCIDO, lucidAnalysis.dreamTypeSuggestion?.dreamType)
        assertTrue(lucidAnalysis.emotionSuggestions.any { it.emotion == DreamEmotion.ALEGRIA })

        val nightmareRelato = "Tenía miedo, mucho terror y ansiedad; me sentí triste y angustiado todo el rato."
        val nightmareAnalysis = DreamNarrativeSuggester.analyze(
            relato = nightmareRelato,
            usedSuggestions = DreamSuggestions(),
            savedCustomEmotions = emptyList(),
            aliases = emptyList(),
            feedbackMap = emptyMap(),
            currentTags = emptyList(),
            currentPeople = emptyList(),
            currentPlaces = emptyList(),
            currentEmotions = emptyList(),
            currentCustomEmotions = emptyList(),
            currentDreamType = DreamType.NORMAL,
            dismissedIds = emptySet()
        )
        assertEquals(DreamType.PESADILLA, nightmareAnalysis.dreamTypeSuggestion?.dreamType)
        val suggestedEmotions = nightmareAnalysis.emotionSuggestions.mapNotNull { it.emotion }
        assertTrue(DreamEmotion.MIEDO in suggestedEmotions)
        assertTrue(DreamEmotion.ANSIEDAD in suggestedEmotions)
        assertTrue(DreamEmotion.TRISTEZA in suggestedEmotions)
        assertTrue(DreamEmotion.ANGUSTIA in suggestedEmotions)

        // Dismissing an emotion stops suggesting it in the same dream
        val miedoSuggestion = nightmareAnalysis.emotionSuggestions.first { it.emotion == DreamEmotion.MIEDO }
        val afterDismiss = DreamNarrativeSuggester.analyze(
            relato = nightmareRelato,
            usedSuggestions = DreamSuggestions(),
            savedCustomEmotions = emptyList(),
            aliases = emptyList(),
            feedbackMap = emptyMap(),
            currentTags = emptyList(),
            currentPeople = emptyList(),
            currentPlaces = emptyList(),
            currentEmotions = emptyList(),
            currentCustomEmotions = emptyList(),
            currentDreamType = DreamType.NORMAL,
            dismissedIds = setOf(miedoSuggestion.id)
        )
        assertFalse(afterDismiss.emotionSuggestions.any { it.emotion == DreamEmotion.MIEDO })
    }

    @Test
    fun `learning boosts accepted suggestions, stops repeatedly dismissed ones, and skips confirmation after 3 accepts`() {
        val fbCaidaKey = DreamNarrativeSuggester.feedbackKey(SuggestionTargetCategory.TAG, "caída")
        val fbAguaKey = DreamNarrativeSuggester.feedbackKey(SuggestionTargetCategory.TAG, "agua")
        val fbToledoEntityKey = DreamNarrativeSuggester.entityFeedbackKey("Toledo")

        val feedback = mapOf(
            // Dictionary item accepted 5 times -> promoted above unaccepted history item
            fbCaidaKey to SuggestionFeedback(
                key = fbCaidaKey,
                displayLabel = "caída",
                learnedCategory = SuggestionTargetCategory.TAG,
                acceptCount = 5,
                dismissCount = 0
            ),
            // Dismissed 3 times with 0 accepts -> suppressed completely
            fbAguaKey to SuggestionFeedback(
                key = fbAguaKey,
                displayLabel = "agua",
                learnedCategory = SuggestionTargetCategory.TAG,
                acceptCount = 0,
                dismissCount = 3
            ),
            // Capitalized entity accepted 3 times as PLACE -> no longer asks confirmation, defaults to PLACE 1-tap
            fbToledoEntityKey to SuggestionFeedback(
                key = fbToledoEntityKey,
                displayLabel = "Toledo",
                learnedCategory = SuggestionTargetCategory.PLACE,
                acceptCount = 3,
                dismissCount = 0
            )
        )

        val result = DreamNarrativeSuggester.analyze(
            relato = "Ayer caía por una cascada cerca de Toledo con Elena.",
            usedSuggestions = DreamSuggestions(people = listOf("Elena")),
            savedCustomEmotions = emptyList(),
            aliases = emptyList(),
            feedbackMap = feedback,
            currentTags = emptyList(),
            currentPeople = emptyList(),
            currentPlaces = emptyList(),
            currentEmotions = emptyList(),
            currentCustomEmotions = emptyList(),
            currentDreamType = DreamType.NORMAL,
            dismissedIds = emptySet()
        )

        val chips = result.chipSuggestions
        assertFalse(chips.any { it.label == "agua" })
        val caidaIdx = chips.indexOfFirst { it.label == "caída" }
        val elenaIdx = chips.indexOfFirst { it.label == "Elena" }
        assertTrue(caidaIdx >= 0 && elenaIdx >= 0)
        assertTrue(caidaIdx < elenaIdx)

        val toledo = chips.firstOrNull { it.label == "Toledo" }
        assertNotNull(toledo)
        assertEquals(SuggestionTargetCategory.PLACE, toledo?.category)
        assertFalse(toledo!!.requiresConfirmation)
    }

    @Test
    fun `editor viewmodel waits 600ms debounce while typing but analyzes immediately after dictation finishes`() = runBlocking {
        val vm = DreamEditorViewModel(
            dreamId = null,
            dreamRepository = dreamRepository,
            settingsRepository = settingsRepository,
            suggestionPreferencesRepository = suggestionPrefsRepository
        )
        delay(120)
        shadowOf(app.mainLooper).idle()

        // Typing should not immediately trigger suggestions before 600ms
        vm.onRelatoChange("Estaba en una tormenta hablando con mi mami mientras volaba.")
        shadowOf(app.mainLooper).idleFor(Duration.ofMillis(100))
        assertTrue(vm.uiState.value.narrativeSuggestions.isEmpty())

        // After > 600ms debounce, suggestions appear
        shadowOf(app.mainLooper).idleFor(Duration.ofMillis(700))
        val typedLabels = vm.uiState.value.narrativeSuggestions.map { it.label }
        assertTrue("tormenta" in typedLabels)
        assertTrue("Mamá" in typedLabels)
        assertTrue("vuelo" in typedLabels)

        // Dictation finish updates immediately without waiting 600ms
        vm.onRelatoDictationFinished("Había un incendio y vi una serpiente enorme en Toledo.")
        shadowOf(app.mainLooper).idle()
        val dictatedLabels = vm.uiState.value.narrativeSuggestions.map { it.label }
        assertTrue("fuego" in dictatedLabels)
        assertTrue("animal" in dictatedLabels)
        assertTrue("Toledo" in dictatedLabels)
    }

    @Test
    fun `emotions include 33 grouped emotions, preserve legacy emotions, and custom emotions appear first in stats filters and settings`() = runBlocking {
        assertEquals(13, DreamEmotion.selectableByFamily(EmotionFamily.POSITIVE).size)
        assertEquals(13, DreamEmotion.selectableByFamily(EmotionFamily.NEGATIVE).size)
        assertEquals(7, DreamEmotion.selectableByFamily(EmotionFamily.NEUTRAL).size)
        assertEquals(33, DreamEmotion.selectableEntries.size)

        // Legacy compatibility: NOSTALGIA, MISTERIO, ALIVIO deserialize cleanly from JSON & work in Dreams
        val legacyDream = Dream(
            id = "legacy-emotions-1",
            titulo = "Sueño clásico",
            relato = "Recuerdos de infancia",
            emociones = listOf(DreamEmotion.NOSTALGIA, DreamEmotion.MISTERIO, DreamEmotion.ALIVIO),
            customEmotions = listOf("Asombro cósmico")
        )
        val json = DreamJsonSerializer.exportToJson(listOf(legacyDream))
        val parsed = DreamJsonSerializer.importFromJson(json).getOrThrow()
        assertEquals(1, parsed.size)
        assertEquals(
            listOf(DreamEmotion.NOSTALGIA, DreamEmotion.MISTERIO, DreamEmotion.ALIVIO),
            parsed.first().emociones
        )
        assertEquals(listOf("Asombro cósmico"), parsed.first().customEmotions)

        // Save dream + add custom emotion to settings catalog
        dreamRepository.saveDream(legacyDream)
        suggestionPrefsRepository.addCustomEmotion("Asombro cósmico")
        suggestionPrefsRepository.addCustomEmotion("Vértigo dulce")

        // Statistics include custom emotions
        val report = DreamStatisticsCalculator.calculate(listOf(legacyDream))
        assertTrue(report.topEmotions.any { it.customName == "Asombro cósmico" && it.count == 1 })
        assertTrue(report.topEmotions.any { it.emotion == DreamEmotion.NOSTALGIA && it.count == 1 })

        // FilterDreams matches custom emotion both by chip filter and by text search query
        val byChip = DreamListViewModel.filterDreams(
            listOf(legacyDream),
            DreamFilterState(selectedCustomEmotions = setOf("asombro cósmico"))
        )
        assertEquals(1, byChip.size)
        val byQuery = DreamListViewModel.filterDreams(
            listOf(legacyDream),
            DreamFilterState(searchQuery = "cósmico")
        )
        assertEquals(1, byQuery.size)

        // DreamListViewModel puts custom emotions in availableCustomEmotions
        val listVm = DreamListViewModel(
            dreamRepository = dreamRepository,
            settingsRepository = settingsRepository,
            lucidNightRepository = LucidNightRepository(app),
            suggestionPreferencesRepository = suggestionPrefsRepository
        )
        delay(120)
        shadowOf(app.mainLooper).idle()
        val availableCustom = listVm.uiState.first { it.availableCustomEmotions.isNotEmpty() }.availableCustomEmotions
        assertTrue(availableCustom.contains("Asombro cósmico"))
        assertTrue(availableCustom.contains("Vértigo dulce"))

        // SettingsViewModel: rename updates catalog and dreams; delete removes from catalog only without deleting from dream
        val settingsVm = SettingsViewModel(
            dreamRepository = dreamRepository,
            settingsRepository = settingsRepository,
            suggestionPreferencesRepository = suggestionPrefsRepository
        )
        settingsVm.renameCustomEmotion("Asombro cósmico", "Maravilla estelar")
        withTimeout(3_000) {
            while (
                dreamRepository.getDreamById("legacy-emotions-1")?.customEmotions != listOf("Maravilla estelar") ||
                !suggestionPrefsRepository.customEmotionsFlow.first().contains("Maravilla estelar")
            ) {
                shadowOf(app.mainLooper).idle()
                delay(20)
            }
        }
        assertEquals(listOf("Maravilla estelar"), dreamRepository.getDreamById("legacy-emotions-1")?.customEmotions)
        assertTrue(suggestionPrefsRepository.customEmotionsFlow.first().contains("Maravilla estelar"))

        settingsVm.deleteCustomEmotion("Maravilla estelar")
        withTimeout(3_000) {
            while (suggestionPrefsRepository.customEmotionsFlow.first().contains("Maravilla estelar")) {
                shadowOf(app.mainLooper).idle()
                delay(20)
            }
        }
        assertFalse(suggestionPrefsRepository.customEmotionsFlow.first().contains("Maravilla estelar"))
        assertEquals(listOf("Maravilla estelar"), dreamRepository.getDreamById("legacy-emotions-1")?.customEmotions)
    }

    @Test
    fun `room migration 5 to 6 preserves existing dreams and drafts and adds customEmotions column`() = runBlocking {
        val dbName = "migration_v5_v6_oniria.db"
        app.deleteDatabase(dbName)

        val config = SupportSQLiteOpenHelper.Configuration.builder(app)
            .name(dbName)
            .callback(object : SupportSQLiteOpenHelper.Callback(5) {
                override fun onCreate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `dreams` (
                            `id` TEXT NOT NULL, `titulo` TEXT NOT NULL, `relato` TEXT NOT NULL,
                            `fechaHora` INTEGER NOT NULL, `tipo` TEXT NOT NULL, `emociones` TEXT NOT NULL,
                            `intensidad` INTEGER NOT NULL, `claridad` INTEGER NOT NULL,
                            `etiquetas` TEXT NOT NULL, `personas` TEXT NOT NULL, `lugares` TEXT NOT NULL,
                            `calidadSueno` INTEGER NOT NULL, `notas` TEXT NOT NULL,
                            `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL,
                            `deleted` INTEGER NOT NULL, `syncStatus` TEXT NOT NULL,
                            PRIMARY KEY(`id`)
                        )
                        """.trimIndent()
                    )
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `dream_drafts` (
                            `draftKey` TEXT NOT NULL, `dreamId` TEXT NOT NULL, `titulo` TEXT NOT NULL,
                            `relato` TEXT NOT NULL, `fechaHora` INTEGER NOT NULL, `tipo` TEXT NOT NULL,
                            `emociones` TEXT NOT NULL, `intensidad` INTEGER NOT NULL, `claridad` INTEGER NOT NULL,
                            `etiquetas` TEXT NOT NULL, `personas` TEXT NOT NULL, `lugares` TEXT NOT NULL,
                            `calidadSueno` INTEGER NOT NULL, `notas` TEXT NOT NULL, `updatedAt` INTEGER NOT NULL,
                            PRIMARY KEY(`draftKey`)
                        )
                        """.trimIndent()
                    )
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `meditation_sessions` (
                            `id` TEXT NOT NULL, `mode` TEXT NOT NULL, `soundscape` TEXT NOT NULL,
                            `durationMinutes` INTEGER NOT NULL, `completedSeconds` INTEGER NOT NULL,
                            `startedAtMillis` INTEGER NOT NULL, `completedAtMillis` INTEGER NOT NULL,
                            `updatedAtMillis` INTEGER NOT NULL DEFAULT 0,
                            `deleted` INTEGER NOT NULL DEFAULT 0,
                            `syncStatus` TEXT NOT NULL DEFAULT 'PENDING',
                            PRIMARY KEY(`id`)
                        )
                        """.trimIndent()
                    )
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `reality_check_logs` (
                            `id` TEXT NOT NULL, `challengeId` TEXT NOT NULL, `challengeText` TEXT NOT NULL,
                            `scheduledAtMillis` INTEGER NOT NULL, `respondedAtMillis` INTEGER NOT NULL,
                            `awareness` TEXT NOT NULL, `completed` INTEGER NOT NULL,
                            PRIMARY KEY(`id`)
                        )
                        """.trimIndent()
                    )
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `lucid_morning_records` (
                            `id` TEXT NOT NULL, `nightStartMillis` INTEGER NOT NULL,
                            `recordedAtMillis` INTEGER NOT NULL, `wakeupCount` INTEGER NOT NULL,
                            `recallNotes` TEXT NOT NULL, `summary` TEXT NOT NULL,
                            PRIMARY KEY(`id`)
                        )
                        """.trimIndent()
                    )
                    db.execSQL(
                        """
                        INSERT INTO `dreams` VALUES (
                            'dream-v5-1', 'Sueño v5', 'Con nostalgia previa',
                            1700000000000, 'NORMAL', '["NOSTALGIA","ALIVIO"]', 4, 4,
                            '["hogar"]', '[]', '["Casa"]', 4, '',
                            1700000000000, 1700000000000, 0, 'SYNCED'
                        )
                        """.trimIndent()
                    )
                    db.execSQL(
                        """
                        INSERT INTO `dream_drafts` VALUES (
                            'new', 'draft-v5-1', 'Borrador v5', 'Texto borrador',
                            1700000000000, 'NORMAL', '["MISTERIO"]', 3, 3,
                            '[]', '[]', '[]', 3, '', 1700000000000
                        )
                        """.trimIndent()
                    )
                }

                override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
            })
            .build()

        val v5Helper = FrameworkSQLiteOpenHelperFactory().create(config)
        v5Helper.writableDatabase.close()
        v5Helper.close()

        val migratedDb = Room.databaseBuilder(app, DreamDatabase::class.java, dbName)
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
            val migratedDream = migratedDb.dreamDao().getDreamById("dream-v5-1")
            assertNotNull(migratedDream)
            assertEquals(listOf(DreamEmotion.NOSTALGIA, DreamEmotion.ALIVIO), migratedDream?.emociones)
            assertEquals(emptyList<String>(), migratedDream?.customEmotions)

            val migratedDraft = migratedDb.dreamDraftDao().getDraft(DreamDraft.KEY_NEW)
            assertNotNull(migratedDraft)
            assertEquals("Borrador v5", migratedDraft?.titulo)
            assertEquals(emptyList<String>(), migratedDraft?.customEmotions)
        } finally {
            migratedDb.close()
            app.deleteDatabase(dbName)
        }
    }

    @Test
    fun `dream editor ui shows suggestion chips under etiquetas, allows 1-tap accept, dismiss X, and adding custom emotion`() {
        val vm = DreamEditorViewModel(
            dreamId = null,
            dreamRepository = dreamRepository,
            settingsRepository = settingsRepository,
            suggestionPreferencesRepository = suggestionPrefsRepository
        )

        composeRule.setContent {
            val state by vm.uiState.collectAsState()
            OniriaTheme {
                DreamEditorScreen(
                    uiState = state,
                    onBackClick = {},
                    onTituloChange = vm::onTituloChange,
                    onRelatoChange = vm::onRelatoChange,
                    onRelatoDictationFinished = vm::onRelatoDictationFinished,
                    onFechaHoraChange = vm::onFechaHoraChange,
                    onTipoChange = vm::onTipoChange,
                    onToggleEmotion = vm::toggleEmotion,
                    onToggleCustomEmotion = vm::toggleCustomEmotion,
                    onAddCustomEmotion = vm::addAndSelectCustomEmotion,
                    onAcceptNarrativeSuggestion = vm::acceptNarrativeSuggestion,
                    onDismissNarrativeSuggestion = vm::dismissNarrativeSuggestion,
                    onIntensidadChange = vm::onIntensidadChange,
                    onClaridadChange = vm::onClaridadChange,
                    onCalidadChange = vm::onCalidadChange,
                    onAddEtiqueta = vm::addEtiqueta,
                    onRemoveEtiqueta = vm::removeEtiqueta,
                    onAddPersona = vm::addPersona,
                    onRemovePersona = vm::removePersona,
                    onAddLugar = vm::addLugar,
                    onRemoveLugar = vm::removeLugar,
                    onNotasChange = vm::onNotasChange,
                    onDiscardDraft = vm::discardDraft,
                    onTranscribeAudio = { Result.success("") },
                    onSaveClick = {}
                )
            }
        }

        composeRule.waitUntil(timeoutMillis = 3_000) {
            composeRule.onAllNodesWithTag("dream_story_input").fetchSemanticsNodes().isNotEmpty()
        }

        // Simulate dictation finish with rich example narrative
        composeRule.runOnUiThread {
            vm.onRelatoDictationFinished(
                "Supe que estaba soñando cuando volaba con mi mami sobre la casa y tenía miedo."
            )
        }
        composeRule.waitForIdle()

        // Suggested lucid dream banner visible & applicable
        composeRule.onNodeWithTag("suggested_dream_type_banner").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("accept_suggested_dream_type").performScrollTo().performClick()
        assertEquals(DreamType.LUCIDO, vm.uiState.value.tipo)

        // Suggestions under Etiquetas: tap "vuelo" to add, dismiss "casa" with X
        composeRule.onNodeWithTag("narrative_suggestions_container").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("accept_suggestion_vuelo").performScrollTo().performClick()
        assertTrue(vm.uiState.value.etiquetas.contains("vuelo"))

        composeRule.onNodeWithTag("dismiss_suggestion_casa").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertFalse(vm.uiState.value.narrativeSuggestions.any { it.label == "casa" })

        // Add custom emotion via "+ Otra" dialog
        composeRule.onNodeWithTag("add_custom_emotion_button").performScrollTo().performClick()
        composeRule.onNodeWithTag("custom_emotion_input").performTextInput("Fascinación lúcida")
        composeRule.onNodeWithTag("confirm_custom_emotion_button").performClick()
        composeRule.waitForIdle()

        assertTrue(vm.uiState.value.customEmotions.contains("Fascinación lúcida"))
        composeRule.onNodeWithTag("custom_emotions_group").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Fascinación lúcida").assertExists()

        // Suggested emotion "Miedo" is visible and can be dismissed
        composeRule.onNodeWithTag("emotion_suggestion_miedo").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("dismiss_emotion_suggestion_miedo").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertFalse(vm.uiState.value.emotionSuggestions.any { it.emotion == DreamEmotion.MIEDO })
    }
}
