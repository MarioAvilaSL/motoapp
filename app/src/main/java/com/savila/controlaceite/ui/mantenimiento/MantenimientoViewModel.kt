package com.savila.controlaceite.ui.mantenimiento

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.savila.controlaceite.data.local.entity.AceiteEntity
import com.savila.controlaceite.data.local.entity.MantenimientoEntity
import com.savila.controlaceite.data.repository.AceiteRepository
import com.savila.controlaceite.data.repository.ConfiguracionRepository
import com.savila.controlaceite.data.repository.MantenimientoRepository
import com.savila.controlaceite.data.repository.VehiculoRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class MantenimientoFormState(
    val fecha: Long = System.currentTimeMillis(),
    val kilometraje: String = "",
    val aceiteId: Long? = null,
    val cantidadUtilizada: String = "",
    val filtroCambiado: Boolean = false,
    val observaciones: String = "",
    val proximoCambioKm: String = "",
    val error: String? = null
)

class MantenimientoViewModel(
    private val repository: MantenimientoRepository,
    private val vehiculoRepository: VehiculoRepository,
    aceiteRepository: AceiteRepository,
    configuracionRepository: ConfiguracionRepository
) : ViewModel() {

    val vehiculoActivoId: StateFlow<Long?> = configuracionRepository.vehiculoActivoId
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    @OptIn(ExperimentalCoroutinesApi::class)
    val kilometrajeActualVehiculo: StateFlow<Double> = vehiculoActivoId
        .flatMapLatest { id ->
            if (id != null) vehiculoRepository.observarPorId(id) else flowOf(null)
        }
        .map { it?.kilometrajeActual ?: 0.0 }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0.0)

    @OptIn(ExperimentalCoroutinesApi::class)
    val historial: StateFlow<List<MantenimientoEntity>> = vehiculoActivoId
        .flatMapLatest { id -> if (id != null) repository.observarPorVehiculo(id) else flowOf(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val aceites: StateFlow<List<AceiteEntity>> = aceiteRepository.observarTodos()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // RF16: km por defecto entre cambios, usado para pre-rellenar el próximo cambio
    val kmEntreCambiosDefecto: StateFlow<Double> = configuracionRepository.kmEntreCambios
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 5000.0)

    var formState by mutableStateOf(MantenimientoFormState())
        private set

    var mensaje by mutableStateOf<String?>(null)
        private set

    fun limpiarFormulario(kilometrajeSugerido: Double, proximoSugerido: Double) {
        formState = MantenimientoFormState(
            kilometraje = if (kilometrajeSugerido > 0) kilometrajeSugerido.toString() else "",
            proximoCambioKm = if (proximoSugerido > 0) proximoSugerido.toString() else ""
        )
    }

    fun actualizarCampo(actualizar: (MantenimientoFormState) -> MantenimientoFormState) {
        formState = actualizar(formState).copy(error = null)
    }

    /** RF06: registra un nuevo cambio de aceite, validando contra RNF11. */
    fun registrar(onGuardado: () -> Unit) {
        val vehiculoId = vehiculoActivoId.value
        if (vehiculoId == null) {
            mensaje = "Selecciona un vehículo activo primero"
            return
        }
        val estado = formState
        val km = estado.kilometraje.toDoubleOrNull()
        val cantidad = estado.cantidadUtilizada.toDoubleOrNull()
        val proximo = estado.proximoCambioKm.toDoubleOrNull()

        if (km == null || km < 0) {
            formState = estado.copy(error = "Kilometraje inválido")
            return
        }
        if (cantidad == null || cantidad <= 0) {
            formState = estado.copy(error = "Cantidad de aceite inválida")
            return
        }
        if (proximo == null || proximo <= km) {
            formState = estado.copy(error = "El próximo cambio debe ser mayor al kilometraje actual")
            return
        }

        viewModelScope.launch {
            val vehiculo = vehiculoRepository.obtenerPorId(vehiculoId)
            // RNF11: el kilometraje nunca debe ser inferior al ya registrado
            if (vehiculo != null && km < vehiculo.kilometrajeActual) {
                formState = estado.copy(
                    error = "El kilometraje no puede ser menor al actual (${"%.1f".format(vehiculo.kilometrajeActual)} km)"
                )
                return@launch
            }

            repository.registrar(
                MantenimientoEntity(
                    vehiculoId = vehiculoId,
                    fecha = estado.fecha,
                    kilometraje = km,
                    aceiteId = estado.aceiteId,
                    cantidadUtilizada = cantidad,
                    filtroCambiado = estado.filtroCambiado,
                    observaciones = estado.observaciones.ifBlank { null },
                    proximoCambioKm = proximo
                )
            )
            mensaje = "Mantenimiento registrado correctamente"
            onGuardado()
        }
    }

    fun eliminar(mantenimiento: MantenimientoEntity) {
        viewModelScope.launch { repository.eliminar(mantenimiento) }
    }

    fun limpiarMensaje() {
        mensaje = null
    }
}
