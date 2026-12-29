package com.example.ui.lucid

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.preferences.RealityCheckRepository
import com.example.domain.model.PendingRealityCheckPrompt
import com.example.domain.model.RealityCheckAwareness
import com.example.domain.model.RealityCheckDefaults
import com.example.ui.components.SubtleStarfieldBackground
import com.example.ui.theme.LucidCyan
import com.example.ui.theme.MoonLavender
import com.example.ui.theme.StarlightGold
import com.example.ui.theme.SyncedEmerald
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RealityCheckPromptScreen(
    initialChallengeId: String,
    initialChallengeText: String,
    initialScheduledAtMillis: Long,
    repository: RealityCheckRepository,
    onDoneBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    var activePrompt by remember {
        mutableStateOf(
            if (initialChallengeText.isNotBlank()) {
                PendingRealityCheckPrompt(
                    challengeId = initialChallengeId,
                    challengeText = initialChallengeText,
                    scheduledAtMillis = if (initialScheduledAtMillis > 0L) initialScheduledAtMillis else System.currentTimeMillis()
                )
            } else {
                null
            }
        )
    }
    var selectedAwareness by remember { mutableStateOf<RealityCheckAwareness?>(null) }
    var isSaving by remember { mutableStateOf(false) }
    var completedMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        if (activePrompt == null) {
            val saved = repository.getPendingPrompt()
            if (saved != null) {
                activePrompt = saved
            } else {
                val fallback = repository.getChallenges().firstOrNull()
                    ?: RealityCheckDefaults.DEFAULT_CHALLENGES.first()
                activePrompt = PendingRealityCheckPrompt(
                    challengeId = fallback.id,
                    challengeText = fallback.text,
                    scheduledAtMillis = System.currentTimeMillis()
                )
            }
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Prueba de realidad",
                        style = MaterialTheme.typography.titleMedium
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onDoneBack,
                        modifier = Modifier.testTag("rc_prompt_back_button")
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
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            SubtleStarfieldBackground(
                alphaMultiplier = 0.7f,
                nebulaAccent = LucidCyan
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 600.dp)
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 20.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, LucidCyan.copy(alpha = 0.45f))
                ) {
                    Column(
                        modifier = Modifier.padding(22.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Visibility,
                            contentDescription = null,
                            tint = LucidCyan,
                            modifier = Modifier.size(34.dp)
                        )
                        Text(
                            text = "DETENTE Y COMPRUEBA",
                            style = MaterialTheme.typography.labelLarge,
                            color = LucidCyan
                        )
                        Text(
                            text = activePrompt?.challengeText.orEmpty(),
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.testTag("rc_prompt_challenge_text")
                        )
                    }
                }

                if (completedMessage != null) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        color = SyncedEmerald.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, SyncedEmerald.copy(alpha = 0.5f))
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CheckCircle,
                                contentDescription = null,
                                tint = SyncedEmerald,
                                modifier = Modifier.size(32.dp)
                            )
                            Text(
                                text = completedMessage.orEmpty(),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.testTag("rc_prompt_completed_text")
                            )
                        }
                    }

                    Button(
                        onClick = onDoneBack,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("rc_prompt_finish_close_button")
                    ) {
                        Text("Continuar")
                    }
                } else {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(22.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Psychology,
                                    contentDescription = null,
                                    tint = MoonLavender,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = "¿Estabas atento o en piloto automático?",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.testTag("rc_awareness_question")
                                )
                            }

                            AwarenessChoiceCard(
                                label = RealityCheckAwareness.ATTENTIVE.labelEs,
                                description = "Presente, observando mi entorno con claridad.",
                                selected = selectedAwareness == RealityCheckAwareness.ATTENTIVE,
                                accentColor = SyncedEmerald,
                                testTag = "rc_choice_attentive",
                                onClick = { selectedAwareness = RealityCheckAwareness.ATTENTIVE }
                            )

                            AwarenessChoiceCard(
                                label = RealityCheckAwareness.AUTOPILOT.labelEs,
                                description = "Distraído o actuando por inercia hasta ver el aviso.",
                                selected = selectedAwareness == RealityCheckAwareness.AUTOPILOT,
                                accentColor = StarlightGold,
                                testTag = "rc_choice_autopilot",
                                onClick = { selectedAwareness = RealityCheckAwareness.AUTOPILOT }
                            )
                        }
                    }

                    Button(
                        onClick = {
                            val prompt = activePrompt ?: return@Button
                            val awareness = selectedAwareness ?: return@Button
                            if (isSaving) return@Button
                            isSaving = true
                            scope.launch {
                                repository.recordCompletedCheck(
                                    challengeId = prompt.challengeId,
                                    challengeText = prompt.challengeText,
                                    scheduledAtMillis = prompt.scheduledAtMillis,
                                    awareness = awareness
                                )
                                isSaving = false
                                completedMessage = "Prueba registrada como «${awareness.labelEs}». ¡Cada chequeo consciente entrena tus sueños lúcidos!"
                            }
                        },
                        enabled = selectedAwareness != null && !isSaving,
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = LucidCyan,
                            contentColor = MaterialTheme.colorScheme.surface
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .testTag("rc_done_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.AutoAwesome,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Lo hice",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    OutlinedButton(
                        onClick = onDoneBack,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("rc_skip_button")
                    ) {
                        Text("Responder después (no cuenta)")
                    }
                }
            }
        }
    }
}

@Composable
private fun AwarenessChoiceCard(
    label: String,
    description: String,
    selected: Boolean,
    accentColor: androidx.compose.ui.graphics.Color,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag(testTag),
        shape = RoundedCornerShape(16.dp),
        color = if (selected) accentColor.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) accentColor else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall,
                color = if (selected) accentColor else MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
