package com.example

import android.Manifest
import android.app.Application
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import com.example.data.preferences.AppSettings
import com.example.data.remote.ConnectionTestResult
import com.example.data.repository.DreamRepository
import com.example.domain.model.Dream
import com.example.domain.model.DreamDraft
import com.example.domain.model.DreamEmotion
import com.example.domain.model.DreamStatisticsCalculator
import com.example.domain.model.DreamSuggestions
import com.example.domain.model.DreamType
import com.example.domain.model.ImportResult
import com.example.domain.model.StatsDatePreset
import com.example.domain.model.StatsSymbolFilter
import com.example.domain.model.SymbolCategory
import com.example.domain.model.SyncResult
import com.example.ui.editor.DreamEditorScreen
import com.example.ui.editor.DreamEditorUiState
import com.example.ui.navigation.OniriaNavHost
import com.example.ui.navigation.OniriaRoutes
import com.example.ui.security.AppLockManager
import com.example.ui.security.AppLockScreen
import com.example.ui.statistics.DreamStatisticsScreen
import com.example.ui.statistics.DreamStatisticsViewModel
import com.example.ui.theme.LocalReducedMotion
import com.example.ui.theme.OniriaTheme
import com.example.ui.util.DayKey
import com.example.ui.util.millisForDay
import com.example.widget.OniriaQuickWidgetProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class WidgetAndStatisticsTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `widget RemoteViews exposes all actions including sound monitor and contains zero dream content`() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val remoteViews = OniriaQuickWidgetProvider.buildRemoteViews(context)
        val inflated = remoteViews.apply(context, null)

        val collectedTexts = collectTexts(inflated)
        assertTrue(collectedTexts.contains("Oniria"))
        assertTrue(collectedTexts.contains("Privado"))
        assertTrue(collectedTexts.contains("Anotar sueño"))
        assertTrue(collectedTexts.contains("Dictar sueño"))
        assertTrue(collectedTexts.contains("Noche lúcida"))
        assertTrue(collectedTexts.contains("Meditar"))
        assertTrue(collectedTexts.contains("Monitor · Iniciar"))

        assertEquals(7, collectedTexts.size)
        assertFalse(collectedTexts.any { it.contains("sueños", ignoreCase = true) })
    }

    @Test
    fun `widget intents map to expected deep link routes and preserve widget launch flag`() {
        val context = ApplicationProvider.getApplicationContext<Application>()

        val writeIntent = OniriaQuickWidgetProvider.buildActionIntent(
            context,
            OniriaQuickWidgetProvider.ACTION_WIDGET_WRITE_DREAM
        )
        assertTrue(writeIntent.getBooleanExtra(OniriaQuickWidgetProvider.EXTRA_WIDGET_LAUNCH, false))
        assertEquals(
            OniriaRoutes.createDream(startDictation = false),
            MainActivity.resolveDeepLinkRoute(writeIntent)
        )

        val dictateIntent = OniriaQuickWidgetProvider.buildActionIntent(
            context,
            OniriaQuickWidgetProvider.ACTION_WIDGET_DICTATE_DREAM
        )
        assertTrue(dictateIntent.getBooleanExtra(OniriaQuickWidgetProvider.EXTRA_WIDGET_LAUNCH, false))
        assertEquals(
            OniriaRoutes.createDream(startDictation = true),
            MainActivity.resolveDeepLinkRoute(dictateIntent)
        )

        val lucidIntent = OniriaQuickWidgetProvider.buildActionIntent(
            context,
            OniriaQuickWidgetProvider.ACTION_WIDGET_LUCID_NIGHT
        )
        assertEquals(
            OniriaRoutes.LUCID_NIGHT,
            MainActivity.resolveDeepLinkRoute(lucidIntent)
        )

        val meditateIntent = OniriaQuickWidgetProvider.buildActionIntent(
            context,
            OniriaQuickWidgetProvider.ACTION_WIDGET_MEDITATE
        )
        assertEquals(
            OniriaRoutes.MEDITATE,
            MainActivity.resolveDeepLinkRoute(meditateIntent)
        )

        val soundMonitorIntent = OniriaQuickWidgetProvider.buildActionIntent(
            context,
            OniriaQuickWidgetProvider.ACTION_WIDGET_SOUND_MONITOR
        )
        assertEquals(
            OniriaRoutes.SOUND_MONITOR,
            MainActivity.resolveDeepLinkRoute(soundMonitorIntent)
        )

        val toggleMonitorIntent = OniriaQuickWidgetProvider.buildActionIntent(
            context,
            OniriaQuickWidgetProvider.ACTION_WIDGET_TOGGLE_SOUND_MONITOR
        )
        assertEquals(
            OniriaRoutes.SOUND_MONITOR,
            MainActivity.resolveDeepLinkRoute(toggleMonitorIntent)
        )
    }

    @Test
    fun `widget dictate action stays locked until PIN unlock then opens editor and starts recording`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        shadowOf(app).grantPermissions(Manifest.permission.RECORD_AUDIO)

        val appContainer = (app as OniriaApplication).container
        val salt = AppLockManager.generateSalt()
        val pinHash = AppLockManager.hashPin("2468", salt)
        runBlocking {
            appContainer.settingsRepository.saveAppPin(pinHash = pinHash, pinSalt = salt)
            appContainer.settingsRepository.setAppLockEnabled(true)
        }

        val dictateIntent = OniriaQuickWidgetProvider.buildActionIntent(
            app,
            OniriaQuickWidgetProvider.ACTION_WIDGET_DICTATE_DREAM
        )
        val pendingRoute = MainActivity.resolveDeepLinkRoute(dictateIntent)
        assertEquals("dream_editor?startDictation=true", pendingRoute)

        var isLocked = true
        var consumedRoute: String? = pendingRoute

        composeRule.setContent {
            val lockedState = androidx.compose.runtime.remember {
                androidx.compose.runtime.mutableStateOf(isLocked)
            }
            val routeState = androidx.compose.runtime.remember {
                androidx.compose.runtime.mutableStateOf(consumedRoute)
            }

            OniriaTheme {
                CompositionLocalProvider(LocalReducedMotion provides true) {
                    if (lockedState.value) {
                        AppLockScreen(
                            settings = AppSettings(
                                appLockEnabled = true,
                                pinHash = pinHash,
                                pinSalt = salt
                            ),
                            onUnlocked = {
                                isLocked = false
                                lockedState.value = false
                            }
                        )
                    } else {
                        OniriaNavHost(
                            appContainer = appContainer,
                            pendingDeepLinkRoute = routeState.value,
                            onDeepLinkConsumed = {
                                consumedRoute = null
                                routeState.value = null
                            },
                            onLockAppRequested = {
                                isLocked = true
                                lockedState.value = true
                            }
                        )
                    }
                }
            }
        }

        // While locked, PIN gate is visible and Dream Editor is NOT exposed
        composeRule.onNodeWithText("Oniria está protegida").assertIsDisplayed()
        composeRule.onAllNodesWithTag("dream_title_input").assertCountEquals(0)
        composeRule.onAllNodesWithTag("relato_mic_button").assertCountEquals(0)

        // Unlock with PIN 2468
        listOf("2", "4", "6", "8").forEach { digit ->
            composeRule.onNodeWithTag("pin_key_$digit").performScrollTo().performClick()
        }
        composeRule.onNodeWithTag("pin_unlock_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertFalse(isLocked)
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag("dream_title_input").fetchSemanticsNodes().isNotEmpty()
        }

        // Once unlocked, pending dictate widget route opens Dream Editor and starts recording
        composeRule.onNodeWithTag("dream_title_input").assertExists()
        composeRule.onNodeWithTag("relato_mic_button").assertExists()
        composeRule.onNodeWithTag("dictation_live_banner").performScrollTo().assertIsDisplayed()
        assertNull(consumedRoute)
    }

    @Test
    fun `dream editor autoStartDictation immediately starts recording when permitted`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        shadowOf(app).grantPermissions(Manifest.permission.RECORD_AUDIO)

        composeRule.setContent {
            OniriaTheme {
                DreamEditorScreen(
                    uiState = DreamEditorUiState(isLoading = false, id = "widget_dictate_1"),
                    autoStartDictation = true,
                    onBackClick = {},
                    onTituloChange = {},
                    onRelatoChange = {},
                    onFechaHoraChange = {},
                    onTipoChange = {},
                    onToggleEmotion = {},
                    onIntensidadChange = {},
                    onClaridadChange = {},
                    onCalidadChange = {},
                    onAddEtiqueta = {},
                    onRemoveEtiqueta = {},
                    onAddPersona = {},
                    onRemovePersona = {},
                    onAddLugar = {},
                    onRemoveLugar = {},
                    onNotasChange = {},
                    onDiscardDraft = {},
                    onTranscribeAudio = { Result.success("texto") },
                    onSaveClick = {}
                )
            }
        }

        composeRule.onNodeWithTag("dictation_live_banner").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `statistics calculator ranks emotions and symbols, builds monthly evolution, filters by date, and excludes deleted dreams`() {
        val jan10 = millisForDay(DayKey(2026, 0, 10), hour = 7, minute = 30)
        val feb14 = millisForDay(DayKey(2026, 1, 14), hour = 8, minute = 0)
        val mar03 = millisForDay(DayKey(2026, 2, 3), hour = 6, minute = 45)
        val mar20 = millisForDay(DayKey(2026, 2, 20), hour = 7, minute = 15)

        val dreams = listOf(
            Dream(
                id = "1",
                titulo = "Océano nocturno",
                relato = "Volando sobre olas",
                fechaHora = jan10,
                tipo = DreamType.LUCIDO,
                emociones = listOf(DreamEmotion.ASOMBRO, DreamEmotion.PAZ),
                claridad = 5,
                intensidad = 4,
                calidadSueno = 4,
                etiquetas = listOf("agua", "vuelo"),
                personas = listOf("Elena"),
                lugares = listOf("Océano"),
                deleted = false
            ),
            Dream(
                id = "2",
                titulo = "Biblioteca del faro",
                relato = "Conversación con Elena",
                fechaHora = feb14,
                tipo = DreamType.NORMAL,
                emociones = listOf(DreamEmotion.PAZ, DreamEmotion.CURIOSIDAD),
                claridad = 3,
                intensidad = 3,
                calidadSueno = 5,
                etiquetas = listOf("agua", "libros"),
                personas = listOf("elena", "Mateo"),
                lugares = listOf("Faro"),
                deleted = false
            ),
            Dream(
                id = "3",
                titulo = "Regreso al océano",
                relato = "Mucha calma y luces",
                fechaHora = mar03,
                tipo = DreamType.LUCIDO,
                emociones = listOf(DreamEmotion.PAZ),
                claridad = 4,
                intensidad = 5,
                calidadSueno = 4,
                etiquetas = listOf("vuelo", "agua"),
                personas = listOf("Elena"),
                lugares = listOf("océano"),
                deleted = false
            ),
            Dream(
                id = "deleted_secret",
                titulo = "Sueño eliminado secreto",
                relato = "No debe contarse",
                fechaHora = mar20,
                tipo = DreamType.PESADILLA,
                emociones = listOf(DreamEmotion.MIEDO, DreamEmotion.MIEDO),
                claridad = 1,
                intensidad = 5,
                calidadSueno = 1,
                etiquetas = listOf("secreto_borrado"),
                personas = listOf("Fantasma"),
                lugares = listOf("Sótano"),
                deleted = true
            )
        )

        val fullReport = DreamStatisticsCalculator.calculate(dreams)

        // Excludes deleted dream cleanly
        assertEquals(3, fullReport.totalDreams)
        assertEquals(2, fullReport.lucidDreams)
        assertEquals(66.67f, fullReport.lucidRatePercent, 0.2f)
        assertEquals(4.0f, fullReport.averageClarity, 0.01f)
        assertFalse(fullReport.topEmotions.any { it.emotion == DreamEmotion.MIEDO })
        assertFalse(fullReport.topSymbols.any { it.name.equals("secreto_borrado", ignoreCase = true) })
        assertFalse(fullReport.topPeople.any { it.name.equals("Fantasma", ignoreCase = true) })
        assertFalse(fullReport.topPlaces.any { it.name.equals("Sótano", ignoreCase = true) })

        // Emotions ranked properly
        assertEquals(DreamEmotion.PAZ, fullReport.topEmotions.first().emotion)
        assertEquals(3, fullReport.topEmotions.first().count)
        assertEquals(100f, fullReport.topEmotions.first().percentage, 0.01f)

        // Symbols across tags, people, places (case-insensitive deduplication per dream)
        assertEquals("agua", fullReport.topTags.first().name)
        assertEquals(3, fullReport.topTags.first().count)
        assertEquals(SymbolCategory.TAG, fullReport.topTags.first().category)

        assertEquals("Elena", fullReport.topPeople.first().name)
        assertEquals(3, fullReport.topPeople.first().count)
        assertEquals(SymbolCategory.PERSON, fullReport.topPeople.first().category)

        assertEquals("Océano", fullReport.topPlaces.first().name)
        assertEquals(2, fullReport.topPlaces.first().count)
        assertEquals(SymbolCategory.PLACE, fullReport.topPlaces.first().category)

        // Monthly evolution chronological Jan -> Feb -> Mar
        assertEquals(3, fullReport.monthlyEvolution.size)
        assertEquals(listOf(0, 1, 2), fullReport.monthlyEvolution.map { it.month })
        assertEquals(1, fullReport.monthlyEvolution[0].lucidCount)
        assertEquals(0, fullReport.monthlyEvolution[1].lucidCount)
        assertEquals(1, fullReport.monthlyEvolution[2].lucidCount)

        // Date filter (also supports swapped bounds automatically)
        val filteredReport = DreamStatisticsCalculator.calculate(
            dreams = dreams,
            dateFromMillis = mar03,
            dateToMillis = feb14
        )
        assertEquals(2, filteredReport.totalDreams)
        assertEquals(listOf(1, 2), filteredReport.monthlyEvolution.map { it.month })
    }

    @Test
    fun `statistics screen renders metrics, monthly evolution, emotions, symbol filters and resets date range`() {
        val repo = FakeDreamRepository()
        val now = millisForDay(DayKey(2026, 5, 15))
        val old = millisForDay(DayKey(2026, 0, 5))

        repo.emitDreams(
            listOf(
                Dream(
                    id = "s1",
                    titulo = "Bosque dorado",
                    relato = "Caminando entre pinos",
                    fechaHora = now,
                    tipo = DreamType.LUCIDO,
                    emociones = listOf(DreamEmotion.ALEGRIA, DreamEmotion.PAZ),
                    etiquetas = listOf("naturaleza"),
                    personas = listOf("Sofía"),
                    lugares = listOf("Bosque"),
                    deleted = false
                ),
                Dream(
                    id = "s2",
                    titulo = "Ciudad de cristal",
                    relato = "Torre alta",
                    fechaHora = old,
                    tipo = DreamType.NORMAL,
                    emociones = listOf(DreamEmotion.ASOMBRO),
                    etiquetas = listOf("arquitectura"),
                    personas = listOf("Sofía", "Marco"),
                    lugares = listOf("Ciudad"),
                    deleted = false
                ),
                Dream(
                    id = "s_deleted",
                    titulo = "Borrado",
                    relato = "Ignorar",
                    fechaHora = now,
                    tipo = DreamType.PESADILLA,
                    emociones = listOf(DreamEmotion.MIEDO),
                    etiquetas = listOf("ignorado"),
                    personas = listOf("Oculto"),
                    lugares = listOf("Nada"),
                    deleted = true
                )
            )
        )

        val vm = DreamStatisticsViewModel(
            dreamRepository = repo,
            computeDispatcher = Dispatchers.Main.immediate
        )

        composeRule.setContent {
            val liveState by vm.uiState.collectAsState()
            OniriaTheme {
                CompositionLocalProvider(LocalReducedMotion provides true) {
                    DreamStatisticsScreen(
                        uiState = liveState,
                        onBackClick = {},
                        onPresetSelect = { preset -> vm.selectPreset(preset, nowMillis = now) },
                        onDateRangeChange = vm::setDateRange,
                        onClearDateFilter = vm::clearDateFilter,
                        onSymbolFilterSelect = vm::selectSymbolFilter,
                        onSectionSelect = vm::selectSection,
                        onEmotionRangeSelect = vm::selectEmotionRange,
                        onToggleSeriesKey = vm::toggleSeriesKey,
                        onQualityClarityMetricSelect = vm::selectQualityClarityMetric,
                        onRadarModeSelect = vm::selectRadarMode
                    )
                }
            }
        }

        // Deleted dream excluded -> 2 active dreams shown
        composeRule.onNodeWithTag("stats_active_count_label")
            .assertTextContains("2 sueños activos", substring = true)

        val listNode = composeRule.onNodeWithTag("stats_lazy_column")
        listNode.performScrollToNode(hasTestTag("stats_monthly_card"))
        composeRule.onNodeWithTag("stats_monthly_card").assertExists()
        // 2 months -> bar mode with exact values and interactive inspection card
        composeRule.onNodeWithTag("stats_monthly_mode_bars").assertExists()
        composeRule.onNodeWithTag("stats_monthly_period_0").performScrollTo().performClick()
        composeRule.onNodeWithTag("stats_monthly_inspect_card").assertExists()

        // Navigate to Emociones tab -> shows non-deleted emotion and excludes deleted dream emotion
        listNode.performScrollToNode(hasTestTag("stats_section_tabs"))
        composeRule.onNodeWithTag("stats_section_emociones").performScrollTo().performClick()
        listNode.performScrollToNode(hasTestTag("stats_emotions_card"))
        composeRule.onNodeWithTag("stats_emotions_card").assertExists()
        composeRule.onNodeWithTag("stats_emotion_row_alegria").performScrollTo().assertIsDisplayed()
        composeRule.onAllNodesWithTag("stats_emotion_row_miedo").assertCountEquals(0)

        // Navigate to Símbolos tab -> filter switches between Todos -> Personas -> Etiquetas -> Lugares
        listNode.performScrollToNode(hasTestTag("stats_section_tabs"))
        composeRule.onNodeWithTag("stats_section_simbolos").performScrollTo().performClick()
        listNode.performScrollToNode(hasTestTag("stats_symbols_card"))
        composeRule.onNodeWithTag("stats_symbols_card").assertExists()
        composeRule.onNodeWithTag("stats_symbol_filter_people").performScrollTo().performClick()
        composeRule.onNodeWithTag("stats_symbol_row_0").performScrollTo().assertTextContains("Sofía", substring = true)
        composeRule.onNodeWithTag("stats_symbol_row_1").performScrollTo().assertTextContains("Marco", substring = true)

        composeRule.onNodeWithTag("stats_symbol_filter_tags").performScrollTo().performClick()
        composeRule.onNodeWithTag("stats_symbol_row_0").performScrollTo().assertTextContains("#arquitectura", substring = true)

        composeRule.onNodeWithTag("stats_symbol_filter_places").performScrollTo().performClick()
        composeRule.onNodeWithTag("stats_symbol_row_0").performScrollTo().assertTextContains("Bosque", substring = true)

        // Apply "30 días" date preset (centered around `now` = Jun 15, excluding Jan 5)
        listNode.performScrollToNode(hasTestTag("stats_date_filter_card"))
        composeRule.onNodeWithTag("stats_preset_last_30_days").performScrollTo().performClick()
        composeRule.onNodeWithTag("stats_active_count_label")
            .performScrollTo()
            .assertTextContains("1 sueños activos", substring = true)

        // Clear filter restores all 2 active dreams
        composeRule.onNodeWithTag("stats_clear_dates_button").performScrollTo().performClick()
        composeRule.onNodeWithTag("stats_active_count_label")
            .performScrollTo()
            .assertTextContains("2 sueños activos", substring = true)
    }

    private fun collectTexts(root: View): List<String> {
        val result = mutableListOf<String>()
        if (root is TextView && !root.text.isNullOrBlank()) {
            result.add(root.text.toString())
        }
        if (root is ViewGroup) {
            for (i in 0 until root.childCount) {
                result.addAll(collectTexts(root.getChildAt(i)))
            }
        }
        return result
    }

    private class FakeDreamRepository : DreamRepository {
        private val allDreams = MutableStateFlow<List<Dream>>(emptyList())

        fun emitDreams(dreams: List<Dream>) {
            allDreams.value = dreams
        }

        override fun observeDreams(includeDeleted: Boolean): Flow<List<Dream>> =
            allDreams.map { list -> if (includeDeleted) list else list.filter { !it.deleted } }

        override fun observeDeletedDreams(): Flow<List<Dream>> =
            allDreams.map { list -> list.filter { it.deleted } }

        override fun observeDreamById(id: String): Flow<Dream?> =
            allDreams.map { list -> list.firstOrNull { it.id == id } }

        override fun observePendingSyncCount(): Flow<Int> =
            allDreams.map { 0 }

        override fun observeUsedSuggestions(): Flow<DreamSuggestions> =
            MutableStateFlow(DreamSuggestions())

        override suspend fun getDreamById(id: String): Dream? = allDreams.value.firstOrNull { it.id == id }
        override suspend fun saveDream(dream: Dream) {}
        override suspend fun softDeleteDream(id: String) {}
        override suspend fun restoreDream(id: String) {}
        override suspend fun permanentlyDeleteDream(id: String) {}
        override suspend fun emptyTrash() {}
        override suspend fun getPendingSyncDreams(): List<Dream> = emptyList()
        override suspend fun syncWithRemote(primaryUrl: String, altUrl: String, token: String): SyncResult =
            SyncResult.NotConfigured("")
        override suspend fun testConnection(primaryUrl: String, altUrl: String, token: String): ConnectionTestResult =
            ConnectionTestResult.ServerNotFound
        override suspend fun transcribeAudio(
            audioFile: File,
            primaryUrl: String,
            altUrl: String,
            token: String
        ): Result<String> = Result.success("")
        override suspend fun importDreams(dreams: List<Dream>): ImportResult = ImportResult(0, 0, 0)
        override suspend fun importFromJson(jsonString: String): Result<ImportResult> =
            Result.success(ImportResult(0, 0, 0))

        override fun observeDraft(draftKey: String): Flow<DreamDraft?> = MutableStateFlow(null)
        override suspend fun getDraft(draftKey: String): DreamDraft? = null
        override suspend fun saveDraft(draft: DreamDraft) {}
        override suspend fun deleteDraft(draftKey: String) {}
    }
}
