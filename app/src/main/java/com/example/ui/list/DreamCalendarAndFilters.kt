package com.example.ui.list

import androidx.compose.animation.AnimatedContent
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
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Label
import androidx.compose.material.icons.outlined.Mood
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.domain.model.Dream
import com.example.domain.model.CustomDreamType
import com.example.domain.model.DreamEmotion
import com.example.domain.model.EmotionFamily
import com.example.ui.components.dreamVisualsFor
import com.example.ui.theme.LocalReducedMotion
import com.example.ui.theme.StarlightGold
import com.example.ui.util.DayKey
import com.example.ui.util.dayKeyFromMillis
import com.example.ui.util.formatDayKeyEs
import com.example.ui.util.formatMonthYearEs
import com.example.ui.util.formatShortDate
import java.util.Calendar
import java.util.TimeZone

@Composable
fun DreamCalendarSection(
    selectedYear: Int,
    selectedMonth: Int,
    selectedDay: DayKey,
    dreamsByDay: Map<DayKey, List<Dream>>,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onSelectDay: (DayKey) -> Unit,
    onCreateDreamForDay: () -> Unit,
    modifier: Modifier = Modifier,
    customTypes: List<CustomDreamType> = emptyList()
) {
    val reducedMotion = LocalReducedMotion.current
    val today = remember { dayKeyFromMillis(System.currentTimeMillis()) }
    val selectedDayDreams = dreamsByDay[selectedDay].orEmpty()

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Explora tus sueños por día y revisa tu constancia mensual.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.testTag("calendar_screen_subtitle")
        )
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onPreviousMonth,
                        modifier = Modifier.testTag("calendar_prev_month")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                            contentDescription = "Mes anterior"
                        )
                    }
                    Text(
                        text = formatMonthYearEs(selectedYear, selectedMonth),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    IconButton(
                        onClick = onNextMonth,
                        modifier = Modifier.testTag("calendar_next_month")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = "Mes siguiente"
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Weekday headers (Monday first)
                Row(modifier = Modifier.fillMaxWidth()) {
                    listOf("L", "M", "X", "J", "V", "S", "D").forEach { dayName ->
                        Text(
                            text = dayName,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                AnimatedContent(
                    targetState = selectedYear * 12 + selectedMonth,
                    transitionSpec = {
                        if (reducedMotion) {
                            EnterTransition.None togetherWith ExitTransition.None
                        } else if (targetState >= initialState) {
                            (fadeIn(tween(220, easing = FastOutSlowInEasing)) +
                                slideInHorizontally(tween(240, easing = FastOutSlowInEasing)) { it / 8 })
                                .togetherWith(
                                    fadeOut(tween(150)) +
                                        slideOutHorizontally(tween(200, easing = FastOutSlowInEasing)) { -it / 8 }
                                )
                        } else {
                            (fadeIn(tween(220, easing = FastOutSlowInEasing)) +
                                slideInHorizontally(tween(240, easing = FastOutSlowInEasing)) { -it / 8 })
                                .togetherWith(
                                    fadeOut(tween(150)) +
                                        slideOutHorizontally(tween(200, easing = FastOutSlowInEasing)) { it / 8 }
                                )
                        }
                    },
                    label = "calendar_month_transition"
                ) { packedMonth ->
                    val displayYear = packedMonth / 12
                    val displayMonth = packedMonth % 12
                    val displayCells = remember(displayYear, displayMonth) {
                        buildMonthGridCells(displayYear, displayMonth)
                    }
                    Column {
                        displayCells.chunked(7).forEach { week ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                week.forEach { cellDay ->
                                    if (cellDay == null) {
                                        Spacer(
                                            modifier = Modifier
                                                .weight(1f)
                                                .aspectRatio(1f)
                                        )
                                    } else {
                                        val dayKey = DayKey(displayYear, displayMonth, cellDay)
                                        val dayDreams = dreamsByDay[dayKey].orEmpty()
                                        val isSelected = dayKey == selectedDay
                                        val isToday = dayKey == today
                                        val hasDreams = dayDreams.isNotEmpty()

                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .aspectRatio(1f)
                                                .padding(vertical = 2.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(
                                                    when {
                                                        isSelected -> MaterialTheme.colorScheme.primaryContainer
                                                        hasDreams -> MaterialTheme.colorScheme.surfaceContainerHigh
                                                        else -> MaterialTheme.colorScheme.surfaceContainer
                                                    }
                                                )
                                                .then(
                                                    when {
                                                        isSelected -> Modifier.border(
                                                            1.5.dp,
                                                            MaterialTheme.colorScheme.primary,
                                                            RoundedCornerShape(12.dp)
                                                        )
                                                        isToday -> Modifier.border(
                                                            1.dp,
                                                            StarlightGold.copy(alpha = 0.7f),
                                                            RoundedCornerShape(12.dp)
                                                        )
                                                        else -> Modifier
                                                    }
                                                )
                                                .clickable { onSelectDay(dayKey) }
                                                .testTag("calendar_day_$cellDay"),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Column(
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.Center
                                            ) {
                                                Text(
                                                    text = cellDay.toString(),
                                                    style = MaterialTheme.typography.bodySmall.copy(
                                                        fontWeight = if (hasDreams || isSelected) FontWeight.Bold else FontWeight.Normal
                                                    ),
                                                    color = when {
                                                        isSelected -> MaterialTheme.colorScheme.onPrimaryContainer
                                                        hasDreams -> MaterialTheme.colorScheme.onSurface
                                                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                                                    }
                                                )
                                                if (hasDreams) {
                                                    Spacer(modifier = Modifier.height(3.dp))
                                                    Row(
                                                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        dayDreams.take(3).forEach { dream ->
                                                            Box(
                                                                modifier = Modifier
                                                                    .size(5.dp)
                                                                    .clip(CircleShape)
                                                                    .background(dreamVisualsFor(dream, customTypes).accent)
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Selected day header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = formatDayKeyEs(selectedDay),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = when (selectedDayDreams.size) {
                        0 -> "Sin sueños registrados este día"
                        1 -> "1 sueño registrado"
                        else -> "${selectedDayDreams.size} sueños registrados"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (selectedDayDreams.isEmpty()) {
                TextButton(
                    onClick = onCreateDreamForDay,
                    modifier = Modifier.testTag("calendar_add_dream_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Registrar")
                }
            }
        }
    }
}

private fun buildMonthGridCells(year: Int, month: Int): List<Int?> {
    val cal = Calendar.getInstance().apply {
        clear()
        set(year, month, 1)
    }
    val daysInMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
    val firstDayOfWeek = cal.get(Calendar.DAY_OF_WEEK)
    // Convert Sunday=1..Saturday=7 to Monday=0..Sunday=6
    val leadingBlanks = (firstDayOfWeek + 5) % 7
    return buildList {
        repeat(leadingBlanks) { add(null) }
        for (day in 1..daysInMonth) {
            add(day)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DreamFiltersBottomSheet(
    filterState: DreamFilterState,
    matchingCount: Int,
    availableCustomEmotions: List<String> = emptyList(),
    availableTags: List<String>,
    availablePeople: List<String>,
    availablePlaces: List<String>,
    onToggleTag: (String) -> Unit,
    onToggleEmotion: (DreamEmotion) -> Unit,
    onToggleCustomEmotion: (String) -> Unit = {},
    onTogglePerson: (String) -> Unit,
    onTogglePlace: (String) -> Unit,
    onDateRangeChange: (Long?, Long?) -> Unit,
    onClearAll: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var pickingFromDate by remember { mutableStateOf(false) }
    var pickingToDate by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Filtros combinables",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                TextButton(
                    onClick = onClearAll,
                    enabled = filterState.hasAnyFilter,
                    modifier = Modifier.testTag("sheet_clear_filters")
                ) {
                    Text("Limpiar todo")
                }
            }

            Text(
                text = "Combina fechas, emociones, etiquetas, personas y lugares al mismo tiempo.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(12.dp))

            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Rango de fechas
                FilterGroupHeader(
                    icon = Icons.Outlined.CalendarToday,
                    title = "Rango de fechas"
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    DateFilterButton(
                        label = "Desde",
                        value = filterState.dateFromMillis?.let { formatShortDate(it) } ?: "Cualquiera",
                        onClick = { pickingFromDate = true },
                        onClear = if (filterState.dateFromMillis != null) {
                            { onDateRangeChange(null, filterState.dateToMillis) }
                        } else null,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("filter_date_from")
                    )
                    DateFilterButton(
                        label = "Hasta",
                        value = filterState.dateToMillis?.let { formatShortDate(it) } ?: "Cualquiera",
                        onClick = { pickingToDate = true },
                        onClear = if (filterState.dateToMillis != null) {
                            { onDateRangeChange(filterState.dateFromMillis, null) }
                        } else null,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("filter_date_to")
                    )
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AssistChip(
                        onClick = {
                            val now = System.currentTimeMillis()
                            onDateRangeChange(now, now)
                        },
                        label = { Text("Hoy") }
                    )
                    AssistChip(
                        onClick = {
                            val now = System.currentTimeMillis()
                            val weekAgo = Calendar.getInstance().apply {
                                timeInMillis = now
                                add(Calendar.DAY_OF_YEAR, -6)
                            }.timeInMillis
                            onDateRangeChange(weekAgo, now)
                        },
                        label = { Text("Últimos 7 días") }
                    )
                    AssistChip(
                        onClick = {
                            val now = System.currentTimeMillis()
                            val monthStart = Calendar.getInstance().apply {
                                timeInMillis = now
                                set(Calendar.DAY_OF_MONTH, 1)
                            }.timeInMillis
                            onDateRangeChange(monthStart, now)
                        },
                        label = { Text("Este mes") }
                    )
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                // Emociones (propias primero + familias)
                FilterGroupHeader(
                    icon = Icons.Outlined.Mood,
                    title = "Emociones"
                )
                if (availableCustomEmotions.isNotEmpty()) {
                    Text(
                        text = "Tus emociones",
                        style = MaterialTheme.typography.labelMedium,
                        color = StarlightGold
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        availableCustomEmotions.forEach { customName ->
                            val selected = filterState.selectedCustomEmotions.any {
                                it.equals(customName, ignoreCase = true)
                            }
                            val safeName = customName.lowercase().replace(Regex("[^a-z0-9]+"), "_")
                            FilterChip(
                                selected = selected,
                                onClick = { onToggleCustomEmotion(customName) },
                                label = { Text(customName) },
                                leadingIcon = if (selected) {
                                    {
                                        Icon(
                                            imageVector = Icons.Filled.Check,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                } else null,
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = StarlightGold.copy(alpha = 0.22f),
                                    selectedLabelColor = MaterialTheme.colorScheme.onSurface
                                ),
                                modifier = Modifier.testTag("filter_custom_emotion_$safeName")
                            )
                        }
                    }
                }
                EmotionFamily.entries.forEach { family ->
                    Text(
                        text = family.labelEs,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        DreamEmotion.selectableByFamily(family).forEach { emotion ->
                            val selected = emotion in filterState.selectedEmotions
                            FilterChip(
                                selected = selected,
                                onClick = { onToggleEmotion(emotion) },
                                label = { Text(emotion.labelEs) },
                                leadingIcon = if (selected) {
                                    {
                                        Icon(
                                            imageVector = Icons.Filled.Check,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                } else null,
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                ),
                                modifier = Modifier.testTag("filter_emotion_${emotion.name.lowercase()}")
                            )
                        }
                    }
                }

                // Etiquetas
                if (availableTags.isNotEmpty()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    FilterGroupHeader(
                        icon = Icons.Outlined.Label,
                        title = "Etiquetas"
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        availableTags.forEach { tag ->
                            val selected = tag in filterState.selectedTags
                            FilterChip(
                                selected = selected,
                                onClick = { onToggleTag(tag) },
                                label = { Text("#$tag") },
                                modifier = Modifier.testTag("filter_tag_${tag.lowercase()}")
                            )
                        }
                    }
                }

                // Personas
                if (availablePeople.isNotEmpty()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    FilterGroupHeader(
                        icon = Icons.Outlined.Person,
                        title = "Personas"
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        availablePeople.forEach { person ->
                            val selected = person in filterState.selectedPeople
                            FilterChip(
                                selected = selected,
                                onClick = { onTogglePerson(person) },
                                label = { Text(person) },
                                modifier = Modifier.testTag("filter_person_${person.lowercase()}")
                            )
                        }
                    }
                }

                // Lugares
                if (availablePlaces.isNotEmpty()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    FilterGroupHeader(
                        icon = Icons.Outlined.Place,
                        title = "Lugares"
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        availablePlaces.forEach { place ->
                            val selected = place in filterState.selectedPlaces
                            FilterChip(
                                selected = selected,
                                onClick = { onTogglePlace(place) },
                                label = { Text(place) },
                                modifier = Modifier.testTag("filter_place_${place.lowercase()}")
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("apply_filters_button")
            ) {
                Text("Mostrar $matchingCount sueños")
            }
        }
    }

    if (pickingFromDate || pickingToDate) {
        val currentMillis = if (pickingFromDate) {
            filterState.dateFromMillis ?: System.currentTimeMillis()
        } else {
            filterState.dateToMillis ?: System.currentTimeMillis()
        }
        val initialUtc = remember(currentMillis) {
            val local = Calendar.getInstance().apply { timeInMillis = currentMillis }
            Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
                clear()
                set(
                    local.get(Calendar.YEAR),
                    local.get(Calendar.MONTH),
                    local.get(Calendar.DAY_OF_MONTH)
                )
            }.timeInMillis
        }
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = initialUtc)

        DatePickerDialog(
            onDismissRequest = {
                pickingFromDate = false
                pickingToDate = false
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let { selectedUtc ->
                            val utcCal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
                                timeInMillis = selectedUtc
                            }
                            val localMillis = Calendar.getInstance().apply {
                                clear()
                                set(
                                    utcCal.get(Calendar.YEAR),
                                    utcCal.get(Calendar.MONTH),
                                    utcCal.get(Calendar.DAY_OF_MONTH)
                                )
                            }.timeInMillis
                            if (pickingFromDate) {
                                onDateRangeChange(localMillis, filterState.dateToMillis)
                            } else {
                                onDateRangeChange(filterState.dateFromMillis, localMillis)
                            }
                        }
                        pickingFromDate = false
                        pickingToDate = false
                    }
                ) {
                    Text("Aceptar")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        pickingFromDate = false
                        pickingToDate = false
                    }
                ) {
                    Text("Cancelar")
                }
            }
        ) {
            DatePicker(state = pickerState)
        }
    }
}

@Composable
private fun FilterGroupHeader(
    icon: ImageVector,
    title: String
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp)
        )
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun DateFilterButton(
    label: String,
    value: String,
    onClick: () -> Unit,
    onClear: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = value,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            if (onClear != null) {
                IconButton(
                    onClick = onClear,
                    modifier = Modifier.size(28.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "Quitar fecha $label",
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}
