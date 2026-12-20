package com.savila.motoapp.ui.vehiculos

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.Button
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.savila.motoapp.data.local.entity.TipoVehiculo

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VehiculoFormScreen(
    viewModel: VehiculoViewModel,
    esEdicion: Boolean,
    onVolver: () -> Unit
) {
    val estado = viewModel.formState

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (esEdicion) "Editar vehículo" else "Nuevo vehículo") },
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
            OutlinedTextField(
                value = estado.nombre,
                onValueChange = { valor -> viewModel.actualizarCampo { it.copy(nombre = valor) } },
                label = { Text("Nombre del vehículo") },
                modifier = Modifier.fillMaxWidth()
            )
            androidx.compose.foundation.layout.Spacer(Modifier.padding(6.dp))

            TipoDropdown(
                seleccionado = estado.tipo,
                onSeleccionar = { valor -> viewModel.actualizarCampo { it.copy(tipo = valor) } }
            )
            androidx.compose.foundation.layout.Spacer(Modifier.padding(6.dp))

            OutlinedTextField(
                value = estado.marca,
                onValueChange = { valor -> viewModel.actualizarCampo { it.copy(marca = valor) } },
                label = { Text("Marca") },
                modifier = Modifier.fillMaxWidth()
            )
            androidx.compose.foundation.layout.Spacer(Modifier.padding(6.dp))

            OutlinedTextField(
                value = estado.modelo,
                onValueChange = { valor -> viewModel.actualizarCampo { it.copy(modelo = valor) } },
                label = { Text("Modelo") },
                modifier = Modifier.fillMaxWidth()
            )
            androidx.compose.foundation.layout.Spacer(Modifier.padding(6.dp))

            OutlinedTextField(
                value = estado.anio,
                onValueChange = { valor -> viewModel.actualizarCampo { it.copy(anio = valor.filter { c -> c.isDigit() }) } },
                label = { Text("Año") },
                modifier = Modifier.fillMaxWidth()
            )
            androidx.compose.foundation.layout.Spacer(Modifier.padding(6.dp))

            OutlinedTextField(
                value = estado.cilindrada,
                onValueChange = { valor -> viewModel.actualizarCampo { it.copy(cilindrada = valor) } },
                label = { Text("Cilindrada (cc, opcional)") },
                modifier = Modifier.fillMaxWidth()
            )
            androidx.compose.foundation.layout.Spacer(Modifier.padding(6.dp))

            OutlinedTextField(
                value = estado.placa,
                onValueChange = { valor -> viewModel.actualizarCampo { it.copy(placa = valor) } },
                label = { Text("Placa (opcional)") },
                modifier = Modifier.fillMaxWidth()
            )
            androidx.compose.foundation.layout.Spacer(Modifier.padding(6.dp))

            OutlinedTextField(
                value = estado.fechaAdquisicion,
                onValueChange = { valor -> viewModel.actualizarCampo { it.copy(fechaAdquisicion = valor) } },
                label = { Text("Fecha de adquisición (AAAA-MM-DD, opcional)") },
                modifier = Modifier.fillMaxWidth()
            )
            androidx.compose.foundation.layout.Spacer(Modifier.padding(6.dp))

            OutlinedTextField(
                value = estado.kilometrajeInicial,
                onValueChange = { valor ->
                    viewModel.actualizarCampo { it.copy(kilometrajeInicial = valor.filter { c -> c.isDigit() || c == '.' }) }
                },
                label = { Text("Kilometraje inicial") },
                enabled = !esEdicion, // el km actual se gestiona luego vía viajes/mantenimientos
                modifier = Modifier.fillMaxWidth()
            )
            androidx.compose.foundation.layout.Spacer(Modifier.padding(6.dp))

            OutlinedTextField(
                value = estado.aceiteRecomendado,
                onValueChange = { valor -> viewModel.actualizarCampo { it.copy(aceiteRecomendado = valor) } },
                label = { Text("Aceite recomendado (opcional)") },
                modifier = Modifier.fillMaxWidth()
            )
            androidx.compose.foundation.layout.Spacer(Modifier.padding(6.dp))

            OutlinedTextField(
                value = estado.capacidadAceiteL,
                onValueChange = { valor -> viewModel.actualizarCampo { it.copy(capacidadAceiteL = valor) } },
                label = { Text("Capacidad de aceite en litros (opcional)") },
                modifier = Modifier.fillMaxWidth()
            )
            androidx.compose.foundation.layout.Spacer(Modifier.padding(6.dp))

            OutlinedTextField(
                value = estado.notas,
                onValueChange = { valor -> viewModel.actualizarCampo { it.copy(notas = valor) } },
                label = { Text("Notas (opcional)") },
                modifier = Modifier.fillMaxWidth()
            )
            androidx.compose.foundation.layout.Spacer(Modifier.padding(6.dp))

            estado.error?.let {
                Text(
                    it,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(top = 12.dp)
                )
            }

            Button(
                onClick = { viewModel.guardar(onVolver) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 20.dp)
            ) {
                Text(if (esEdicion) "Guardar cambios" else "Registrar vehículo")
            }
        }
    }
}

@Composable
private fun TipoDropdown(
    seleccionado: TipoVehiculo,
    onSeleccionar: (TipoVehiculo) -> Unit
) {
    var expandido by remember { mutableStateOf(false) }

    // Usamos DropdownMenu (API estable, sin cambios entre versiones de Material3)
    // en vez de ExposedDropdownMenuBox, cuya API experimental cambia seguido de versión
    // a versión y puede romper la compilación según el BOM que resuelva Gradle.
    Box(modifier = Modifier.fillMaxWidth()) {
        OutlinedTextField(
            value = if (seleccionado == TipoVehiculo.AUTOMOVIL) "Automóvil" else "Motocicleta",
            onValueChange = {},
            readOnly = true,
            label = { Text("Tipo de vehículo") },
            trailingIcon = { Icon(Icons.Filled.ArrowDropDown, contentDescription = null) },
            modifier = Modifier.fillMaxWidth()
        )
        // Overlay transparente: captura el toque para abrir el menú sin
        // deshabilitar visualmente el campo (enabled = false lo pondría gris).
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
            DropdownMenuItem(
                text = { Text("Automóvil") },
                onClick = { onSeleccionar(TipoVehiculo.AUTOMOVIL); expandido = false }
            )
            DropdownMenuItem(
                text = { Text("Motocicleta") },
                onClick = { onSeleccionar(TipoVehiculo.MOTOCICLETA); expandido = false }
            )
        }
    }
}
