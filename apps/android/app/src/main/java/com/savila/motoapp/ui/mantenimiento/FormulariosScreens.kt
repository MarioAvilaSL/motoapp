package com.savila.motoapp.ui.mantenimiento

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.savila.motoapp.data.local.entity.Categoria
import com.savila.motoapp.data.local.entity.Consumible
import com.savila.motoapp.data.local.entity.TipoRegistro

/** Campo de texto simple con una sola línea de etiqueta. */
@Composable
private fun Campo(
    etiqueta: String,
    valor: String,
    alCambiar: (String) -> Unit,
    modifier: Modifier = Modifier.fillMaxWidth(),
    lineas: Int = 1
) {
    OutlinedTextField(
        value = valor,
        onValueChange = alCambiar,
        label = { Text(etiqueta) },
        modifier = modifier,
        singleLine = lineas == 1,
        minLines = lineas
    )
}

/** Lista desplegable de opciones (valor de la API → etiqueta). La opción "" es "Ninguno". */
@Composable
private fun Selector(
    etiqueta: String,
    valor: String,
    opciones: List<Pair<String, String>>,
    alElegir: (String) -> Unit,
    modifier: Modifier = Modifier.fillMaxWidth()
) {
    var abierto by remember { mutableStateOf(false) }
    Box(modifier = modifier) {
        OutlinedTextField(
            value = opciones.firstOrNull { it.first == valor }?.second ?: "Ninguno",
            onValueChange = {},
            readOnly = true,
            label = { Text(etiqueta) },
            trailingIcon = { Icon(Icons.Filled.ArrowDropDown, contentDescription = null) },
            modifier = Modifier.fillMaxWidth()
        )
        Box(
            modifier = Modifier
                .matchParentSize()
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { abierto = true }
        )
        DropdownMenu(expanded = abierto, onDismissRequest = { abierto = false }) {
            opciones.forEach { (v, texto) ->
                DropdownMenuItem(text = { Text(texto) }, onClick = { alElegir(v); abierto = false })
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlanFormScreen(viewModel: MantenimientoViewModel, onVolver: () -> Unit) {
    val estado = viewModel.formularioPlan
    val f = estado.form
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (estado.editando == null) "Nuevo plan" else "Editar plan") },
                navigationIcon = {
                    IconButton(onClick = onVolver) { Icon(Icons.Filled.ArrowBack, contentDescription = "Volver") }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).padding(20.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Campo("Nombre", f.nombre, { v -> viewModel.cambiarPlan { it.copy(nombre = v) } })
            Selector("Categoría", f.categoria, Categoria.TODAS.map { it to Categoria.etiqueta(it) }) { v ->
                viewModel.cambiarPlan { it.copy(categoria = v) }
            }
            Selector("Consumible (opcional)", f.consumible, listOf("" to "Ninguno") + Consumible.TODOS.map { it to Consumible.etiqueta(it) }) { v ->
                viewModel.cambiarPlan { it.copy(consumible = v) }
            }
            Text("¿Cuándo toca? Vale lo que ocurra primero.", style = MaterialTheme.typography.titleSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Campo("Cada (km)", f.cadaKm, { v -> viewModel.cambiarPlan { it.copy(cadaKm = v) } }, Modifier.weight(1f))
                Campo("Cada (días)", f.cadaDias, { v -> viewModel.cambiarPlan { it.copy(cadaDias = v) } }, Modifier.weight(1f))
            }
            Campo("O en una fecha fija (AAAA-MM-DD)", f.venceEl, { v -> viewModel.cambiarPlan { it.copy(venceEl = v) } })
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Campo("Avisar con (km)", f.avisoKm, { v -> viewModel.cambiarPlan { it.copy(avisoKm = v) } }, Modifier.weight(1f))
                Campo("Avisar con (días)", f.avisoDias, { v -> viewModel.cambiarPlan { it.copy(avisoDias = v) } }, Modifier.weight(1f))
            }
            Campo("Descripción (opcional)", f.descripcion, { v -> viewModel.cambiarPlan { it.copy(descripcion = v) } }, lineas = 2)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = f.activo, onCheckedChange = { v -> viewModel.cambiarPlan { it.copy(activo = v) } })
                Text("Plan activo (si lo pausas, no avisa)")
            }
            estado.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            Button(onClick = { viewModel.guardarPlan(onVolver) }, modifier = Modifier.fillMaxWidth()) { Text("Guardar plan") }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RegistroFormScreen(viewModel: MantenimientoViewModel, onVolver: () -> Unit) {
    val estado = viewModel.formularioRegistro
    val f = estado.form
    val resumen by viewModel.resumen.collectAsState()
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (estado.editando == null) "Registrar mantenimiento" else "Editar mantenimiento") },
                navigationIcon = {
                    IconButton(onClick = onVolver) { Icon(Icons.Filled.ArrowBack, contentDescription = "Volver") }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).padding(20.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Campo("Fecha (AAAA-MM-DD)", f.fecha, { v -> viewModel.cambiarRegistro { it.copy(fecha = v) } }, Modifier.weight(1f))
                Campo("Kilometraje (km)", f.kilometraje, { v -> viewModel.cambiarRegistro { it.copy(kilometraje = v) } }, Modifier.weight(1f))
            }
            Selector("Tipo", f.tipo, TipoRegistro.TODOS.map { it to TipoRegistro.etiqueta(it) }) { v ->
                viewModel.cambiarRegistro { it.copy(tipo = v) }
            }
            Selector("Plan que cumple (opcional)", f.planId, listOf("" to "Ninguno") + resumen.map { it.plan.id to it.plan.nombre }) { v ->
                viewModel.cambiarRegistro { it.copy(planId = v) }
            }
            Campo("Costo total (USD)", f.costo, { v -> viewModel.cambiarRegistro { it.copy(costo = v) } })
            Text(
                "Es el costo que cuenta en las estadísticas; el de cada pieza es solo informativo.",
                style = MaterialTheme.typography.bodySmall
            )
            Campo("Trabajo realizado", f.trabajo, { v -> viewModel.cambiarRegistro { it.copy(trabajo = v) } }, lineas = 2)
            Campo("Problema detectado (opcional)", f.problema, { v -> viewModel.cambiarRegistro { it.copy(problema = v) } }, lineas = 2)

            Text("Piezas y consumibles", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
            f.piezas.forEachIndexed { i, pieza ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Pieza ${i + 1}", style = MaterialTheme.typography.titleSmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Campo("Nombre", pieza.nombre, { v -> viewModel.cambiarPieza(i) { it.copy(nombre = v) } }, Modifier.weight(1f))
                            Campo("Marca", pieza.marca, { v -> viewModel.cambiarPieza(i) { it.copy(marca = v) } }, Modifier.weight(1f))
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Selector(
                                "Tipo", pieza.tipo, listOf("consumable" to "Consumible", "part" to "Repuesto"),
                                { v -> viewModel.cambiarPieza(i) { it.copy(tipo = v) } }, Modifier.weight(1f)
                            )
                            Campo("Viscosidad", pieza.viscosidad, { v -> viewModel.cambiarPieza(i) { it.copy(viscosidad = v) } }, Modifier.weight(1f))
                        }
                        Selector(
                            "Aceite", pieza.tipoAceite,
                            listOf("" to "No aplica", "mineral" to "Mineral", "semi_synthetic" to "Semisintético", "synthetic" to "Sintético"),
                            { v -> viewModel.cambiarPieza(i) { it.copy(tipoAceite = v) } }
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Campo("Cantidad", pieza.cantidad, { v -> viewModel.cambiarPieza(i) { it.copy(cantidad = v) } }, Modifier.weight(1f))
                            Selector(
                                "Unidad", pieza.unidad,
                                listOf("" to "—", "l" to "Litros", "ml" to "Mililitros", "unit" to "Unidades"),
                                { v -> viewModel.cambiarPieza(i) { it.copy(unidad = v) } }, Modifier.weight(1f)
                            )
                        }
                        Campo("Costo (USD, informativo)", pieza.costo, { v -> viewModel.cambiarPieza(i) { it.copy(costo = v) } })
                        TextButton(onClick = { viewModel.quitarPieza(i) }) {
                            Text("Quitar pieza ${i + 1}", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
            OutlinedButton(onClick = { viewModel.agregarPieza() }, modifier = Modifier.fillMaxWidth()) { Text("Agregar pieza") }

            Campo("Notas (opcional)", f.notas, { v -> viewModel.cambiarRegistro { it.copy(notas = v) } }, lineas = 2)
            estado.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            Button(onClick = { viewModel.guardarRegistro(onVolver) }, modifier = Modifier.fillMaxWidth()) {
                Text("Guardar mantenimiento")
            }
            Spacer(Modifier.size(24.dp))
        }
    }
}
