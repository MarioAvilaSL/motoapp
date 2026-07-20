package com.savila.controlaceite.ui.aceites

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.lifecycle.viewmodel.compose.viewModel
import com.savila.controlaceite.data.local.entity.AceiteEntity
import com.savila.controlaceite.data.local.entity.TipoAceite
import com.savila.controlaceite.di.GenericViewModelFactory

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AceiteScreen(onVolver: () -> Unit) {
    val viewModel: AceiteViewModel = viewModel(
        factory = GenericViewModelFactory { container -> AceiteViewModel(container.aceiteRepository) }
    )
    val aceites by viewModel.aceites.collectAsState()
    var mostrarFormulario by remember { mutableStateOf(false) }
    var aceiteAEliminar by remember { mutableStateOf<AceiteEntity?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Catálogo de aceites") },
                navigationIcon = {
                    IconButton(onClick = onVolver) {
                        Icon(Icons.Filled.ArrowBack, contentDescription = "Volver")
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = {
                viewModel.limpiarFormulario()
                mostrarFormulario = true
            }) {
                Icon(Icons.Filled.Add, contentDescription = "Agregar aceite")
            }
        }
    ) { padding ->
        if (aceites.isEmpty()) {
            Column(
                modifier = Modifier.fillMaxSize().padding(padding).padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    "No hay aceites en tu catálogo todavía.",
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    "Toca + para agregar mineral, semisintético o sintético.",
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(aceites, key = { it.id }) { aceite ->
                    Card(modifier = Modifier.fillMaxWidth()) {
                        androidx.compose.foundation.layout.Row(
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${aceite.marca} ${aceite.viscosidad}", style = MaterialTheme.typography.titleMedium)
                                Text(nombreTipo(aceite.tipo), style = MaterialTheme.typography.bodyMedium)
                            }
                            IconButton(onClick = {
                                viewModel.cargarParaEditar(aceite)
                                mostrarFormulario = true
                            }) {
                                Icon(Icons.Filled.Edit, contentDescription = "Editar")
                            }
                            IconButton(onClick = { aceiteAEliminar = aceite }) {
                                Icon(Icons.Filled.Delete, contentDescription = "Eliminar", tint = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
        }
    }

    if (mostrarFormulario) {
        AceiteFormDialog(
            viewModel = viewModel,
            onDismiss = { mostrarFormulario = false },
            onGuardado = { mostrarFormulario = false }
        )
    }

    aceiteAEliminar?.let { aceite ->
        AlertDialog(
            onDismissRequest = { aceiteAEliminar = null },
            title = { Text("Eliminar aceite") },
            text = { Text("¿Eliminar \"${aceite.marca} ${aceite.viscosidad}\" del catálogo?") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.eliminar(aceite)
                    aceiteAEliminar = null
                }) { Text("Eliminar") }
            },
            dismissButton = {
                TextButton(onClick = { aceiteAEliminar = null }) { Text("Cancelar") }
            }
        )
    }
}

@Composable
private fun AceiteFormDialog(
    viewModel: AceiteViewModel,
    onDismiss: () -> Unit,
    onGuardado: () -> Unit
) {
    val estado = viewModel.formState

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (estado.id == null) "Nuevo aceite" else "Editar aceite") },
        text = {
            Column {
                TipoAceiteSelector(
                    seleccionado = estado.tipo,
                    onSeleccionar = { viewModel.actualizarCampo { s -> s.copy(tipo = it) } }
                )
                androidx.compose.foundation.layout.Spacer(Modifier.size(8.dp))
                OutlinedTextField(
                    value = estado.marca,
                    onValueChange = { valor -> viewModel.actualizarCampo { it.copy(marca = valor) } },
                    label = { Text("Marca") },
                    modifier = Modifier.fillMaxWidth()
                )
                androidx.compose.foundation.layout.Spacer(Modifier.size(8.dp))
                OutlinedTextField(
                    value = estado.viscosidad,
                    onValueChange = { valor -> viewModel.actualizarCampo { it.copy(viscosidad = valor) } },
                    label = { Text("Viscosidad (ej. 5W30)") },
                    modifier = Modifier.fillMaxWidth()
                )
                estado.error?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 8.dp))
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { viewModel.guardar(onGuardado) }) { Text("Guardar") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}

@Composable
private fun TipoAceiteSelector(
    seleccionado: TipoAceite,
    onSeleccionar: (TipoAceite) -> Unit
) {
    Column {
        Text("Tipo de aceite", style = MaterialTheme.typography.bodyMedium)
        androidx.compose.foundation.layout.Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(top = 4.dp)
        ) {
            TipoAceite.entries.forEach { tipo ->
                val seleccionadoActual = seleccionado == tipo
                Card(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { onSeleccionar(tipo) },
                    colors = if (seleccionadoActual) {
                        androidx.compose.material3.CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer
                        )
                    } else {
                        androidx.compose.material3.CardDefaults.cardColors()
                    }
                ) {
                    Text(
                        nombreTipo(tipo),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(vertical = 10.dp).fillMaxWidth(),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                }
            }
        }
    }
}

private fun nombreTipo(tipo: TipoAceite): String = when (tipo) {
    TipoAceite.MINERAL -> "Mineral"
    TipoAceite.SEMISINTETICO -> "Semisintético"
    TipoAceite.SINTETICO -> "Sintético"
}
