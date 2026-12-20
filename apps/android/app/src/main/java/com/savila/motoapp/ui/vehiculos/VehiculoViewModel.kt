package com.savila.motoapp.ui.vehiculos

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.savila.motoapp.data.local.entity.TipoVehiculo
import com.savila.motoapp.data.local.entity.VehiculoEntity
import com.savila.motoapp.data.repository.ConfiguracionRepository
import com.savila.motoapp.data.repository.VehiculoRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class VehiculoFormState(
    val id: String? = null,
    val nombre: String = "",
    val tipo: TipoVehiculo = TipoVehiculo.MOTOCICLETA,
    val marca: String = "",
    val modelo: String = "",
    val anio: String = "",
    val cilindrada: String = "",
    val placa: String = "",
    val fechaAdquisicion: String = "",
    val kilometrajeInicial: String = "",
    val aceiteRecomendado: String = "",
    val capacidadAceiteL: String = "",
    val notas: String = "",
    val error: String? = null
)

class VehiculoViewModel(
    private val repository: VehiculoRepository,
    private val configuracionRepository: ConfiguracionRepository
) : ViewModel() {

    val vehiculos: StateFlow<List<VehiculoEntity>> = repository.observarTodos()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val vehiculoActivoId: StateFlow<String?> = configuracionRepository.vehiculoActivoId
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    var formState by mutableStateOf(VehiculoFormState())
        private set

    init {
        // Si no hay moto activa (o la activa desapareció, p. ej. se borró desde la web), se elige la primera.
        // Así, tras sincronizar en un teléfono nuevo, la app ya muestra una moto.
        viewModelScope.launch {
            combine(repository.observarTodos(), configuracionRepository.vehiculoActivoId) { lista, activo -> lista to activo }
                .collect { (lista, activo) ->
                    if (lista.isNotEmpty() && lista.none { it.id == activo }) {
                        configuracionRepository.setVehiculoActivo(lista.first().id)
                    }
                }
        }
    }

    fun cargarParaEditar(vehiculo: VehiculoEntity) {
        formState = VehiculoFormState(
            id = vehiculo.id,
            nombre = vehiculo.nombre,
            tipo = vehiculo.tipo,
            marca = vehiculo.marca,
            modelo = vehiculo.modelo,
            anio = vehiculo.anio?.toString() ?: "",
            cilindrada = vehiculo.cilindrada?.toString() ?: "",
            placa = vehiculo.placa ?: "",
            fechaAdquisicion = vehiculo.fechaAdquisicion ?: "",
            kilometrajeInicial = vehiculo.kilometrajeInicial.toString(),
            aceiteRecomendado = vehiculo.aceiteRecomendado ?: "",
            capacidadAceiteL = vehiculo.capacidadAceiteL?.toString() ?: "",
            notas = vehiculo.notas ?: ""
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
        val anio = estado.anio.trim().toIntOrNull()
        val cilindrada = estado.cilindrada.trim().toIntOrNull()
        val capacidad = estado.capacidadAceiteL.trim().replace(',', '.').toDoubleOrNull()
        val kmInicial = estado.kilometrajeInicial.toDoubleOrNull()
        val fecha = estado.fechaAdquisicion.trim()

        if (estado.nombre.isBlank() || estado.marca.isBlank() || estado.modelo.isBlank()) {
            formState = estado.copy(error = "Nombre, marca y modelo son obligatorios")
            return
        }
        if (estado.anio.isNotBlank() && (anio == null || anio < 1885 || anio > 2100)) {
            formState = estado.copy(error = "Año inválido")
            return
        }
        if (estado.cilindrada.isNotBlank() && (cilindrada == null || cilindrada < 1 || cilindrada > 10000)) {
            formState = estado.copy(error = "Cilindrada inválida (entre 1 y 10000 cc)")
            return
        }
        if (estado.capacidadAceiteL.isNotBlank() && (capacidad == null || capacidad <= 0 || capacidad > 99)) {
            formState = estado.copy(error = "Capacidad de aceite inválida (entre 0 y 99 L)")
            return
        }
        if (fecha.isNotEmpty() && !esFechaValida(fecha)) {
            formState = estado.copy(error = "La fecha debe tener el formato AAAA-MM-DD")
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
                        nombre = estado.nombre.trim(),
                        tipo = estado.tipo,
                        marca = estado.marca.trim(),
                        modelo = estado.modelo.trim(),
                        anio = anio,
                        cilindrada = cilindrada,
                        placa = placaNormalizada(estado.placa),
                        fechaAdquisicion = fecha.ifEmpty { null },
                        kilometrajeInicial = kmInicial,
                        kilometrajeActual = kmInicial,
                        aceiteRecomendado = estado.aceiteRecomendado.trim().ifEmpty { null },
                        capacidadAceiteL = capacidad,
                        notas = estado.notas.trim().ifEmpty { null }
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
                            nombre = estado.nombre.trim(),
                            tipo = estado.tipo,
                            marca = estado.marca.trim(),
                            modelo = estado.modelo.trim(),
                            anio = anio,
                            cilindrada = cilindrada,
                            placa = placaNormalizada(estado.placa),
                            fechaAdquisicion = fecha.ifEmpty { null },
                            aceiteRecomendado = estado.aceiteRecomendado.trim().ifEmpty { null },
                            capacidadAceiteL = capacidad,
                            notas = estado.notas.trim().ifEmpty { null }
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

    // La API guarda la placa en mayúsculas; igualarla aquí evita cambios "fantasma" al sincronizar.
    private fun placaNormalizada(texto: String): String? = texto.trim().uppercase().ifEmpty { null }

    private fun esFechaValida(texto: String): Boolean =
        try {
            java.time.LocalDate.parse(texto)
            true
        } catch (e: java.time.format.DateTimeParseException) {
            false
        }
}
