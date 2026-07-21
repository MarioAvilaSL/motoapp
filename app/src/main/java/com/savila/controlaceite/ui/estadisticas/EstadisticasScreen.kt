package com.savila.controlaceite.ui.estadisticas

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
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
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Cuadrícula 2x2, mismo lenguaje visual que el Dashboard
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                EstadisticaCard(
                    icono = Icons.Filled.Timeline,
                    titulo = "Km totales",
                    valor = "${"%.0f".format(estado.kmTotalesRecorridos)} km",
                    modifier = Modifier.weight(1f)
                )
                EstadisticaCard(
                    icono = Icons.Filled.Water,
                    titulo = "Cambios realizados",
                    valor = "${estado.numeroCambios}",
                    modifier = Modifier.weight(1f)
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                EstadisticaCard(
                    icono = Icons.Filled.Speed,
                    titulo = "Promedio entre cambios",
                    valor = if (estado.numeroCambios > 0) "${"%.0f".format(estado.kmPromedioEntreCambios)} km" else "—",
                    modifier = Modifier.weight(1f)
                )
                EstadisticaCard(
                    icono = Icons.Filled.LocalGasStation,
                    titulo = "Aceite más usado",
                    valor = estado.aceiteMasUtilizado ?: "—",
                    modifier = Modifier.weight(1f)
                )
            }

            if (estado.intervalosKm.size >= 2) {
                Text("Km recorridos entre cada cambio", style = MaterialTheme.typography.titleMedium)
                Card(modifier = Modifier.fillMaxWidth()) {
                    GraficaBarras(
                        valores = estado.intervalosKm,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(180.dp)
                            .padding(16.dp)
                    )
                }
            }
        }
    }
}

/**
 * Gráfica de barras simple hecha con Canvas nativo de Compose (sin librerías externas,
 * para no depender de una API que pueda cambiar de versión a versión como pasó con
 * otros componentes de Material 3).
 */
@Composable
private fun GraficaBarras(valores: List<Double>, modifier: Modifier = Modifier) {
    val colorBarra = MaterialTheme.colorScheme.primary
    val colorLinea = MaterialTheme.colorScheme.outlineVariant
    val maximo = (valores.maxOrNull() ?: 1.0).coerceAtLeast(1.0)

    Canvas(modifier = modifier) {
        val ancho = size.width
        val alto = size.height
        val espacio = 8.dp.toPx()
        val anchoBarra = (ancho - espacio * (valores.size - 1)) / valores.size

        // Línea base
        drawLine(
            color = colorLinea,
            start = Offset(0f, alto),
            end = Offset(ancho, alto),
            strokeWidth = 2f
        )

        valores.forEachIndexed { index, valor ->
            val alturaBarra = (valor / maximo * (alto - 4.dp.toPx())).toFloat().coerceAtLeast(2f)
            val x = index * (anchoBarra + espacio)
            drawRoundRect(
                color = colorBarra,
                topLeft = Offset(x, alto - alturaBarra),
                size = Size(anchoBarra, alturaBarra),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(6f, 6f)
            )
        }
    }
}

@Composable
private fun EstadisticaCard(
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
            Text(titulo, style = MaterialTheme.typography.bodyMedium, maxLines = 1)
            Text(valor, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
        }
    }
}
