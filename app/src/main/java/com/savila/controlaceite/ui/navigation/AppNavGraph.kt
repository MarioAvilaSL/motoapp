package com.savila.controlaceite.ui.navigation

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.savila.controlaceite.di.GenericViewModelFactory
import com.savila.controlaceite.ui.aceites.AceiteScreen
import com.savila.controlaceite.ui.configuracion.ConfiguracionScreen
import com.savila.controlaceite.ui.dashboard.DashboardScreen
import com.savila.controlaceite.ui.estadisticas.EstadisticasScreen
import com.savila.controlaceite.ui.mantenimiento.MantenimientoFormScreen
import com.savila.controlaceite.ui.mantenimiento.MantenimientoScreen
import com.savila.controlaceite.ui.mantenimiento.MantenimientoViewModel
import com.savila.controlaceite.ui.vehiculos.PerfilScreen
import com.savila.controlaceite.ui.vehiculos.VehiculoFormScreen
import com.savila.controlaceite.ui.vehiculos.VehiculoViewModel
import com.savila.controlaceite.ui.viajes.ViajeScreen

private const val RUTA_MANTENIMIENTO_FORM = "mantenimiento_form"
private const val RUTA_CONFIGURACION = "configuracion"
private const val RUTA_ACEITES = "aceites"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppNavGraph() {
    val navController = rememberNavController()
    val appContext = LocalContext.current.applicationContext

    // ViewModels compartidos entre pantallas hermanas (lista <-> formulario)
    val vehiculoViewModel: VehiculoViewModel = viewModel(
        factory = GenericViewModelFactory { container ->
            VehiculoViewModel(container.vehiculoRepository, container.configuracionRepository)
        }
    )
    val mantenimientoViewModel: MantenimientoViewModel = viewModel(
        factory = GenericViewModelFactory { container ->
            MantenimientoViewModel(
                repository = container.mantenimientoRepository,
                vehiculoRepository = container.vehiculoRepository,
                aceiteRepository = container.aceiteRepository,
                configuracionRepository = container.configuracionRepository
            )
        }
    )

    val backStackEntry by navController.currentBackStackEntryAsState()
    val rutaActual = backStackEntry?.destination?.route
    val mostrarBarraInferior = rutaActual in itemsBarraInferior.map { it.ruta }

    Scaffold(
        bottomBar = {
            if (mostrarBarraInferior) {
                NavigationBar {
                    val destinoActual = backStackEntry?.destination
                    itemsBarraInferior.forEach { pantalla ->
                        NavigationBarItem(
                            selected = destinoActual?.hierarchy?.any { it.route == pantalla.ruta } == true,
                            onClick = {
                                navController.navigate(pantalla.ruta) {
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(pantalla.icono, contentDescription = pantalla.etiqueta) },
                            label = { Text(pantalla.etiqueta) }
                        )
                    }
                }
            }
        }
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = Pantalla.Inicio.ruta,
            modifier = Modifier.padding(padding)
        ) {
            composable(Pantalla.Inicio.ruta) {
                DashboardScreen()
            }
            composable(Pantalla.Viajes.ruta) {
                ViajeScreen()
            }
            composable(Pantalla.Mantenimiento.ruta) {
                MantenimientoScreen(
                    viewModel = mantenimientoViewModel,
                    onAgregar = { navController.navigate(RUTA_MANTENIMIENTO_FORM) }
                )
            }
            composable(Pantalla.Estadisticas.ruta) {
                EstadisticasScreen()
            }
            composable(Pantalla.Perfil.ruta) {
                PerfilScreen(
                    viewModel = vehiculoViewModel,
                    onAgregarVehiculo = {
                        vehiculoViewModel.limpiarFormulario()
                        navController.navigate("$RUTA_VEHICULO_FORM?vehiculoId=-1")
                    },
                    onEditarVehiculo = { vehiculo ->
                        vehiculoViewModel.cargarParaEditar(vehiculo)
                        navController.navigate("$RUTA_VEHICULO_FORM?vehiculoId=${vehiculo.id}")
                    },
                    onAbrirConfiguracion = { navController.navigate(RUTA_CONFIGURACION) }
                )
            }
            composable(
                route = RUTA_VEHICULO_FORM_CON_ID,
                arguments = listOf(navArgument("vehiculoId") {
                    type = NavType.LongType
                    defaultValue = -1L
                })
            ) { entry ->
                val vehiculoId = entry.arguments?.getLong("vehiculoId") ?: -1L
                VehiculoFormScreen(
                    viewModel = vehiculoViewModel,
                    esEdicion = vehiculoId != -1L,
                    onVolver = { navController.popBackStack() }
                )
            }
            composable(RUTA_MANTENIMIENTO_FORM) {
                val kmActual by mantenimientoViewModel.kilometrajeActualVehiculo.collectAsState()
                MantenimientoFormScreen(
                    viewModel = mantenimientoViewModel,
                    kilometrajeActualVehiculo = kmActual,
                    onVolver = { navController.popBackStack() }
                )
            }
            composable(RUTA_CONFIGURACION) {
                ConfiguracionScreen(
                    onVolver = { navController.popBackStack() },
                    onAbrirCatalogoAceites = { navController.navigate(RUTA_ACEITES) }
                )
            }
            composable(RUTA_ACEITES) {
                AceiteScreen(onVolver = { navController.popBackStack() })
            }
        }
    }
}
