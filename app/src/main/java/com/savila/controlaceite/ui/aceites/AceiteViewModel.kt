package com.savila.controlaceite.ui.aceites

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.savila.controlaceite.data.local.entity.AceiteEntity
import com.savila.controlaceite.data.local.entity.TipoAceite
import com.savila.controlaceite.data.repository.AceiteRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class AceiteFormState(
    val id: Long? = null,
    val tipo: TipoAceite = TipoAceite.SINTETICO,
    val marca: String = "",
    val viscosidad: String = "",
    val error: String? = null
)

class AceiteViewModel(private val repository: AceiteRepository) : ViewModel() {

    val aceites: StateFlow<List<AceiteEntity>> = repository.observarTodos()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    var formState by mutableStateOf(AceiteFormState())
        private set

    fun limpiarFormulario() {
        formState = AceiteFormState()
    }

    fun cargarParaEditar(aceite: AceiteEntity) {
        formState = AceiteFormState(
            id = aceite.id,
            tipo = aceite.tipo,
            marca = aceite.marca,
            viscosidad = aceite.viscosidad
        )
    }

    fun actualizarCampo(actualizar: (AceiteFormState) -> AceiteFormState) {
        formState = actualizar(formState).copy(error = null)
    }

    fun guardar(alTerminar: () -> Unit) {
        val estado = formState
        if (estado.marca.isBlank() || estado.viscosidad.isBlank()) {
            formState = estado.copy(error = "Marca y viscosidad son obligatorias")
            return
        }
        viewModelScope.launch {
            if (estado.id == null) {
                repository.registrar(
                    AceiteEntity(tipo = estado.tipo, marca = estado.marca, viscosidad = estado.viscosidad)
                )
            } else {
                repository.actualizar(
                    AceiteEntity(
                        id = estado.id,
                        tipo = estado.tipo,
                        marca = estado.marca,
                        viscosidad = estado.viscosidad
                    )
                )
            }
            limpiarFormulario()
            alTerminar()
        }
    }

    fun eliminar(aceite: AceiteEntity) {
        viewModelScope.launch { repository.eliminar(aceite) }
    }
}
