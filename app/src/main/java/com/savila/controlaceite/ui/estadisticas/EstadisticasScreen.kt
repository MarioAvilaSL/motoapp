package com.savila.controlaceite.ui.estadisticas

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocalGasStation
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material.icons.filled.Water
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.savila.controlaceite.di.GenericViewModelFactory

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EstadisticasScreen() {
    val viewModel: EstadisticasViewModel = viewModel(
        factory = GenericViewModelFactory { container ->
            EstadisticasViewModel(
                vehiculoRepository = container.vehiculoRepository,
                mantenimientoRepository = container.mantenimientoRepository,
                aceiteRepository = container.aceiteRepository,
                configuracionRepository = container.configuracionRepository
            )
        }
    )
    val estado by viewModel.estado.collectAsState()

    Scaffold(topBar = { TopAppBar(title = { Text("Estadísticas") }) }) { padding ->
        if (!estado.hayVehiculoActivo) {
            Column(
                modifier = Modifier.fillMaxSize().padding(padding).padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text("Selecciona un vehículo activo para ver sus estadísticas.")
            }
            return@Scaffold
        }

        Column(
            modifier = Modifier.fillMaxSize().padding(padding).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            EstadisticaCard(
                icono = Icons.Filled.Timeline,
                titulo = "Kilómetros totales recorridos",
                valor = "${"%.1f".format(estado.kmTotalesRecorridos)} km"
            )
            EstadisticaCard(
                icono = Icons.Filled.Water,
                titulo = "Cambios de aceite realizados",
                valor = "${estado.numeroCambios}"
            )
            EstadisticaCard(
                icono = Icons.Filled.Speed,
                titulo = "Kilómetros promedio entre cambios",
                valor = if (estado.numeroCambios > 0) "${"%.1f".format(estado.kmPromedioEntreCambios)} km" else "Sin datos aún"
            )
            EstadisticaCard(
                icono = Icons.Filled.LocalGasStation,
                titulo = "Tipo de aceite más utilizado",
                valor = estado.aceiteMasUtilizado ?: "Sin datos aún"
            )
        }
    }
}

@Composable
private fun EstadisticaCard(icono: ImageVector, titulo: String, valor: String) {
    Card(modifier = Modifier.fillMaxWidth()) {
        androidx.compose.foundation.layout.Row(
            modifier = Modifier.fillMaxWidth().padding(18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icono, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(end = 16.dp))
            Column {
                Text(titulo, style = MaterialTheme.typography.bodyMedium)
                Text(valor, style = MaterialTheme.typography.headlineLarge)
            }
        }
    }
}
