package com.savila.controlaceite.ui.viajes

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.savila.controlaceite.data.local.entity.EstadoViaje
import com.savila.controlaceite.data.local.entity.ViajeEntity
import com.savila.controlaceite.data.repository.ConfiguracionRepository
import com.savila.controlaceite.data.repository.ViajeRepository
import com.savila.controlaceite.util.LocationTracker
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class ViajeViewModel(
    private val repository: ViajeRepository,
    private val configuracionRepository: ConfiguracionRepository,
    appContext: Context
) : ViewModel() {

    val tracker = LocationTracker(appContext)

    val vehiculoActivoId: StateFlow<Long?> = configuracionRepository.vehiculoActivoId
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val historialViajes: StateFlow<List<ViajeEntity>> = vehiculoActivoId
        .flatMapLatest { id ->
            if (id != null) repository.observarPorVehiculo(id)
            else kotlinx.coroutines.flow.flowOf(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    var viajeActivoId by mutableStateOf<Long?>(null)
        private set

    var mensaje by mutableStateOf<String?>(null)
        private set

    /** RF09: inicia un nuevo recorrido para el vehículo activo. Requiere permiso GPS ya concedido. */
    fun iniciarViaje() {
        val vehiculoId = vehiculoActivoId.value
        if (vehiculoId == null) {
            mensaje = "Selecciona un vehículo activo primero"
            return
        }
        viewModelScope.launch {
            val id = repository.iniciarViaje(vehiculoId)
            viajeActivoId = id
            tracker.iniciar()
        }
    }

    /** RF10: finaliza el recorrido y actualiza el kilometraje del vehículo automáticamente. */
    fun finalizarViaje() {
        val id = viajeActivoId ?: return
        val distanciaKm = tracker.distanciaKmActual()
        tracker.detener()
        viewModelScope.launch {
            repository.finalizarViaje(id, distanciaKm)
            viajeActivoId = null
            mensaje = "Viaje guardado: %.2f km".format(distanciaKm)
        }
    }

    /** RF11: registra un viaje con distancia ingresada a mano (sin usar el GPS). */
    fun registrarViajeManual(km: Double) {
        val vehiculoId = vehiculoActivoId.value
        if (vehiculoId == null) {
            mensaje = "Selecciona un vehículo activo primero"
            return
        }
        if (km <= 0) {
            mensaje = "Ingresa una distancia válida"
            return
        }
        viewModelScope.launch {
            repository.registrarViajeManual(vehiculoId, km)
            mensaje = "Viaje manual guardado: %.2f km".format(km)
        }
    }

    fun limpiarMensaje() {
        mensaje = null
    }

    override fun onCleared() {
        super.onCleared()
        if (tracker.rastreando.value) tracker.detener()
    }
}
