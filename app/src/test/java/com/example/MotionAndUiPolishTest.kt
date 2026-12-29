package com.example

import android.app.Application
import android.provider.Settings
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.alarm.LucidAlarmScheduler
import com.example.data.local.DreamDatabase
import com.example.data.repository.MeditationConfig
import com.example.data.repository.MeditationRepository
import com.example.domain.model.MeditationMode
import com.example.domain.model.MeditationStats
import com.example.domain.model.ThirdEyeBackdropMix
import com.example.domain.model.ThirdEyeFrequency
import com.example.meditation.MeditationRuntimeState
import com.example.ui.lucid.LucidNightScreen
import com.example.ui.lucid.LucidNightUiState
import com.example.ui.meditation.AnimatedBreathingVisual
import com.example.ui.meditation.MeditationScreen
import com.example.ui.meditation.MeditationUiState
import com.example.ui.meditation.buildRoundedSquareBoxPath
import com.example.ui.theme.LocalReducedMotion
import com.example.ui.theme.OniriaMotion
import com.example.ui.theme.OniriaTheme
import com.example.ui.theme.isSystemReducedMotionEnabled
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MotionAndUiPolishTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `system reduced motion tracks Settings Global ANIMATOR_DURATION_SCALE`() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val original = Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f
        )
        try {
            Settings.Global.putFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            )
            assertFalse(isSystemReducedMotionEnabled(context))

            Settings.Global.putFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                0.5f
            )
            assertFalse(isSystemReducedMotionEnabled(context))

            Settings.Global.putFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                0f
            )
            assertTrue(isSystemReducedMotionEnabled(context))
        } finally {
            Settings.Global.putFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                original
            )
        }
    }

    @Test
    fun `OniriaMotion disables transitions and durations when reduced motion is enabled`() {
        assertEquals(0, OniriaMotion.duration(reducedMotion = true, normalMillis = 300))
        assertEquals(300, OniriaMotion.duration(reducedMotion = false, normalMillis = 300))

        assertEquals(EnterTransition.None, OniriaMotion.screenEnter(true))
        assertEquals(ExitTransition.None, OniriaMotion.screenExit(true))
        assertEquals(EnterTransition.None, OniriaMotion.screenPopEnter(true))
        assertEquals(ExitTransition.None, OniriaMotion.screenPopExit(true))
        assertEquals(EnterTransition.None, OniriaMotion.expandEnter(true))
        assertEquals(ExitTransition.None, OniriaMotion.shrinkExit(true))

        assertNotEquals(EnterTransition.None, OniriaMotion.screenEnter(false))
        assertNotEquals(ExitTransition.None, OniriaMotion.screenExit(false))
    }

    @Test
    fun `OniriaTheme propagates LocalReducedMotion from system setting`() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val original = Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f
        )
        try {
            Settings.Global.putFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                0f
            )
            var capturedReduced = false
            composeRule.setContent {
                OniriaTheme {
                    capturedReduced = LocalReducedMotion.current
                }
            }
            composeRule.runOnIdle {
                assertTrue(capturedReduced)
            }
        } finally {
            Settings.Global.putFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                original
            )
        }
    }

    @Test
    fun `meditation repository defaults breathing vibration off and persists toggle`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val db = Room.inMemoryDatabaseBuilder(context, DreamDatabase::class.java)
            .allowMainThreadQueries()
            .build()

        try {
            val repo = MeditationRepository(context, db.meditationSessionDao())
            assertFalse(MeditationConfig().breathingVibrationEnabled)

            repo.setBreathingVibrationEnabled(true)
            assertTrue(repo.configFlow.first().breathingVibrationEnabled)

            repo.setBreathingVibrationEnabled(false)
            assertFalse(repo.configFlow.first().breathingVibrationEnabled)
        } finally {
            db.close()
        }
    }

    @Test
    fun `meditation screen renders starfield, vibration toggle, equal stat tiles, and animated third eye visual`() {
        val uiState = MeditationUiState(
            config = MeditationConfig(
                selectedMode = MeditationMode.BREATHING_4_6,
                breathingVibrationEnabled = false,
                thirdEyeFrequency = ThirdEyeFrequency.BINAURAL_THETA_6,
                thirdEyeBackdropMix = ThirdEyeBackdropMix.SOFT_RAIN
            ),
            runtime = MeditationRuntimeState(isRunning = false),
            stats = MeditationStats(
                currentStreakDays = 3,
                bestStreakDays = 7,
                totalSessions = 14,
                totalMinutes = 180
            )
        )
        val uiStateHolder = androidx.compose.runtime.mutableStateOf(uiState)
        var vibrationToggledValue: Boolean? = null

        composeRule.setContent {
            OniriaTheme {
                CompositionLocalProvider(LocalReducedMotion provides true) {
                    MeditationScreen(
                        uiState = uiStateHolder.value,
                        onBackClick = {},
                        onModeSelect = {},
                        onDurationSelect = {},
                        onSoundscapeSelect = {},
                        onBreathingVibrationToggle = { vibrationToggledValue = it },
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
                        onTabSelect = { tab ->
                            uiStateHolder.value = uiStateHolder.value.copy(selectedTab = tab)
                        }
                    )
                }
            }
        }

        composeRule.onNodeWithTag("nocturnal_starfield_background").assertExists()
        composeRule.onNodeWithTag("breathing_animation_canvas").assertExists()
        composeRule.onNodeWithTag("meditate_breathing_vibration_switch")
            .performScrollTo()
            .performClick()
        composeRule.runOnIdle {
            assertEquals(true, vibrationToggledValue)
        }

        // Switch to History tab where the 2x2 streak/stats grid lives
        composeRule.onNodeWithTag("meditate_tab_history").performClick()

        // All 4 streak/stats tiles in the 2x2 grid share equal width and matching row heights
        val currentBounds = composeRule.onNodeWithTag("meditation_current_streak").getUnclippedBoundsInRoot()
        val bestBounds = composeRule.onNodeWithTag("meditation_best_streak").getUnclippedBoundsInRoot()
        val sessionsBounds = composeRule.onNodeWithTag("meditation_total_sessions").getUnclippedBoundsInRoot()
        val minutesBounds = composeRule.onNodeWithTag("meditation_total_minutes").getUnclippedBoundsInRoot()

        val row1HeightDiff = abs((currentBounds.bottom - currentBounds.top).value - (bestBounds.bottom - bestBounds.top).value)
        val row2HeightDiff = abs((sessionsBounds.bottom - sessionsBounds.top).value - (minutesBounds.bottom - minutesBounds.top).value)
        val widthDiff = abs((currentBounds.right - currentBounds.left).value - (bestBounds.right - bestBounds.left).value)
        assertTrue(row1HeightDiff < 1f)
        assertTrue(row2HeightDiff < 1f)
        assertTrue(widthDiff < 1f)
    }

    @Test
    fun `third eye mode displays animated frequency visual caption in reduced motion mode`() {
        val uiState = MeditationUiState(
            config = MeditationConfig(
                selectedMode = MeditationMode.THIRD_EYE,
                thirdEyeFrequency = ThirdEyeFrequency.BINAURAL_THETA_6,
                thirdEyeBackdropMix = ThirdEyeBackdropMix.NIGHT_WAVES
            )
        )

        composeRule.setContent {
            OniriaTheme {
                CompositionLocalProvider(LocalReducedMotion provides true) {
                    MeditationScreen(
                        uiState = uiState,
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
                        onDeleteSession = {}
                    )
                }
            }
        }

        composeRule.onNodeWithTag("third_eye_indigo_visual").assertExists()
        composeRule.onNodeWithTag("third_eye_visual_caption")
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithText("Estéreo 200 Hz ↔ 206 Hz", substring = true)
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun `lucid night 3 alarmas chip displays cleanly without splitting onto multiple lines on narrow screen`() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val scheduler = LucidAlarmScheduler(context)

        composeRule.setContent {
            OniriaTheme {
                CompositionLocalProvider(LocalReducedMotion provides true) {
                    Box(modifier = Modifier.width(320.dp)) {
                        LucidNightScreen(
                            uiState = LucidNightUiState(),
                            scheduler = scheduler,
                            onBackClick = {},
                            onSleepLatencyChange = {},
                            onFirstDelayChange = {},
                            onMaxWakeupsChange = {},
                            onFinalWakeTimeChange = { _, _ -> },
                            onRequestStartNight = {},
                            onDismissConfirmation = {},
                            onConfirmStartNight = {},
                            onBackToSleepClick = {},
                            onFinishNightClick = {},
                            onRecordDreamClick = {},
                            onDismissMessage = {}
                        )
                    }
                }
            }
        }

        composeRule.onNodeWithTag("nocturnal_starfield_background").assertExists()
        val chip1 = composeRule.onNodeWithTag("wakeups_option_1")
        val chip3 = composeRule.onNodeWithTag("wakeups_option_3")
        chip1.assertExists()
        chip3.assertExists()

        // Both single-line FilterChips should have matching single-line height (no 2-line word wrap)
        val h1 = (chip1.getUnclippedBoundsInRoot().bottom - chip1.getUnclippedBoundsInRoot().top).value
        val h3 = (chip3.getUnclippedBoundsInRoot().bottom - chip3.getUnclippedBoundsInRoot().top).value
        assertTrue("Expected single-line chip height for '3 alarmas', got h1=$h1 vs h3=$h3", abs(h1 - h3) < 2f)
    }

    @Test
    fun `box breathing visual tracks elapsed time across 0, 4, 8, 12, 16s, survives recomposition, preserves pause, and never overlaps text`() {
        var elapsedMillis by mutableLongStateOf(0L)
        var isPaused by mutableStateOf(false)
        var unrelatedCounter by mutableIntStateOf(0)

        composeRule.mainClock.autoAdvance = false
        try {
            composeRule.setContent {
                OniriaTheme {
                    CompositionLocalProvider(LocalReducedMotion provides false) {
                        Box {
                            val triggerRecompose = unrelatedCounter
                            AnimatedBreathingVisual(
                                mode = MeditationMode.BREATHING_BOX,
                                isRunning = true,
                                isPaused = isPaused,
                                serviceElapsedMillis = elapsedMillis + (triggerRecompose * 0L)
                            )
                        }
                    }
                }
            }

            composeRule.mainClock.advanceTimeByFrame()

            // Verify text never overlaps the breathing circle/square canvas
            val canvasBounds = composeRule.onNodeWithTag("breathing_animation_canvas").getUnclippedBoundsInRoot()
            val labelBounds = composeRule.onNodeWithTag("breathing_phase_label").getUnclippedBoundsInRoot()
            assertTrue(
                "Expected breathing label below canvas without overlap, canvasBottom=${canvasBounds.bottom} labelTop=${labelBounds.top}",
                labelBounds.top >= canvasBounds.bottom
            )

            val expectedPhases = listOf(
                0L to ("Inhala" to "4 s"),
                4_000L to ("Mantén" to "4 s"),
                8_000L to ("Exhala" to "4 s"),
                12_000L to ("Mantén" to "4 s"),
                16_000L to ("Inhala" to "4 s")
            )

            expectedPhases.forEach { (ms, expected) ->
                composeRule.runOnUiThread {
                    elapsedMillis = ms
                    unrelatedCounter++
                }
                composeRule.mainClock.advanceTimeBy(300L)
                composeRule.onNodeWithTag("breathing_phase_label").assertTextEquals(expected.first)
                composeRule.onNodeWithTag("breathing_phase_seconds").assertTextEquals(expected.second)
            }

            // Pause at 6.5s (HOLD_FULL, 2s remaining) and resume preserves exact phase
            composeRule.runOnUiThread {
                elapsedMillis = 6_500L
                isPaused = true
            }
            composeRule.mainClock.advanceTimeBy(300L)
            composeRule.onNodeWithTag("breathing_phase_label").assertTextEquals("Mantén")
            composeRule.onNodeWithTag("breathing_phase_seconds").assertTextEquals("2 s")

            composeRule.runOnUiThread {
                isPaused = false
            }
            composeRule.mainClock.advanceTimeByFrame()
            composeRule.onNodeWithTag("breathing_phase_label").assertTextEquals("Mantén")
            composeRule.onNodeWithTag("breathing_phase_seconds").assertTextEquals("2 s")
        } finally {
            composeRule.mainClock.autoAdvance = true
        }
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `rounded square breathing path aligns 0, 25, 50, 75 percent milestones to the four corners`() {
        val path = buildRoundedSquareBoxPath(
            left = 20f,
            top = 20f,
            right = 220f,
            bottom = 220f,
            cornerRadiusPx = 24f
        )
        val measure = PathMeasure().apply { setPath(path, false) }
        val total = measure.length
        assertTrue("Expected positive path length, got $total", total > 0f)

        val center = 120f
        val p0 = measure.getPosition(0f) // Top-left corner
        val p25 = measure.getPosition(total * 0.25f) // Top-right corner
        val p50 = measure.getPosition(total * 0.50f) // Bottom-right corner
        val p75 = measure.getPosition(total * 0.75f) // Bottom-left corner
        val diag = "total=$total, p0=$p0, p25=$p25, p50=$p50, p75=$p75"

        // Symmetric quadrants around square center (120, 120)
        assertTrue("p0 quadrant failed: $diag", p0.x < center && p0.y < center)
        assertTrue("p25 quadrant failed: $diag", p25.x > center && p25.y < center)
        assertTrue("p50 quadrant failed: $diag", p50.x > center && p50.y > center)
        assertTrue("p75 quadrant failed: $diag", p75.x < center && p75.y > center)

        // All 4 corner points must sit at equal distance from square center and on 45° diagonals
        assertEquals(abs(p0.x - center), abs(p0.y - center), 1.5f)
        assertEquals(abs(p25.x - center), abs(p25.y - center), 1.5f)
        assertEquals(abs(p50.x - center), abs(p50.y - center), 1.5f)
        assertEquals(abs(p75.x - center), abs(p75.y - center), 1.5f)
        assertEquals(abs(p0.x - center), abs(p25.x - center), 1.5f)
        assertEquals(abs(p0.x - center), abs(p50.x - center), 1.5f)
        assertEquals(abs(p0.x - center), abs(p75.x - center), 1.5f)
    }
}
