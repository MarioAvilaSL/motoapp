package com.savila.motoapp.data.sync

import com.savila.motoapp.data.local.dao.VehiculoDao
import com.savila.motoapp.data.remote.ApiClient
import com.savila.motoapp.data.remote.ApiException
import com.savila.motoapp.data.remote.SesionStore
import com.savila.motoapp.data.remote.SinSesionException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.IOException

/** Cómo terminó una sincronización. */
sealed interface ResultadoSync {
    data class Listo(val enviadas: Int, val recibidas: Int, val rechazadas: Int) : ResultadoSync

    /** No hay sesión (o caducó): no es un error, solo hay que iniciar sesión. */
    data class SinSesion(val mensaje: String) : ResultadoSync

    /** Sin red o error del servidor. `reintentable` indica si tiene sentido volver a intentarlo solo. */
    data class Fallo(val mensaje: String, val reintentable: Boolean) : ResultadoSync
}

/**
 * Motor de sincronización. Primero envía lo pendiente y luego trae los cambios del servidor.
 * Cada paso es seguro de repetir: si se corta a la mitad, la próxima vez continúa sin duplicar nada.
 */
class SyncRepository(
    private val dao: VehiculoDao,
    private val api: ApiClient,
    private val sesion: SesionStore
) {
    // Una sola sincronización a la vez (el botón, el trabajo en segundo plano y el periódico pueden coincidir).
    private val exclusion = Mutex()

    suspend fun sincronizar(): ResultadoSync = exclusion.withLock {
        try {
            val (enviadas, rechazadas) = enviarPendientes()
            val recibidas = traerCambios()
            sesion.marcarSincronizado(System.currentTimeMillis())
            ResultadoSync.Listo(enviadas, recibidas, rechazadas)
        } catch (e: SinSesionException) {
            ResultadoSync.SinSesion(e.message ?: "Inicia sesión para sincronizar.")
        } catch (e: ApiException) {
            // 4xx = algo que reintentar no arregla (salvo 408/429); 5xx = servidor con problemas, se reintenta.
            val reintentable = e.status >= 500 || e.status == 408 || e.status == 429
            ResultadoSync.Fallo(e.message ?: "Error del servidor.", reintentable)
        } catch (e: IOException) {
            ResultadoSync.Fallo("No hay conexión con el servidor.", reintentable = true)
        } catch (e: IllegalArgumentException) {
            // Respuesta que no se pudo interpretar (incluye errores de lectura del JSON).
            ResultadoSync.Fallo("Respuesta inesperada del servidor.", reintentable = false)
        }
    }

    private suspend fun enviarPendientes(): Pair<Int, Int> {
        var enviadas = 0
        var rechazadas = 0
        val pendientes = dao.obtenerPendientes()
        for (lote in pendientes.chunked(LOTE)) {
            val enviados = lote.associate { it.id to CamposVehiculo.cambiosParaEnviar(it) }
            val resultados = api.push(lote.map { ApiJson.operacion(it) })
            for (resultado in resultados) {
                // Se relee la moto: el usuario pudo editarla mientras se enviaba.
                val local = dao.obtenerPorId(resultado.id)
                aplicar(SyncLogic.alResultado(local, enviados[resultado.id].orEmpty(), resultado))
                if (resultado is ResultadoOp.Rechazado) rechazadas++ else enviadas++
            }
        }
        return enviadas to rechazadas
    }

    private suspend fun traerCambios(): Int {
        var recibidas = 0
        var cursor = sesion.cursor()
        do {
            val pagina = api.pull(cursor)
            for (cambio in pagina.cambios) {
                aplicar(SyncLogic.alCambioRemoto(dao.obtenerPorId(cambio.id), cambio))
                recibidas++
            }
            // El cursor se guarda página a página: si se corta, se continúa desde aquí.
            cursor = pagina.cursor
            sesion.guardarCursor(cursor)
        } while (pagina.hayMas)
        return recibidas
    }

    private suspend fun aplicar(accion: Accion) {
        when (accion) {
            is Accion.Guardar -> dao.guardar(accion.moto)
            is Accion.Quitar -> dao.obtenerPorId(accion.id)?.let { dao.eliminar(it) }
            Accion.Nada -> Unit
        }
    }

    private companion object {
        const val LOTE = 50
    }
}
