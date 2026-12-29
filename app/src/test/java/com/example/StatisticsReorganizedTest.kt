package com.example

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import com.example.data.remote.ConnectionTestResult
import com.example.data.repository.DreamRepository
import com.example.domain.model.CustomDreamType
import com.example.domain.model.Dream
import com.example.domain.model.DreamDraft
import com.example.domain.model.DreamEmotion
import com.example.domain.model.DreamStatisticsExtendedCalculator
import com.example.domain.model.DreamSuggestions
import com.example.domain.model.DreamType
import com.example.domain.model.ImportResult
import com.example.domain.model.QualityClarityMetric
import com.example.domain.model.RadarComparisonMode
import com.example.domain.model.StatisticsSection
import com.example.domain.model.StatsSeriesOption
import com.example.domain.model.SyncResult
import com.example.ui.statistics.DreamStatisticsScreen
import com.example.ui.statistics.DreamStatisticsViewModel
import com.example.ui.theme.LocalReducedMotion
import com.example.ui.theme.OniriaTheme
import com.example.ui.util.DayKey
import com.example.ui.util.millisForDay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class StatisticsReorganizedTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Before
    fun clearCache() {
        DreamStatisticsExtendedCalculator.clearCache()
    }

    private fun makeDream(
        id: String,
        day: DayKey,
        type: DreamType = DreamType.NORMAL,
        customType: String = "",
        emotions: List<DreamEmotion> = listOf(DreamEmotion.PAZ),
        clarity: Int = 3,
        quality: Int = 4,
        deleted: Boolean = false
    ) = Dream(
        id = id,
        titulo = "Sueño $id",
        relato = "Relato $id",
        fechaHora = millisForDay(day, hour = 7),
        tipo = type,
        customType = customType,
        emociones = emotions,
        claridad = clarity,
        calidadSueno = quality,
        deleted = deleted
    )

    @Test
    fun `totals and distribution invariant hold for 0, 1, 2, and 50 dreams including deleted and custom types`() {
        val customTypes = listOf(
            CustomDreamType(id = "ct-astral", name = "Astral", colorHex = "#7ED6DF")
        )

        // 0 dreams (plus a deleted one)
        val r0 = DreamStatisticsExtendedCalculator.calculate(
            dreams = listOf(makeDream("del0", DayKey(2026, 5, 1), type = DreamType.LUCIDO, deleted = true)),
            customDreamTypes = customTypes,
            useCache = false
        )
        assertEquals(0, r0.base.totalDreams)
        assertEquals(0, r0.dreamTypeDistribution.sumOf { it.count })

        // 1 dream
        val r1 = DreamStatisticsExtendedCalculator.calculate(
            dreams = listOf(makeDream("one", DayKey(2026, 5, 2), type = DreamType.VUELO)),
            customDreamTypes = customTypes,
            useCache = false
        )
        assertEquals(1, r1.base.totalDreams)
        assertEquals(1, r1.dreamTypeDistribution.sumOf { it.count })
        assertEquals("VUELO", r1.dreamTypeDistribution.single().key)
        assertEquals(1, r1.base.monthlyEvolution.size)

        // 2 dreams (1 Normal + 1 custom type)
        val r2 = DreamStatisticsExtendedCalculator.calculate(
            dreams = listOf(
                makeDream("a", DayKey(2026, 4, 10), type = DreamType.NORMAL),
                makeDream("b", DayKey(2026, 5, 10), type = DreamType.NORMAL, customType = "Astral"),
                makeDream("del", DayKey(2026, 5, 11), type = DreamType.PESADILLA, deleted = true)
            ),
            customDreamTypes = customTypes,
            useCache = false
        )
        assertEquals(2, r2.base.totalDreams)
        assertEquals(2, r2.dreamTypeDistribution.sumOf { it.count })
        assertEquals(1, r2.dreamTypeDistribution.first { it.key == DreamType.NORMAL.name }.count)
        assertEquals(1, r2.dreamTypeDistribution.first { it.key == CustomDreamType.keyForName("Astral") }.count)
        assertEquals(0, r2.base.lucidDreams)

        // 50 active dreams spread across all built-in + custom types + 5 deleted dreams
        val builtIns = DreamType.entries
        val fiftyDreams = buildList {
            for (i in 0 until 50) {
                val month = i % 5 // 5 months (>= 3 -> line chart)
                val day = ((i / 5) * 2 + 1).coerceAtMost(28)
                if (i % 10 == 0) {
                    add(
                        makeDream(
                            id = "d$i",
                            day = DayKey(2026, month, day),
                            type = DreamType.LUCIDO, // must NOT double-count as LUCIDO when customType is set
                            customType = "Astral",
                            emotions = listOf(DreamEmotion.ASOMBRO, DreamEmotion.PAZ),
                            clarity = (i % 5) + 1,
                            quality = ((i + 2) % 5) + 1
                        )
                    )
                } else {
                    val t = builtIns[i % builtIns.size]
                    add(
                        makeDream(
                            id = "d$i",
                            day = DayKey(2026, month, day),
                            type = t,
                            emotions = listOf(DreamEmotion.selectableEntries[i % 6]),
                            clarity = (i % 5) + 1,
                            quality = ((i + 1) % 5) + 1
                        )
                    )
                }
            }
            for (j in 0 until 5) {
                add(
                    makeDream(
                        id = "deleted_$j",
                        day = DayKey(2026, 2, 10 + j),
                        type = DreamType.PESADILLA,
                        deleted = true
                    )
                )
            }
        }

        val r50 = DreamStatisticsExtendedCalculator.calculate(
            dreams = fiftyDreams,
            customDreamTypes = customTypes,
            useCache = false
        )
        assertEquals(50, r50.base.totalDreams)
        assertEquals(50, r50.dreamTypeDistribution.sumOf { it.count })
        assertEquals(50, r50.base.monthlyEvolution.sumOf { it.totalCount })
        assertEquals(50, r50.weeklyEvolution.sumOf { it.totalCount })
        assertEquals(5, r50.dreamTypeDistribution.first { it.key == CustomDreamType.keyForName("Astral") }.count)
        assertEquals(5, r50.base.monthlyEvolution.size)
        // Monthly countsByTypeKey sum equals monthly total for every month
        r50.base.monthlyEvolution.forEach { month ->
            assertEquals(month.totalCount, month.countsByTypeKey.values.sum())
        }
        // Available series includes Total + all present types
        assertTrue(r50.availableSeries.any { it.key == StatsSeriesOption.KEY_TOTAL })
        assertTrue(r50.availableSeries.any { it.key == CustomDreamType.keyForName("Astral") })
        assertEquals(r50.dreamTypeDistribution.size + 1, r50.availableSeries.size)
    }

    @Test
    fun `statistics screen enforces bar mode under 3 periods, line mode at 3+, tabs, descriptions, series toggle, and radar`() {
        val repo = StatsFakeDreamRepository()
        // Start with 2 dreams in 2 months (< 3 -> bars mode)
        repo.emitDreams(
            listOf(
                makeDream("m1", DayKey(2026, 3, 10), type = DreamType.LUCIDO, emotions = listOf(DreamEmotion.ALEGRIA)),
                makeDream("m2", DayKey(2026, 4, 10), type = DreamType.VUELO, emotions = listOf(DreamEmotion.PAZ, DreamEmotion.ASOMBRO))
            )
        )

        val vm = DreamStatisticsViewModel(
            dreamRepository = repo,
            computeDispatcher = Dispatchers.Main.immediate
        )

        composeRule.setContent {
            val state by vm.uiState.collectAsState()
            OniriaTheme {
                CompositionLocalProvider(LocalReducedMotion provides true) {
                    DreamStatisticsScreen(
                        uiState = state,
                        onBackClick = {},
                        onPresetSelect = vm::selectPreset,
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

        // Subtitle and tab description shown
        composeRule.onNodeWithTag("stats_screen_subtitle").assertIsDisplayed()
        composeRule.onNodeWithTag("stats_tab_description")
            .assertTextContains(StatisticsSection.RESUMEN.descriptionEs, substring = true)

        val list = composeRule.onNodeWithTag("stats_lazy_column")
        list.performScrollToNode(hasTestTag("stats_monthly_card"))
        composeRule.onNodeWithTag("stats_monthly_mode_bars").assertExists()

        // Toggle extra series chip (Lúcido)
        list.performScrollToNode(hasTestTag("stats_series_selector_row"))
        composeRule.onNodeWithTag("stats_series_chip_lucido").performScrollTo().performClick()
        assertTrue(DreamType.LUCIDO.name in vm.uiState.value.selectedSeriesKeys)

        // Tap period label to open exact-value inspection card
        list.performScrollToNode(hasTestTag("stats_monthly_period_0"))
        composeRule.onNodeWithTag("stats_monthly_period_0").performClick()
        composeRule.onNodeWithTag("stats_monthly_inspect_card").assertExists()

        // Switch to Tipos tab -> Donut + Quality/Clarity (metric chips + <3 bars mode)
        list.performScrollToNode(hasTestTag("stats_section_tabs"))
        composeRule.onNodeWithTag("stats_section_tipos").performScrollTo().performClick()
        composeRule.onNodeWithTag("stats_tab_description")
            .assertTextContains(StatisticsSection.TIPOS.descriptionEs, substring = true)
        list.performScrollToNode(hasTestTag("stats_type_donut_card"))
        composeRule.onNodeWithTag("stats_type_donut_card").assertExists()
        list.performScrollToNode(hasTestTag("stats_weekly_quality_clarity_card"))
        composeRule.onNodeWithTag("stats_qc_mode_bars").assertExists()
        composeRule.onNodeWithTag("stats_qc_metric_calidad").performScrollTo().performClick()
        assertEquals(QualityClarityMetric.CALIDAD, vm.uiState.value.qualityClarityMetric)

        // Switch to Emociones tab -> Emotions card + Radar card (>= 3 emotions -> canvas drawn)
        list.performScrollToNode(hasTestTag("stats_section_tabs"))
        composeRule.onNodeWithTag("stats_section_emociones").performScrollTo().performClick()
        list.performScrollToNode(hasTestTag("stats_radar_card"))
        composeRule.onNodeWithTag("stats_radar_canvas").assertExists()
        composeRule.onNodeWithTag("stats_radar_mode_tipos").performScrollTo().performClick()
        assertEquals(RadarComparisonMode.TIPOS, vm.uiState.value.radarMode)

        // Add a 3rd month dream -> monthly chart switches to line mode
        repo.emitDreams(
            listOf(
                makeDream("m1", DayKey(2026, 2, 10), type = DreamType.LUCIDO),
                makeDream("m2", DayKey(2026, 3, 10), type = DreamType.VUELO),
                makeDream("m3", DayKey(2026, 4, 10), type = DreamType.NORMAL)
            )
        )
        list.performScrollToNode(hasTestTag("stats_section_tabs"))
        composeRule.onNodeWithTag("stats_section_resumen").performScrollTo().performClick()
        list.performScrollToNode(hasTestTag("stats_monthly_card"))
        composeRule.onNodeWithTag("stats_monthly_mode_line").assertExists()
    }

    private class StatsFakeDreamRepository : DreamRepository {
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

        override fun observePendingSyncCount(): Flow<Int> = allDreams.map { 0 }
        override fun observeUsedSuggestions(): Flow<DreamSuggestions> = MutableStateFlow(DreamSuggestions())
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
        override suspend fun transcribeAudio(audioFile: File, primaryUrl: String, altUrl: String, token: String): Result<String> =
            Result.success("")
        override suspend fun importDreams(dreams: List<Dream>): ImportResult = ImportResult(0, 0, 0)
        override suspend fun importFromJson(jsonString: String): Result<ImportResult> =
            Result.success(ImportResult(0, 0, 0))
        override fun observeDraft(draftKey: String): Flow<DreamDraft?> = MutableStateFlow(null)
        override suspend fun getDraft(draftKey: String): DreamDraft? = null
        override suspend fun saveDraft(draft: DreamDraft) {}
        override suspend fun deleteDraft(draftKey: String) {}
    }
}
