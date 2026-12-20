package com.savila.motoapp.ui.navigation

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.savila.motoapp.data.local.entity.VehiculoEntity
import com.savila.motoapp.di.GenericViewModelFactory
import com.savila.motoapp.ui.configuracion.ConfiguracionScreen
import com.savila.motoapp.ui.cuenta.CuentaScreen
import com.savila.motoapp.ui.dashboard.DashboardScreen
import com.savila.motoapp.ui.estadisticas.EstadisticasScreen
import com.savila.motoapp.ui.mantenimiento.MantenimientoScreen
import com.savila.motoapp.ui.mantenimiento.PlanFormScreen
import com.savila.motoapp.ui.mantenimiento.RegistroFormScreen
import com.savila.motoapp.ui.mantenimiento.MantenimientoViewModel
import com.savila.motoapp.ui.vehiculos.PerfilScreen
import com.savila.motoapp.ui.vehiculos.VehiculoFormScreen
import com.savila.motoapp.ui.vehiculos.VehiculoViewModel
import com.savila.motoapp.ui.viajes.ViajeScreen
import kotlinx.coroutines.launch

private const val RUTA_PRINCIPAL = "main"
private const val RUTA_PLAN_FORM = "plan_form"
private const val RUTA_REGISTRO_FORM = "registro_form"
private const val RUTA_CONFIGURACION = "configuracion"
private const val RUTA_CUENTA = "cuenta"

// Duración corta y consistente para todas las transiciones (RNF05: fluidez, sensación "iOS-like")
private const val DURACION_TRANSICION_MS = 260

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AppNavGraph() {
    val navController = rememberNavController()
    val appContext = LocalContext.current.applicationContext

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
                configuracionRepository = container.configuracionRepository
            )
        }
    )

    // Se recuerda a nivel de AppNavGraph (y no dentro del composable "main") para que
    // conserve la pestaña activa aunque se navegue a una pantalla hija y se regrese.
    val pagerState = rememberPagerState(pageCount = { itemsBarraInferior.size })

    val backStackEntry by navController.currentBackStackEntryAsState()
    val rutaActual = backStackEntry?.destination?.route
    val mostrarBarraInferior = rutaActual == RUTA_PRINCIPAL

    Scaffold(
        bottomBar = {
            if (mostrarBarraInferior) {
                BarraInferior(pagerState)
            }
        }
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = RUTA_PRINCIPAL,
            // consumeWindowInsets evita que las barras internas repitan el margen del sistema.
            modifier = Modifier.padding(padding).consumeWindowInsets(padding),
            // Transiciones por defecto para TODA la navegación (formularios, configuración, etc.):
            // deslizamiento horizontal + fundido, más fluido que el corte seco por defecto.
            enterTransition = {
                slideInHorizontally(
                    initialOffsetX = { ancho -> ancho },
                    animationSpec = tween(DURACION_TRANSICION_MS)
                ) + fadeIn(tween(DURACION_TRANSICION_MS))
            },
            exitTransition = {
                slideOutHorizontally(
                    targetOffsetX = { ancho -> -ancho / 4 },
                    animationSpec = tween(DURACION_TRANSICION_MS)
                ) + fadeOut(tween(DURACION_TRANSICION_MS))
            },
            popEnterTransition = {
                slideInHorizontally(
                    initialOffsetX = { ancho -> -ancho / 4 },
                    animationSpec = tween(DURACION_TRANSICION_MS)
                ) + fadeIn(tween(DURACION_TRANSICION_MS))
            },
            popExitTransition = {
                slideOutHorizontally(
                    targetOffsetX = { ancho -> ancho },
                    animationSpec = tween(DURACION_TRANSICION_MS)
                ) + fadeOut(tween(DURACION_TRANSICION_MS))
            }
        ) {
            composable(RUTA_PRINCIPAL) {
                // Las 5 pestañas viven en un solo Pager: permite cambiar de pestaña
                // tocando la barra inferior O deslizando el dedo (gesto), sincronizados.
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.fillMaxSize()
                ) { pagina ->
                    when (pagina) {
                        0 -> DashboardScreen()
                        1 -> ViajeScreen()
                        2 -> MantenimientoScreen(
                            viewModel = mantenimientoViewModel,
                            onNuevoPlan = {
                                mantenimientoViewModel.nuevoPlan()
                                navController.navigate(RUTA_PLAN_FORM)
                            },
                            onEditarPlan = { plan ->
                                mantenimientoViewModel.editarPlan(plan)
                                navController.navigate(RUTA_PLAN_FORM)
                            },
                            onNuevoRegistro = { plan ->
                                mantenimientoViewModel.nuevoRegistro(plan)
                                navController.navigate(RUTA_REGISTRO_FORM)
                            },
                            onEditarRegistro = { registro ->
                                mantenimientoViewModel.editarRegistro(registro)
                                navController.navigate(RUTA_REGISTRO_FORM)
                            }
                        )
                        3 -> EstadisticasScreen()
                        4 -> PerfilScreen(
                            viewModel = vehiculoViewModel,
                            onAgregarVehiculo = {
                                vehiculoViewModel.limpiarFormulario()
                                navController.navigate(RUTA_VEHICULO_FORM)
                            },
                            onEditarVehiculo = { vehiculo ->
                                vehiculoViewModel.cargarParaEditar(vehiculo)
                                navController.navigate("$RUTA_VEHICULO_FORM?vehiculoId=${vehiculo.id}")
                            },
                            onAbrirConfiguracion = { navController.navigate(RUTA_CONFIGURACION) }
                        )
                    }
                }
            }
            composable(
                route = RUTA_VEHICULO_FORM_CON_ID,
                arguments = listOf(navArgument("vehiculoId") {
                    type = NavType.StringType
                    defaultValue = ""
                })
            ) { entry ->
                val vehiculoId = entry.arguments?.getString("vehiculoId").orEmpty()
                VehiculoFormScreen(
                    viewModel = vehiculoViewModel,
                    esEdicion = vehiculoId.isNotEmpty(),
                    onVolver = { navController.popBackStack() }
                )
            }
            composable(RUTA_PLAN_FORM) {
                PlanFormScreen(viewModel = mantenimientoViewModel, onVolver = { navController.popBackStack() })
            }
            composable(RUTA_REGISTRO_FORM) {
                RegistroFormScreen(viewModel = mantenimientoViewModel, onVolver = { navController.popBackStack() })
            }
            composable(RUTA_CONFIGURACION) {
                ConfiguracionScreen(
                    onVolver = { navController.popBackStack() },
                    onAbrirCuenta = { navController.navigate(RUTA_CUENTA) }
                )
            }
            composable(RUTA_CUENTA) {
                CuentaScreen(onVolver = { navController.popBackStack() })
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BarraInferior(pagerState: PagerState) {
    val scope = rememberCoroutineScope()
    NavigationBar {
        itemsBarraInferior.forEachIndexed { index, pantalla ->
            NavigationBarItem(
                selected = pagerState.currentPage == index,
                onClick = {
                    scope.launch { pagerState.animateScrollToPage(index) }
                },
                icon = { Icon(pantalla.icono, contentDescription = pantalla.etiqueta) },
                label = { Text(pantalla.etiqueta) }
            )
        }
    }
}
