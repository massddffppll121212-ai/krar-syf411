package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.GradePreferencesRepository
import com.example.data.local.PreferencesLoadState
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface AppLaunchUiState {
    data object Loading : AppLaunchUiState
    data object NeedsGradeSelection : AppLaunchUiState
    data class GradeSelected(val gradeNumber: Int) : AppLaunchUiState
}

class AppLaunchViewModel(
    private val gradePreferencesRepository: GradePreferencesRepository
) : ViewModel() {

    val launchState: StateFlow<AppLaunchUiState> =
        gradePreferencesRepository.preferencesState
            .map { state ->
                when (state) {
                    PreferencesLoadState.Loading -> AppLaunchUiState.Loading
                    is PreferencesLoadState.Ready -> {
                        val grade = state.preferences.selectedGradeNumber
                        if (grade != null) {
                            AppLaunchUiState.GradeSelected(grade)
                        } else {
                            AppLaunchUiState.NeedsGradeSelection
                        }
                    }
                }
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000),
                initialValue = AppLaunchUiState.Loading
            )

    fun selectGrade(gradeNumber: Int, onSaved: (() -> Unit)? = null) {
        viewModelScope.launch {
            gradePreferencesRepository.saveSelectedGrade(gradeNumber)
            onSaved?.invoke()
        }
    }

    companion object {
        fun factory(repository: GradePreferencesRepository): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return AppLaunchViewModel(repository) as T
                }
            }
    }
}
