package com.savila.controlaceite.ui.configuracion

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.savila.controlaceite.data.repository.ConfiguracionRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class ConfiguracionViewModel(private val repository: ConfiguracionRepository) : ViewModel() {

    val kmEntreCambios: StateFlow<Double> = repository.kmEntreCambios
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 5000.0)

    val kmAvisoRecordatorio: StateFlow<Double> = repository.kmAvisoRecordatorio
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 500.0)

    fun actualizarKmEntreCambios(valor: Double) {
        viewModelScope.launch { repository.setKmEntreCambios(valor) }
    }

    fun actualizarKmAvisoRecordatorio(valor: Double) {
        viewModelScope.launch { repository.setKmAvisoRecordatorio(valor) }
    }
}
