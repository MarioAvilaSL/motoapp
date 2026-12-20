package com.savila.motoapp.ui.dashboard

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.savila.motoapp.data.repository.ConfiguracionRepository
import com.savila.motoapp.data.repository.MantenimientoRepository
import com.savila.motoapp.data.repository.VehiculoRepository
import com.savila.motoapp.data.sync.EstadoPlan
import com.savila.motoapp.data.sync.EstadosMantenimiento
import com.savila.motoapp.data.sync.PlanConEstado
import com.savila.motoapp.di.AppContainer
import com.savila.motoapp.util.AvisosMantenimiento
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate

data class DashboardUiState(
    val hayVehiculo: Boolean = false,
    val nombreVehiculo: String = "",
    val kilometrajeActual: Double = 0.0,
    val cantidadPlanes: Int = 0,
    val vencidos: Int = 0,
    val proximos: Int = 0,
    /** El plan más urgente (lo vencido primero, luego lo próximo, luego el más cercano a vencer). */
    val destacado: PlanConEstado? = null,
    /** Fecha (`AAAA-MM-DD`) del último mantenimiento registrado. */
    val ultimoMantenimiento: String? = null
)

class DashboardViewModel(
    vehiculoRepository: VehiculoRepository,
    mantenimientoRepository: MantenimientoRepository,
    configuracionRepository: ConfiguracionRepository,
    private val appContext: Context,
    private val container: AppContainer
) : ViewModel() {

    @OptIn(ExperimentalCoroutinesApi::class)
    val estado: StateFlow<DashboardUiState> = configuracionRepository.vehiculoActivoId
        .flatMapLatest { vehiculoId ->
            if (vehiculoId == null) {
                flowOf(DashboardUiState(hayVehiculo = false))
            } else {
                combine(
                    vehiculoRepository.observarPorId(vehiculoId),
                    mantenimientoRepository.observarPlanes(vehiculoId),
                    mantenimientoRepository.observarRegistros(vehiculoId)
                ) { vehiculo, planes, registros ->
                    if (vehiculo == null) {
                        DashboardUiState(hayVehiculo = false)
                    } else {
                        val estados = EstadosMantenimiento.ordenar(
                            EstadosMantenimiento.de(vehiculo, planes, registros, LocalDate.now().toString())
                        )
                        DashboardUiState(
                            hayVehiculo = true,
                            nombreVehiculo = vehiculo.nombre,
                            kilometrajeActual = vehiculo.kilometrajeActual,
                            cantidadPlanes = estados.size,
                            vencidos = estados.count { it.estado.estado == EstadoPlan.VENCIDO },
                            proximos = estados.count { it.estado.estado == EstadoPlan.PROXIMO },
                            destacado = estados.firstOrNull { it.estado.estado != EstadoPlan.PAUSADO },
                            ultimoMantenimiento = registros.maxOfOrNull { it.fecha }
                        )
                    }
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), DashboardUiState())

    init {
        // Al abrir la app se revisan los avisos (además de la revisión periódica en segundo plano).
        viewModelScope.launch { AvisosMantenimiento.revisar(appContext, container) }
    }
}
