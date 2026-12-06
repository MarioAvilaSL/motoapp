package com.savila.controlaceite.ui.dashboard

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.savila.controlaceite.data.local.entity.AceiteEntity
import com.savila.controlaceite.data.repository.AceiteRepository
import com.savila.controlaceite.data.repository.ConfiguracionRepository
import com.savila.controlaceite.data.repository.MantenimientoRepository
import com.savila.controlaceite.data.repository.VehiculoRepository
import com.savila.controlaceite.util.AlertaHelper
import com.savila.controlaceite.util.EstadoAlerta
import com.savila.controlaceite.util.NotificationHelper
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

// RF04: estado completo que necesita el dashboard principal
data class DashboardUiState(
    val hayVehiculo: Boolean = false,
    val nombreVehiculo: String = "",
    val kilometrajeActual: Double = 0.0,
    val hayMantenimientoRegistrado: Boolean = false,
    val kmRestantes: Double = 0.0,
    val fechaUltimoCambio: Long? = null,
    val tipoAceiteUtilizado: String? = null,
    val proximoCambioEstimado: Double = 0.0,
    val estado: EstadoAlerta = EstadoAlerta.OK
)

class DashboardViewModel(
    vehiculoRepository: VehiculoRepository,
    mantenimientoRepository: MantenimientoRepository,
    aceiteRepository: AceiteRepository,
    configuracionRepository: ConfiguracionRepository,
    private val appContext: Context
) : ViewModel() {

    @OptIn(ExperimentalCoroutinesApi::class)
    val estado: StateFlow<DashboardUiState> = configuracionRepository.vehiculoActivoId
        .flatMapLatest { vehiculoId ->
            if (vehiculoId == null) {
                flowOf(DashboardUiState(hayVehiculo = false))
            } else {
                combine(
                    vehiculoRepository.observarPorId(vehiculoId),
                    mantenimientoRepository.observarUltimo(vehiculoId),
                    aceiteRepository.observarTodos(),
                    configuracionRepository.kmAvisoRecordatorio
                ) { vehiculo, ultimoMantenimiento, aceites, kmAviso ->
                    if (vehiculo == null) {
                        DashboardUiState(hayVehiculo = false)
                    } else if (ultimoMantenimiento == null) {
                        DashboardUiState(
                            hayVehiculo = true,
                            nombreVehiculo = vehiculo.nombre,
                            kilometrajeActual = vehiculo.kilometrajeActual,
                            hayMantenimientoRegistrado = false
                        )
                    } else {
                        // RF12/RF13: cálculo automático de km restantes y estado de alerta
                        val calculo = AlertaHelper.calcular(
                            kilometrajeActual = vehiculo.kilometrajeActual,
                            proximoCambioKm = ultimoMantenimiento.proximoCambioKm,
                            umbralAvisoKm = kmAviso
                        )
                        val aceite: AceiteEntity? = aceites.firstOrNull { it.id == ultimoMantenimiento.aceiteId }

                        DashboardUiState(
                            hayVehiculo = true,
                            nombreVehiculo = vehiculo.nombre,
                            kilometrajeActual = vehiculo.kilometrajeActual,
                            hayMantenimientoRegistrado = true,
                            kmRestantes = calculo.kmRestantes,
                            fechaUltimoCambio = ultimoMantenimiento.fecha,
                            tipoAceiteUtilizado = aceite?.let { "${it.marca} ${it.viscosidad}" },
                            proximoCambioEstimado = ultimoMantenimiento.proximoCambioKm,
                            estado = calculo.estado
                        )
                    }
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), DashboardUiState())

    init {
        // RF13: dispara la notificación cuando el estado indique que hay que avisar
        viewModelScope.launch {
            estado.collectLatest { ui ->
                if (ui.hayMantenimientoRegistrado && ui.estado != EstadoAlerta.OK) {
                    NotificationHelper.notificarAlerta(appContext, ui.nombreVehiculo, ui.estado, ui.kmRestantes)
                }
            }
        }
    }
}
