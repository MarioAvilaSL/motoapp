package com.savila.motoapp.ui.cuenta

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.Button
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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.savila.motoapp.di.GenericViewModelFactory
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CuentaScreen(onVolver: () -> Unit) {
    val viewModel: CuentaViewModel = viewModel(
        factory = GenericViewModelFactory { c ->
            CuentaViewModel(c.sesionStore, c.apiClient, c.syncRepository, c.vehiculoDao, c.planDao, c.registroDao, c.piezaDao)
        }
    )
    val sesion by viewModel.estadoSesion.collectAsState()
    val pendientes by viewModel.pendientes.collectAsState()
    val conError by viewModel.conError.collectAsState()
    val form = viewModel.form

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Cuenta y sincronización") },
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
            // Estado
            Text(
                if (sesion.conSesion) "Sesión iniciada como ${sesion.email}" else "Sin sesión: la app funciona solo en este teléfono.",
                style = MaterialTheme.typography.titleMedium
            )
            if (sesion.ultimaSync > 0) {
                Text(
                    "Última sincronización: " + DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(sesion.ultimaSync)),
                    style = MaterialTheme.typography.bodyMedium
                )
            }
            Text(
                when {
                    pendientes == 0 -> "Todo está sincronizado."
                    pendientes == 1 -> "1 cambio pendiente de enviar."
                    else -> "$pendientes cambios pendientes de enviar."
                },
                style = MaterialTheme.typography.bodyMedium
            )
            if (conError > 0) {
                Text(
                    "$conError con un cambio rechazado por el servidor: ábrelo, corrígelo y guárdalo de nuevo.",
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium
                )
            }

            // Datos de la cuenta
            OutlinedTextField(
                value = form.servidor,
                onValueChange = { v -> viewModel.actualizar { it.copy(servidor = v) } },
                label = { Text("Dirección del servidor") },
                placeholder = { Text("http://192.168.1.10:3000") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                modifier = Modifier.fillMaxWidth().padding(top = 20.dp)
            )
            OutlinedTextField(
                value = form.email,
                onValueChange = { v -> viewModel.actualizar { it.copy(email = v) } },
                label = { Text("Correo") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
            )
            OutlinedTextField(
                value = form.clave,
                onValueChange = { v -> viewModel.actualizar { it.copy(clave = v) } },
                label = { Text("Contraseña") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
            )

            Row(modifier = Modifier.fillMaxWidth().padding(top = 16.dp)) {
                Button(
                    onClick = viewModel::iniciarSesion,
                    enabled = !form.trabajando,
                    modifier = Modifier.weight(1f).padding(end = 8.dp)
                ) { Text("Iniciar sesión") }
                OutlinedButton(
                    onClick = viewModel::crearCuenta,
                    enabled = !form.trabajando,
                    modifier = Modifier.weight(1f)
                ) { Text("Crear cuenta") }
            }

            if (sesion.conSesion) {
                Button(
                    onClick = viewModel::sincronizarAhora,
                    enabled = !form.trabajando,
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
                ) { Text(if (form.trabajando) "Sincronizando…" else "Sincronizar ahora") }
                OutlinedButton(
                    onClick = viewModel::cerrarSesion,
                    enabled = !form.trabajando,
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
                ) { Text("Cerrar sesión") }
            }

            form.mensaje?.let {
                Text(
                    it,
                    color = if (form.esError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = 16.dp)
                )
            }

            Text(
                "Los cambios se envían solos cuando hay conexión. La conexión usa http: úsala solo en tu red de confianza.",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(top = 24.dp)
            )
        }
    }
}
