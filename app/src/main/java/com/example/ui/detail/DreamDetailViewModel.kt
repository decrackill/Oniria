package com.example.ui.detail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.repository.DreamRepository
import com.example.domain.model.CustomDreamType
import com.example.domain.model.Dream
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface DreamDetailUiState {
    data object Loading : DreamDetailUiState
    data object NotFound : DreamDetailUiState
    data class Content(
        val dream: Dream,
        val customTypes: List<CustomDreamType> = emptyList()
    ) : DreamDetailUiState
}

class DreamDetailViewModel(
    private val dreamId: String,
    private val dreamRepository: DreamRepository
) : ViewModel() {

    val uiState: StateFlow<DreamDetailUiState> = combine(
        dreamRepository.observeDreamById(dreamId),
        dreamRepository.observeCustomDreamTypes()
    ) { dream, customTypes ->
        if (dream == null || dream.deleted) {
            DreamDetailUiState.NotFound
        } else {
            DreamDetailUiState.Content(dream = dream, customTypes = customTypes)
        }
    }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = DreamDetailUiState.Loading
        )

    fun softDelete(onDeleted: () -> Unit) {
        viewModelScope.launch {
            dreamRepository.softDeleteDream(dreamId)
            onDeleted()
        }
    }

    companion object {
        fun factory(
            dreamId: String,
            dreamRepository: DreamRepository
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return DreamDetailViewModel(dreamId, dreamRepository) as T
            }
        }
    }
}
