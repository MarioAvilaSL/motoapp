package com.savila.motoapp.di

import android.content.Context
import com.savila.motoapp.data.local.AppDatabase
import com.savila.motoapp.data.remote.ApiClient
import com.savila.motoapp.data.remote.SesionStore
import com.savila.motoapp.data.repository.ConfiguracionRepository
import com.savila.motoapp.data.repository.MantenimientoRepository
import com.savila.motoapp.data.repository.VehiculoRepository
import com.savila.motoapp.data.repository.ViajeRepository
import com.savila.motoapp.data.sync.SyncRepository
import com.savila.motoapp.data.sync.SyncScheduler

/**
 * Contenedor manual de dependencias (Service Locator).
 * Se evita Hilt/Dagger para mantener el proyecto simple de compilar y depurar
 * en esta primera versión; se puede migrar a Hilt más adelante sin tocar la UI,
 * ya que los ViewModels solo dependen de estos repositorios.
 */
class AppContainer(context: Context) {

    private val database: AppDatabase = AppDatabase.getInstance(context)

    val sesionStore: SesionStore by lazy { SesionStore(context.applicationContext) }

    val apiClient: ApiClient by lazy { ApiClient(sesionStore) }

    val syncScheduler: SyncScheduler by lazy { SyncScheduler(context.applicationContext) }

    val syncRepository: SyncRepository by lazy {
        SyncRepository(
            database.vehiculoDao(), database.planDao(), database.registroDao(), database.piezaDao(),
            apiClient, sesionStore
        )
    }

    val planDao get() = database.planDao()
    val registroDao get() = database.registroDao()
    val piezaDao get() = database.piezaDao()

    /** Para los indicadores de la interfaz: cuántas motos esperan envío o tienen un error. */
    val vehiculoDao get() = database.vehiculoDao()

    val vehiculoRepository: VehiculoRepository by lazy {
        // Cada cambio local pide una sincronización; si no hay sesión o red, el trabajo espera o no hace nada.
        VehiculoRepository(database.vehiculoDao(), alCambiar = { syncScheduler.solicitar() })
    }

    val mantenimientoRepository: MantenimientoRepository by lazy {
        MantenimientoRepository(
            db = database,
            planDao = database.planDao(),
            registroDao = database.registroDao(),
            piezaDao = database.piezaDao(),
            vehiculoRepository = vehiculoRepository,
            alCambiar = { syncScheduler.solicitar() }
        )
    }

    val viajeRepository: ViajeRepository by lazy {
        ViajeRepository(database.viajeDao(), vehiculoRepository)
    }

    val configuracionRepository: ConfiguracionRepository by lazy {
        ConfiguracionRepository(context.applicationContext)
    }
}
