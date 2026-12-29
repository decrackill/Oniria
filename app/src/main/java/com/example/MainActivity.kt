package com.example

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.alarm.LucidAlarmScheduler
import com.example.alarm.RealityCheckScheduler
import com.example.meditation.MeditationService
import com.example.sleep.SleepSoundMonitorService
import com.example.ui.navigation.OniriaNavHost
import com.example.ui.navigation.OniriaRoutes
import com.example.ui.security.AppLockScreen
import com.example.ui.theme.OniriaTheme
import com.example.widget.OniriaQuickWidgetProvider
import kotlinx.coroutines.flow.MutableStateFlow
import java.net.URLEncoder

class MainActivity : FragmentActivity() {

    private val pendingDeepLinkRoute = MutableStateFlow<String?>(null)
    private val relockEpoch = MutableStateFlow(0)
    private var leftForegroundSinceUnlock = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleIntentDeepLink(intent, isNewIntent = false)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        val appContainer = (application as OniriaApplication).container
        setContent {
            OniriaTheme {
                val settingsOrNull by appContainer.settingsRepository.settingsFlow
                    .collectAsStateWithLifecycle(initialValue = null)
                val deepLinkRoute by pendingDeepLinkRoute.collectAsStateWithLifecycle()
                val currentRelockEpoch by relockEpoch.collectAsStateWithLifecycle()
                var handledRelockEpoch by rememberSaveable { mutableIntStateOf(0) }
                var hasInitializedLock by rememberSaveable { mutableStateOf(false) }
                var isLocked by rememberSaveable { mutableStateOf(false) }

                val settings = settingsOrNull
                LaunchedEffect(settings, currentRelockEpoch) {
                    if (settings != null && !hasInitializedLock) {
                        isLocked = settings.appLockEnabled
                        hasInitializedLock = true
                    } else if (settings != null && currentRelockEpoch > handledRelockEpoch) {
                        handledRelockEpoch = currentRelockEpoch
                        if (settings.appLockEnabled) {
                            isLocked = true
                        }
                    }
                }

                when {
                    settings == null || !hasInitializedLock -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(MaterialTheme.colorScheme.background)
                        )
                    }
                    isLocked && settings.appLockEnabled -> {
                        AppLockScreen(
                            settings = settings,
                            onUnlocked = {
                                leftForegroundSinceUnlock = false
                                isLocked = false
                            }
                        )
                    }
                    else -> {
                        OniriaNavHost(
                            appContainer = appContainer,
                            pendingDeepLinkRoute = deepLinkRoute,
                            onDeepLinkConsumed = { pendingDeepLinkRoute.value = null },
                            onLockAppRequested = { isLocked = true }
                        )
                    }
                }
            }
        }
        val app = application as OniriaApplication
        window.decorView.post {
            app.scheduleDeferredStartupWork()
        }
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) {
            leftForegroundSinceUnlock = true
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntentDeepLink(intent, isNewIntent = true)
    }

    private fun handleIntentDeepLink(intent: Intent?, isNewIntent: Boolean) {
        if (intent == null) return
        val isWidgetLaunch = intent.getBooleanExtra(
            OniriaQuickWidgetProvider.EXTRA_WIDGET_LAUNCH,
            false
        )
        if (isNewIntent && isWidgetLaunch && leftForegroundSinceUnlock) {
            relockEpoch.value += 1
        }
        val widgetAction = intent.getStringExtra(OniriaQuickWidgetProvider.EXTRA_WIDGET_ACTION)
            ?: intent.action?.takeIf { it.startsWith("com.example.widget.") }
        if (widgetAction == OniriaQuickWidgetProvider.ACTION_WIDGET_TOGGLE_SOUND_MONITOR &&
            SleepSoundMonitorService.hasMicrophonePermission(this)
        ) {
            SleepSoundMonitorService.toggleStandaloneMonitor(this)
            OniriaQuickWidgetProvider.updateAllWidgets(this)
        }
        val route = resolveDeepLinkRoute(intent)
        if (route != null) {
            pendingDeepLinkRoute.value = route
            intent.removeExtra(LucidAlarmScheduler.EXTRA_OPEN_NEW_DREAM)
            intent.removeExtra(LucidAlarmScheduler.EXTRA_OPEN_LUCID_NIGHT)
            intent.removeExtra(MeditationService.EXTRA_OPEN_MEDITATION)
            intent.removeExtra(RealityCheckScheduler.EXTRA_OPEN_REALITY_CHECK)
            intent.removeExtra(RealityCheckScheduler.EXTRA_CHALLENGE_ID)
            intent.removeExtra(RealityCheckScheduler.EXTRA_CHALLENGE_TEXT)
            intent.removeExtra(RealityCheckScheduler.EXTRA_SCHEDULED_AT)
            intent.removeExtra(OniriaQuickWidgetProvider.EXTRA_WIDGET_ACTION)
            intent.removeExtra(OniriaQuickWidgetProvider.EXTRA_WIDGET_LAUNCH)
            if (intent.action?.startsWith("com.example.widget.") == true) {
                intent.action = null
            }
        }
    }

    companion object {
        fun resolveDeepLinkRoute(intent: Intent?): String? {
            if (intent == null) return null
            val widgetAction = intent.getStringExtra(OniriaQuickWidgetProvider.EXTRA_WIDGET_ACTION)
                ?: intent.action?.takeIf { it.startsWith("com.example.widget.") }
            return when {
                widgetAction == OniriaQuickWidgetProvider.ACTION_WIDGET_WRITE_DREAM ->
                    OniriaRoutes.createDream(startDictation = false)
                widgetAction == OniriaQuickWidgetProvider.ACTION_WIDGET_DICTATE_DREAM ->
                    OniriaRoutes.createDream(startDictation = true)
                widgetAction == OniriaQuickWidgetProvider.ACTION_WIDGET_LUCID_NIGHT ->
                    OniriaRoutes.LUCID_NIGHT
                widgetAction == OniriaQuickWidgetProvider.ACTION_WIDGET_MEDITATE ->
                    OniriaRoutes.MEDITATE
                widgetAction == OniriaQuickWidgetProvider.ACTION_WIDGET_SOUND_MONITOR ->
                    OniriaRoutes.SOUND_MONITOR
                widgetAction == OniriaQuickWidgetProvider.ACTION_WIDGET_TOGGLE_SOUND_MONITOR ->
                    OniriaRoutes.SOUND_MONITOR
                intent.getBooleanExtra(RealityCheckScheduler.EXTRA_OPEN_REALITY_CHECK, false) -> {
                    val challengeId = intent.getStringExtra(RealityCheckScheduler.EXTRA_CHALLENGE_ID).orEmpty()
                    val challengeText = intent.getStringExtra(RealityCheckScheduler.EXTRA_CHALLENGE_TEXT).orEmpty()
                    val scheduledAt = intent.getLongExtra(RealityCheckScheduler.EXTRA_SCHEDULED_AT, 0L)
                    OniriaRoutes.realityCheck(
                        challengeId = URLEncoder.encode(challengeId, Charsets.UTF_8.name()),
                        challengeText = URLEncoder.encode(challengeText, Charsets.UTF_8.name()),
                        scheduledAtMillis = scheduledAt
                    )
                }
                intent.getBooleanExtra(LucidAlarmScheduler.EXTRA_OPEN_NEW_DREAM, false) ->
                    OniriaRoutes.createDream(startDictation = false)
                intent.getBooleanExtra(LucidAlarmScheduler.EXTRA_OPEN_LUCID_NIGHT, false) ->
                    OniriaRoutes.LUCID_NIGHT
                intent.getBooleanExtra(MeditationService.EXTRA_OPEN_MEDITATION, false) ->
                    OniriaRoutes.MEDITATE
                else -> null
            }
        }
    }
}
