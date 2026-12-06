package com.savila.controlaceite.ui.estadisticas

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.savila.controlaceite.data.local.entity.TipoAceite
import com.savila.controlaceite.data.repository.AceiteRepository
import com.savila.controlaceite.data.repository.ConfiguracionRepository
import com.savila.controlaceite.data.repository.MantenimientoRepository
import com.savila.controlaceite.data.repository.VehiculoRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn

data class EstadisticasUiState(
    val kmTotalesRecorridos: Double = 0.0,
    val numeroCambios: Int = 0,
    val kmPromedioEntreCambios: Double = 0.0,
    val aceiteMasUtilizado: String? = null,
    val hayVehiculoActivo: Boolean = false,
    // Km recorridos en cada intervalo entre cambios de aceite, en orden cronológico,
    // usado para dibujar la gráfica de barras simple.
    val intervalosKm: List<Double> = emptyList()
)

class EstadisticasViewModel(
    vehiculoRepository: VehiculoRepository,
    mantenimientoRepository: MantenimientoRepository,
    aceiteRepository: AceiteRepository,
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
                    mantenimientoRepository.observarPorVehiculo(vehiculoId),
                    aceiteRepository.observarTodos()
                ) { vehiculo, mantenimientos, aceites ->
                    if (vehiculo == null) {
                        EstadisticasUiState(hayVehiculoActivo = false)
                    } else {
                        // RF15: km totales recorridos desde el registro del vehículo
                        val kmTotales = (vehiculo.kilometrajeActual - vehiculo.kilometrajeInicial)
                            .coerceAtLeast(0.0)

                        val numeroCambios = mantenimientos.size

                        // Promedio entre cambios: distancia total recorrida / número de cambios
                        val promedio = if (numeroCambios > 0) kmTotales / numeroCambios else 0.0

                        // Tipo de aceite más utilizado entre los mantenimientos registrados
                        val tipoMasUsado = mantenimientos
                            .mapNotNull { m -> aceites.firstOrNull { it.id == m.aceiteId }?.tipo }
                            .groupingBy { it }
                            .eachCount()
                            .maxByOrNull { it.value }
                            ?.key

                        // Intervalos km entre cambios consecutivos (orden cronológico),
                        // partiendo del kilometraje inicial del vehículo.
                        val ordenados = mantenimientos.sortedBy { it.fecha }
                        val intervalos = mutableListOf<Double>()
                        var kmAnterior = vehiculo.kilometrajeInicial
                        for (m in ordenados) {
                            intervalos.add((m.kilometraje - kmAnterior).coerceAtLeast(0.0))
                            kmAnterior = m.kilometraje
                        }

                        EstadisticasUiState(
                            kmTotalesRecorridos = kmTotales,
                            numeroCambios = numeroCambios,
                            kmPromedioEntreCambios = promedio,
                            aceiteMasUtilizado = tipoMasUsado?.let { nombreTipoAceite(it) },
                            hayVehiculoActivo = true,
                            intervalosKm = intervalos
                        )
                    }
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), EstadisticasUiState())
}

fun nombreTipoAceite(tipo: TipoAceite): String = when (tipo) {
    TipoAceite.MINERAL -> "Mineral"
    TipoAceite.SEMISINTETICO -> "Semisintético"
    TipoAceite.SINTETICO -> "Sintético"
}
