package com.example.ui.meditation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.model.MeditationSoundLibrary
import com.example.domain.model.MeditationSoundSection
import com.example.domain.model.SoundLibraryItem
import com.example.ui.theme.LocalReducedMotion
import com.example.ui.theme.LucidCyan
import com.example.ui.theme.MoonLavender
import com.example.ui.theme.StarlightGold

@Composable
internal fun MeditationSoundsTabContent(
    uiState: MeditationUiState,
    onSearchQueryChange: (String) -> Unit,
    onToggleFavoritesOnly: () -> Unit,
    onToggleSection: (MeditationSoundSection) -> Unit,
    onToggleFavoriteSound: (String) -> Unit,
    onOpenSoundDetail: (SoundLibraryItem) -> Unit,
    onOpenSafetyInfo: () -> Unit,
    modifier: Modifier = Modifier
) {
    val reducedMotion = LocalReducedMotion.current
    val allItems = remember { MeditationSoundLibrary.allItems() }
    val favoriteIds = uiState.config.favoriteSoundIds
    val filteredItems = remember(allItems, uiState.soundSearchQuery, uiState.favoritesOnly, favoriteIds) {
        MeditationSoundLibrary.filterItems(
            items = allItems,
            query = uiState.soundSearchQuery,
            favoritesOnly = uiState.favoritesOnly,
            favoriteIds = favoriteIds
        )
    }
    val hasActiveFilter = uiState.soundSearchQuery.isNotBlank() || uiState.favoritesOnly

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Search bar + Favorites chip + Safety info icon
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            OutlinedTextField(
                value = uiState.soundSearchQuery,
                onValueChange = onSearchQueryChange,
                placeholder = {
                    Text(
                        text = "Buscar sonido o frecuencia",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Outlined.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                },
                trailingIcon = if (uiState.soundSearchQuery.isNotEmpty()) {
                    {
                        IconButton(
                            onClick = { onSearchQueryChange("") },
                            modifier = Modifier.testTag("sound_search_clear_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = "Limpiar búsqueda"
                            )
                        }
                    }
                } else {
                    null
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = LucidCyan,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer
                ),
                modifier = Modifier
                    .weight(1f)
                    .testTag("sound_search_input")
            )

            IconButton(
                onClick = onOpenSafetyInfo,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("sound_safety_info_button")
            ) {
                Icon(
                    imageVector = Icons.Outlined.Info,
                    contentDescription = "Avisos de seguridad y uso de binaurales",
                    tint = StarlightGold
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = uiState.favoritesOnly,
                onClick = onToggleFavoritesOnly,
                leadingIcon = {
                    Icon(
                        imageVector = if (uiState.favoritesOnly) Icons.Filled.Star else Icons.Outlined.StarBorder,
                        contentDescription = null,
                        tint = if (uiState.favoritesOnly) StarlightGold else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                },
                label = {
                    val count = favoriteIds.size
                    Text(
                        text = if (count > 0) "Favoritos ($count)" else "Favoritos",
                        maxLines = 1,
                        softWrap = false
                    )
                },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = StarlightGold.copy(alpha = 0.16f),
                    selectedLabelColor = MaterialTheme.colorScheme.onSurface
                ),
                modifier = Modifier.testTag("sound_favorites_filter_chip")
            )

            Text(
                text = "Toca un sonido para ver su ficha",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }

        if (filteredItems.isEmpty()) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("sound_empty_filter_state")
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = if (uiState.favoritesOnly) {
                            "Aún no tienes sonidos favoritos"
                        } else {
                            "Sin resultados para \"${uiState.soundSearchQuery}\""
                        },
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (uiState.favoritesOnly) {
                            "Pulsa la estrella junto a cualquier sonido para guardarlo aquí."
                        } else {
                            "Prueba con otra palabra como lluvia, cuenco, 432 o theta."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            MeditationSoundSection.entries.forEach { section ->
                val sectionItems = filteredItems.filter { it.section == section }
                if (sectionItems.isEmpty() && hasActiveFilter) return@forEach

                val isExpanded = hasActiveFilter || section in uiState.expandedSections
                CollapsibleSoundSectionCard(
                    section = section,
                    items = sectionItems,
                    expanded = isExpanded,
                    activeAmbient = uiState.activeSoundscape,
                    activeFrequency = uiState.activeThirdEyeFrequency,
                    favoriteIds = favoriteIds,
                    reducedMotion = reducedMotion,
                    onToggleExpand = { onToggleSection(section) },
                    onToggleFavorite = onToggleFavoriteSound,
                    onOpenDetail = onOpenSoundDetail
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))
    }
}

@Composable
private fun CollapsibleSoundSectionCard(
    section: MeditationSoundSection,
    items: List<SoundLibraryItem>,
    expanded: Boolean,
    activeAmbient: com.example.domain.model.AmbientSoundscape,
    activeFrequency: com.example.domain.model.ThirdEyeFrequency,
    favoriteIds: Set<String>,
    reducedMotion: Boolean,
    onToggleExpand: () -> Unit,
    onToggleFavorite: (String) -> Unit,
    onOpenDetail: (SoundLibraryItem) -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("sound_category_${section.name.lowercase()}"),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(
            width = 1.dp,
            color = if (expanded) MoonLavender.copy(alpha = 0.45f) else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggleExpand)
                    .padding(horizontal = 16.dp, vertical = 14.dp)
                    .testTag("sound_category_header_${section.name.lowercase()}"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = section.labelEs,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            shape = RoundedCornerShape(999.dp)
                        ) {
                            Text(
                                text = "${items.size}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Text(
                        text = section.subtitleEs,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Icon(
                    imageVector = if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                    contentDescription = if (expanded) "Contraer ${section.labelEs}" else "Expandir ${section.labelEs}",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (reducedMotion) {
                if (expanded) {
                    SectionSoundList(
                        items = items,
                        activeAmbient = activeAmbient,
                        activeFrequency = activeFrequency,
                        favoriteIds = favoriteIds,
                        onToggleFavorite = onToggleFavorite,
                        onOpenDetail = onOpenDetail
                    )
                }
            } else {
                AnimatedVisibility(
                    visible = expanded,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                    SectionSoundList(
                        items = items,
                        activeAmbient = activeAmbient,
                        activeFrequency = activeFrequency,
                        favoriteIds = favoriteIds,
                        onToggleFavorite = onToggleFavorite,
                        onOpenDetail = onOpenDetail
                    )
                }
            }
        }
    }
}

@Composable
private fun SectionSoundList(
    items: List<SoundLibraryItem>,
    activeAmbient: com.example.domain.model.AmbientSoundscape,
    activeFrequency: com.example.domain.model.ThirdEyeFrequency,
    favoriteIds: Set<String>,
    onToggleFavorite: (String) -> Unit,
    onOpenDetail: (SoundLibraryItem) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
        items.forEachIndexed { idx, item ->
            val isActive = (item.ambient != null && item.ambient == activeAmbient) ||
                (item.frequency != null && item.frequency == activeFrequency)
            val isFavorite = item.id in favoriteIds

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpenDetail(item) }
                    .padding(start = 16.dp, end = 6.dp, top = 8.dp, bottom = 8.dp)
                    .testTag("sound_item_${item.id}"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (isActive) {
                    Icon(
                        imageVector = Icons.Outlined.GraphicEq,
                        contentDescription = "Seleccionado",
                        tint = LucidCyan,
                        modifier = Modifier.size(18.dp)
                    )
                } else if (item.isBinaural) {
                    Icon(
                        imageVector = Icons.Outlined.Headphones,
                        contentDescription = "Requiere audífonos",
                        tint = StarlightGold,
                        modifier = Modifier.size(18.dp)
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (isActive) LucidCyan else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = item.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                IconButton(
                    onClick = { onToggleFavorite(item.id) },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("sound_star_${item.id}")
                ) {
                    Icon(
                        imageVector = if (isFavorite) Icons.Filled.Star else Icons.Outlined.StarBorder,
                        contentDescription = if (isFavorite) "Quitar ${item.title} de favoritos" else "Marcar ${item.title} como favorito",
                        tint = if (isFavorite) StarlightGold else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            if (idx < items.lastIndex) {
                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                )
            }
        }
    }
}
