package com.example

import android.app.Application
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.example.alarm.LucidAlarmScheduler
import com.example.data.preferences.LucidNightRepository
import com.example.domain.model.LucidMorningRecord
import com.example.domain.model.LucidNightSession
import com.example.ui.lucid.LucidNightScreen
import com.example.ui.lucid.LucidNightTab
import com.example.ui.lucid.LucidNightUiState
import com.example.ui.theme.LocalReducedMotion
import com.example.ui.theme.OniriaTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LucidNightTabsAndPersistenceTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `lucid night tabs switch smoothly, keep active mini panel visible, and open tips sheet`() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val scheduler = LucidAlarmScheduler(context)
        val now = System.currentTimeMillis()
        val stateHolder = mutableStateOf(
            LucidNightUiState(
                session = LucidNightSession(
                    isActive = true,
                    bedTimeMillis = now - 60_000L,
                    nextAlarmAtMillis = now + 4 * 3600_000L,
                    finalDeadlineMillis = now + 7 * 3600_000L,
                    currentWakeupIndex = 1,
                    maxWakeups = 2
                ),
                morningRecords = listOf(
                    LucidMorningRecord(
                        id = "m1",
                        nightStartMillis = now - 24 * 3600_000L,
                        recordedAtMillis = now - 16 * 3600_000L,
                        wakeupCount = 2,
                        recallNotes = "Recordé un sueño en la playa.",
                        summary = "Noche completada"
                    )
                ),
                selectedTab = LucidNightTab.NIGHT
            )
        )

        composeRule.setContent {
            OniriaTheme {
                CompositionLocalProvider(LocalReducedMotion provides true) {
                    LucidNightScreen(
                        uiState = stateHolder.value,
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
                        onDismissMessage = {},
                        onTabSelect = { tab ->
                            stateHolder.value = stateHolder.value.copy(selectedTab = tab)
                        }
                    )
                }
            }
        }

        // Fixed tab bar, screen subtitle, and active-night mini panel visible across tabs
        composeRule.onNodeWithTag("lucid_tab_bar").assertIsDisplayed()
        composeRule.onNodeWithTag("lucid_screen_subtitle").assertIsDisplayed()
        composeRule.onNodeWithTag("lucid_active_mini_panel").assertIsDisplayed()

        // Switch to Realidad -> mini panel stays visible
        composeRule.onNodeWithTag("lucid_tab_reality").performClick()
        composeRule.onNodeWithTag("lucid_active_mini_panel").assertIsDisplayed()
        composeRule.onNodeWithTag("lucid_tab_description_reality").assertIsDisplayed()

        // Switch to Registro -> morning records visible & mini panel stays visible
        composeRule.onNodeWithTag("lucid_tab_log").performClick()
        composeRule.onNodeWithTag("lucid_active_mini_panel").assertIsDisplayed()
        composeRule.onNodeWithTag("lucid_log_record_dream_button").performScrollTo().assertIsDisplayed()

        // Monitor tab is now separated into its own standalone screen
        composeRule.onNodeWithTag("lucid_tab_monitor").assertDoesNotExist()

        // Info button opens tips bottom sheet
        composeRule.onNodeWithTag("lucid_info_tips_button").performClick()
        composeRule.onNodeWithTag("lucid_tips_sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("lucid_tips_card").assertExists()
    }

    @Test
    fun `lucid night repository persists last selected tab`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val repo = LucidNightRepository(context)
        repo.setLastSelectedTab(LucidNightTab.LOG)
        assertEquals(LucidNightTab.LOG, repo.lastSelectedTabFlow.first())
        repo.setLastSelectedTab(LucidNightTab.REALITY)
        assertEquals(LucidNightTab.REALITY, repo.lastSelectedTabFlow.first())
        repo.setLastSelectedTab(LucidNightTab.NIGHT)
        assertEquals(LucidNightTab.NIGHT, repo.lastSelectedTabFlow.first())
    }
}
