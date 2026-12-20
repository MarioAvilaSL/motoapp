package com.savila.motoapp.ui.mantenimiento

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.savila.motoapp.data.local.entity.PiezaEntity
import com.savila.motoapp.data.local.entity.PlanEntity
import com.savila.motoapp.data.local.entity.RegistroEntity
import com.savila.motoapp.data.local.entity.VehiculoEntity
import com.savila.motoapp.data.repository.ConfiguracionRepository
import com.savila.motoapp.data.repository.MantenimientoRepository
import com.savila.motoapp.data.repository.VehiculoRepository
import com.savila.motoapp.data.sync.EstadosMantenimiento
import com.savila.motoapp.data.sync.PlanConEstado
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate

/** Un formulario abierto: el contenido, qué se edita (null = nuevo) y el último error de validación. */
data class FormularioPlan(val form: PlanForm = PlanForm(), val editando: PlanEntity? = null, val error: String? = null)
data class FormularioRegistro(val form: RegistroForm = RegistroForm(), val editando: RegistroEntity? = null, val error: String? = null)

class MantenimientoViewModel(
    private val repository: MantenimientoRepository,
    vehiculoRepository: VehiculoRepository,
    private val configuracionRepository: ConfiguracionRepository
) : ViewModel() {

    val vehiculoActivoId: StateFlow<String?> = configuracionRepository.vehiculoActivoId
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    @OptIn(ExperimentalCoroutinesApi::class)
    val vehiculo: StateFlow<VehiculoEntity?> = configuracionRepository.vehiculoActivoId
        .flatMapLatest { id -> if (id == null) flowOf(null) else vehiculoRepository.observarPorId(id) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    @OptIn(ExperimentalCoroutinesApi::class)
    val planes: StateFlow<List<PlanEntity>> = configuracionRepository.vehiculoActivoId
        .flatMapLatest { id -> if (id == null) flowOf(emptyList()) else repository.observarPlanes(id) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val registros: StateFlow<List<RegistroEntity>> = configuracionRepository.vehiculoActivoId
        .flatMapLatest { id -> if (id == null) flowOf(emptyList()) else repository.observarRegistros(id) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val piezas: StateFlow<List<PiezaEntity>> = configuracionRepository.vehiculoActivoId
        .flatMapLatest { id -> if (id == null) flowOf(emptyList()) else repository.observarPiezas(id) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** Planes con su estado de hoy, lo vencido primero. Se recalcula al cambiar la moto, los planes o los registros. */
    val resumen: StateFlow<List<PlanConEstado>> = combine(vehiculo, planes, registros) { moto, planes, registros ->
        if (moto == null) emptyList()
        else EstadosMantenimiento.ordenar(EstadosMantenimiento.de(moto, planes, registros, LocalDate.now().toString()))
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    var formularioPlan by mutableStateOf(FormularioPlan())
        private set
    var formularioRegistro by mutableStateOf(FormularioRegistro())
        private set

    // ---------------- Planes ----------------

    fun nuevoPlan() {
        viewModelScope.launch {
            // Los valores de Configuración son los de partida de cada plan nuevo.
            val km = configuracionRepository.kmEntreCambiosActual()
            val aviso = configuracionRepository.kmAvisoActual()
            formularioPlan = FormularioPlan(PlanForm(cadaKm = quitarCeros(km), avisoKm = quitarCeros(aviso)))
        }
    }

    fun editarPlan(plan: PlanEntity) {
        formularioPlan = FormularioPlan(PlanForm.de(plan), plan)
    }

    fun cambiarPlan(cambio: (PlanForm) -> PlanForm) {
        formularioPlan = formularioPlan.copy(form = cambio(formularioPlan.form), error = null)
    }

    fun guardarPlan(alTerminar: () -> Unit) {
        val actual = formularioPlan
        val vehiculoId = vehiculoActivoId.value ?: return
        val problema = ValidacionPlan.validar(actual.form)
        if (problema != null) {
            formularioPlan = actual.copy(error = problema)
            return
        }
        viewModelScope.launch {
            val plan = ValidacionPlan.aEntidad(actual.form, vehiculoId, actual.editando, LocalDate.now().toString())
            if (actual.editando == null) repository.crearPlan(plan) else repository.editarPlan(plan)
            alTerminar()
        }
    }

    fun eliminarPlan(plan: PlanEntity) {
        viewModelScope.launch { repository.eliminarPlan(plan) }
    }

    // ---------------- Registros ----------------

    /** Formulario para registrar un mantenimiento; si viene de un plan, queda enlazado a él. */
    fun nuevoRegistro(plan: PlanEntity? = null) {
        val moto = vehiculo.value
        val form = RegistroForm(
            planId = plan?.id.orEmpty(),
            tipo = if (plan?.consumible != null) "consumable_change" else "routine",
            fecha = LocalDate.now().toString(),
            kilometraje = moto?.let { quitarCeros(it.kilometrajeActual) }.orEmpty(),
            trabajo = plan?.nombre.orEmpty()
        )
        formularioRegistro = FormularioRegistro(form)
    }

    fun editarRegistro(registro: RegistroEntity) {
        viewModelScope.launch {
            formularioRegistro = FormularioRegistro(RegistroForm.de(registro, repository.piezasDe(registro.id)), registro)
        }
    }

    fun cambiarRegistro(cambio: (RegistroForm) -> RegistroForm) {
        formularioRegistro = formularioRegistro.copy(form = cambio(formularioRegistro.form), error = null)
    }

    fun agregarPieza() = cambiarRegistro { it.copy(piezas = it.piezas + PiezaForm()) }

    fun quitarPieza(indice: Int) = cambiarRegistro { f -> f.copy(piezas = f.piezas.filterIndexed { i, _ -> i != indice }) }

    fun cambiarPieza(indice: Int, cambio: (PiezaForm) -> PiezaForm) =
        cambiarRegistro { f -> f.copy(piezas = f.piezas.mapIndexed { i, p -> if (i == indice) cambio(p) else p }) }

    fun guardarRegistro(alTerminar: () -> Unit) {
        val actual = formularioRegistro
        val vehiculoId = vehiculoActivoId.value ?: return
        val problema = ValidacionRegistro.validar(actual.form)
        if (problema != null) {
            formularioRegistro = actual.copy(error = problema)
            return
        }
        viewModelScope.launch {
            val (registro, piezas) = ValidacionRegistro.aEntidades(actual.form, vehiculoId, actual.editando)
            if (actual.editando == null) repository.registrar(registro, piezas) else repository.editarRegistro(registro, piezas)
            alTerminar()
        }
    }

    fun eliminarRegistro(registro: RegistroEntity) {
        viewModelScope.launch { repository.eliminarRegistro(registro) }
    }
}
