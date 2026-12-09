package com.savila.motoapp.data.sync

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.savila.motoapp.MotoApp
import java.util.concurrent.TimeUnit

/** Trabajo en segundo plano: sincroniza cuando hay red y reintenta con espera creciente si falla. */
class SyncWorker(contexto: Context, parametros: WorkerParameters) : CoroutineWorker(contexto, parametros) {

    override suspend fun doWork(): Result {
        val app = applicationContext as MotoApp
        return when (val resultado = app.container.syncRepository.sincronizar()) {
            is ResultadoSync.Listo -> Result.success()
            // Sin sesión no hay nada que reintentar hasta que el usuario inicie sesión.
            is ResultadoSync.SinSesion -> Result.success()
            is ResultadoSync.Fallo -> if (resultado.reintentable) Result.retry() else Result.failure()
        }
    }
}

class SyncScheduler(contexto: Context) {

    private val trabajo = WorkManager.getInstance(contexto.applicationContext)

    private val conRed = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

    /** Pide una sincronización en cuanto haya red (se llama después de cada cambio local). */
    fun solicitar() {
        val peticion = OneTimeWorkRequestBuilder<SyncWorker>()
            .setConstraints(conRed)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()
        // Si ya hay una ejecución en curso, la nueva espera a que termine: así no se pierden cambios hechos durante ella.
        trabajo.enqueueUniqueWork(NOMBRE_INMEDIATO, ExistingWorkPolicy.APPEND_OR_REPLACE, peticion)
    }

    /** Sincronización periódica de respaldo (cada 15 min como mínimo), para recibir lo que se cambió en la web. */
    fun programarPeriodica() {
        val peticion = PeriodicWorkRequestBuilder<SyncWorker>(15, TimeUnit.MINUTES)
            .setConstraints(conRed)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()
        trabajo.enqueueUniquePeriodicWork(NOMBRE_PERIODICO, ExistingPeriodicWorkPolicy.KEEP, peticion)
    }

    private companion object {
        const val NOMBRE_INMEDIATO = "sync-inmediata"
        const val NOMBRE_PERIODICO = "sync-periodica"
    }
}
