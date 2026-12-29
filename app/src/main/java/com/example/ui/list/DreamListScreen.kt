package com.example.ui.list

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.FormatListBulleted
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.NightsStay
import androidx.compose.material.icons.outlined.SelfImprovement
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.model.CustomDreamType
import com.example.domain.model.Dream
import com.example.domain.model.DreamEmotion
import com.example.domain.model.DreamType
import com.example.ui.components.CompactMetricDots
import com.example.ui.components.DreamTypeBadge
import com.example.ui.components.SubtleStarfieldBackground
import com.example.ui.components.SyncStatusBadge
import com.example.ui.components.customDreamTypeVisuals
import com.example.ui.components.dreamTypeVisuals
import com.example.ui.components.dreamVisualsFor
import com.example.ui.theme.LocalReducedMotion
import com.example.ui.theme.LucidCyan
import com.example.ui.theme.MoonLavender
import com.example.ui.theme.NightVoid
import com.example.ui.theme.OniriaMotion
import com.example.ui.theme.StarlightGold
import com.example.ui.util.DayKey
import com.example.ui.util.formatDreamCardDate
import com.example.ui.util.formatShortDate
import com.example.ui.util.formatTimeOnly

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DreamListScreen(
    uiState: DreamListUiState,
    snackbarHostState: SnackbarHostState,
    onViewModeChange: (DreamListViewMode) -> Unit,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onSelectDay: (DayKey) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onTypeSelected: (DreamType?) -> Unit,
    onCustomTypeSelected: (String?) -> Unit = {},
    onToggleTagFilter: (String) -> Unit,
    onToggleEmotionFilter: (DreamEmotion) -> Unit,
    onToggleCustomEmotionFilter: (String) -> Unit = {},
    onTogglePersonFilter: (String) -> Unit,
    onTogglePlaceFilter: (String) -> Unit,
    onDateRangeChange: (Long?, Long?) -> Unit,
    onClearFilters: () -> Unit,
    onDreamClick: (String) -> Unit,
    onCreateDreamClick: () -> Unit,
    onLucidNightClick: () -> Unit,
    onMeditateClick: () -> Unit,
    onSettingsClick: () -> Unit,
    modifier: Modifier = Modifier,
    onStatisticsClick: () -> Unit = {},
    onSoundMonitorClick: () -> Unit = {}
) {
    var showFiltersSheet by remember { mutableStateOf(false) }
    val reducedMotion = LocalReducedMotion.current

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.navigationBarsPadding()
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onCreateDreamClick,
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .navigationBarsPadding()
                    .testTag("new_dream_fab")
            ) {
                Icon(
                    imageVector = Icons.Filled.Add,
                    contentDescription = null
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.new_dream),
                    style = MaterialTheme.typography.labelLarge
                )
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
                alphaMultiplier = 0.78f,
                nebulaAccent = MoonLavender
            )

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 720.dp),
                contentPadding = PaddingValues(bottom = 104.dp)
            ) {
                item(key = "header", contentType = "header") {
                    NocturnalHeaderBanner(
                        uiState = uiState,
                        onLucidNightClick = onLucidNightClick,
                        onSoundMonitorClick = onSoundMonitorClick,
                        onMeditateClick = onMeditateClick,
                        onStatisticsClick = onStatisticsClick,
                        onSettingsClick = onSettingsClick
                    )
                }

                if (uiState.isSoundMonitorRunning) {
                    item(key = "active_sound_monitor_banner", contentType = "banner") {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 6.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .clickable(onClick = onSoundMonitorClick)
                                .testTag("active_sound_monitor_banner"),
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f),
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, LucidCyan.copy(alpha = 0.55f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.GraphicEq,
                                    contentDescription = null,
                                    tint = LucidCyan
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Monitor de sonidos activo",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                    Text(
                                        text = "Detectando eventos sin conexión · Toca para gestionar",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.9f)
                                    )
                                }
                            }
                        }
                    }
                }

                if (uiState.isMeditationRunning) {
                    item(key = "active_meditation_banner", contentType = "banner") {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 6.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .clickable(onClick = onMeditateClick)
                                .testTag("active_meditation_banner"),
                            color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.7f),
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, LucidCyan.copy(alpha = 0.55f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.SelfImprovement,
                                    contentDescription = null,
                                    tint = LucidCyan
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Meditación en curso",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onTertiaryContainer
                                    )
                                    Text(
                                        text = "Toca para ver la guía y el temporizador",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.9f)
                                    )
                                }
                            }
                        }
                    }
                }

                uiState.activeLucidAlarmMillis?.let { nextAlarmMillis ->
                    item(key = "active_lucid_night_banner", contentType = "banner") {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 6.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .clickable(onClick = onLucidNightClick)
                                .testTag("active_lucid_night_banner"),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, LucidCyan.copy(alpha = 0.5f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Bedtime,
                                    contentDescription = null,
                                    tint = LucidCyan
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Noche lúcida activa",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                    Text(
                                        text = "Próxima alarma a las ${formatTimeOnly(nextAlarmMillis)} · Toca para gestionar",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.9f)
                                    )
                                }
                            }
                        }
                    }
                }

                if (uiState.hasNewDreamDraft) {
                    item(key = "draft_banner", contentType = "banner") {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 6.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .clickable(onClick = onCreateDreamClick)
                                .testTag("continue_draft_banner"),
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, StarlightGold.copy(alpha = 0.45f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.EditNote,
                                    contentDescription = null,
                                    tint = StarlightGold
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Tienes un borrador guardado",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                    Text(
                                        text = "Toca para continuar escribiendo donde lo dejaste",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f)
                                    )
                                }
                            }
                        }
                    }
                }

                item(key = "mode_and_filters", contentType = "filters") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        SingleChoiceSegmentedButtonRow(
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            SegmentedButton(
                                selected = uiState.viewMode == DreamListViewMode.LISTA,
                                onClick = { onViewModeChange(DreamListViewMode.LISTA) },
                                shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                                icon = {
                                    SegmentedButtonDefaults.Icon(active = uiState.viewMode == DreamListViewMode.LISTA) {
                                        Icon(
                                            imageVector = Icons.Outlined.FormatListBulleted,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                },
                                modifier = Modifier.testTag("mode_list_button")
                            ) {
                                Text("Lista")
                            }
                            SegmentedButton(
                                selected = uiState.viewMode == DreamListViewMode.CALENDARIO,
                                onClick = { onViewModeChange(DreamListViewMode.CALENDARIO) },
                                shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                                icon = {
                                    SegmentedButtonDefaults.Icon(active = uiState.viewMode == DreamListViewMode.CALENDARIO) {
                                        Icon(
                                            imageVector = Icons.Outlined.CalendarMonth,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                },
                                modifier = Modifier.testTag("mode_calendar_button")
                            ) {
                                Text("Calendario")
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = uiState.searchQuery,
                                onValueChange = onSearchQueryChange,
                                placeholder = {
                                    Text(
                                        text = stringResource(R.string.search_hint),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Filled.Search,
                                        contentDescription = "Buscar"
                                    )
                                },
                                trailingIcon = {
                                    if (uiState.searchQuery.isNotEmpty()) {
                                        IconButton(
                                            onClick = { onSearchQueryChange("") },
                                            modifier = Modifier.testTag("clear_search_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.Close,
                                                contentDescription = "Limpiar búsqueda"
                                            )
                                        }
                                    }
                                },
                                singleLine = true,
                                shape = RoundedCornerShape(16.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("search_input")
                            )

                            val activeAdvanced = uiState.filterState.activeAdvancedCount
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = if (activeAdvanced > 0) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainer
                                },
                                border = BorderStroke(
                                    1.dp,
                                    if (activeAdvanced > 0) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.outlineVariant
                                ),
                                modifier = Modifier
                                    .height(56.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .clickable { showFiltersSheet = true }
                                    .testTag("open_filters_button")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.FilterList,
                                        contentDescription = "Filtros avanzados",
                                        tint = if (activeAdvanced > 0) {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        }
                                    )
                                    if (activeAdvanced > 0) {
                                        Text(
                                            text = activeAdvanced.toString(),
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                    }
                                }
                            }
                        }

                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            item(key = "all", contentType = "all_chip") {
                                FilterChip(
                                    selected = uiState.selectedType == null && uiState.selectedCustomType.isNullOrBlank(),
                                    onClick = { onTypeSelected(null) },
                                    label = { Text("Todos") },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                    ),
                                    modifier = Modifier.testTag("filter_all")
                                )
                            }
                            items(
                                items = DreamType.entries,
                                key = { it.name },
                                contentType = { "type_chip" }
                            ) { type ->
                                val visuals = dreamTypeVisuals(type)
                                FilterChip(
                                    selected = uiState.selectedCustomType.isNullOrBlank() && uiState.selectedType == type,
                                    onClick = { onTypeSelected(type) },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = visuals.icon,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    },
                                    label = { Text(type.labelEs) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = visuals.container,
                                        selectedLabelColor = visuals.accent,
                                        selectedLeadingIconColor = visuals.accent
                                    ),
                                    modifier = Modifier.testTag("filter_${type.name.lowercase()}")
                                )
                            }
                            items(
                                items = uiState.availableCustomTypes,
                                key = { "custom_${it.id}" },
                                contentType = { "custom_type_chip" }
                            ) { ct ->
                                val visuals = customDreamTypeVisuals(ct.colorHex)
                                val safeName = ct.name.lowercase().replace(Regex("[^a-z0-9]+"), "_")
                                FilterChip(
                                    selected = uiState.selectedCustomType.equals(ct.name, ignoreCase = true),
                                    onClick = { onCustomTypeSelected(ct.name) },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = visuals.icon,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    },
                                    label = { Text(ct.name) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = visuals.container,
                                        selectedLabelColor = visuals.accent,
                                        selectedLeadingIconColor = visuals.accent
                                    ),
                                    modifier = Modifier.testTag("filter_custom_$safeName")
                                )
                            }
                        }

                        // Active combinable filter chips summary
                        if (uiState.filterState.activeAdvancedCount > 0) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                val f = uiState.filterState
                                if (f.dateFromMillis != null || f.dateToMillis != null) {
                                    val fromLabel = f.dateFromMillis?.let { formatShortDate(it) } ?: "…"
                                    val toLabel = f.dateToMillis?.let { formatShortDate(it) } ?: "…"
                                    InputChip(
                                        selected = true,
                                        onClick = { onDateRangeChange(null, null) },
                                        label = { Text("$fromLabel – $toLabel") },
                                        trailingIcon = {
                                            Icon(
                                                imageVector = Icons.Filled.Close,
                                                contentDescription = "Quitar fechas",
                                                modifier = Modifier.size(14.dp)
                                            )
                                        }
                                    )
                                }
                                f.selectedCustomEmotions.forEach { customEmotion ->
                                    InputChip(
                                        selected = true,
                                        onClick = { onToggleCustomEmotionFilter(customEmotion) },
                                        label = { Text(customEmotion) },
                                        trailingIcon = {
                                            Icon(
                                                imageVector = Icons.Filled.Close,
                                                contentDescription = "Quitar $customEmotion",
                                                modifier = Modifier.size(14.dp)
                                            )
                                        }
                                    )
                                }
                                f.selectedEmotions.forEach { emotion ->
                                    InputChip(
                                        selected = true,
                                        onClick = { onToggleEmotionFilter(emotion) },
                                        label = { Text(emotion.labelEs) },
                                        trailingIcon = {
                                            Icon(
                                                imageVector = Icons.Filled.Close,
                                                contentDescription = "Quitar ${emotion.labelEs}",
                                                modifier = Modifier.size(14.dp)
                                            )
                                        }
                                    )
                                }
                                f.selectedTags.forEach { tag ->
                                    InputChip(
                                        selected = true,
                                        onClick = { onToggleTagFilter(tag) },
                                        label = { Text("#$tag") },
                                        trailingIcon = {
                                            Icon(
                                                imageVector = Icons.Filled.Close,
                                                contentDescription = "Quitar #$tag",
                                                modifier = Modifier.size(14.dp)
                                            )
                                        }
                                    )
                                }
                                f.selectedPeople.forEach { person ->
                                    InputChip(
                                        selected = true,
                                        onClick = { onTogglePersonFilter(person) },
                                        label = { Text(person) },
                                        trailingIcon = {
                                            Icon(
                                                imageVector = Icons.Filled.Close,
                                                contentDescription = "Quitar $person",
                                                modifier = Modifier.size(14.dp)
                                            )
                                        }
                                    )
                                }
                                f.selectedPlaces.forEach { place ->
                                    InputChip(
                                        selected = true,
                                        onClick = { onTogglePlaceFilter(place) },
                                        label = { Text(place) },
                                        trailingIcon = {
                                            Icon(
                                                imageVector = Icons.Filled.Close,
                                                contentDescription = "Quitar $place",
                                                modifier = Modifier.size(14.dp)
                                            )
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                when {
                    uiState.isLoading -> {
                        item(key = "loading", contentType = "loading") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 64.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                    uiState.viewMode == DreamListViewMode.CALENDARIO -> {
                        item(key = "calendar_section", contentType = "calendar") {
                            DreamCalendarSection(
                                selectedYear = uiState.selectedYear,
                                selectedMonth = uiState.selectedMonth,
                                selectedDay = uiState.selectedDay,
                                dreamsByDay = uiState.dreamsByDay,
                                customTypes = uiState.availableCustomTypes,
                                onPreviousMonth = onPreviousMonth,
                                onNextMonth = onNextMonth,
                                onSelectDay = onSelectDay,
                                onCreateDreamForDay = onCreateDreamClick,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                            )
                        }
                        val dayDreams = uiState.dreamsByDay[uiState.selectedDay].orEmpty()
                        items(
                            items = dayDreams,
                            key = { "cal_${it.id}" },
                            contentType = { "dream_card" }
                        ) { dream ->
                            val cardClick = remember(dream.id, onDreamClick) { { onDreamClick(dream.id) } }
                            DreamCard(
                                dream = dream,
                                customTypes = uiState.availableCustomTypes,
                                onClick = cardClick,
                                modifier = Modifier
                                    .animateItem(
                                        fadeInSpec = OniriaMotion.listFadeSpec(reducedMotion),
                                        placementSpec = OniriaMotion.listPlacementSpec(reducedMotion),
                                        fadeOutSpec = OniriaMotion.listFadeSpec(reducedMotion)
                                    )
                                    .padding(horizontal = 16.dp, vertical = 6.dp)
                                    .testTag("calendar_dream_card_${dream.id}")
                            )
                        }
                    }
                    uiState.allDreamsCount == 0 -> {
                        item(key = "empty_journal", contentType = "empty") {
                            EmptyJournalState(
                                onCreateDreamClick = onCreateDreamClick,
                                modifier = Modifier
                                    .animateItem(
                                        fadeInSpec = OniriaMotion.listFadeSpec(reducedMotion),
                                        placementSpec = OniriaMotion.listPlacementSpec(reducedMotion),
                                        fadeOutSpec = OniriaMotion.listFadeSpec(reducedMotion)
                                    )
                                    .padding(horizontal = 24.dp, vertical = 20.dp)
                            )
                        }
                    }
                    uiState.dreams.isEmpty() -> {
                        item(key = "empty_filtered", contentType = "empty") {
                            EmptyFilterState(
                                onClearFilters = onClearFilters,
                                modifier = Modifier
                                    .animateItem(
                                        fadeInSpec = OniriaMotion.listFadeSpec(reducedMotion),
                                        placementSpec = OniriaMotion.listPlacementSpec(reducedMotion),
                                        fadeOutSpec = OniriaMotion.listFadeSpec(reducedMotion)
                                    )
                                    .padding(horizontal = 24.dp, vertical = 32.dp)
                            )
                        }
                    }
                    else -> {
                        items(
                            items = uiState.dreams,
                            key = { it.id },
                            contentType = { "dream_card" }
                        ) { dream ->
                            val cardClick = remember(dream.id, onDreamClick) { { onDreamClick(dream.id) } }
                            DreamCard(
                                dream = dream,
                                customTypes = uiState.availableCustomTypes,
                                onClick = cardClick,
                                modifier = Modifier
                                    .animateItem(
                                        fadeInSpec = OniriaMotion.listFadeSpec(reducedMotion),
                                        placementSpec = OniriaMotion.listPlacementSpec(reducedMotion),
                                        fadeOutSpec = OniriaMotion.listFadeSpec(reducedMotion)
                                    )
                                    .padding(horizontal = 16.dp, vertical = 6.dp)
                                    .testTag("dream_card_${dream.id}")
                            )
                        }
                    }
                }
            }
        }
    }

    if (showFiltersSheet) {
        DreamFiltersBottomSheet(
            filterState = uiState.filterState,
            matchingCount = uiState.dreams.size,
            availableCustomEmotions = uiState.availableCustomEmotions,
            availableTags = uiState.availableTags,
            availablePeople = uiState.availablePeople,
            availablePlaces = uiState.availablePlaces,
            onToggleTag = onToggleTagFilter,
            onToggleEmotion = onToggleEmotionFilter,
            onToggleCustomEmotion = onToggleCustomEmotionFilter,
            onTogglePerson = onTogglePersonFilter,
            onTogglePlace = onTogglePlaceFilter,
            onDateRangeChange = onDateRangeChange,
            onClearAll = onClearFilters,
            onDismiss = { showFiltersSheet = false }
        )
    }
}

@Composable
private fun NocturnalHeaderBanner(
    uiState: DreamListUiState,
    onLucidNightClick: () -> Unit,
    onSoundMonitorClick: () -> Unit,
    onMeditateClick: () -> Unit,
    onStatisticsClick: () -> Unit,
    onSettingsClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp))
    ) {
        Image(
            painter = painterResource(id = R.drawable.img_night_sky_banner),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.matchParentSize()
        )
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            NightVoid.copy(alpha = 0.45f),
                            NightVoid.copy(alpha = 0.85f),
                            NightVoid
                        )
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 20.dp, vertical = 18.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.NightsStay,
                            contentDescription = null,
                            tint = StarlightGold,
                            modifier = Modifier.size(22.dp)
                        )
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.displaySmall,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    }
                    Text(
                        text = "Archivo íntimo de sueños · Offline-first",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.8f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    IconButton(
                        onClick = onSettingsClick,
                        modifier = Modifier.testTag("settings_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Settings,
                            contentDescription = stringResource(R.string.nav_settings),
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (uiState.isMeditationRunning) {
                        MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.9f)
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.82f)
                    },
                    border = BorderStroke(
                        1.dp,
                        if (uiState.isMeditationRunning) {
                            LucidCyan.copy(alpha = 0.75f)
                        } else {
                            MaterialTheme.colorScheme.outlineVariant
                        }
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(16.dp))
                        .clickable(onClick = onMeditateClick)
                        .testTag("meditate_button")
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.SelfImprovement,
                                contentDescription = stringResource(R.string.nav_meditate),
                                tint = if (uiState.isMeditationRunning) LucidCyan else StarlightGold,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = stringResource(R.string.nav_meditate),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = "Respiración y sonidos para dormir",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (uiState.activeLucidAlarmMillis != null) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.9f)
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.82f)
                    },
                    border = BorderStroke(
                        1.dp,
                        if (uiState.activeLucidAlarmMillis != null) {
                            LucidCyan.copy(alpha = 0.7f)
                        } else {
                            MaterialTheme.colorScheme.outlineVariant
                        }
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(16.dp))
                        .clickable(onClick = onLucidNightClick)
                        .testTag("lucid_night_button")
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Bedtime,
                                contentDescription = stringResource(R.string.nav_lucid_night),
                                tint = if (uiState.activeLucidAlarmMillis != null) LucidCyan else MoonLavender,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = stringResource(R.string.nav_lucid_night),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = "Alarmas y retos para sueños lúcidos",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (uiState.isSoundMonitorRunning) {
                        MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.9f)
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.82f)
                    },
                    border = BorderStroke(
                        1.dp,
                        if (uiState.isSoundMonitorRunning) {
                            LucidCyan.copy(alpha = 0.72f)
                        } else {
                            MaterialTheme.colorScheme.outlineVariant
                        }
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(16.dp))
                        .clickable(onClick = onSoundMonitorClick)
                        .testTag("sound_monitor_button")
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.GraphicEq,
                                contentDescription = stringResource(R.string.nav_sound_monitor),
                                tint = LucidCyan,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = stringResource(R.string.nav_sound_monitor),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = "Detecta y clasifica sonidos nocturnos sin conexión",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.82f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(16.dp))
                        .clickable(onClick = onStatisticsClick)
                        .testTag("statistics_button")
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Insights,
                                contentDescription = stringResource(R.string.nav_statistics),
                                tint = StarlightGold,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = stringResource(R.string.nav_statistics),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = "Tipos, emociones, símbolos y evolución",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            val reducedMotion = LocalReducedMotion.current
            AnimatedVisibility(
                visible = uiState.showStatsBanner,
                enter = if (reducedMotion) EnterTransition.None else fadeIn(),
                exit = if (reducedMotion) ExitTransition.None else fadeOut()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min)
                        .padding(top = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    StatMiniPill(
                        value = uiState.allDreamsCount.toString(),
                        label = "Sueños",
                        accent = MoonLavender,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    )
                    StatMiniPill(
                        value = uiState.lucidCount.toString(),
                        label = "Lúcidos",
                        accent = LucidCyan,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    )
                    StatMiniPill(
                        value = uiState.pendingSyncCount.toString(),
                        label = "Pendientes",
                        accent = StarlightGold,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    )
                }
            }
        }
    }
}

@Composable
private fun StatMiniPill(
    value: String,
    label: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.88f),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                color = accent
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DreamCard(
    dream: Dream,
    onClick: () -> Unit,
    customTypes: List<CustomDreamType> = emptyList(),
    modifier: Modifier = Modifier
) {
    val visuals = dreamVisualsFor(dream, customTypes)
    val customHex = if (dream.isCustomType()) {
        customTypes.firstOrNull { it.name.equals(dream.customType.trim(), ignoreCase = true) }?.colorHex
    } else null
    Card(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
        ) {
            Box(
                modifier = Modifier
                    .width(5.dp)
                    .fillMaxHeight()
                    .background(visuals.accent)
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        DreamTypeBadge(
                            type = dream.tipo,
                            customTypeName = dream.customType,
                            customTypeColorHex = customHex
                        )
                        Text(
                            text = formatDreamCardDate(dream.fechaHora),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    SyncStatusBadge(status = dream.syncStatus, compact = true)
                }

                Text(
                    text = dream.titulo.ifBlank { "Sueño sin título" },
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                if (dream.relato.isNotBlank()) {
                    Text(
                        text = dream.relato,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                val allEmotions = dream.allEmotionLabels()
                if (allEmotions.isNotEmpty() || dream.etiquetas.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        allEmotions.take(3).forEach { emotionLabel ->
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                shape = RoundedCornerShape(50)
                            ) {
                                Text(
                                    text = emotionLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                )
                            }
                        }
                        if (allEmotions.size > 3) {
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                shape = RoundedCornerShape(50)
                            ) {
                                Text(
                                    text = "+${allEmotions.size - 3}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                        dream.etiquetas.take(2).forEach { tag ->
                            Text(
                                text = "#$tag",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(vertical = 4.dp, horizontal = 2.dp)
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CompactMetricDots(
                        label = "Int.",
                        value = dream.intensidad,
                        accentColor = StarlightGold
                    )
                    CompactMetricDots(
                        label = "Clar.",
                        value = dream.claridad,
                        accentColor = LucidCyan
                    )
                    CompactMetricDots(
                        label = "Cal.",
                        value = dream.calidadSueno,
                        accentColor = MoonLavender
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyJournalState(
    onCreateDreamClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Image(
            painter = painterResource(id = R.drawable.img_empty_dreams),
            contentDescription = "Ilustración de diario de sueños nocturno",
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(200.dp)
                .clip(RoundedCornerShape(28.dp))
        )
        Text(
            text = stringResource(R.string.empty_title),
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center
        )
        Text(
            text = stringResource(R.string.empty_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(4.dp))
        Button(
            onClick = onCreateDreamClick,
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            ),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.testTag("empty_create_button")
        ) {
            Icon(imageVector = Icons.Filled.Add, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text("Registrar primer sueño")
        }
    }
}

@Composable
private fun EmptyFilterState(
    onClearFilters: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Sin coincidencias",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "Ningún sueño coincide con tu búsqueda o filtros actuales.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            TextButton(
                onClick = onClearFilters,
                modifier = Modifier.testTag("clear_filters_button")
            ) {
                Text("Limpiar filtros")
            }
        }
    }
}
