package com.example.ui.lucid

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.outlined.AccessTime
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.NightsStay
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.PowerSettingsNew
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.example.R
import com.example.alarm.LucidAlarmScheduler
import com.example.alarm.RealityCheckScheduler
import com.example.domain.model.LucidNightConfig
import com.example.domain.model.LucidNightPlan
import com.example.domain.model.LucidNightPlanner
import com.example.domain.model.SleepMonitorSensitivity
import com.example.domain.model.SleepSoundCategory
import com.example.domain.model.SleepSoundEvent
import com.example.ui.components.SubtleStarfieldBackground
import com.example.ui.theme.LocalReducedMotion
import com.example.ui.theme.LucidCyan
import com.example.ui.theme.MoonLavender
import com.example.ui.theme.OniriaMotion
import com.example.ui.theme.StarlightGold
import com.example.ui.util.formatTimeOnly
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun LucidNightScreen(
    uiState: LucidNightUiState,
    scheduler: LucidAlarmScheduler,
    onBackClick: () -> Unit,
    onSleepLatencyChange: (Int) -> Unit,
    onFirstDelayChange: (Int) -> Unit,
    onMaxWakeupsChange: (Int) -> Unit,
    onFinalWakeTimeChange: (Int, Int) -> Unit,
    onRequestStartNight: () -> Unit,
    onDismissConfirmation: () -> Unit,
    onConfirmStartNight: () -> Unit,
    onBackToSleepClick: () -> Unit,
    onFinishNightClick: () -> Unit,
    onRecordDreamClick: () -> Unit,
    onDismissMessage: () -> Unit,
    onRealityToggleEnabled: (Boolean) -> Unit = {},
    onRealityToggleSleepMode: (Boolean) -> Unit = {},
    onRealityDailyCountChange: (Int) -> Unit = {},
    onRealityStartTimeChange: (Int, Int) -> Unit = { _, _ -> },
    onRealityEndTimeChange: (Int, Int) -> Unit = { _, _ -> },
    onRealityAddChallenge: (String) -> Unit = {},
    onRealityUpdateChallenge: (String, String) -> Unit = { _, _ -> },
    onRealityDeleteChallenge: (String) -> Unit = {},
    onRealityRestoreDefaults: () -> Unit = {},
    onRealityPracticeNowClick: () -> Unit = {},
    onSoundMonitorToggleEnabled: (Boolean) -> Unit = {},
    onSoundStartDelayChange: (Int) -> Unit = {},
    onSoundSensitivityChange: (SleepMonitorSensitivity) -> Unit = {},
    onSoundClipDurationChange: (Int) -> Unit = {},
    onSoundStopMonitorNow: () -> Unit = {},
    onSoundPlayOrStopEvent: (SleepSoundEvent) -> Unit = {},
    onSoundToggleStarEvent: (SleepSoundEvent) -> Unit = {},
    onSoundDeleteEvent: (SleepSoundEvent) -> Unit = {},
    onSoundSelectCategoryFilter: (SleepSoundCategory?) -> Unit = {},
    onSoundToggleStarredFilter: () -> Unit = {},
    onSoundRetentionPolicyChange: (com.example.domain.model.SleepSoundRetentionPolicy) -> Unit = {},
    onSoundMaxStorageMbChange: (Int) -> Unit = {},
    onSoundToggleDeleteUnmarkedAfterWake: (Boolean) -> Unit = {},
    onSoundDeleteAllEvents: () -> Unit = {},
    onLoadMoreSoundEvents: () -> Unit = {},
    onTabSelect: (LucidNightTab) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val reducedMotion = LocalReducedMotion.current
    var showFinalWakeTimePicker by remember { mutableStateOf(false) }
    var showTipsSheet by remember { mutableStateOf(false) }
    var showSoundMicRationaleDialog by remember { mutableStateOf(false) }
    val selectedTab = uiState.selectedTab

    val soundMicPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            onSoundMonitorToggleEnabled(true)
        }
    }

    var hasExactAlarmPerm by remember { mutableStateOf(scheduler.canScheduleExactAlarms()) }
    var hasFullScreenPerm by remember { mutableStateOf(scheduler.canUseFullScreenIntent()) }
    var isDndActive by remember { mutableStateOf(RealityCheckScheduler.isDndRestricted(context)) }
    var hasNotificationPerm by remember {
        mutableStateOf(
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
        )
    }

    fun refreshPermissions() {
        hasExactAlarmPerm = scheduler.canScheduleExactAlarms()
        hasFullScreenPerm = scheduler.canUseFullScreenIntent()
        isDndActive = RealityCheckScheduler.isDndRestricted(context)
        hasNotificationPerm = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        refreshPermissions()
    }

    val notificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotificationPerm = granted
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            Column(modifier = Modifier.fillMaxWidth()) {
                TopAppBar(
                    title = {
                        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                            Text(
                                text = stringResource(R.string.nav_lucid_night),
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Alarmas y técnicas para despertar en la madrugada y volver a dormir con más probabilidad de sueño lúcido.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.testTag("lucid_screen_subtitle")
                            )
                        }
                    },
                    navigationIcon = {
                        IconButton(
                            onClick = onBackClick,
                            modifier = Modifier.testTag("lucid_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Volver"
                            )
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = { showTipsSheet = true },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("lucid_info_tips_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Info,
                                contentDescription = "Consejos y guía MILD",
                                tint = StarlightGold
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                        titleContentColor = MaterialTheme.colorScheme.onBackground
                    )
                )
                LucidNightFixedTabBar(
                    selectedTab = selectedTab,
                    onTabSelect = onTabSelect
                )
                if (uiState.session.isActive) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        ActiveNightMiniPanel(
                            session = uiState.session,
                            onClick = { onTabSelect(LucidNightTab.NIGHT) },
                            modifier = Modifier.widthIn(max = 720.dp)
                        )
                    }
                }
            }
        },
        bottomBar = {
            if (selectedTab == LucidNightTab.NIGHT && !uiState.session.isActive) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    tonalElevation = 4.dp,
                    shadowElevation = 8.dp,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("lucid_night_bottom_bar")
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Button(
                            onClick = onRequestStartNight,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = 720.dp)
                                .height(54.dp)
                                .testTag("go_to_sleep_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Bedtime,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Me voy a dormir",
                                style = MaterialTheme.typography.titleSmall
                            )
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            SubtleStarfieldBackground(
                alphaMultiplier = 0.85f,
                nebulaAccent = MoonLavender
            )

            AnimatedContent(
                targetState = selectedTab,
                transitionSpec = {
                    if (reducedMotion) {
                        EnterTransition.None togetherWith ExitTransition.None
                    } else {
                        fadeIn(tween(220, easing = FastOutSlowInEasing)) togetherWith
                            fadeOut(tween(170, easing = FastOutSlowInEasing))
                    }
                },
                label = "lucid_tab_transition",
                modifier = Modifier.fillMaxSize()
            ) { tab ->
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 720.dp)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 10.dp)
                            .then(
                                if (tab != LucidNightTab.NIGHT || uiState.session.isActive) {
                                    Modifier.navigationBarsPadding()
                                } else {
                                    Modifier
                                }
                            ),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        // One-line tab description
                        Text(
                            text = tab.descriptionEs,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.testTag("lucid_tab_description_${tab.name.lowercase()}")
                        )

                        AnimatedVisibility(
                            visible = uiState.statusMessage != null,
                            enter = OniriaMotion.expandEnter(reducedMotion),
                            exit = OniriaMotion.shrinkExit(reducedMotion)
                        ) {
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f))
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = uiState.statusMessage.orEmpty(),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.weight(1f)
                                    )
                                    TextButton(onClick = onDismissMessage) {
                                        Text("Cerrar")
                                    }
                                }
                            }
                        }

                        when (tab) {
                            LucidNightTab.NIGHT -> {


                // Permissions readiness banner (if any system permission needs user attention)
                if (!hasExactAlarmPerm || !hasNotificationPerm || !hasFullScreenPerm) {
                    LucidSectionCard(
                        icon = Icons.Outlined.NotificationsActive,
                        title = "Permisos de alarma y pantalla completa"
                    ) {
                        Text(
                            text = "Para sonar con la pantalla apagada y mostrar el despertar tenue a pantalla completa:",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(10.dp))

                        PermissionStatusRow(
                            label = "Alarma exacta (AlarmClock)",
                            granted = hasExactAlarmPerm,
                            actionLabel = "Permitir",
                            onActionClick = {
                                context.startActivity(
                                    LucidAlarmScheduler.createExactAlarmSettingsIntent(context)
                                )
                            },
                            testTag = "perm_exact_alarm_button"
                        )

                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            Spacer(modifier = Modifier.height(8.dp))
                            PermissionStatusRow(
                                label = "Notificaciones de alarma",
                                granted = hasNotificationPerm,
                                actionLabel = "Activar",
                                onActionClick = {
                                    notificationLauncher.launch(
                                        Manifest.permission.POST_NOTIFICATIONS
                                    )
                                },
                                testTag = "perm_notifications_button"
                            )
                        }

                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                            Spacer(modifier = Modifier.height(8.dp))
                            PermissionStatusRow(
                                label = "Pantalla completa sobre bloqueo",
                                granted = hasFullScreenPerm,
                                actionLabel = "Configurar",
                                onActionClick = {
                                    context.startActivity(
                                        LucidAlarmScheduler.createFullScreenSettingsIntent(context)
                                    )
                                },
                                testTag = "perm_fullscreen_button"
                            )
                        }
                    }
                }



                AnimatedContent(
                    targetState = uiState.session.isActive,
                    transitionSpec = {
                        if (reducedMotion) {
                            EnterTransition.None togetherWith ExitTransition.None
                        } else {
                            fadeIn(tween(260, easing = FastOutSlowInEasing)) togetherWith
                                fadeOut(tween(180, easing = FastOutSlowInEasing))
                        }
                    },
                    label = "lucid_session_mode_transition"
                ) { isActive ->
                    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        if (isActive) {
                            ActiveLucidNightCard(
                                uiState = uiState,
                                onRecordDreamClick = onRecordDreamClick,
                                onBackToSleepClick = onBackToSleepClick,
                                onFinishNightClick = onFinishNightClick
                            )
                        } else {
                    // Editable timing parameters
                    LucidSectionCard(
                        icon = Icons.Outlined.AccessTime,
                        title = "Configuración de ciclos"
                    ) {
                        // Sleep latency
                        Text(
                            text = "Tiempo para quedarme dormido",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Se suma al acostarte y cada vez que pulses «Volver a dormir».",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        StepperRow(
                            valueLabel = "${uiState.config.sleepLatencyMinutes} min",
                            onDecrease = {
                                onSleepLatencyChange((uiState.config.sleepLatencyMinutes - 5).coerceAtLeast(0))
                            },
                            onIncrease = {
                                onSleepLatencyChange((uiState.config.sleepLatencyMinutes + 5).coerceAtMost(90))
                            },
                            decreaseTag = "latency_minus_button",
                            increaseTag = "latency_plus_button",
                            valueTag = "latency_value_text"
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(10, 15, 20, 30).forEach { preset ->
                                FilterChip(
                                    selected = uiState.config.sleepLatencyMinutes == preset,
                                    onClick = { onSleepLatencyChange(preset) },
                                    label = { Text("$preset min") },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                    ),
                                    modifier = Modifier.testTag("latency_preset_$preset")
                                )
                            }
                        }

                        HorizontalDivider(
                            modifier = Modifier.padding(vertical = 14.dp),
                            color = MaterialTheme.colorScheme.outlineVariant
                        )

                        // First alarm delay after sleep onset
                        Text(
                            text = "Primera alarma tras dormirme",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Por defecto 5 h 00 min después de conciliar el sueño.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        StepperRow(
                            valueLabel = formatDurationHoursMinutes(uiState.config.firstDelayMinutes),
                            onDecrease = {
                                onFirstDelayChange((uiState.config.firstDelayMinutes - 15).coerceAtLeast(60))
                            },
                            onIncrease = {
                                onFirstDelayChange((uiState.config.firstDelayMinutes + 15).coerceAtMost(540))
                            },
                            decreaseTag = "first_delay_minus_button",
                            increaseTag = "first_delay_plus_button",
                            valueTag = "first_delay_value_text"
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(240, 270, 300, 330, 360).forEach { mins ->
                                FilterChip(
                                    selected = uiState.config.firstDelayMinutes == mins,
                                    onClick = { onFirstDelayChange(mins) },
                                    label = { Text(formatDurationHoursMinutes(mins)) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                    ),
                                    modifier = Modifier.testTag("first_delay_preset_$mins")
                                )
                            }
                        }

                        HorizontalDivider(
                            modifier = Modifier.padding(vertical = 14.dp),
                            color = MaterialTheme.colorScheme.outlineVariant
                        )

                        // Optional wakeups (1..3 every 90 min)
                        Text(
                            text = "Alarmas MILD (cada 90 min)",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Opcional hasta 3 alarmas; las siguientes cada 90 min.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            (1..3).forEach { count ->
                                val selected = uiState.config.maxWakeups == count
                                FilterChip(
                                    selected = selected,
                                    onClick = { onMaxWakeupsChange(count) },
                                    label = {
                                        Text(
                                            text = if (count == 1) "1 alarma" else "$count alarmas",
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                                        selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer
                                    ),
                                    modifier = Modifier.testTag("wakeups_option_$count")
                                )
                            }
                        }

                        HorizontalDivider(
                            modifier = Modifier.padding(vertical = 14.dp),
                            color = MaterialTheme.colorScheme.outlineVariant
                        )

                        // Final wake-up deadline
                        Text(
                            text = "Hora límite de despertar final",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Ninguna alarma se programará después de esta hora.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { showFinalWakeTimePicker = true }
                                .testTag("final_wake_time_button"),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Alarm,
                                        contentDescription = null,
                                        tint = StarlightGold,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Text(
                                        text = "Alarma final",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                Text(
                                    text = String.format(
                                        Locale.getDefault(),
                                        "%02d:%02d",
                                        uiState.config.finalWakeHour,
                                        uiState.config.finalWakeMinute
                                    ),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = StarlightGold,
                                    modifier = Modifier.testTag("final_wake_time_text")
                                )
                            }
                        }
                    }

                    // Exact clock times preview card
                    LucidSectionCard(
                        icon = Icons.Outlined.Alarm,
                        title = "Horario exacto si te acuestas ahora"
                    ) {
                        AlarmSchedulePreviewList(plan = uiState.previewPlan)
                    }

                    // MILD phrase preview (compact)
                    LucidSectionCard(
                        icon = Icons.Outlined.Psychology,
                        title = "Guía MILD incluida al despertar"
                    ) {
                        Text(
                            text = "“${LucidNightConfig.MILD_AFFIRMATION}”",
                            style = MaterialTheme.typography.bodyMedium.copy(fontStyle = FontStyle.Italic),
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        TextButton(
                            onClick = { showTipsSheet = true },
                            modifier = Modifier.testTag("lucid_open_tips_link")
                        ) {
                            Text("Ver consejos y guía completa")
                        }
                    }
                        }
                    }
                }
                            }

                            LucidNightTab.REALITY -> {
                                RealityCheckSectionCard(
                                    config = uiState.realityConfig,
                                    challenges = uiState.realityChallenges,
                                    todayScheduleMillis = uiState.todayRealitySchedule,
                                    stats = uiState.realityStats,
                                    isLucidNightActive = uiState.session.isActive,
                                    isDndActive = isDndActive,
                                    onToggleEnabled = onRealityToggleEnabled,
                                    onToggleSleepMode = onRealityToggleSleepMode,
                                    onDailyCountChange = onRealityDailyCountChange,
                                    onStartTimeChange = onRealityStartTimeChange,
                                    onEndTimeChange = onRealityEndTimeChange,
                                    onAddChallenge = onRealityAddChallenge,
                                    onUpdateChallenge = onRealityUpdateChallenge,
                                    onDeleteChallenge = onRealityDeleteChallenge,
                                    onRestoreDefaults = onRealityRestoreDefaults,
                                    onPracticeNowClick = onRealityPracticeNowClick
                                )
                            }

                            LucidNightTab.LOG -> {
                                LucidLogTabContent(
                                    morningRecords = uiState.morningRecords,
                                    realityStats = uiState.realityStats,
                                    soundEventsCount = if (uiState.totalSoundEventsCount > 0) {
                                        uiState.totalSoundEventsCount
                                    } else {
                                        uiState.soundEvents.size
                                    },
                                    onRecordDreamClick = onRecordDreamClick
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(18.dp))
                    }
                }
            }
        }
    }

    if (showSoundMicRationaleDialog) {
        SleepSoundMicRationaleDialog(
            onDismiss = { showSoundMicRationaleDialog = false },
            onAllow = {
                showSoundMicRationaleDialog = false
                soundMicPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
        )
    }

    if (showTipsSheet) {
        LucidTipsBottomSheet(onDismiss = { showTipsSheet = false })
    }

    if (uiState.showConfirmDialog && uiState.confirmPlan != null) {
        AlertDialog(
            onDismissRequest = onDismissConfirmation,
            title = { Text("Confirmar Noche lúcida") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(
                            1.dp,
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
                        )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Bedtime,
                                contentDescription = null,
                                tint = LucidCyan,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Iniciaste a las ${formatTimeOnly(uiState.confirmPlan.bedTimeMillis)}",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.testTag("confirm_started_at_text")
                            )
                        }
                    }
                    Text(
                        text = "Hora exacta de cada alarma programada:",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    AlarmSchedulePreviewList(plan = uiState.confirmPlan)
                    Text(
                        text = "Al pulsar «Volver a dormir» después de una alarma se sumará de nuevo tu tiempo para dormirte (${uiState.config.sleepLatencyMinutes} min).",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = onConfirmStartNight,
                    modifier = Modifier.testTag("confirm_start_night_button")
                ) {
                    Text("Activar alarmas")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = onDismissConfirmation,
                    modifier = Modifier.testTag("cancel_start_night_button")
                ) {
                    Text("Cancelar")
                }
            }
        )
    }

    if (showFinalWakeTimePicker) {
        val timePickerState = rememberTimePickerState(
            initialHour = uiState.config.finalWakeHour,
            initialMinute = uiState.config.finalWakeMinute,
            is24Hour = true
        )

        AlertDialog(
            onDismissRequest = { showFinalWakeTimePicker = false },
            title = { Text("Hora límite de despertar final") },
            text = {
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    TimePicker(state = timePickerState)
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onFinalWakeTimeChange(timePickerState.hour, timePickerState.minute)
                        showFinalWakeTimePicker = false
                    },
                    modifier = Modifier.testTag("confirm_final_wake_time_button")
                ) {
                    Text("Aceptar")
                }
            },
            dismissButton = {
                TextButton(onClick = { showFinalWakeTimePicker = false }) {
                    Text("Cancelar")
                }
            }
        )
    }
}

@Composable
private fun ActiveLucidNightCard(
    uiState: LucidNightUiState,
    onRecordDreamClick: () -> Unit,
    onBackToSleepClick: () -> Unit,
    onFinishNightClick: () -> Unit
) {
    val session = uiState.session
    val canBackToSleep = session.hasAlarmRung &&
        !session.isFinalAlarm &&
        uiState.nowMillis < session.finalDeadlineMillis
    val nextAlarmLabel = LucidNightPlanner.alarmLabel(
        wakeupIndex = session.currentWakeupIndex,
        isFinalAlarm = session.isFinalAlarm
    )

    LucidSectionCard(
        icon = Icons.Outlined.NightsStay,
        title = "Noche lúcida en curso"
    ) {
        if (session.bedTimeMillis > 0L) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, MoonLavender.copy(alpha = 0.35f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Bedtime,
                        contentDescription = null,
                        tint = MoonLavender,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Iniciaste a las ${formatTimeOnly(session.bedTimeMillis)}",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.testTag("active_started_at_text")
                    )
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
        }

        Surface(
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = if (session.isSnoozed && !session.isFinalAlarm) {
                        "Próxima alarma · $nextAlarmLabel (pospuesta)"
                    } else {
                        "Próxima alarma · $nextAlarmLabel"
                    },
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
                Text(
                    text = formatTimeOnly(session.nextAlarmAtMillis),
                    style = MaterialTheme.typography.displayMedium,
                    color = LucidCyan,
                    modifier = Modifier.testTag("active_next_alarm_time")
                )
                Text(
                    text = "Alarma final límite: ${formatTimeOnly(session.finalDeadlineMillis)} · Latencia: ${session.sleepLatencyMinutes} min",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.9f)
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "Guía MILD",
                    style = MaterialTheme.typography.labelMedium,
                    color = MoonLavender
                )
                Text(
                    text = "“${LucidNightConfig.MILD_AFFIRMATION}”",
                    style = MaterialTheme.typography.bodyMedium.copy(fontStyle = FontStyle.Italic),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        Button(
            onClick = onRecordDreamClick,
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            ),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .testTag("lucid_record_dream_button")
        ) {
            Icon(
                imageVector = Icons.Outlined.EditNote,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text("Grabar sueño")
        }

        if (canBackToSleep) {
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedButton(
                onClick = onBackToSleepClick,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("lucid_back_to_sleep_button")
            ) {
                Icon(
                    imageVector = Icons.Outlined.Bedtime,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Volver a dormir (+${session.sleepLatencyMinutes} min + 90 min)")
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        OutlinedButton(
            onClick = onFinishNightClick,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.55f)),
            colors = ButtonDefaults.outlinedButtonColors(
                contentColor = MaterialTheme.colorScheme.error
            ),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .testTag("lucid_finish_night_button")
        ) {
            Icon(
                imageVector = Icons.Outlined.PowerSettingsNew,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text("Terminar noche")
        }
    }
}

@Composable
private fun AlarmSchedulePreviewList(plan: LucidNightPlan) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            shape = RoundedCornerShape(12.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Inicio estimado del sueño",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = formatTimeOnly(plan.sleepOnsetMillis),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }

        plan.alarms.forEach { alarm ->
            Surface(
                color = if (alarm.isFinalDeadline) {
                    MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f)
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHigh
                },
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(
                    1.dp,
                    if (alarm.isFinalDeadline) {
                        StarlightGold.copy(alpha = 0.45f)
                    } else {
                        MaterialTheme.colorScheme.outlineVariant
                    }
                )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = alarm.label,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = formatTimeOnly(alarm.triggerAtMillis),
                        style = MaterialTheme.typography.titleMedium,
                        color = if (alarm.isFinalDeadline) StarlightGold else LucidCyan,
                        modifier = Modifier.testTag("preview_alarm_${alarm.wakeupIndex}")
                    )
                }
            }
        }
    }
}

@Composable
private fun StepperRow(
    valueLabel: String,
    onDecrease: () -> Unit,
    onIncrease: () -> Unit,
    decreaseTag: String,
    increaseTag: String,
    valueTag: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        OutlinedButton(
            onClick = onDecrease,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag(decreaseTag)
        ) {
            Icon(
                imageVector = Icons.Filled.Remove,
                contentDescription = "Reducir"
            )
        }
        Text(
            text = valueLabel,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.testTag(valueTag)
        )
        OutlinedButton(
            onClick = onIncrease,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag(increaseTag)
        ) {
            Icon(
                imageVector = Icons.Filled.Add,
                contentDescription = "Aumentar"
            )
        }
    }
}

@Composable
private fun PermissionStatusRow(
    label: String,
    granted: Boolean,
    actionLabel: String,
    onActionClick: () -> Unit,
    testTag: String
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(12.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = if (granted) Icons.Filled.CheckCircle else Icons.Outlined.WarningAmber,
                    contentDescription = null,
                    tint = if (granted) LucidCyan else StarlightGold,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            if (!granted) {
                TextButton(
                    onClick = onActionClick,
                    modifier = Modifier.testTag(testTag)
                ) {
                    Text(actionLabel)
                }
            } else {
                Text(
                    text = "Activo",
                    style = MaterialTheme.typography.labelSmall,
                    color = LucidCyan
                )
            }
        }
    }
}

@Composable
private fun LucidSectionCard(
    icon: ImageVector,
    title: String,
    content: @Composable () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            content()
        }
    }
}

private fun formatDurationHoursMinutes(totalMinutes: Int): String {
    val hours = totalMinutes / 60
    val mins = totalMinutes % 60
    return if (mins == 0) {
        "$hours h"
    } else {
        "$hours h ${String.format(Locale.getDefault(), "%02d", mins)} min"
    }
}
