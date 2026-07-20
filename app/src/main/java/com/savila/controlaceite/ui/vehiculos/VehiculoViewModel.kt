package com.savila.controlaceite.ui.vehiculos

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.savila.controlaceite.data.local.entity.TipoVehiculo
import com.savila.controlaceite.data.local.entity.VehiculoEntity
import com.savila.controlaceite.data.repository.ConfiguracionRepository
import com.savila.controlaceite.data.repository.VehiculoRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class VehiculoFormState(
    val id: Long? = null,
    val nombre: String = "",
    val tipo: TipoVehiculo = TipoVehiculo.AUTOMOVIL,
    val marca: String = "",
    val modelo: String = "",
    val anio: String = "",
    val placa: String = "",
    val kilometrajeInicial: String = "",
    val error: String? = null
)

class VehiculoViewModel(
    private val repository: VehiculoRepository,
    private val configuracionRepository: ConfiguracionRepository
) : ViewModel() {

    val vehiculos: StateFlow<List<VehiculoEntity>> = repository.observarTodos()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val vehiculoActivoId: StateFlow<Long?> = configuracionRepository.vehiculoActivoId
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    var formState by mutableStateOf(VehiculoFormState())
        private set

    fun cargarParaEditar(vehiculo: VehiculoEntity) {
        formState = VehiculoFormState(
            id = vehiculo.id,
            nombre = vehiculo.nombre,
            tipo = vehiculo.tipo,
            marca = vehiculo.marca,
            modelo = vehiculo.modelo,
            anio = vehiculo.anio.toString(),
            placa = vehiculo.placa ?: "",
            kilometrajeInicial = vehiculo.kilometrajeInicial.toString()
        )
    }

    fun limpiarFormulario() {
        formState = VehiculoFormState()
    }

    fun actualizarCampo(actualizar: (VehiculoFormState) -> VehiculoFormState) {
        formState = actualizar(formState).copy(error = null)
    }

    /** RF01/RF02: valida y guarda (inserta o actualiza) un vehículo. */
    fun guardar(alTerminar: () -> Unit) {
        val estado = formState
        val anio = estado.anio.toIntOrNull()
        val kmInicial = estado.kilometrajeInicial.toDoubleOrNull()

        if (estado.nombre.isBlank() || estado.marca.isBlank() || estado.modelo.isBlank()) {
            formState = estado.copy(error = "Nombre, marca y modelo son obligatorios")
            return
        }
        if (anio == null || anio < 1950 || anio > 2100) {
            formState = estado.copy(error = "Año inválido")
            return
        }
        if (kmInicial == null || kmInicial < 0) {
            formState = estado.copy(error = "Kilometraje inicial inválido")
            return
        }

        viewModelScope.launch {
            if (estado.id == null) {
                val nuevoId = repository.registrar(
                    VehiculoEntity(
                        nombre = estado.nombre,
                        tipo = estado.tipo,
                        marca = estado.marca,
                        modelo = estado.modelo,
                        anio = anio,
                        placa = estado.placa.ifBlank { null },
                        kilometrajeInicial = kmInicial,
                        kilometrajeActual = kmInicial
                    )
                )
                // Si es el primer vehículo, lo marcamos como activo automáticamente (RF05)
                if (vehiculos.value.isEmpty()) {
                    configuracionRepository.setVehiculoActivo(nuevoId)
                }
            } else {
                val existente = repository.obtenerPorId(estado.id)
                if (existente != null) {
                    repository.actualizar(
                        existente.copy(
                            nombre = estado.nombre,
                            tipo = estado.tipo,
                            marca = estado.marca,
                            modelo = estado.modelo,
                            anio = anio,
                            placa = estado.placa.ifBlank { null }
                        )
                    )
                }
            }
            limpiarFormulario()
            alTerminar()
        }
    }

    /** RF03: elimina un vehículo y su historial (CASCADE en Room). */
    fun eliminar(vehiculo: VehiculoEntity) {
        viewModelScope.launch {
            repository.eliminar(vehiculo)
            if (vehiculoActivoId.value == vehiculo.id) {
                vehiculos.value.firstOrNull { it.id != vehiculo.id }?.let {
                    configuracionRepository.setVehiculoActivo(it.id)
                }
            }
        }
    }

    /** RF05: cambia el vehículo activo. */
    fun seleccionar(vehiculo: VehiculoEntity) {
        viewModelScope.launch {
            configuracionRepository.setVehiculoActivo(vehiculo.id)
        }
    }
}
