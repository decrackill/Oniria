package com.example

import android.app.Application
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.DreamDatabase
import com.example.data.repository.MeditationConfig
import com.example.data.repository.MeditationRepository
import com.example.domain.model.AmbientSoundscape
import com.example.domain.model.MeditationHistoryChartCalculator
import com.example.domain.model.MeditationMode
import com.example.domain.model.MeditationSessionRecord
import com.example.domain.model.MeditationSoundLibrary
import com.example.domain.model.MeditationSoundSection
import com.example.domain.model.MeditationTab
import com.example.domain.model.ThirdEyeFrequency
import com.example.meditation.MeditationRuntimeState
import com.example.ui.meditation.MeditationScreen
import com.example.ui.meditation.MeditationUiState
import com.example.ui.theme.LocalReducedMotion
import com.example.ui.theme.OniriaTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Calendar

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MeditationTabsAndPersistenceTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `switching tabs keeps active session running and shows mini player outside practice`() {
        var pauseClicks = 0
        var stopClicks = 0
        val stateHolder = mutableStateOf(
            MeditationUiState(
                config = MeditationConfig(
                    selectedMode = MeditationMode.BREATHING_4_6,
                    selectedDurationMinutes = 10,
                    thirdEyeFrequency = ThirdEyeFrequency.TONE_432
                ),
                runtime = MeditationRuntimeState(
                    isRunning = true,
                    isPaused = false,
                    mode = MeditationMode.BREATHING_4_6,
                    durationMinutes = 10,
                    remainingMillis = 540_000L,
                    thirdEyeFrequency = ThirdEyeFrequency.TONE_432
                ),
                selectedTab = MeditationTab.PRACTICE
            )
        )

        composeRule.setContent {
            OniriaTheme {
                CompositionLocalProvider(LocalReducedMotion provides true) {
                    MeditationScreen(
                        uiState = stateHolder.value,
                        onBackClick = {},
                        onModeSelect = {},
                        onDurationSelect = {},
                        onSoundscapeSelect = {},
                        onBreathingVibrationToggle = {},
                        onThirdEyeFrequencySelect = {},
                        onThirdEyeMixSelect = {},
                        onThirdEyeVolumeChange = {},
                        onStartClick = {},
                        onTogglePauseClick = { pauseClicks++ },
                        onStopClick = { stopClicks++ },
                        onDismissCompleted = {},
                        onPreviousGuidedStep = {},
                        onNextGuidedStep = {},
                        onDeleteSession = {},
                        onTabSelect = { tab ->
                            stateHolder.value = stateHolder.value.copy(selectedTab = tab)
                        }
                    )
                }
            }
        }

        // Fixed tab bar and Practice bottom bar visible
        composeRule.onNodeWithTag("meditate_tab_bar").assertIsDisplayed()
        composeRule.onNodeWithTag("meditate_practice_bottom_bar").assertIsDisplayed()
        composeRule.onNodeWithTag("meditate_pause_resume_button").assertIsDisplayed()
        composeRule.onNodeWithTag("meditate_mini_player").assertDoesNotExist()

        // Switch to Sounds -> mini player appears and session remains active
        composeRule.onNodeWithTag("meditate_tab_sounds").performClick()
        composeRule.onNodeWithTag("meditate_mini_player").assertIsDisplayed()
        composeRule.onNodeWithTag("sound_category_ambients").assertIsDisplayed()

        // Switch to Mix -> mini player remains visible
        composeRule.onNodeWithTag("meditate_tab_mix").performClick()
        composeRule.onNodeWithTag("meditate_mini_player").assertIsDisplayed()
        composeRule.onNodeWithTag("mix_fade_in_value").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("mix_sleep_timer_15").performScrollTo().assertIsDisplayed()

        // Switch to History -> mini player pause & stop callbacks work
        composeRule.onNodeWithTag("meditate_tab_history").performClick()
        composeRule.onNodeWithTag("meditate_mini_player").assertIsDisplayed()
        composeRule.onNodeWithTag("meditate_mini_pause_button").performClick()
        composeRule.onNodeWithTag("meditate_mini_stop_button").performClick()

        composeRule.runOnIdle {
            assertEquals(1, pauseClicks)
            assertEquals(1, stopClicks)
            assertTrue(stateHolder.value.runtime.isRunning)
        }
    }

    @Test
    fun `sounds tab opens only ambients by default, filters by search and favorites, and handles one-time binaural prompt`() {
        val stateHolder = mutableStateOf(
            MeditationUiState(
                selectedTab = MeditationTab.SOUNDS,
                expandedSections = setOf(MeditationSoundSection.AMBIENTS)
            )
        )
        var acceptedBinaural = false

        composeRule.setContent {
            OniriaTheme {
                CompositionLocalProvider(LocalReducedMotion provides true) {
                    MeditationScreen(
                        uiState = stateHolder.value,
                        onBackClick = {},
                        onModeSelect = {},
                        onDurationSelect = {},
                        onSoundscapeSelect = {},
                        onBreathingVibrationToggle = {},
                        onThirdEyeFrequencySelect = {},
                        onThirdEyeMixSelect = {},
                        onThirdEyeVolumeChange = {},
                        onStartClick = {},
                        onTogglePauseClick = {},
                        onStopClick = {},
                        onDismissCompleted = {},
                        onPreviousGuidedStep = {},
                        onNextGuidedStep = {},
                        onDeleteSession = {},
                        onTabSelect = { tab -> stateHolder.value = stateHolder.value.copy(selectedTab = tab) },
                        onSoundSearchQueryChange = { q ->
                            stateHolder.value = stateHolder.value.copy(soundSearchQuery = q)
                        },
                        onToggleFavoritesOnly = {
                            stateHolder.value = stateHolder.value.copy(
                                favoritesOnly = !stateHolder.value.favoritesOnly
                            )
                        },
                        onToggleSoundSection = { sec ->
                            val current = stateHolder.value.expandedSections
                            stateHolder.value = stateHolder.value.copy(
                                expandedSections = if (sec in current) current - sec else current + sec
                            )
                        },
                        onToggleFavoriteSound = { id ->
                            val favs = stateHolder.value.config.favoriteSoundIds
                            val next = if (id in favs) favs - id else favs + id
                            stateHolder.value = stateHolder.value.copy(
                                config = stateHolder.value.config.copy(favoriteSoundIds = next)
                            )
                        },
                        onOpenSoundDetail = { item ->
                            stateHolder.value = stateHolder.value.copy(detailSoundItem = item)
                        },
                        onDismissSoundDetail = {
                            stateHolder.value = stateHolder.value.copy(detailSoundItem = null)
                        },
                        onDismissPendingBinaural = { proceed ->
                            acceptedBinaural = proceed
                            stateHolder.value = stateHolder.value.copy(pendingBinauralSound = null)
                        }
                    )
                }
            }
        }

        // Subtitles and only Ambientes expanded initially
        composeRule.onNodeWithTag("meditate_screen_subtitle").assertIsDisplayed()
        composeRule.onNodeWithTag("meditate_tab_description_sounds").assertIsDisplayed()
        composeRule.onNodeWithTag("sound_item_ambient_soft_rain").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("sound_item_freq_tone_432").assertDoesNotExist()
        composeRule.onNodeWithTag("sound_item_freq_binaural_theta_6").assertDoesNotExist()

        // Star soft rain and filter to favorites
        composeRule.onNodeWithTag("sound_star_ambient_soft_rain").performScrollTo().performClick()
        composeRule.onNodeWithTag("sound_favorites_filter_chip").performScrollTo().performClick()
        composeRule.onNodeWithTag("sound_item_ambient_soft_rain").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("sound_favorites_filter_chip").performScrollTo().performClick()

        // Search expands matching closed category automatically
        composeRule.onNodeWithTag("sound_search_input").performScrollTo().performTextInput("theta")
        composeRule.onNodeWithTag("sound_item_freq_binaural_theta_6").performScrollTo().assertIsDisplayed()

        // Simulate one-time binaural prompt
        val thetaItem = MeditationSoundLibrary.itemForFrequency(ThirdEyeFrequency.BINAURAL_THETA_6)!!
        composeRule.runOnIdle {
            stateHolder.value = stateHolder.value.copy(pendingBinauralSound = thetaItem)
        }
        composeRule.onNodeWithTag("third_eye_safety_notice").assertIsDisplayed()
        composeRule.onNodeWithTag("binaural_safety_accept_button").performClick()
        composeRule.runOnIdle {
            assertTrue(acceptedBinaural)
        }
    }

    @Test
    fun `meditation repository persists tab, favorites, binaural warning dismissal, mix volume, fades, and sleep timer`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val db = Room.inMemoryDatabaseBuilder(context, DreamDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val repo = MeditationRepository(context, db.meditationSessionDao())

            repo.setLastSelectedTab(MeditationTab.MIX)
            repo.toggleFavoriteSound("ambient_soft_rain")
            repo.toggleFavoriteSound("freq_tone_432")
            repo.toggleFavoriteSound("ambient_soft_rain") // remove
            repo.setBinauralSafetyDismissed(true)
            repo.setAmbientMixVolume(0.75f)
            repo.setFadeInSeconds(6)
            repo.setFadeOutSeconds(9)
            repo.setSleepTimerMinutes(30)

            val saved = repo.configFlow.first()
            assertEquals(MeditationTab.MIX, saved.lastSelectedTab)
            assertEquals(setOf("freq_tone_432"), saved.favoriteSoundIds)
            assertTrue(saved.binauralSafetyDismissed)
            assertEquals(0.75f, saved.ambientMixVolume, 0.01f)
            assertEquals(6, saved.fadeInSeconds)
            assertEquals(9, saved.fadeOutSeconds)
            assertEquals(30, saved.sleepTimerMinutes)

            // Reset to clean defaults for isolation
            repo.setLastSelectedTab(MeditationTab.PRACTICE)
            repo.setBinauralSafetyDismissed(false)
            assertFalse(repo.configFlow.first().binauralSafetyDismissed)
        } finally {
            db.close()
        }
    }

    @Test
    fun `history chart calculator aggregates weekly minutes and mode distribution excluding deleted`() {
        val cal = Calendar.getInstance().apply {
            set(2026, Calendar.MAY, 6, 22, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val t1 = cal.timeInMillis
        val t2 = t1 - 7L * 24L * 60L * 60L * 1000L

        val sessions = listOf(
            MeditationSessionRecord(
                id = "s1",
                mode = MeditationMode.BREATHING_4_6,
                durationMinutes = 10,
                completedSeconds = 600,
                soundscape = AmbientSoundscape.SOFT_RAIN,
                startedAtMillis = t1 - 600_000L,
                completedAtMillis = t1
            ),
            MeditationSessionRecord(
                id = "s2",
                mode = MeditationMode.THIRD_EYE,
                durationMinutes = 15,
                completedSeconds = 900,
                soundscape = AmbientSoundscape.NIGHT_WAVES,
                startedAtMillis = t2 - 900_000L,
                completedAtMillis = t2
            ),
            MeditationSessionRecord(
                id = "s3",
                mode = MeditationMode.BREATHING_BOX,
                durationMinutes = 20,
                completedSeconds = 1200,
                soundscape = AmbientSoundscape.SILENCE,
                startedAtMillis = t1 - 1_200_000L,
                completedAtMillis = t1,
                deleted = true
            )
        )

        val charts = MeditationHistoryChartCalculator.calculate(sessions)
        assertEquals(2, charts.weeklyMinutes.size)
        assertEquals(15f, charts.weeklyMinutes[0].minutes, 0.01f)
        assertEquals(10f, charts.weeklyMinutes[1].minutes, 0.01f)

        assertEquals(2, charts.byMode.size)
        assertEquals(MeditationMode.THIRD_EYE, charts.byMode[0].mode)
        assertEquals(15f, charts.byMode[0].minutes, 0.01f)
        assertEquals(MeditationMode.BREATHING_4_6, charts.byMode[1].mode)
        assertEquals(10f, charts.byMode[1].minutes, 0.01f)
    }
}
