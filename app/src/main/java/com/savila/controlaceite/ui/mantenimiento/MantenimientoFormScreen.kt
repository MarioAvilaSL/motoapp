package com.savila.controlaceite.ui.mantenimiento

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.savila.controlaceite.data.local.entity.AceiteEntity
import com.savila.controlaceite.di.GenericViewModelFactory
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MantenimientoFormScreen(
    viewModel: MantenimientoViewModel,
    kilometrajeActualVehiculo: Double,
    onVolver: () -> Unit
) {
    val estado = viewModel.formState
    val aceites by viewModel.aceites.collectAsState()
    val kmDefecto by viewModel.kmEntreCambiosDefecto.collectAsState()

    LaunchedEffect(Unit) {
        if (estado.kilometraje.isBlank()) {
            viewModel.limpiarFormulario(
                kilometrajeSugerido = kilometrajeActualVehiculo,
                proximoSugerido = kilometrajeActualVehiculo + kmDefecto
            )
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Registrar cambio de aceite") },
                navigationIcon = {
                    IconButton(onClick = onVolver) {
                        Icon(Icons.Filled.ArrowBack, contentDescription = "Volver")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(20.dp)
                .verticalScroll(rememberScrollState())
        ) {
            Text(
                "Fecha: ${SimpleDateFormat("dd MMM yyyy", Locale("es", "ES")).format(Date(estado.fecha))}",
                style = MaterialTheme.typography.bodyMedium
            )
            Spacer(Modifier.size(12.dp))

            OutlinedTextField(
                value = estado.kilometraje,
                onValueChange = { valor ->
                    viewModel.actualizarCampo { it.copy(kilometraje = valor.filter { c -> c.isDigit() || c == '.' }) }
                },
                label = { Text("Kilometraje actual") },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.size(12.dp))

            AceiteSelector(
                aceites = aceites,
                seleccionadoId = estado.aceiteId,
                onSeleccionar = { id -> viewModel.actualizarCampo { it.copy(aceiteId = id) } }
            )
            Spacer(Modifier.size(12.dp))

            OutlinedTextField(
                value = estado.cantidadUtilizada,
                onValueChange = { valor ->
                    viewModel.actualizarCampo { it.copy(cantidadUtilizada = valor.filter { c -> c.isDigit() || c == '.' }) }
                },
                label = { Text("Cantidad utilizada (litros)") },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.size(12.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(
                    checked = estado.filtroCambiado,
                    onCheckedChange = { valor -> viewModel.actualizarCampo { it.copy(filtroCambiado = valor) } }
                )
                Text("¿Se cambió el filtro?")
            }
            Spacer(Modifier.size(12.dp))

            OutlinedTextField(
                value = estado.observaciones,
                onValueChange = { valor -> viewModel.actualizarCampo { it.copy(observaciones = valor) } },
                label = { Text("Observaciones (opcional)") },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.size(12.dp))

            OutlinedTextField(
                value = estado.proximoCambioKm,
                onValueChange = { valor ->
                    viewModel.actualizarCampo { it.copy(proximoCambioKm = valor.filter { c -> c.isDigit() || c == '.' }) }
                },
                label = { Text("Próximo cambio en (km)") },
                modifier = Modifier.fillMaxWidth()
            )

            estado.error?.let {
                Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 12.dp))
            }

            Button(
                onClick = { viewModel.registrar(onVolver) },
                modifier = Modifier.fillMaxWidth().padding(top = 20.dp)
            ) {
                Text("Guardar mantenimiento")
            }
        }
    }
}

@Composable
private fun AceiteSelector(
    aceites: List<AceiteEntity>,
    seleccionadoId: Long?,
    onSeleccionar: (Long?) -> Unit
) {
    var expandido by remember { mutableStateOf(false) }
    val seleccionado = aceites.firstOrNull { it.id == seleccionadoId }

    Box(modifier = Modifier.fillMaxWidth()) {
        OutlinedTextField(
            value = seleccionado?.let { "${it.marca} ${it.viscosidad}" } ?: "Ninguno seleccionado",
            onValueChange = {},
            readOnly = true,
            label = { Text("Tipo de aceite (catálogo)") },
            trailingIcon = { Icon(Icons.Filled.ArrowDropDown, contentDescription = null) },
            modifier = Modifier.fillMaxWidth()
        )
        Box(
            modifier = Modifier
                .matchParentSize()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) { expandido = true }
        )
        DropdownMenu(
            expanded = expandido,
            onDismissRequest = { expandido = false },
            modifier = Modifier.fillMaxWidth()
        ) {
            if (aceites.isEmpty()) {
                DropdownMenuItem(text = { Text("Agrega aceites desde Configuración") }, onClick = { expandido = false })
            }
            aceites.forEach { aceite ->
                DropdownMenuItem(
                    text = { Text("${aceite.marca} ${aceite.viscosidad}") },
                    onClick = { onSeleccionar(aceite.id); expandido = false }
                )
            }
        }
    }
}
