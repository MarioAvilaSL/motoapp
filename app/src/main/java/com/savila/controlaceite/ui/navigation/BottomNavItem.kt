package com.savila.controlaceite.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.ui.graphics.vector.ImageVector

sealed class Pantalla(val ruta: String, val etiqueta: String, val icono: ImageVector) {
    data object Inicio : Pantalla("inicio", "Inicio", Icons.Filled.Home)
    data object Viajes : Pantalla("viajes", "Viajes", Icons.Filled.DirectionsCar)
    data object Mantenimiento : Pantalla("mantenimiento", "Mantenimiento", Icons.Filled.Build)
    data object Estadisticas : Pantalla("estadisticas", "Estadísticas", Icons.Filled.BarChart)
    data object Perfil : Pantalla("perfil", "Perfil", Icons.Filled.Person)
}

val itemsBarraInferior = listOf(
    Pantalla.Inicio,
    Pantalla.Viajes,
    Pantalla.Mantenimiento,
    Pantalla.Estadisticas,
    Pantalla.Perfil
)

// Rutas adicionales fuera de la barra inferior
const val RUTA_VEHICULO_FORM = "vehiculo_form"
const val RUTA_VEHICULO_FORM_CON_ID = "vehiculo_form?vehiculoId={vehiculoId}"
