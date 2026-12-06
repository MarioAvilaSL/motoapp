package com.savila.controlaceite.ui.vehiculos

import androidx.compose.runtime.Composable
import com.savila.controlaceite.data.local.entity.VehiculoEntity

/**
 * Pantalla "Perfil/Ajustes" del documento: administra vehículos y da acceso
 * a Configuración (RF16-RF18) desde el ícono de la barra superior.
 */
@Composable
fun PerfilScreen(
    viewModel: VehiculoViewModel,
    onAgregarVehiculo: () -> Unit,
    onEditarVehiculo: (VehiculoEntity) -> Unit,
    onAbrirConfiguracion: () -> Unit
) {
    VehiculoListScreen(
        viewModel = viewModel,
        onAgregar = onAgregarVehiculo,
        onEditar = onEditarVehiculo,
        onAbrirConfiguracion = onAbrirConfiguracion
    )
}
