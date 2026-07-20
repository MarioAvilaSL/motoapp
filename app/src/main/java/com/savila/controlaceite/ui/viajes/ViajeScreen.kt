package com.savila.controlaceite.ui.viajes

import android.Manifest
import android.content.pm.PackageManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.viewmodel.compose.viewModel
import com.savila.controlaceite.data.repository.ConfiguracionRepository
import com.savila.controlaceite.data.repository.ViajeRepository
import com.savila.controlaceite.di.GenericViewModelFactory

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ViajeScreen() {
    val context = LocalContext.current
    val appContext = context.applicationContext

    val viewModel: ViajeViewModel = viewModel(
        factory = GenericViewModelFactory { container ->
            ViajeViewModel(container.viajeRepository, container.configuracionRepository, appContext)
        }
    )

    val rastreando by viewModel.tracker.rastreando.collectAsState()
    val distanciaMetros by viewModel.tracker.distanciaMetros.collectAsState()
    val velocidad by viewModel.tracker.velocidadActualKmh.collectAsState()
    val vehiculoActivoId by viewModel.vehiculoActivoId.collectAsState()

    var permisoConcedido by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
        )
    }

    val lanzadorPermiso = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { concedido ->
        permisoConcedido = concedido
        if (concedido) viewModel.iniciarViaje()
    }

    var mostrarDialogoManual by remember { mutableStateOf(false) }

    Scaffold(
        topBar = { TopAppBar(title = { Text("Viajes") }) }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            if (vehiculoActivoId == null) {
                Text(
                    "Selecciona un vehículo activo en la pestaña Perfil antes de iniciar un viaje.",
                    style = MaterialTheme.typography.bodyLarge
                )
                return@Column
            }

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("Distancia recorrida", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        "%.2f km".format(distanciaMetros / 1000.0),
                        style = MaterialTheme.typography.headlineLarge
                    )
                    if (rastreando) {
                        Text(
                            "%.0f km/h".format(velocidad),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            androidx.compose.foundation.layout.Spacer(Modifier.padding(16.dp))

            if (!rastreando) {
                Button(
                    onClick = {
                        if (permisoConcedido) {
                            viewModel.iniciarViaje()
                        } else {
                            lanzadorPermiso.launch(Manifest.permission.ACCESS_FINE_LOCATION)
                        }
                    },
                    modifier = Modifier.size(140.dp),
                    shape = CircleShape
                ) {
                    Text("Iniciar\nviaje", textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                }
            } else {
                Button(
                    onClick = { viewModel.finalizarViaje() },
                    modifier = Modifier.size(140.dp),
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Finalizar\nviaje", textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                }
            }

            if (!rastreando) {
                androidx.compose.material3.TextButton(
                    onClick = { mostrarDialogoManual = true },
                    modifier = Modifier.padding(top = 12.dp)
                ) {
                    Text("Agregar viaje manualmente")
                }
            }

            viewModel.mensaje?.let { texto ->
                LaunchedEffect(texto) {
                    kotlinx.coroutines.delay(3000)
                    viewModel.limpiarMensaje()
                }
                Text(
                    texto,
                    modifier = Modifier.padding(top = 20.dp),
                    color = MaterialTheme.colorScheme.primary
                )
            }

            if (!permisoConcedido) {
                Text(
                    "Se necesita permiso de ubicación para medir la distancia recorrida por GPS.",
                    modifier = Modifier.padding(top = 20.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
            }
        }
    }

    if (mostrarDialogoManual) {
        DialogoViajeManual(
            onDismiss = { mostrarDialogoManual = false },
            onConfirmar = { km ->
                viewModel.registrarViajeManual(km)
                mostrarDialogoManual = false
            }
        )
    }
}

@Composable
private fun DialogoViajeManual(
    onDismiss: () -> Unit,
    onConfirmar: (Double) -> Unit
) {
    var texto by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Agregar viaje manual") },
        text = {
            Column {
                Text(
                    "Ingresa la distancia recorrida si prefieres no usar el GPS.",
                    style = MaterialTheme.typography.bodyMedium
                )
                androidx.compose.foundation.layout.Spacer(Modifier.padding(top = 8.dp))
                OutlinedTextField(
                    value = texto,
                    onValueChange = { valor -> texto = valor.filter { it.isDigit() || it == '.' } },
                    label = { Text("Distancia (km)") },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                texto.toDoubleOrNull()?.let { onConfirmar(it) }
            }) { Text("Guardar") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}
