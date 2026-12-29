package com.example.ui.meditation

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
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material.icons.outlined.SelfImprovement
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.Vibration
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.domain.model.AmbientSoundscape
import com.example.domain.model.MeditationContent
import com.example.domain.model.MeditationMode
import com.example.domain.model.MeditationSoundSection
import com.example.domain.model.MeditationTab
import com.example.domain.model.SoundLibraryItem
import com.example.domain.model.ThirdEyeBackdropMix
import com.example.domain.model.ThirdEyeFrequency
import com.example.ui.components.SubtleStarfieldBackground
import com.example.ui.theme.LocalReducedMotion
import com.example.ui.theme.LucidCyan
import com.example.ui.theme.MoonLavender
import com.example.ui.theme.OniriaMotion
import com.example.ui.theme.StarlightGold
import com.example.ui.theme.SyncedEmerald
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MeditationScreen(
    uiState: MeditationUiState,
    onBackClick: () -> Unit,
    onModeSelect: (MeditationMode) -> Unit,
    onDurationSelect: (Int) -> Unit,
    onSoundscapeSelect: (AmbientSoundscape) -> Unit,
    onBreathingVibrationToggle: (Boolean) -> Unit,
    onThirdEyeFrequencySelect: (ThirdEyeFrequency) -> Unit,
    onThirdEyeMixSelect: (ThirdEyeBackdropMix) -> Unit,
    onThirdEyeVolumeChange: (Float) -> Unit,
    onStartClick: () -> Unit,
    onTogglePauseClick: () -> Unit,
    onStopClick: () -> Unit,
    onDismissCompleted: () -> Unit,
    onPreviousGuidedStep: () -> Unit,
    onNextGuidedStep: () -> Unit,
    onDeleteSession: (String) -> Unit,
    onSyncNowClick: () -> Unit = {},
    onVoiceGuideToggle: (Boolean) -> Unit = {},
    onVoiceGuideVolumeChange: (Float) -> Unit = {},
    onCheckSpanishVoice: () -> Unit = {},
    onInstallSpanishVoiceClick: () -> Unit = {},
    onTabSelect: (MeditationTab) -> Unit = {},
    onSoundSearchQueryChange: (String) -> Unit = {},
    onToggleFavoritesOnly: () -> Unit = {},
    onToggleSoundSection: (MeditationSoundSection) -> Unit = {},
    onToggleFavoriteSound: (String) -> Unit = {},
    onOpenSoundDetail: (SoundLibraryItem) -> Unit = {},
    onDismissSoundDetail: () -> Unit = {},
    onPlaySoundItem: (SoundLibraryItem) -> Unit = {},
    onAddSoundItemToMix: (SoundLibraryItem) -> Unit = {},
    onOpenSafetyInfo: () -> Unit = {},
    onDismissSafetyInfo: () -> Unit = {},
    onDismissPendingBinaural: (Boolean) -> Unit = {},
    onAmbientMixVolumeChange: (Float) -> Unit = {},
    onFadeInSecondsChange: (Int) -> Unit = {},
    onFadeOutSecondsChange: (Int) -> Unit = {},
    onSleepTimerSelect: (Int) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val reducedMotion = LocalReducedMotion.current

    LaunchedEffect(Unit) {
        onCheckSpanishVoice()
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                onCheckSpanishVoice()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    var hasNotificationPerm by remember {
        mutableStateOf(
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
        )
    }
    val notificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotificationPerm = granted
    }

    val activeMode = uiState.activeMode
    val isRunning = uiState.runtime.isRunning
    val isPaused = uiState.runtime.isPaused
    val isFreeDuration = uiState.isFreeDurationSelected
    val selectedTab = uiState.selectedTab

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
                                text = stringResource(R.string.nav_meditate),
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Respiración, sonidos y frecuencias para relajarte o prepararte para dormir.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.testTag("meditate_screen_subtitle")
                            )
                        }
                    },
                    navigationIcon = {
                        IconButton(
                            onClick = onBackClick,
                            modifier = Modifier.testTag("meditate_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Volver"
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                        titleContentColor = MaterialTheme.colorScheme.onBackground
                    )
                )
                MeditationFixedTabBar(
                    selectedTab = selectedTab,
                    onTabSelect = onTabSelect
                )
            }
        },
        bottomBar = {
            when {
                selectedTab == MeditationTab.PRACTICE -> {
                    PracticeFixedBottomBar(
                        isRunning = isRunning,
                        isPaused = isPaused,
                        isFreeDuration = isFreeDuration,
                        activeDurationMinutes = uiState.activeDurationMinutes,
                        onStartClick = onStartClick,
                        onTogglePauseClick = onTogglePauseClick,
                        onStopClick = onStopClick
                    )
                }
                isRunning -> {
                    MeditationMiniPlayerBar(
                        uiState = uiState,
                        onTogglePause = onTogglePauseClick,
                        onStop = onStopClick,
                        onOpenPractice = { onTabSelect(MeditationTab.PRACTICE) }
                    )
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
                nebulaAccent = if (activeMode == MeditationMode.THIRD_EYE) LucidCyan else MoonLavender
            )

            AnimatedContent(
                targetState = selectedTab,
                transitionSpec = {
                    if (reducedMotion) {
                        EnterTransition.None togetherWith ExitTransition.None
                    } else {
                        val direction = if (targetState.ordinal >= initialState.ordinal) 1 else -1
                        (fadeIn(tween(220, easing = FastOutSlowInEasing)) +
                            slideInHorizontally(tween(220, easing = FastOutSlowInEasing)) { w ->
                                direction * (w / 10)
                            }) togetherWith
                            (fadeOut(tween(180, easing = FastOutSlowInEasing)) +
                                slideOutHorizontally(tween(180, easing = FastOutSlowInEasing)) { w ->
                                    -direction * (w / 10)
                                })
                    }
                },
                label = "meditation_tab_transition",
                modifier = Modifier.fillMaxSize()
            ) { tab ->
                val scrollState = rememberScrollState()
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 720.dp)
                            .verticalScroll(scrollState)
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                            .then(
                                if (selectedTab != MeditationTab.PRACTICE && !isRunning) {
                                    Modifier.navigationBarsPadding()
                                } else {
                                    Modifier
                                }
                            ),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Text(
                            text = tab.descriptionEs,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.testTag("meditate_tab_description_${tab.name.lowercase()}")
                        )

                        when (tab) {
                            MeditationTab.PRACTICE -> {
                                CompletedSessionBanner(
                                    visible = uiState.runtime.isCompleted,
                                    reducedMotion = reducedMotion,
                                    onDismiss = onDismissCompleted
                                )

                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotificationPerm) {
                                    NotificationPermissionBanner(
                                        onRequest = {
                                            notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                        }
                                    )
                                }

                                PracticeTabContent(
                                    uiState = uiState,
                                    activeMode = activeMode,
                                    isRunning = isRunning,
                                    isPaused = isPaused,
                                    isFreeDuration = isFreeDuration,
                                    reducedMotion = reducedMotion,
                                    onModeSelect = onModeSelect,
                                    onDurationSelect = onDurationSelect,
                                    onBreathingVibrationToggle = onBreathingVibrationToggle,
                                    onPreviousGuidedStep = onPreviousGuidedStep,
                                    onNextGuidedStep = onNextGuidedStep,
                                    onVoiceGuideToggle = onVoiceGuideToggle,
                                    onVoiceGuideVolumeChange = onVoiceGuideVolumeChange,
                                    onInstallSpanishVoiceClick = onInstallSpanishVoiceClick
                                )
                            }

                            MeditationTab.SOUNDS -> {
                                MeditationSoundsTabContent(
                                    uiState = uiState,
                                    onSearchQueryChange = onSoundSearchQueryChange,
                                    onToggleFavoritesOnly = onToggleFavoritesOnly,
                                    onToggleSection = onToggleSoundSection,
                                    onToggleFavoriteSound = onToggleFavoriteSound,
                                    onOpenSoundDetail = onOpenSoundDetail,
                                    onOpenSafetyInfo = onOpenSafetyInfo
                                )
                            }

                            MeditationTab.MIX -> {
                                MeditationMixTabContent(
                                    uiState = uiState,
                                    onThirdEyeMixSelect = onThirdEyeMixSelect,
                                    onThirdEyeVolumeChange = onThirdEyeVolumeChange,
                                    onClearFrequencyClick = {
                                        onThirdEyeFrequencySelect(ThirdEyeFrequency.SILENCE)
                                    },
                                    onAmbientMixVolumeChange = onAmbientMixVolumeChange,
                                    onVoiceGuideToggle = onVoiceGuideToggle,
                                    onVoiceGuideVolumeChange = onVoiceGuideVolumeChange,
                                    onFadeInSecondsChange = onFadeInSecondsChange,
                                    onFadeOutSecondsChange = onFadeOutSecondsChange,
                                    onSleepTimerSelect = onSleepTimerSelect,
                                    onOpenSoundsTab = { onTabSelect(MeditationTab.SOUNDS) }
                                )
                            }

                            MeditationTab.HISTORY -> {
                                MeditationHistoryTabContent(
                                    uiState = uiState,
                                    onSyncNowClick = onSyncNowClick,
                                    onDeleteSession = onDeleteSession
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))
                    }
                }
            }
        }
    }

    // Bottom sheet for sound details (Qué es / Se usa para / Evidencia)
    uiState.detailSoundItem?.let { item ->
        val isFavorite = item.id in uiState.config.favoriteSoundIds
        SoundDetailBottomSheet(
            item = item,
            isFavorite = isFavorite,
            onToggleFavorite = { onToggleFavoriteSound(item.id) },
            onPlayNow = {
                onPlaySoundItem(item)
                onDismissSoundDetail()
            },
            onAddToMix = {
                onAddSoundItemToMix(item)
                onDismissSoundDetail()
            },
            onDismiss = onDismissSoundDetail
        )
    }

    // Info icon modal (always accessible)
    if (uiState.showSafetyInfoDialog) {
        BinauralSafetyDialog(
            isOneTimeActivationPrompt = false,
            onDismiss = onDismissSafetyInfo
        )
    }

    // One-time safety warning when activating a binaural sound
    uiState.pendingBinauralSound?.let { pending ->
        BinauralSafetyDialog(
            isOneTimeActivationPrompt = true,
            pendingTitle = pending.title,
            onDismiss = { onDismissPendingBinaural(false) },
            onConfirmAndRemember = { onDismissPendingBinaural(true) }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PracticeTabContent(
    uiState: MeditationUiState,
    activeMode: MeditationMode,
    isRunning: Boolean,
    isPaused: Boolean,
    isFreeDuration: Boolean,
    reducedMotion: Boolean,
    onModeSelect: (MeditationMode) -> Unit,
    onDurationSelect: (Int) -> Unit,
    onBreathingVibrationToggle: (Boolean) -> Unit,
    onPreviousGuidedStep: () -> Unit,
    onNextGuidedStep: () -> Unit,
    onVoiceGuideToggle: (Boolean) -> Unit,
    onVoiceGuideVolumeChange: (Float) -> Unit,
    onInstallSpanishVoiceClick: () -> Unit
) {
    // Exercise selector
    MeditationSectionCard(
        icon = Icons.Outlined.SelfImprovement,
        title = "Práctica nocturna"
    ) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            MeditationMode.entries.forEach { mode ->
                FilterChip(
                    selected = activeMode == mode,
                    enabled = !isRunning,
                    onClick = { onModeSelect(mode) },
                    label = { Text(mode.titleEs) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                    ),
                    modifier = Modifier.testTag("meditate_mode_${mode.name.lowercase()}")
                )
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = activeMode.subtitleEs,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }

    // Active visual / animation + timer readout
    MeditationSectionCard(
        icon = Icons.Outlined.Bedtime,
        title = activeMode.titleEs
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            AnimatedContent(
                targetState = activeMode,
                transitionSpec = {
                    if (reducedMotion) {
                        EnterTransition.None togetherWith ExitTransition.None
                    } else {
                        fadeIn(tween(240, easing = FastOutSlowInEasing)) togetherWith
                            fadeOut(tween(180, easing = FastOutSlowInEasing))
                    }
                },
                label = "meditation_mode_visual_transition"
            ) { mode ->
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    if (mode.isBreathingMode) {
                        AnimatedBreathingVisual(
                            mode = mode,
                            isRunning = isRunning,
                            isPaused = isPaused,
                            serviceElapsedMillis = uiState.runtime.elapsedMillis
                        )
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Vibration,
                                        contentDescription = null,
                                        tint = LucidCyan,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Column {
                                        Text(
                                            text = "Vibración en cada fase",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = "Pulso suave al inhalar o exhalar",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Switch(
                                    checked = uiState.activeBreathingVibrationEnabled,
                                    onCheckedChange = onBreathingVibrationToggle,
                                    modifier = Modifier.testTag("meditate_breathing_vibration_switch")
                                )
                            }
                        }
                    } else {
                        if (mode == MeditationMode.THIRD_EYE) {
                            IndigoThirdEyeVisual(
                                selectedFrequency = uiState.activeThirdEyeFrequency,
                                selectedBackdropMix = uiState.activeThirdEyeBackdropMix,
                                isRunning = isRunning,
                                isPaused = isPaused
                            )
                        }
                        GuidedMeditationStepCard(
                            mode = mode,
                            stepIndex = uiState.currentGuidedStepIndex,
                            onPreviousStep = onPreviousGuidedStep,
                            onNextStep = onNextGuidedStep
                        )
                    }
                }
            }

            MeditationTimerReadout(
                isRunning = isRunning,
                isPaused = isPaused,
                isFreeDuration = isFreeDuration,
                activeDurationMinutes = uiState.activeDurationMinutes,
                elapsedMillis = uiState.runtime.elapsedMillis,
                remainingMillis = uiState.runtime.remainingMillis
            )
        }
    }

    // Duration selector (including Libre) + voice guide
    MeditationSectionCard(
        icon = Icons.Outlined.Timer,
        title = "Duración y guía de voz"
    ) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            MeditationContent.AVAILABLE_DURATIONS_MINUTES.forEach { mins ->
                FilterChip(
                    selected = uiState.activeDurationMinutes == mins,
                    enabled = !isRunning,
                    onClick = { onDurationSelect(mins) },
                    label = {
                        Text(
                            text = "$mins min",
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                    ),
                    modifier = Modifier.testTag("meditate_duration_$mins")
                )
            }
            FilterChip(
                selected = uiState.activeDurationMinutes == MeditationContent.FREE_DURATION_MINUTES,
                enabled = !isRunning,
                onClick = { onDurationSelect(MeditationContent.FREE_DURATION_MINUTES) },
                label = {
                    Text(
                        text = "Libre",
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                ),
                modifier = Modifier.testTag("meditate_duration_free")
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        VoiceGuideSection(
            enabled = uiState.activeVoiceGuideEnabled,
            volume = uiState.activeVoiceGuideVolume,
            isSpanishVoiceMissing = uiState.isSpanishVoiceMissing,
            reducedMotion = reducedMotion,
            onToggle = onVoiceGuideToggle,
            onVolumeChange = onVoiceGuideVolumeChange,
            onInstallVoiceClick = onInstallSpanishVoiceClick
        )
    }
}

@Composable
private fun PracticeFixedBottomBar(
    isRunning: Boolean,
    isPaused: Boolean,
    isFreeDuration: Boolean,
    activeDurationMinutes: Int,
    onStartClick: () -> Unit,
    onTogglePauseClick: () -> Unit,
    onStopClick: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 4.dp,
        shadowElevation = 8.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("meditate_practice_bottom_bar")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth()) {
                if (!isRunning) {
                    Button(
                        onClick = onStartClick,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .testTag("meditate_start_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (isFreeDuration) {
                                "Comenzar (Libre)"
                            } else {
                                "Comenzar ($activeDurationMinutes min)"
                            },
                            style = MaterialTheme.typography.titleSmall
                        )
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = onTogglePauseClick,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                            ),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(52.dp)
                                .testTag("meditate_pause_resume_button")
                        ) {
                            Icon(
                                imageVector = if (isPaused) Icons.Outlined.PlayArrow else Icons.Outlined.Pause,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (isPaused) "Reanudar" else "Pausar")
                        }

                        OutlinedButton(
                            onClick = onStopClick,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.6f)),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = MaterialTheme.colorScheme.error
                            ),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(52.dp)
                                .testTag("meditate_stop_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Stop,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Finalizar")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CompletedSessionBanner(
    visible: Boolean,
    reducedMotion: Boolean,
    onDismiss: () -> Unit
) {
    AnimatedVisibility(
        visible = visible,
        enter = OniriaMotion.expandEnter(reducedMotion),
        exit = OniriaMotion.shrinkExit(reducedMotion)
    ) {
        Surface(
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, SyncedEmerald.copy(alpha = 0.6f))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.CheckCircle,
                    contentDescription = null,
                    tint = SyncedEmerald
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Sesión completada",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Text(
                        text = "Sonó la campana final y se actualizó tu racha.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.9f)
                    )
                }
                TextButton(onClick = onDismiss) {
                    Text("Listo")
                }
            }
        }
    }
}

@Composable
private fun NotificationPermissionBanner(onRequest: () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.NotificationsActive,
                contentDescription = null,
                tint = StarlightGold,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = "Activa notificaciones para controlar el temporizador con pantalla bloqueada.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
            TextButton(
                onClick = onRequest,
                modifier = Modifier.testTag("meditate_perm_notifications_button")
            ) {
                Text("Activar")
            }
        }
    }
}

@Composable
internal fun MeditationSectionCard(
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

@Composable
private fun MeditationTimerReadout(
    isRunning: Boolean,
    isPaused: Boolean,
    isFreeDuration: Boolean,
    activeDurationMinutes: Int,
    elapsedMillis: Long,
    remainingMillis: Long
) {
    val timerDisplayText = if (isFreeDuration) {
        if (isRunning) formatElapsedMillis(elapsedMillis) else "00:00"
    } else {
        val displayMillis = if (isRunning) remainingMillis else activeDurationMinutes * 60_000L
        formatCountdownMillis(displayMillis)
    }

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = timerDisplayText,
            style = MaterialTheme.typography.displayMedium,
            color = if (isRunning) LucidCyan else MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.testTag("meditation_timer_text")
        )
        Text(
            text = when {
                isRunning && isPaused -> "En pausa"
                isRunning && isFreeDuration -> "Modo Libre · sube hasta pulsar Finalizar"
                isRunning -> "Sigue activo aunque apagues la pantalla"
                isFreeDuration -> "Sube desde 00:00 con sonido continuo hasta Finalizar"
                else -> "Campana suave al inicio y al final"
            },
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}

private fun formatCountdownMillis(millis: Long): String {
    val totalSeconds = ((millis + 999L) / 1000L).coerceAtLeast(0L)
    val mins = totalSeconds / 60L
    val secs = totalSeconds % 60L
    return String.format(Locale.getDefault(), "%02d:%02d", mins, secs)
}

private fun formatElapsedMillis(millis: Long): String {
    val totalSeconds = (millis / 1000L).coerceAtLeast(0L)
    val mins = totalSeconds / 60L
    val secs = totalSeconds % 60L
    return String.format(Locale.getDefault(), "%02d:%02d", mins, secs)
}

@Composable
internal fun VoiceGuideSection(
    enabled: Boolean,
    volume: Float,
    isSpanishVoiceMissing: Boolean,
    reducedMotion: Boolean,
    onToggle: (Boolean) -> Unit,
    onVolumeChange: (Float) -> Unit,
    onInstallVoiceClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("meditate_voice_guide_section"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 10.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.RecordVoiceOver,
                    contentDescription = null,
                    tint = LucidCyan,
                    modifier = Modifier.size(20.dp)
                )
                Column {
                    Text(
                        text = "Voz guía en español",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Dice Inhala, Mantén, Exhala y lee pasos guiados",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Switch(
                checked = enabled,
                onCheckedChange = onToggle,
                modifier = Modifier.testTag("meditate_voice_guide_switch")
            )
        }

        AnimatedVisibility(
            visible = enabled,
            enter = OniriaMotion.expandEnter(reducedMotion),
            exit = OniriaMotion.shrinkExit(reducedMotion)
        ) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "Volumen de voz guía: ${(volume * 100f).roundToInt()}%",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Slider(
                        value = volume.coerceIn(0.10f, 1.0f),
                        onValueChange = onVolumeChange,
                        valueRange = 0.10f..1.0f,
                        colors = SliderDefaults.colors(
                            thumbColor = LucidCyan,
                            activeTrackColor = LucidCyan
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("meditate_voice_volume_slider")
                    )
                    Text(
                        text = "Atenúa el sonido ambiente mientras habla y sigue activa con pantalla apagada.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        if (isSpanishVoiceMissing) {
            Surface(
                color = StarlightGold.copy(alpha = 0.12f),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, StarlightGold.copy(alpha = 0.55f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("meditate_tts_missing_banner")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.WarningAmber,
                        contentDescription = null,
                        tint = StarlightGold,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "No hay voz en español instalada para la guía hablada.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(
                        onClick = onInstallVoiceClick,
                        modifier = Modifier.testTag("meditate_tts_install_button")
                    ) {
                        Text(
                            text = "Instalar voz",
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }
    }
}
