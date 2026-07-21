package com.savila.controlaceite.ui.mantenimiento

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Opacity
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.savila.controlaceite.data.local.entity.AceiteEntity
import com.savila.controlaceite.data.local.entity.MantenimientoEntity
import com.savila.controlaceite.di.GenericViewModelFactory
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MantenimientoListScreen(
    viewModel: MantenimientoViewModel,
    onAgregar: () -> Unit
) {
    val historial by viewModel.historial.collectAsState()
    val aceites by viewModel.aceites.collectAsState()
    val vehiculoActivoId by viewModel.vehiculoActivoId.collectAsState()
    var detalleSeleccionado by remember { mutableStateOf<MantenimientoEntity?>(null) }
    var aEliminar by remember { mutableStateOf<MantenimientoEntity?>(null) }

    Scaffold(
        topBar = { TopAppBar(title = { Text("Mantenimiento") }) },
        floatingActionButton = {
            FloatingActionButton(onClick = onAgregar) {
                Icon(Icons.Filled.Add, contentDescription = "Registrar cambio de aceite")
            }
        }
    ) { padding ->
        if (vehiculoActivoId == null) {
            Column(
                modifier = Modifier.fillMaxSize().padding(padding).padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text("Selecciona un vehículo activo en la pestaña Perfil.", style = MaterialTheme.typography.bodyLarge)
            }
        } else if (historial.isEmpty()) {
            Column(
                modifier = Modifier.fillMaxSize().padding(padding).padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text("Aún no hay cambios de aceite registrados.", style = MaterialTheme.typography.titleMedium)
                Text("Toca + para registrar el primero.", style = MaterialTheme.typography.bodyMedium)
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(historial, key = { it.id }) { mantenimiento ->
                    val aceite = aceites.firstOrNull { it.id == mantenimiento.aceiteId }
                    MantenimientoCard(
                        mantenimiento = mantenimiento,
                        aceite = aceite,
                        onClick = { detalleSeleccionado = mantenimiento },
                        onEliminar = { aEliminar = mantenimiento }
                    )
                }
            }
        }
    }

    // RF08: detalle de mantenimiento
    detalleSeleccionado?.let { mantenimiento ->
        val aceite = aceites.firstOrNull { it.id == mantenimiento.aceiteId }
        MantenimientoDetailDialog(mantenimiento, aceite) { detalleSeleccionado = null }
    }

    aEliminar?.let { mantenimiento ->
        AlertDialog(
            onDismissRequest = { aEliminar = null },
            title = { Text("Eliminar registro") },
            text = { Text("¿Eliminar este registro de mantenimiento del historial?") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.eliminar(mantenimiento)
                    aEliminar = null
                }) { Text("Eliminar") }
            },
            dismissButton = {
                TextButton(onClick = { aEliminar = null }) { Text("Cancelar") }
            }
        )
    }
}

@Composable
private fun MantenimientoCard(
    mantenimiento: MantenimientoEntity,
    aceite: AceiteEntity?,
    onClick: () -> Unit,
    onEliminar: () -> Unit
) {
    Card(modifier = Modifier.fillMaxWidth().clickable { onClick() }) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(androidx.compose.foundation.shape.CircleShape)
                    .background(MaterialTheme.colorScheme.secondaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Filled.Opacity,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer
                )
            }
            Column(modifier = Modifier.weight(1f).padding(start = 12.dp)) {
                Text(formatearFecha(mantenimiento.fecha), style = MaterialTheme.typography.titleMedium)
                Text(
                    "${"%.1f".format(mantenimiento.kilometraje)} km" +
                        (aceite?.let { " · ${it.marca} ${it.viscosidad}" } ?: ""),
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    "Próximo: ${"%.1f".format(mantenimiento.proximoCambioKm)} km",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            if (mantenimiento.filtroCambiado) {
                Icon(
                    Icons.Filled.CheckCircle,
                    contentDescription = "Filtro cambiado",
                    tint = MaterialTheme.colorScheme.primary
                )
            }
            IconButton(onClick = onEliminar) {
                Icon(Icons.Filled.Delete, contentDescription = "Eliminar", tint = MaterialTheme.colorScheme.error)
            }
        }
    }
}

@Composable
private fun MantenimientoDetailDialog(
    mantenimiento: MantenimientoEntity,
    aceite: AceiteEntity?,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Detalle del mantenimiento") },
        text = {
            Column {
                DetalleFila("Fecha", formatearFecha(mantenimiento.fecha))
                DetalleFila("Kilometraje", "${"%.1f".format(mantenimiento.kilometraje)} km")
                DetalleFila("Aceite", aceite?.let { "${it.marca} ${it.viscosidad}" } ?: "No especificado")
                DetalleFila("Cantidad utilizada", "${mantenimiento.cantidadUtilizada} L")
                DetalleFila("Filtro cambiado", if (mantenimiento.filtroCambiado) "Sí" else "No")
                DetalleFila("Próximo cambio", "${"%.1f".format(mantenimiento.proximoCambioKm)} km")
                if (!mantenimiento.observaciones.isNullOrBlank()) {
                    DetalleFila("Observaciones", mantenimiento.observaciones)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Cerrar") }
        }
    )
}

@Composable
private fun DetalleFila(etiqueta: String, valor: String) {
    Column(modifier = Modifier.padding(vertical = 4.dp)) {
        Text(etiqueta, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.outline)
        Text(valor, style = MaterialTheme.typography.bodyLarge)
    }
}

private fun formatearFecha(epochMillis: Long): String {
    val formato = SimpleDateFormat("dd MMM yyyy", Locale("es", "ES"))
    return formato.format(Date(epochMillis))
}
