package com.example.ui.lucid

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color as AndroidColor
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.NightsStay
import androidx.compose.material.icons.outlined.PowerSettingsNew
import androidx.compose.material.icons.outlined.Snooze
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.example.MainActivity
import com.example.OniriaApplication
import com.example.alarm.AlarmScheduleResult
import com.example.alarm.LucidAlarmScheduler
import com.example.alarm.LucidAlarmService
import com.example.sleep.SleepSoundMonitorService
import com.example.domain.model.LucidNightConfig
import com.example.domain.model.LucidNightPlanner
import com.example.domain.model.LucidNightSession
import com.example.ui.components.SubtleStarfieldBackground
import com.example.ui.theme.LocalReducedMotion
import com.example.ui.theme.OniriaTheme
import com.example.ui.util.formatTimeOnly
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class LucidAlarmActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureDimLockScreenWindow()

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT)
        )

        val container = (application as OniriaApplication).container

        setContent {
            OniriaTheme {
                val session by container.lucidNightRepository.sessionFlow
                    .collectAsStateWithLifecycle(initialValue = LucidNightSession())
                val isRinging by LucidAlarmService.isRingingFlow
                    .collectAsStateWithLifecycle(initialValue = false)
                val scope = rememberCoroutineScope()
                var backToSleepScheduledTime by remember { mutableStateOf<Long?>(null) }
                var statusFeedback by remember { mutableStateOf<String?>(null) }

                BackHandler {
                    // Prevent accidental hardware back press from leaving the alarm unaddressed
                }

                LaunchedEffect(backToSleepScheduledTime) {
                    if (backToSleepScheduledTime != null) {
                        delay(12_000L)
                        finish()
                    }
                }

                DimAlarmScreen(
                    session = session,
                    isRinging = isRinging,
                    backToSleepScheduledTime = backToSleepScheduledTime,
                    statusFeedback = statusFeedback,
                    onRecordDream = {
                        LucidAlarmService.stopRinging(this@LucidAlarmActivity)
                        openDreamEditorFromAlarm()
                    },
                    onSnooze = {
                        scope.launch {
                            LucidAlarmService.stopRinging(this@LucidAlarmActivity)
                            val now = System.currentTimeMillis()
                            val snoozed = LucidNightPlanner.scheduleSnooze(session, now)
                            if (snoozed != null) {
                                container.lucidNightRepository.saveSession(snoozed)
                                container.lucidAlarmScheduler.scheduleAlarmClock(snoozed.nextAlarmAtMillis)
                            }
                            finish()
                        }
                    },
                    onBackToSleep = {
                        scope.launch {
                            LucidAlarmService.stopRinging(this@LucidAlarmActivity)
                            val now = System.currentTimeMillis()
                            val nextSession = LucidNightPlanner.scheduleBackToSleep(session, now)
                            if (nextSession != null) {
                                val scheduleResult = container.lucidAlarmScheduler
                                    .scheduleAlarmClock(nextSession.nextAlarmAtMillis)
                                when (scheduleResult) {
                                    is AlarmScheduleResult.Scheduled -> {
                                        container.lucidNightRepository.saveSession(nextSession)
                                        val soundCfg = container.sleepSoundRepository.getConfig()
                                        container.microphoneCoordinator.onBackToSleep(
                                            sleepLatencyMinutes = nextSession.sleepLatencyMinutes,
                                            finalDeadlineMillis = nextSession.finalDeadlineMillis,
                                            monitorEnabled = soundCfg.enabled,
                                            nowMillis = now
                                        )
                                        if (soundCfg.enabled) {
                                            SleepSoundMonitorService.startMonitor(
                                                context = this@LucidAlarmActivity,
                                                delayMinutes = nextSession.sleepLatencyMinutes,
                                                finalDeadlineMillis = nextSession.finalDeadlineMillis
                                            )
                                        }
                                        backToSleepScheduledTime = nextSession.nextAlarmAtMillis
                                    }
                                    AlarmScheduleResult.ExactAlarmPermissionMissing -> {
                                        statusFeedback = "Falta permiso de alarma exacta para reprogramar."
                                    }
                                    is AlarmScheduleResult.Failed -> {
                                        statusFeedback = scheduleResult.reason
                                    }
                                }
                            } else {
                                if (session.isActive) {
                                    container.realityCheckRepository.recordMorningEntry(
                                        com.example.domain.model.LucidMorningRecord(
                                            nightStartMillis = session.bedTimeMillis,
                                            recordedAtMillis = now,
                                            wakeupCount = session.currentWakeupIndex,
                                            summary = "Despertar final en Noche lúcida"
                                        )
                                    )
                                }
                                container.lucidAlarmScheduler.cancelScheduledAlarm()
                                container.lucidNightRepository.clearSession()
                                container.microphoneCoordinator.onFinishNight()
                                container.sleepSoundRepository.markWakeupReviewWindowIfNeeded(now)
                                SleepSoundMonitorService.stopMonitor(this@LucidAlarmActivity)
                                finish()
                            }
                        }
                    },
                    onFinishNight = {
                        scope.launch {
                            LucidAlarmService.stopRinging(this@LucidAlarmActivity)
                            if (session.isActive) {
                                container.realityCheckRepository.recordMorningEntry(
                                    com.example.domain.model.LucidMorningRecord(
                                        nightStartMillis = session.bedTimeMillis,
                                        recordedAtMillis = System.currentTimeMillis(),
                                        wakeupCount = session.currentWakeupIndex,
                                        summary = "Noche lúcida finalizada desde alarma"
                                    )
                                )
                            }
                            container.lucidAlarmScheduler.cancelScheduledAlarm()
                            container.lucidNightRepository.clearSession()
                            container.microphoneCoordinator.onFinishNight()
                            container.sleepSoundRepository.markWakeupReviewWindowIfNeeded(System.currentTimeMillis())
                            SleepSoundMonitorService.stopMonitor(this@LucidAlarmActivity)
                            finish()
                        }
                    },
                    onCloseMildOverlay = {
                        finish()
                    }
                )
            }
        }
    }

    private fun configureDimLockScreenWindow() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window.attributes = window.attributes.apply {
            screenBrightness = 0.14f
        }
    }

    private fun openDreamEditorFromAlarm() {
        val launchEditor = {
            val intent = Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(LucidAlarmScheduler.EXTRA_OPEN_NEW_DREAM, true)
            }
            startActivity(intent)
            finish()
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val keyguardManager = getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
            if (keyguardManager?.isKeyguardLocked == true) {
                keyguardManager.requestDismissKeyguard(
                    this,
                    object : KeyguardManager.KeyguardDismissCallback() {
                        override fun onDismissSucceeded() {
                            launchEditor()
                        }

                        override fun onDismissCancelled() {
                            launchEditor()
                        }

                        override fun onDismissError() {
                            launchEditor()
                        }
                    }
                )
                return
            }
        }
        launchEditor()
    }
}

private val DimAbyss = Color(0xFF03050B)
private val DimCard = Color(0xFF0B1020)
private val DimBorder = Color(0xFF1E2642)
private val DimTextPrimary = Color(0xFFB5BFDF)
private val DimTextSecondary = Color(0xFF7B86A8)
private val DimAccentLavender = Color(0xFF8C7FD1)
private val DimAccentCyan = Color(0xFF56A9BD)

@Composable
private fun DimAlarmScreen(
    session: LucidNightSession,
    isRinging: Boolean,
    backToSleepScheduledTime: Long?,
    statusFeedback: String?,
    onRecordDream: () -> Unit,
    onSnooze: () -> Unit,
    onBackToSleep: () -> Unit,
    onFinishNight: () -> Unit,
    onCloseMildOverlay: () -> Unit
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                nowMillis = System.currentTimeMillis()
                delay(15_000L)
            }
        }
    }

    val reducedMotion = LocalReducedMotion.current

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(DimAbyss)
            .windowInsetsPadding(WindowInsets.safeDrawing),
        contentAlignment = Alignment.Center
    ) {
        SubtleStarfieldBackground(
            alphaMultiplier = 0.35f,
            nebulaAccent = DimAccentLavender
        )

        AnimatedContent(
            targetState = backToSleepScheduledTime,
            transitionSpec = {
                if (reducedMotion) {
                    EnterTransition.None togetherWith ExitTransition.None
                } else {
                    fadeIn(tween(280, easing = FastOutSlowInEasing)) togetherWith
                        fadeOut(tween(200, easing = FastOutSlowInEasing))
                }
            },
            label = "alarm_mode"
        ) { scheduledNext ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 560.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                if (scheduledNext != null) {
                    Spacer(modifier = Modifier.height(24.dp))
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(18.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.NightsStay,
                            contentDescription = null,
                            tint = DimAccentLavender,
                            modifier = Modifier.size(42.dp)
                        )
                        Text(
                            text = "Volviendo a dormir",
                            style = MaterialTheme.typography.headlineMedium,
                            color = DimTextPrimary,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = "Próxima alarma a las ${formatTimeOnly(scheduledNext)}",
                            style = MaterialTheme.typography.titleMedium,
                            color = DimAccentCyan,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.testTag("alarm_next_scheduled_text")
                        )
                        Text(
                            text = "Incluye ${session.sleepLatencyMinutes} min para conciliar el sueño.",
                            style = MaterialTheme.typography.bodySmall,
                            color = DimTextSecondary,
                            textAlign = TextAlign.Center
                        )

                        MildGuideCard(isExpandedFocus = true)
                    }

                    Spacer(modifier = Modifier.height(24.dp))

                    OutlinedButton(
                        onClick = onCloseMildOverlay,
                        border = BorderStroke(1.dp, DimBorder),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("alarm_close_mild_button")
                    ) {
                        Text(
                            text = "Cerrar pantalla",
                            color = DimTextPrimary
                        )
                    }
                } else {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            color = DimCard,
                            shape = RoundedCornerShape(50),
                            border = BorderStroke(1.dp, DimBorder)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.NightsStay,
                                    contentDescription = null,
                                    tint = DimAccentLavender,
                                    modifier = Modifier.size(16.dp)
                                )
                                val alarmTitle = LucidNightPlanner.alarmLabel(
                                    wakeupIndex = session.currentWakeupIndex,
                                    isFinalAlarm = session.isFinalAlarm
                                )
                                Text(
                                    text = when {
                                        session.isFinalAlarm -> "Noche lúcida · $alarmTitle"
                                        session.isSnoozed -> "Noche lúcida · $alarmTitle (pospuesta)"
                                        else -> "Noche lúcida · $alarmTitle"
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = DimTextSecondary
                                )
                            }
                        }

                        Text(
                            text = formatTimeOnly(nowMillis),
                            style = MaterialTheme.typography.displayLarge,
                            color = DimTextPrimary
                        )

                        if (session.finalDeadlineMillis > 0L) {
                            Text(
                                text = "Límite final: ${formatTimeOnly(session.finalDeadlineMillis)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = DimTextSecondary
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(20.dp))

                    MildGuideCard(isExpandedFocus = false)

                    if (statusFeedback != null) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = statusFeedback,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            textAlign = TextAlign.Center
                        )
                    }

                    Spacer(modifier = Modifier.height(20.dp))

                    val canGoBackToSleep = session.isActive &&
                        (session.hasAlarmRung || isRinging) &&
                        !session.isFinalAlarm &&
                        nowMillis < session.finalDeadlineMillis

                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Button(
                            onClick = onRecordDream,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = DimAccentLavender.copy(alpha = 0.25f),
                                contentColor = DimTextPrimary
                            ),
                            border = BorderStroke(1.dp, DimAccentLavender.copy(alpha = 0.6f)),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp)
                                .testTag("alarm_record_dream_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.EditNote,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Grabar sueño")
                        }

                        if (canGoBackToSleep) {
                            Button(
                                onClick = onBackToSleep,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = DimAccentCyan.copy(alpha = 0.20f),
                                    contentColor = DimTextPrimary
                                ),
                                border = BorderStroke(1.dp, DimAccentCyan.copy(alpha = 0.55f)),
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(54.dp)
                                    .testTag("alarm_back_to_sleep_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Bedtime,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Volver a dormir")
                            }
                        }

                        OutlinedButton(
                            onClick = onSnooze,
                            border = BorderStroke(1.dp, DimBorder),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = DimTextPrimary
                            ),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("alarm_snooze_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Snooze,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Posponer (${session.snoozeMinutes} min)")
                        }

                        TextButton(
                            onClick = onFinishNight,
                            modifier = Modifier
                                .align(Alignment.CenterHorizontally)
                                .testTag("alarm_finish_night_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.PowerSettingsNew,
                                contentDescription = null,
                                tint = DimTextSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Terminar noche",
                                color = DimTextSecondary
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MildGuideCard(isExpandedFocus: Boolean) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = DimCard,
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(1.dp, DimBorder)
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "GUÍA MILD",
                style = MaterialTheme.typography.labelMedium,
                color = DimAccentLavender
            )
            Text(
                text = "“${LucidNightConfig.MILD_AFFIRMATION}”",
                style = MaterialTheme.typography.headlineSmall.copy(fontStyle = FontStyle.Italic),
                color = DimTextPrimary,
                textAlign = TextAlign.Center,
                modifier = Modifier.testTag("mild_affirmation_text")
            )
            Text(
                text = if (isExpandedFocus) {
                    "Repite la frase mientras te duermes e imagina reconocer que estás soñando."
                } else {
                    "Al despertar, quédate quieto y recuerda el sueño antes de tocar el celular."
                },
                style = MaterialTheme.typography.bodySmall,
                color = DimTextSecondary,
                textAlign = TextAlign.Center
            )
        }
    }
}
