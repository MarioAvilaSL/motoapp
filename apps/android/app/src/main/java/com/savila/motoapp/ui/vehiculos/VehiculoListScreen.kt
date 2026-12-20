package com.savila.motoapp.ui.vehiculos

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.TwoWheeler
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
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
import androidx.compose.ui.unit.dp
import com.savila.motoapp.data.local.entity.TipoVehiculo
import com.savila.motoapp.data.local.entity.VehiculoEntity

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VehiculoListScreen(
    viewModel: VehiculoViewModel,
    onAgregar: () -> Unit,
    onEditar: (VehiculoEntity) -> Unit,
    onAbrirConfiguracion: (() -> Unit)? = null
) {
    val vehiculos by viewModel.vehiculos.collectAsState()
    val activoId by viewModel.vehiculoActivoId.collectAsState()
    var vehiculoAEliminar by remember { mutableStateOf<VehiculoEntity?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Mis vehículos") },
                actions = {
                    onAbrirConfiguracion?.let { abrir ->
                        IconButton(onClick = abrir) {
                            Icon(Icons.Filled.Settings, contentDescription = "Configuración")
                        }
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = onAgregar) {
                Icon(Icons.Filled.Add, contentDescription = "Agregar vehículo")
            }
        }
    ) { padding ->
        if (vehiculos.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    "Aún no tienes vehículos registrados.",
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    "Toca el botón + para agregar el primero.",
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(vehiculos, key = { it.id }) { vehiculo ->
                    VehiculoCard(
                        vehiculo = vehiculo,
                        esActivo = vehiculo.id == activoId,
                        onSeleccionar = { viewModel.seleccionar(vehiculo) },
                        onEditar = { onEditar(vehiculo) },
                        onEliminar = { vehiculoAEliminar = vehiculo }
                    )
                }
            }
        }
    }

    // RF03: confirmación previa antes de eliminar
    vehiculoAEliminar?.let { vehiculo ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { vehiculoAEliminar = null },
            title = { Text("Eliminar vehículo") },
            text = {
                Text("¿Eliminar \"${vehiculo.nombre}\" y todo su historial de mantenimientos? Esta acción no se puede deshacer.")
            },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = {
                    viewModel.eliminar(vehiculo)
                    vehiculoAEliminar = null
                }) { Text("Eliminar") }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = { vehiculoAEliminar = null }) {
                    Text("Cancelar")
                }
            }
        )
    }
}

@Composable
private fun VehiculoCard(
    vehiculo: VehiculoEntity,
    esActivo: Boolean,
    onSeleccionar: () -> Unit,
    onEditar: () -> Unit,
    onEliminar: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onSeleccionar() },
        colors = if (esActivo) {
            CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
        } else {
            CardDefaults.cardColors()
        }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(
                        if (esActivo) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.surfaceVariant
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (vehiculo.tipo == TipoVehiculo.AUTOMOVIL) Icons.Filled.DirectionsCar else Icons.Filled.TwoWheeler,
                    contentDescription = null,
                    tint = if (esActivo) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(vehiculo.nombre, style = MaterialTheme.typography.titleMedium)
                    if (esActivo) {
                        Icon(
                            Icons.Filled.CheckCircle,
                            contentDescription = "Vehículo activo",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp).padding(start = 6.dp)
                        )
                    }
                }
                Text(
                    listOfNotNull(vehiculo.marca, vehiculo.modelo, vehiculo.anio?.let { "($it)" }).joinToString(" "),
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    "${"%.1f".format(vehiculo.kilometrajeActual)} km actuales",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                // Indicador de sincronización: un error del servidor o cambios que aún no se enviaron.
                if (vehiculo.errorSync != null) {
                    Text(
                        "No se pudo sincronizar: ${vehiculo.errorSync}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                } else if (vehiculo.camposPendientes.isNotEmpty()) {
                    Text(
                        "Pendiente de sincronizar",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            IconButton(onClick = onEditar) {
                Icon(Icons.Filled.Edit, contentDescription = "Editar")
            }
            IconButton(onClick = onEliminar) {
                Icon(Icons.Filled.Delete, contentDescription = "Eliminar", tint = MaterialTheme.colorScheme.error)
            }
        }
    }
}
