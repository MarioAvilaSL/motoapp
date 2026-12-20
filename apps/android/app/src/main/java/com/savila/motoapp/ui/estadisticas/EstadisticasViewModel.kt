package com.savila.motoapp.ui.estadisticas

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.savila.motoapp.data.local.entity.RegistroEntity
import com.savila.motoapp.data.local.entity.VehiculoEntity
import com.savila.motoapp.data.repository.ConfiguracionRepository
import com.savila.motoapp.data.repository.MantenimientoRepository
import com.savila.motoapp.data.repository.VehiculoRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn

data class EstadisticasUiState(
    val kmTotalesRecorridos: Double = 0.0,
    val numeroMantenimientos: Int = 0,
    val kmPromedioEntreMantenimientos: Double = 0.0,
    /** Suma del costo total de cada mantenimiento (USD). El costo de las piezas es informativo y no se suma. */
    val gastoTotal: Double = 0.0,
    val hayVehiculoActivo: Boolean = false,
    /** Km recorridos entre un mantenimiento y el siguiente, en orden cronológico, para la gráfica de barras. */
    val intervalosKm: List<Double> = emptyList()
)

/** Cálculo puro de las estadísticas de una moto (se prueba sin Android). */
object CalculoEstadisticas {
    fun calcular(moto: VehiculoEntity, registros: List<RegistroEntity>): EstadisticasUiState {
        val visibles = registros.filter { !it.eliminado }
        val kmTotales = (moto.kilometrajeActual - moto.kilometrajeInicial).coerceAtLeast(0.0)

        // Intervalos entre mantenimientos consecutivos, partiendo del kilometraje inicial de la moto.
        val ordenados = visibles.sortedWith(compareBy<RegistroEntity> { it.fecha }.thenBy { it.kilometraje })
        val intervalos = mutableListOf<Double>()
        var anterior = moto.kilometrajeInicial
        for (r in ordenados) {
            intervalos += (r.kilometraje - anterior).coerceAtLeast(0.0)
            anterior = maxOf(anterior, r.kilometraje)
        }
        return EstadisticasUiState(
            kmTotalesRecorridos = kmTotales,
            numeroMantenimientos = visibles.size,
            kmPromedioEntreMantenimientos = if (intervalos.isEmpty()) 0.0 else intervalos.average(),
            gastoTotal = visibles.sumOf { it.costo ?: 0.0 },
            hayVehiculoActivo = true,
            intervalosKm = intervalos
        )
    }
}

class EstadisticasViewModel(
    vehiculoRepository: VehiculoRepository,
    mantenimientoRepository: MantenimientoRepository,
    configuracionRepository: ConfiguracionRepository
) : ViewModel() {

    @OptIn(ExperimentalCoroutinesApi::class)
    val estado: StateFlow<EstadisticasUiState> = configuracionRepository.vehiculoActivoId
        .flatMapLatest { vehiculoId ->
            if (vehiculoId == null) {
                flowOf(EstadisticasUiState(hayVehiculoActivo = false))
            } else {
                combine(
                    vehiculoRepository.observarPorId(vehiculoId),
                    mantenimientoRepository.observarRegistros(vehiculoId)
                ) { vehiculo, registros ->
                    if (vehiculo == null) EstadisticasUiState(hayVehiculoActivo = false)
                    else CalculoEstadisticas.calcular(vehiculo, registros)
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), EstadisticasUiState())
}
