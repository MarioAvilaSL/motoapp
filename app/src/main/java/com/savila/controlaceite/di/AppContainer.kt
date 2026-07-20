package com.savila.controlaceite.di

import android.content.Context
import com.savila.controlaceite.data.local.AppDatabase
import com.savila.controlaceite.data.repository.AceiteRepository
import com.savila.controlaceite.data.repository.ConfiguracionRepository
import com.savila.controlaceite.data.repository.MantenimientoRepository
import com.savila.controlaceite.data.repository.VehiculoRepository
import com.savila.controlaceite.data.repository.ViajeRepository

/**
 * Contenedor manual de dependencias (Service Locator).
 * Se evita Hilt/Dagger para mantener el proyecto simple de compilar y depurar
 * en esta primera versión; se puede migrar a Hilt más adelante sin tocar la UI,
 * ya que los ViewModels solo dependen de estos repositorios.
 */
class AppContainer(context: Context) {

    private val database: AppDatabase = AppDatabase.getInstance(context)

    val vehiculoRepository: VehiculoRepository by lazy {
        VehiculoRepository(database.vehiculoDao())
    }

    val aceiteRepository: AceiteRepository by lazy {
        AceiteRepository(database.aceiteDao())
    }

    val mantenimientoRepository: MantenimientoRepository by lazy {
        MantenimientoRepository(database.mantenimientoDao(), vehiculoRepository)
    }

    val viajeRepository: ViajeRepository by lazy {
        ViajeRepository(database.viajeDao(), vehiculoRepository)
    }

    val configuracionRepository: ConfiguracionRepository by lazy {
        ConfiguracionRepository(context.applicationContext)
    }
}
