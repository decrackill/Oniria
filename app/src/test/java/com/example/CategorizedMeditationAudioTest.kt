package com.example

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.example.data.repository.MeditationConfig
import com.example.domain.model.MeditationMode
import com.example.domain.model.MeditationSoundGroup
import com.example.domain.model.ThirdEyeBackdropMix
import com.example.domain.model.ThirdEyeFrequency
import com.example.domain.model.ThirdEyeFrequencyCategory
import com.example.meditation.MeditationAudioEngine
import com.example.meditation.MeditationRuntimeState
import com.example.ui.meditation.MeditationScreen
import com.example.ui.meditation.MeditationUiState
import com.example.ui.theme.LocalReducedMotion
import com.example.ui.theme.OniriaTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CategorizedMeditationAudioTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `sounds are organized cleanly by categories with no duplicates and all prior sounds preserved`() {
        val entries = ThirdEyeFrequency.entries
        assertEquals(entries.size, entries.map { it.name }.distinct().size)
        assertEquals(entries.size, entries.map { it.shortChipEs }.distinct().size)

        // All requested categories and items exist in their exact category
        val thirdEyeGroup = entries.filter { it.soundGroup == MeditationSoundGroup.THIRD_EYE }
        assertTrue(ThirdEyeFrequency.TONE_VENUS_221_23 in thirdEyeGroup)
        assertTrue(ThirdEyeFrequency.TONE_852 in thirdEyeGroup)
        assertTrue(ThirdEyeFrequency.TONE_936 in thirdEyeGroup)
        assertTrue(ThirdEyeFrequency.TONE_963 in thirdEyeGroup)
        assertTrue(ThirdEyeFrequency.CRYSTAL_BOWL in thirdEyeGroup)

        val deepGroup = entries.filter { it.soundGroup == MeditationSoundGroup.DEEP_MEDITATION }
        assertTrue(ThirdEyeFrequency.TONE_111 in deepGroup)
        assertTrue(ThirdEyeFrequency.TONE_OM_136_1 in deepGroup)
        assertTrue(ThirdEyeFrequency.TONE_MOON_210_42 in deepGroup)
        assertTrue(ThirdEyeFrequency.BINAURAL_SCHUMANN_7_83 in deepGroup)
        assertTrue(ThirdEyeFrequency.TIBETAN_BOWLS in deepGroup)
        assertTrue(ThirdEyeFrequency.SOFT_GONG in deepGroup)
        assertTrue(ThirdEyeFrequency.OM_DRONE in deepGroup)
        // Prior sounds preserved
        assertTrue(ThirdEyeFrequency.TONE_432 in deepGroup)
        assertTrue(ThirdEyeFrequency.TONE_528 in deepGroup)
        assertTrue(ThirdEyeFrequency.BINAURAL_DELTA_2 in deepGroup)
        assertTrue(ThirdEyeFrequency.BINAURAL_THETA_6 in deepGroup)
        assertTrue(ThirdEyeFrequency.BINAURAL_ALPHA_10 in deepGroup)
        assertTrue(ThirdEyeFrequency.HARMONIC_BOWL in deepGroup)

        val vizGroup = entries.filter { it.soundGroup == MeditationSoundGroup.VISUALIZATION }
        assertTrue(ThirdEyeFrequency.SHAMANIC_DRUM_4HZ in vizGroup)
        assertTrue(ThirdEyeFrequency.WIND_CHIMES in vizGroup)
        assertTrue(ThirdEyeFrequency.ETHEREAL_ATMOSPHERE in vizGroup)
    }

    @Test
    fun `every sound info sheet includes tradition wording and honest evidence disclaimer`() {
        ThirdEyeFrequency.entries.forEach { sound ->
            assertTrue(
                "${sound.name} missing whatIsEs",
                sound.whatIsEs.isNotBlank()
            )
            assertTrue(
                "${sound.name} usedForEs must mention 'según la tradición'",
                sound.usedForEs.contains("según la tradición", ignoreCase = true)
            )
            assertTrue(
                "${sound.name} evidenceEs must mention 'sin evidencia sólida'",
                sound.evidenceEs.contains("sin evidencia sólida", ignoreCase = true)
            )
        }
    }

    @Test
    fun `all new tones, Schumann 7_83 Hz binaural, and acoustic instruments synthesize valid PCM offline`() {
        val newTones = listOf(
            ThirdEyeFrequency.TONE_111 to 111.0,
            ThirdEyeFrequency.TONE_OM_136_1 to 136.1,
            ThirdEyeFrequency.TONE_MOON_210_42 to 210.42,
            ThirdEyeFrequency.TONE_VENUS_221_23 to 221.23,
            ThirdEyeFrequency.TONE_936 to 936.0
        )
        newTones.forEach { (freq, hz) ->
            assertEquals(hz, freq.baseHz, 0.01)
            val pcm = MeditationAudioEngine.synthesizeThirdEyeStereoLoopPcm16(
                frequency = freq,
                backdropMix = ThirdEyeBackdropMix.NONE
            )
            assertTrue("Empty PCM for ${freq.name}", pcm.size >= MeditationAudioEngine.SAMPLE_RATE * 2 * 2)
            assertTrue("Silent PCM for ${freq.name}", pcm.any { abs(it.toInt()) > 400 })
        }

        // Schumann 7.83 Hz binaural over 200 Hz carrier requires headphones and diverges L vs R
        val schumann = ThirdEyeFrequency.BINAURAL_SCHUMANN_7_83
        assertEquals(200.0, schumann.baseHz, 0.01)
        assertEquals(7.83, schumann.beatHz, 0.01)
        assertTrue(schumann.requiresHeadphones)
        val schumannPcm = MeditationAudioEngine.synthesizeThirdEyeStereoLoopPcm16(
            frequency = schumann,
            backdropMix = ThirdEyeBackdropMix.NONE
        )
        assertTrue(schumannPcm.size >= MeditationAudioEngine.SAMPLE_RATE * 10 * 2)
        val diffFrames = (0 until 4_000).count { frame ->
            abs(schumannPcm[frame * 2].toInt() - schumannPcm[frame * 2 + 1].toInt()) > 50
        }
        assertTrue("Expected stereo separation for Schumann binaural", diffFrames > 800)

        // All synthesized instruments produce non-empty audio and mix cleanly with rain/waves
        val instruments = ThirdEyeFrequency.entries.filter {
            it.category == ThirdEyeFrequencyCategory.INSTRUMENT_SYNTH
        }
        assertTrue(instruments.size >= 7)
        instruments.forEach { instr ->
            val raw = MeditationAudioEngine.synthesizeThirdEyeStereoLoopPcm16(
                frequency = instr,
                backdropMix = ThirdEyeBackdropMix.NONE
            )
            assertTrue("Empty instrument PCM for ${instr.name}", raw.size >= MeditationAudioEngine.SAMPLE_RATE * 8 * 2)
            assertTrue("Silent instrument PCM for ${instr.name}", raw.any { abs(it.toInt()) > 150 })

            val mixed = MeditationAudioEngine.synthesizeThirdEyeStereoLoopPcm16(
                frequency = instr,
                backdropMix = ThirdEyeBackdropMix.SOFT_RAIN
            )
            assertEquals(MeditationAudioEngine.SAMPLE_RATE * 8 * 2, mixed.size)
        }

        // Verify 4 Hz drum pulse peaks ~4 times per second (within window of 4000..12000 samples per beat cycle)
        val drumPcm = MeditationAudioEngine.synthesizeThirdEyeStereoLoopPcm16(
            frequency = ThirdEyeFrequency.SHAMANIC_DRUM_4HZ,
            backdropMix = ThirdEyeBackdropMix.NONE
        )
        val samplesPerBeat = MeditationAudioEngine.SAMPLE_RATE / 4
        val beatStartPeak = (0 until 1_200).maxOf { abs(drumPcm[it * 2].toInt()) }
        val midBeatGapLevel = (samplesPerBeat / 2 + 600 until samplesPerBeat - 200).maxOf {
            abs(drumPcm[it * 2].toInt())
        }
        assertTrue(
            "Expected strong drum transient at start ($beatStartPeak) vs quieter tail ($midBeatGapLevel)",
            beatStartPeak > midBeatGapLevel * 2
        )
    }

    @Test
    fun `meditation screen renders categorized studio, info sheet, mixer, and low default volume`() {
        var clickedItemId: String? = null
        var clickedMix: ThirdEyeBackdropMix? = null

        val drumItem = com.example.domain.model.MeditationSoundLibrary.itemForFrequency(
            ThirdEyeFrequency.SHAMANIC_DRUM_4HZ
        )!!
        val venusItem = com.example.domain.model.MeditationSoundLibrary.itemForFrequency(
            ThirdEyeFrequency.TONE_VENUS_221_23
        )!!

        val stateHolder = androidx.compose.runtime.mutableStateOf(
            MeditationUiState(
                config = MeditationConfig(
                    selectedMode = MeditationMode.SLEEP_VISUALIZATION,
                    thirdEyeFrequency = ThirdEyeFrequency.SHAMANIC_DRUM_4HZ,
                    thirdEyeBackdropMix = ThirdEyeBackdropMix.SOFT_RAIN
                ),
                runtime = MeditationRuntimeState(isRunning = false),
                selectedTab = com.example.domain.model.MeditationTab.SOUNDS,
                expandedSections = setOf(
                    com.example.domain.model.MeditationSoundSection.AMBIENTS,
                    com.example.domain.model.MeditationSoundSection.THIRD_EYE,
                    com.example.domain.model.MeditationSoundSection.DEEP_MEDITATION,
                    com.example.domain.model.MeditationSoundSection.VISUALIZATION
                ),
                detailSoundItem = drumItem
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
                        onThirdEyeMixSelect = { clickedMix = it },
                        onThirdEyeVolumeChange = {},
                        onStartClick = {},
                        onTogglePauseClick = {},
                        onStopClick = {},
                        onDismissCompleted = {},
                        onPreviousGuidedStep = {},
                        onNextGuidedStep = {},
                        onDeleteSession = {},
                        onTabSelect = { tab -> stateHolder.value = stateHolder.value.copy(selectedTab = tab) },
                        onDismissSoundDetail = { stateHolder.value = stateHolder.value.copy(detailSoundItem = null) },
                        onOpenSoundDetail = { item -> stateHolder.value = stateHolder.value.copy(detailSoundItem = item) },
                        onPlaySoundItem = { item -> clickedItemId = item.id },
                        onOpenSafetyInfo = { stateHolder.value = stateHolder.value.copy(showSafetyInfoDialog = true) },
                        onDismissSafetyInfo = { stateHolder.value = stateHolder.value.copy(showSafetyInfoDialog = false) }
                    )
                }
            }
        }

        // Info bottom sheet: Qué es / Se usa para / Evidencia
        composeRule.onNodeWithTag("meditation_sound_info_sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("sound_info_what_is").assertIsDisplayed()
        composeRule.onNodeWithTag("sound_info_used_for")
            .assertIsDisplayed()
            .assertTextContains("según la tradición", substring = true, ignoreCase = true)
        composeRule.onNodeWithTag("sound_info_evidence")
            .assertIsDisplayed()
            .assertTextContains("sin evidencia sólida", substring = true, ignoreCase = true)

        // Dismiss sheet and verify all category sections
        composeRule.runOnIdle {
            stateHolder.value = stateHolder.value.copy(detailSoundItem = null)
        }
        composeRule.onNodeWithTag("sound_category_third_eye").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("sound_category_deep_meditation").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("sound_category_visualization").performScrollTo().assertIsDisplayed()

        // Selecting Venus 221,23 Hz opens its sheet and Reproducir invokes callback
        composeRule.onNodeWithTag("sound_item_${venusItem.id}").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("sound_sheet_play_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.runOnIdle {
            assertEquals(venusItem.id, clickedItemId)
        }

        // Safety info icon opens the warning dialog
        composeRule.onNodeWithTag("sound_safety_info_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("third_eye_safety_notice").assertExists()
        composeRule.onNodeWithTag("binaural_safety_close_button").performClick()

        // Switch to Mix tab to verify low volume default (22%) and Waves mix callback
        composeRule.onNodeWithTag("meditate_tab_mix").performClick()
        composeRule.onNodeWithTag("third_eye_volume_text").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("22%").assertIsDisplayed()
        composeRule.onNodeWithTag("third_eye_mix_night_waves").performScrollTo().performClick()
        composeRule.runOnIdle {
            assertEquals(ThirdEyeBackdropMix.NIGHT_WAVES, clickedMix)
        }
    }
}
