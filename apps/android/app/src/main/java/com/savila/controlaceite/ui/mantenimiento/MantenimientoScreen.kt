package com.savila.controlaceite.ui.mantenimiento

import androidx.compose.runtime.Composable

/** Pantalla raíz de la pestaña Mantenimiento: muestra el historial (RF07). */
@Composable
fun MantenimientoScreen(viewModel: MantenimientoViewModel, onAgregar: () -> Unit) {
    MantenimientoListScreen(viewModel = viewModel, onAgregar = onAgregar)
}
