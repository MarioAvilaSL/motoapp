package com.savila.motoapp.ui.configuracion

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.LocalGasStation
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Divider
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.savila.motoapp.di.GenericViewModelFactory
import com.savila.motoapp.util.RespaldoHelper
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConfiguracionScreen(
    onVolver: () -> Unit,
    onAbrirCatalogoAceites: () -> Unit,
    onAbrirCuenta: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val viewModel: ConfiguracionViewModel = viewModel(
        factory = GenericViewModelFactory { container -> ConfiguracionViewModel(container.configuracionRepository) }
    )

    val kmEntreCambios by viewModel.kmEntreCambios.collectAsState()
    val kmAviso by viewModel.kmAvisoRecordatorio.collectAsState()

    var textoKmEntreCambios by remember { mutableStateOf("") }
    var textoKmAviso by remember { mutableStateOf("") }
    var camposCargados by remember { mutableStateOf(false) }
    var mensajeRespaldo by remember { mutableStateOf<String?>(null) }

    // Se cargan los valores guardados UNA sola vez (al llegar el primer valor real de
    // DataStore). Antes esto se repetía en cada recomposición y competía con el guardado
    // automático por cada tecla, provocando que el campo "volviera" al valor anterior
    // mientras el usuario todavía estaba escribiendo uno nuevo.
    LaunchedEffect(kmEntreCambios, kmAviso) {
        if (!camposCargados) {
            textoKmEntreCambios = kmEntreCambios.toInt().toString()
            textoKmAviso = kmAviso.toInt().toString()
            camposCargados = true
        }
    }

    val lanzadorExportar = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val resultado = RespaldoHelper.exportar(context, uri)
                mensajeRespaldo = if (resultado.isSuccess) "Respaldo exportado correctamente"
                else "Error al exportar: ${resultado.exceptionOrNull()?.message}"
            }
        }
    }

    val lanzadorImportar = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val resultado = RespaldoHelper.importar(context, uri)
                mensajeRespaldo = if (resultado.isSuccess) "Datos importados. Cierra y vuelve a abrir la app para verlos."
                else "Error al importar: ${resultado.exceptionOrNull()?.message}"
            }
        }
    }

    LaunchedEffect(mensajeRespaldo) {
        mensajeRespaldo?.let {
            Toast.makeText(context, it, Toast.LENGTH_LONG).show()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Configuración") },
                navigationIcon = {
                    IconButton(onClick = onVolver) {
                        Icon(Icons.Filled.ArrowBack, contentDescription = "Volver")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            SeccionTitulo(Icons.Filled.NotificationsActive, "Recordatorios")

            OutlinedTextField(
                value = textoKmEntreCambios,
                onValueChange = { valor -> textoKmEntreCambios = valor.filter { it.isDigit() } },
                label = { Text("Km por defecto entre cambios") },
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = textoKmAviso,
                onValueChange = { valor -> textoKmAviso = valor.filter { it.isDigit() } },
                label = { Text("Avisar cuando falten (km)") },
                modifier = Modifier.fillMaxWidth()
            )

            Text("Unidad de distancia: kilómetros (km)", style = MaterialTheme.typography.bodyMedium)

            Button(
                onClick = {
                    val nuevoKmEntreCambios = textoKmEntreCambios.toDoubleOrNull()
                    val nuevoKmAviso = textoKmAviso.toDoubleOrNull()
                    if (nuevoKmEntreCambios == null || nuevoKmEntreCambios <= 0) {
                        mensajeRespaldo = "Ingresa un valor válido para km entre cambios"
                        return@Button
                    }
                    if (nuevoKmAviso == null || nuevoKmAviso <= 0) {
                        mensajeRespaldo = "Ingresa un valor válido para el aviso"
                        return@Button
                    }
                    viewModel.actualizarKmEntreCambios(nuevoKmEntreCambios)
                    viewModel.actualizarKmAvisoRecordatorio(nuevoKmAviso)
                    mensajeRespaldo = "Configuración guardada"
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Guardar cambios") }

            Divider()

            SeccionTitulo(Icons.Filled.Sync, "Cuenta")
            Card(modifier = Modifier.fillMaxWidth().clickable { onAbrirCuenta() }) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Filled.Sync, contentDescription = null, modifier = Modifier.padding(end = 12.dp))
                    Text("Cuenta y sincronización", modifier = Modifier.weight(1f))
                    Icon(Icons.Filled.ChevronRight, contentDescription = null)
                }
            }

            Divider()

            SeccionTitulo(Icons.Filled.LocalGasStation, "Catálogo")
            Card(modifier = Modifier.fillMaxWidth().clickable { onAbrirCatalogoAceites() }) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Filled.LocalGasStation, contentDescription = null, modifier = Modifier.padding(end = 12.dp))
                    Text("Administrar tipos de aceite", modifier = Modifier.weight(1f))
                    Icon(Icons.Filled.ChevronRight, contentDescription = null)
                }
            }

            Divider()

            SeccionTitulo(Icons.Filled.CloudUpload, "Respaldo local")
            Text(
                "Exporta un archivo con toda tu información para conservarla al cambiar de dispositivo, o restaura un respaldo anterior.",
                style = MaterialTheme.typography.bodyMedium
            )
            OutlinedButton(
                onClick = { lanzadorExportar.launch("motoapp_respaldo.db") },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Exportar respaldo") }

            OutlinedButton(
                onClick = { lanzadorImportar.launch(arrayOf("*/*")) },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Importar respaldo") }
        }
    }
}

@Composable
private fun SeccionTitulo(icono: androidx.compose.ui.graphics.vector.ImageVector, texto: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            icono,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(end = 8.dp)
        )
        Text(texto, style = MaterialTheme.typography.titleMedium)
    }
}
