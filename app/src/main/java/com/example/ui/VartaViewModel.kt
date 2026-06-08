package com.example.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.VartaRepository
import com.example.data.Region
import com.example.data.AirTarget
import com.example.data.DefenseStats
import com.example.data.VartaAlertNotification
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class VartaViewModel(private val repository: VartaRepository) : ViewModel() {

    val regions: StateFlow<List<Region>> = repository.regionsFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val targets: StateFlow<List<AirTarget>> = repository.targetsFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val defenseStats: StateFlow<DefenseStats> = repository.defenseStats
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = DefenseStats()
        )

    val currentScenario: StateFlow<String> = repository.currentScenarioName
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = "Все спокійно"
        )

    // Collect alerts notification event stream
    val notificationEvents = repository.notificationsFlow

    val realApiStatus: StateFlow<String?> = repository.realApiStatus

    fun getAlertsToken(): String = repository.getAlertsToken()
    fun saveAlertsToken(token: String) = repository.setAlertsToken(token)
    fun isUsingRealApi(): Boolean = repository.isUsingRealApi()
    fun setUseRealApi(use: Boolean) = repository.setUseRealApi(use)

    fun toggleNotificationPreference(regionId: String) {
        viewModelScope.launch {
            repository.toggleNotification(regionId)
        }
    }

    fun triggerScenario(scenarioId: String) {
        repository.setScenario(scenarioId)
    }

    fun tapRegionAlert(regionId: String) {
        repository.manualToggleAlert(regionId)
    }

    class Factory(private val repository: VartaRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            if (modelClass.isAssignableFrom(VartaViewModel::class.java)) {
                return VartaViewModel(repository) as T
            }
            throw IllegalArgumentException("Unknown ViewModel class")
        }
    }
}
