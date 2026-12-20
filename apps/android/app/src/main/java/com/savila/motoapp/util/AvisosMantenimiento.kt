package com.savila.motoapp.util

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.savila.motoapp.MotoApp
import com.savila.motoapp.data.sync.AvisosLogic
import com.savila.motoapp.data.sync.EstadosMantenimiento
import com.savila.motoapp.di.AppContainer
import java.time.LocalDate
import java.util.concurrent.TimeUnit

/** Revisa todos los planes y notifica los que pasaron a "próximo" o "vencido" desde la última revisión. */
object AvisosMantenimiento {

    suspend fun revisar(context: Context, container: AppContainer) {
        val hoy = LocalDate.now().toString()
        val planes = container.planDao.obtenerTodos()
        val registros = container.registroDao.obtenerTodos()
        val yaAvisados = container.configuracionRepository.obtenerAvisados()

        val vigentes = mutableSetOf<String>()
        val avisos = mutableListOf<AvisosLogic.Aviso>()
        for (moto in container.vehiculoDao.obtenerVisibles()) {
            val estados = EstadosMantenimiento.de(moto, planes, registros, hoy)
            val decision = AvisosLogic.decidir(moto.nombre, estados, yaAvisados)
            vigentes += decision.avisados
            avisos += decision.avisos
        }
        // Si no hay permiso, no se marcan como avisados: se intentará de nuevo cuando lo concedan.
        if (!NotificationHelper.tienePermiso(context)) return
        avisos.forEach { NotificationHelper.notificar(context, it) }
        container.configuracionRepository.guardarAvisados(vigentes)
    }
}

/** Trabajo periódico: los planes por fecha vencen aunque la app no se abra. */
class AvisosWorker(contexto: Context, parametros: WorkerParameters) : CoroutineWorker(contexto, parametros) {
    override suspend fun doWork(): Result {
        val app = applicationContext as MotoApp
        AvisosMantenimiento.revisar(applicationContext, app.container)
        return Result.success()
    }

    companion object {
        fun programar(context: Context) {
            val peticion = PeriodicWorkRequestBuilder<AvisosWorker>(6, TimeUnit.HOURS).build()
            WorkManager.getInstance(context.applicationContext)
                .enqueueUniquePeriodicWork("avisos-mantenimiento", ExistingPeriodicWorkPolicy.KEEP, peticion)
        }
    }
}
