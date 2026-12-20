package com.savila.motoapp.ui.dashboard

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.LocalGasStation
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.savila.motoapp.di.GenericViewModelFactory
import com.savila.motoapp.data.sync.CalculoPlan
import com.savila.motoapp.data.sync.EstadoPlan

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen() {
    val appContext = LocalContext.current.applicationContext
    val viewModel: DashboardViewModel = viewModel(
        factory = GenericViewModelFactory { container ->
            DashboardViewModel(
                vehiculoRepository = container.vehiculoRepository,
                mantenimientoRepository = container.mantenimientoRepository,
                configuracionRepository = container.configuracionRepository,
                appContext = appContext,
                container = container
            )
        }
    )
    val ui by viewModel.estado.collectAsState()

    Scaffold(topBar = { TopAppBar(title = { Text("Inicio") }) }) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (!ui.hayVehiculo) {
                Text(
                    "Registra un vehículo en la pestaña Perfil para ver tu resumen aquí.",
                    style = MaterialTheme.typography.bodyLarge
                )
                return@Column
            }

            Text(
                ui.nombreVehiculo,
                style = MaterialTheme.typography.headlineLarge,
                modifier = Modifier.padding(top = 4.dp)
            )

            val destacado = ui.destacado
            if (destacado == null) {
                EstadisticaMini(
                    icono = Icons.Filled.Speed,
                    titulo = "Kilometraje actual",
                    valor = "${"%.0f".format(ui.kilometrajeActual)} km",
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    "Crea un plan de mantenimiento en la pestaña Mantenimiento (por ejemplo, cambio de aceite " +
                        "cada 3 000 km) para ver aquí cuándo toca y recibir avisos.",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(top = 8.dp)
                )
            } else {
                // Tarjeta principal: el plan más urgente
                val e = destacado.estado
                val colorFondo = when (e.estado) {
                    EstadoPlan.VENCIDO -> Color(0xFFF8D7DA)
                    EstadoPlan.PROXIMO -> Color(0xFFFFF3CD)
                    else -> MaterialTheme.colorScheme.primaryContainer
                }
                val textoEstado = when (e.estado) {
                    EstadoPlan.VENCIDO -> "Mantenimiento vencido"
                    EstadoPlan.PROXIMO -> "Próximo a vencer"
                    else -> "Todo al día"
                }
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = colorFondo)
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(textoEstado, style = MaterialTheme.typography.titleMedium, color = Color.Black)
                        Text(destacado.plan.nombre, style = MaterialTheme.typography.headlineMedium, color = Color.Black)
                        Text(CalculoPlan.describir(e), style = MaterialTheme.typography.titleMedium, color = Color.Black)
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                    EstadisticaMini(
                        icono = Icons.Filled.Speed,
                        titulo = "Kilometraje actual",
                        valor = "${"%.0f".format(ui.kilometrajeActual)} km",
                        modifier = Modifier.weight(1f)
                    )
                    EstadisticaMini(
                        icono = Icons.Filled.CalendarMonth,
                        titulo = "Último mantenimiento",
                        valor = ui.ultimoMantenimiento ?: "—",
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                    EstadisticaMini(
                        icono = Icons.Filled.LocalGasStation,
                        titulo = "Vencidos / próximos",
                        valor = "${ui.vencidos} / ${ui.proximos}",
                        modifier = Modifier.weight(1f)
                    )
                    EstadisticaMini(
                        icono = Icons.Filled.TrendingUp,
                        titulo = "Planes activos",
                        valor = "${ui.cantidadPlanes}",
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun EstadisticaMini(
    icono: ImageVector,
    titulo: String,
    valor: String,
    modifier: Modifier = Modifier
) {
    Card(modifier = modifier) {
        Column(modifier = Modifier.fillMaxWidth().padding(14.dp)) {
            Icon(
                icono,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(bottom = 6.dp)
            )
            Text(titulo, style = MaterialTheme.typography.bodyMedium)
            Text(
                valor,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1
            )
        }
    }
}
