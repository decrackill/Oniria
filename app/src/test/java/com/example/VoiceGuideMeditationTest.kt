package com.example

import android.app.Application
import android.speech.tts.TextToSpeech
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.DreamDatabase
import com.example.data.repository.MeditationConfig
import com.example.data.repository.MeditationRepository
import com.example.domain.model.BreathingPhaseKind
import com.example.domain.model.GuidedMeditationStep
import com.example.domain.model.MeditationContent
import com.example.meditation.MeditationAudioEngine
import com.example.meditation.MeditationRuntimeState
import com.example.meditation.MeditationVoiceGuide
import com.example.meditation.SpanishVoiceAvailability
import com.example.ui.meditation.MeditationScreen
import com.example.ui.meditation.MeditationUiState
import com.example.ui.theme.LocalReducedMotion
import com.example.ui.theme.OniriaTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class VoiceGuideMeditationTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `breathing voice cues return exact Spanish prompts for each phase`() {
        assertEquals("Inhala", MeditationContent.breathingVoiceCue(BreathingPhaseKind.INHALE))
        assertEquals("Mantén", MeditationContent.breathingVoiceCue(BreathingPhaseKind.HOLD_FULL))
        assertEquals("Mantén", MeditationContent.breathingVoiceCue(BreathingPhaseKind.HOLD_EMPTY))
        assertEquals("Exhala", MeditationContent.breathingVoiceCue(BreathingPhaseKind.EXHALE))
    }

    @Test
    fun `guided step voice text strips numbering and reads body scan and visualization cleanly`() {
        val bodyFirst = MeditationContent.bodyScanSteps.first()
        val bodyText = MeditationContent.guidedStepVoiceText(bodyFirst)
        assertFalse(bodyText.startsWith("1."))
        assertTrue(bodyText.startsWith("Acomoda el cuerpo."))
        assertTrue(bodyText.contains(bodyFirst.instruction))

        val vizFirst = MeditationContent.sleepVisualizationSteps.first()
        val vizText = MeditationContent.guidedStepVoiceText(vizFirst)
        assertFalse(vizText.startsWith("1."))
        assertTrue(vizText.startsWith("El umbral de la noche."))
        assertTrue(vizText.contains(vizFirst.instruction))

        val unnumbered = GuidedMeditationStep(title = "", instruction = "Respira suave.")
        assertEquals("Respira suave.", MeditationContent.guidedStepVoiceText(unnumbered))
    }

    @Test
    fun `resolveSpanishAvailability detects installed vs missing Spanish TTS voices`() {
        assertEquals(
            SpanishVoiceAvailability.AVAILABLE,
            MeditationVoiceGuide.resolveSpanishAvailability(
                initSuccess = true,
                languageResults = listOf(TextToSpeech.LANG_COUNTRY_AVAILABLE, TextToSpeech.LANG_AVAILABLE),
                hasListedVoices = true,
                hasInstalledSpanishVoiceInList = true
            )
        )

        assertEquals(
            SpanishVoiceAvailability.MISSING_SPANISH_VOICE,
            MeditationVoiceGuide.resolveSpanishAvailability(
                initSuccess = false,
                languageResults = listOf(TextToSpeech.LANG_AVAILABLE)
            )
        )

        assertEquals(
            SpanishVoiceAvailability.MISSING_SPANISH_VOICE,
            MeditationVoiceGuide.resolveSpanishAvailability(
                initSuccess = true,
                languageResults = listOf(TextToSpeech.LANG_MISSING_DATA, TextToSpeech.LANG_NOT_SUPPORTED)
            )
        )

        assertEquals(
            SpanishVoiceAvailability.MISSING_SPANISH_VOICE,
            MeditationVoiceGuide.resolveSpanishAvailability(
                initSuccess = true,
                languageResults = listOf(TextToSpeech.LANG_AVAILABLE),
                hasListedVoices = true,
                hasInstalledSpanishVoiceInList = false
            )
        )
    }

    @Test
    fun `repository defaults voice guide off with 0_80 volume and persists clamped changes`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val db = Room.inMemoryDatabaseBuilder(context, DreamDatabase::class.java)
            .allowMainThreadQueries()
            .build()

        try {
            val repo = MeditationRepository(context, db.meditationSessionDao())
            val defaults = MeditationConfig()
            assertFalse(defaults.voiceGuideEnabled)
            assertEquals(0.80f, defaults.voiceGuideVolume, 0.001f)

            repo.setVoiceGuideEnabled(true)
            repo.setVoiceGuideVolume(0.55f)
            val updated = repo.configFlow.first()
            assertTrue(updated.voiceGuideEnabled)
            assertEquals(0.55f, updated.voiceGuideVolume, 0.001f)

            repo.setVoiceGuideVolume(0.01f)
            assertEquals(0.10f, repo.configFlow.first().voiceGuideVolume, 0.001f)
        } finally {
            db.close()
        }
    }

    @Test
    fun `audio engine voice ducking ramps safely in coroutine scope`() = runTest {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val engine = MeditationAudioEngine(scope)
            engine.setVoiceDucking(true)
            delay(60L)
            engine.setVoiceDucking(false)
            delay(60L)
            engine.releaseAll()
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun `meditation screen shows voice switch, independent slider when enabled, and missing Spanish warning`() {
        var toggledTo: Boolean? = null
        var installClicked = false

        composeRule.setContent {
            OniriaTheme {
                CompositionLocalProvider(LocalReducedMotion provides true) {
                    MeditationScreen(
                        uiState = MeditationUiState(
                            config = MeditationConfig(
                                voiceGuideEnabled = true,
                                voiceGuideVolume = 0.72f
                            ),
                            runtime = MeditationRuntimeState(isRunning = false),
                            spanishVoiceAvailability = SpanishVoiceAvailability.MISSING_SPANISH_VOICE
                        ),
                        onBackClick = {},
                        onModeSelect = {},
                        onDurationSelect = {},
                        onSoundscapeSelect = {},
                        onBreathingVibrationToggle = {},
                        onVoiceGuideToggle = { toggledTo = it },
                        onVoiceGuideVolumeChange = {},
                        onCheckSpanishVoice = {},
                        onInstallSpanishVoiceClick = { installClicked = true },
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

        composeRule.onNodeWithTag("meditate_voice_guide_switch")
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithTag("meditate_voice_volume_slider")
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithText("Volumen de voz guía: 72%")
            .performScrollTo()
            .assertIsDisplayed()

        composeRule.onNodeWithTag("meditate_tts_missing_banner")
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithTag("meditate_tts_install_button")
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()

        composeRule.onNodeWithTag("meditate_voice_guide_switch")
            .performScrollTo()
            .performClick()

        composeRule.runOnIdle {
            assertTrue(installClicked)
            assertEquals(false, toggledTo)
        }
    }

    @Test
    fun `meditation screen hides volume slider and warning when voice disabled and Spanish available`() {
        composeRule.setContent {
            OniriaTheme {
                CompositionLocalProvider(LocalReducedMotion provides true) {
                    MeditationScreen(
                        uiState = MeditationUiState(
                            config = MeditationConfig(voiceGuideEnabled = false),
                            runtime = MeditationRuntimeState(isRunning = false),
                            spanishVoiceAvailability = SpanishVoiceAvailability.AVAILABLE
                        ),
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

        composeRule.onNodeWithTag("meditate_voice_guide_switch")
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithTag("meditate_voice_volume_slider").assertDoesNotExist()
        composeRule.onNodeWithTag("meditate_tts_missing_banner").assertDoesNotExist()
    }
}
