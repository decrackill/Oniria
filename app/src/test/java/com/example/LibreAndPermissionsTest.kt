package com.example

import android.app.Application
import android.content.pm.PackageManager
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.example.data.preferences.AppSettings
import com.example.data.repository.MeditationConfig
import com.example.domain.model.DreamType
import com.example.domain.model.ImportResult
import com.example.domain.model.MeditationContent
import com.example.meditation.MeditationRuntimeState
import com.example.ui.meditation.MeditationScreen
import com.example.ui.meditation.MeditationUiState
import com.example.ui.settings.AppPermissionsHelper
import com.example.ui.settings.SettingsScreen
import com.example.ui.settings.SettingsUiState
import com.example.ui.theme.LocalReducedMotion
import com.example.ui.theme.OniriaTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LibreAndPermissionsTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `meditation screen renders Libre chip, shows 00_00 idle and counts up while running`() {
        var selectedDuration: Int? = null
        composeRule.setContent {
            OniriaTheme {
                CompositionLocalProvider(LocalReducedMotion provides true) {
                    MeditationScreen(
                        uiState = MeditationUiState(
                            config = MeditationConfig(
                                selectedDurationMinutes = MeditationContent.FREE_DURATION_MINUTES
                            ),
                            runtime = MeditationRuntimeState(
                                isRunning = true,
                                isFreeDuration = true,
                                durationMinutes = MeditationContent.FREE_DURATION_MINUTES,
                                elapsedMillis = 75_000L,
                                remainingMillis = 0L
                            )
                        ),
                        onBackClick = {},
                        onModeSelect = {},
                        onDurationSelect = { selectedDuration = it },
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

        composeRule.onNodeWithTag("meditate_duration_free")
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithTag("meditation_timer_text")
            .performScrollTo()
            .assertTextEquals("01:15")
    }

    @Test
    fun `meditation screen idle Libre displays 00_00 and selects 0 minutes on click`() {
        var selectedDuration = 10
        composeRule.setContent {
            OniriaTheme {
                CompositionLocalProvider(LocalReducedMotion provides true) {
                    MeditationScreen(
                        uiState = MeditationUiState(
                            config = MeditationConfig(
                                selectedDurationMinutes = MeditationContent.FREE_DURATION_MINUTES
                            ),
                            runtime = MeditationRuntimeState(isRunning = false)
                        ),
                        onBackClick = {},
                        onModeSelect = {},
                        onDurationSelect = { selectedDuration = it },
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

        composeRule.onNodeWithTag("meditation_timer_text")
            .performScrollTo()
            .assertTextEquals("00:00")
        composeRule.onNodeWithTag("meditate_start_button")
            .assertIsDisplayed()
        composeRule.onNodeWithText("Comenzar (Libre)", substring = false).assertIsDisplayed()
        composeRule.onNodeWithTag("meditate_duration_free")
            .performScrollTo()
            .performClick()
        composeRule.runOnIdle {
            assertEquals(MeditationContent.FREE_DURATION_MINUTES, selectedDuration)
        }
    }

    @Test
    fun `settings screen renders Permisos section with 5 required permissions and no Bluetooth`() {
        composeRule.setContent {
            OniriaTheme {
                CompositionLocalProvider(LocalReducedMotion provides true) {
                    SettingsScreen(
                        uiState = SettingsUiState(
                            settings = AppSettings(defaultDreamType = DreamType.NORMAL)
                        ),
                        onBackClick = {},
                        onDefaultTypeSelected = {},
                        onShowStatsBannerChange = {},
                        onApiBaseUrlChange = {},
                        onAltApiBaseUrlChange = {},
                        onApiTokenChange = {},
                        onAutoSyncChange = {},
                        onTestConnectionClick = {},
                        onSyncNowClick = {},
                        onAppLockToggle = {},
                        onSaveAppPin = {},
                        onClearAppPin = {},
                        onLockNowClick = {},
                        onRestoreDream = {},
                        onPermanentDeleteDream = {},
                        onEmptyTrash = {},
                        onExportJson = { "{}" },
                        onImportJson = { Result.success(ImportResult(0, 0, 0)) }
                    )
                }
            }
        }

        composeRule.onNodeWithTag("settings_permissions_section").performScrollTo()
        composeRule.onNodeWithTag("perm_notifications_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("perm_microphone_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("perm_exact_alarm_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("perm_fullscreen_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("perm_battery_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Bluetooth", substring = true, ignoreCase = true).assertDoesNotExist()
    }

    @Test
    fun `manifest declares no Bluetooth permissions and AppPermissionsHelper builds valid intents`() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        @Suppress("DEPRECATION")
        val packageInfo = context.packageManager.getPackageInfo(
            context.packageName,
            PackageManager.GET_PERMISSIONS
        )
        val requested = packageInfo.requestedPermissions?.toList().orEmpty()
        assertFalse(
            "App must not declare Bluetooth permissions, found $requested",
            requested.any { it.contains("BLUETOOTH", ignoreCase = true) }
        )

        val status = AppPermissionsHelper.checkStatus(context)
        assertNotNull(status)
        assertNotNull(AppPermissionsHelper.createNotificationSettingsIntent(context))
        assertNotNull(AppPermissionsHelper.createAppDetailsSettingsIntent(context))
        assertNotNull(AppPermissionsHelper.createBatteryOptimizationSettingsIntent())
    }
}
