package com.savila.motoapp.ui.mantenimiento

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.FloatingActionButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.savila.motoapp.data.local.entity.Categoria
import com.savila.motoapp.data.local.entity.PiezaEntity
import com.savila.motoapp.data.local.entity.PlanEntity
import com.savila.motoapp.data.local.entity.RegistroEntity
import com.savila.motoapp.data.local.entity.TipoRegistro
import com.savila.motoapp.data.sync.CalculoPlan
import com.savila.motoapp.data.sync.EstadoPlan
import com.savila.motoapp.data.sync.PlanConEstado
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val formatoFecha = DateTimeFormatter.ofPattern("d MMM yyyy", Locale("es", "EC"))

internal fun fechaLegible(iso: String): String = try {
    LocalDate.parse(iso).format(formatoFecha)
} catch (e: Exception) {
    iso
}

internal fun km(valor: Double): String = if (valor == Math.floor(valor)) "%,d".format(Locale("es", "EC"), valor.toLong()) else "%,.1f".format(Locale("es", "EC"), valor)

internal fun colorEstado(estado: EstadoPlan, esOscuro: Boolean = false): Color = when (estado) {
    EstadoPlan.VENCIDO -> if (esOscuro) Color(0xFF5C2B2E) else Color(0xFFF8D7DA)
    EstadoPlan.PROXIMO -> if (esOscuro) Color(0xFF5C4A1E) else Color(0xFFFFF3CD)
    else -> Color.Unspecified
}

internal fun etiquetaEstado(estado: EstadoPlan): String = when (estado) {
    EstadoPlan.VENCIDO -> "Vencido"
    EstadoPlan.PROXIMO -> "Próximo"
    EstadoPlan.AL_DIA -> "Al día"
    EstadoPlan.PAUSADO -> "Pausado"
}

/** Pestaña Mantenimiento: planes con su estado y, debajo, el historial. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MantenimientoScreen(
    viewModel: MantenimientoViewModel,
    onNuevoPlan: () -> Unit,
    onEditarPlan: (PlanEntity) -> Unit,
    onNuevoRegistro: (PlanEntity?) -> Unit,
    onEditarRegistro: (RegistroEntity) -> Unit
) {
    val vehiculoActivoId by viewModel.vehiculoActivoId.collectAsState()
    val resumen by viewModel.resumen.collectAsState()
    val registros by viewModel.registros.collectAsState()
    val piezas by viewModel.piezas.collectAsState()
    var planAEliminar by remember { mutableStateOf<PlanEntity?>(null) }
    var registroAEliminar by remember { mutableStateOf<RegistroEntity?>(null) }

    Scaffold(
        topBar = { TopAppBar(title = { Text("Mantenimiento") }) },
        floatingActionButton = {
            if (vehiculoActivoId != null) {
                FloatingActionButton(onClick = { onNuevoRegistro(null) }) {
                    Icon(Icons.Filled.Add, contentDescription = "Registrar mantenimiento")
                }
            }
        }
    ) { padding ->
        if (vehiculoActivoId == null) {
            Column(modifier = Modifier.fillMaxSize().padding(padding).padding(24.dp)) {
                Text("Selecciona un vehículo activo en la pestaña Perfil.", style = MaterialTheme.typography.bodyLarge)
            }
            return@Scaffold
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Planes", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                    OutlinedButton(onClick = onNuevoPlan) { Text("Nuevo plan") }
                }
            }
            if (resumen.isEmpty()) {
                item {
                    Text(
                        "Aún no hay planes. Crea uno (por ejemplo, cambio de aceite cada 3 000 km o 6 meses) " +
                            "y la app te avisará cuándo toca.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
            items(resumen, key = { it.plan.id }) { item ->
                TarjetaPlan(
                    item = item,
                    onRegistrar = { onNuevoRegistro(item.plan) },
                    onEditar = { onEditarPlan(item.plan) },
                    onEliminar = { planAEliminar = item.plan }
                )
            }

            item { Text("Historial", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = 12.dp)) }
            if (registros.isEmpty()) {
                item { Text("Todavía no has registrado mantenimientos. Toca + para registrar el primero.", style = MaterialTheme.typography.bodyMedium) }
            }
            items(registros, key = { it.id }) { registro ->
                val nombrePlan = resumen.firstOrNull { it.plan.id == registro.planId }?.plan?.nombre
                TarjetaRegistro(
                    registro = registro,
                    nombrePlan = nombrePlan,
                    piezas = piezas.filter { it.registroId == registro.id },
                    onEditar = { onEditarRegistro(registro) },
                    onEliminar = { registroAEliminar = registro }
                )
            }
        }
    }

    planAEliminar?.let { plan ->
        AlertDialog(
            onDismissRequest = { planAEliminar = null },
            title = { Text("Eliminar plan") },
            text = { Text("Se eliminará el plan \"${plan.nombre}\". Los mantenimientos ya registrados se conservan.") },
            confirmButton = {
                TextButton(onClick = { viewModel.eliminarPlan(plan); planAEliminar = null }) { Text("Eliminar") }
            },
            dismissButton = { TextButton(onClick = { planAEliminar = null }) { Text("Cancelar") } }
        )
    }
    registroAEliminar?.let { registro ->
        AlertDialog(
            onDismissRequest = { registroAEliminar = null },
            title = { Text("Eliminar mantenimiento") },
            text = { Text("Se eliminará el mantenimiento del ${fechaLegible(registro.fecha)} con sus piezas.") },
            confirmButton = {
                TextButton(onClick = { viewModel.eliminarRegistro(registro); registroAEliminar = null }) { Text("Eliminar") }
            },
            dismissButton = { TextButton(onClick = { registroAEliminar = null }) { Text("Cancelar") } }
        )
    }
}

@Composable
private fun TarjetaPlan(item: PlanConEstado, onRegistrar: () -> Unit, onEditar: () -> Unit, onEliminar: () -> Unit) {
    val e = item.estado
    val fondo = colorEstado(e.estado)
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = if (fondo == Color.Unspecified) CardDefaults.cardColors() else CardDefaults.cardColors(containerColor = fondo)
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(item.plan.nombre, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Text(etiquetaEstado(e.estado), style = MaterialTheme.typography.labelLarge)
            }
            Text(
                "${Categoria.etiqueta(item.plan.categoria)} · " + reglas(item.plan),
                style = MaterialTheme.typography.bodyMedium
            )
            Text(CalculoPlan.describir(e), style = MaterialTheme.typography.titleSmall)
            val proximo = listOfNotNull(
                e.proximoKm?.let { "a los ${km(it)} km" },
                e.proximaFecha?.let { fechaLegible(it) }
            ).joinToString(" · ")
            if (proximo.isNotEmpty() && e.estado != EstadoPlan.PAUSADO) {
                Text("Próximo: $proximo", style = MaterialTheme.typography.bodyMedium)
            }
            item.plan.errorSync?.let {
                Text("No se pudo sincronizar: $it", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
                Button(onClick = onRegistrar) { Text("Registrar") }
                OutlinedButton(onClick = onEditar) { Text("Editar") }
                TextButton(onClick = onEliminar) { Text("Eliminar", color = MaterialTheme.colorScheme.error) }
            }
        }
    }
}

private fun reglas(plan: PlanEntity): String = listOfNotNull(
    plan.cadaKm?.let { "cada ${km(it)} km" },
    plan.cadaDias?.let { "cada $it días" },
    plan.venceEl?.let { "el ${fechaLegible(it)}" }
).joinToString(" · ")

@Composable
private fun TarjetaRegistro(
    registro: RegistroEntity,
    nombrePlan: String?,
    piezas: List<PiezaEntity>,
    onEditar: () -> Unit,
    onEliminar: () -> Unit
) {
    Card(modifier = Modifier.fillMaxWidth().clickable { onEditar() }) {
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "${fechaLegible(registro.fecha)} · ${km(registro.kilometraje)} km",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f)
                )
                registro.costo?.let { Text("$" + "%.2f".format(Locale.US, it), style = MaterialTheme.typography.titleSmall) }
            }
            Text(
                TipoRegistro.etiqueta(registro.tipo) + (nombrePlan?.let { " · $it" } ?: ""),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary
            )
            registro.trabajo?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
            registro.problema?.let { Text("Problema: $it", style = MaterialTheme.typography.bodyMedium) }
            piezas.forEach { p ->
                val detalle = listOfNotNull(p.marca, p.nombre, p.viscosidad).joinToString(" ")
                val cantidad = p.cantidad?.let { " · ${km(it)} ${unidadCorta(p.unidad)}".trimEnd() }.orEmpty()
                Text("• $detalle$cantidad", style = MaterialTheme.typography.bodySmall)
            }
            registro.notas?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline) }
            registro.errorSync?.let {
                Text("No se pudo sincronizar: $it", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
            Row {
                TextButton(onClick = onEditar) { Text("Editar") }
                TextButton(onClick = onEliminar) { Text("Eliminar", color = MaterialTheme.colorScheme.error) }
            }
        }
    }
}

internal fun unidadCorta(unidad: String?): String = when (unidad) {
    "l" -> "L"
    "ml" -> "ml"
    "unit" -> "u."
    else -> ""
}
