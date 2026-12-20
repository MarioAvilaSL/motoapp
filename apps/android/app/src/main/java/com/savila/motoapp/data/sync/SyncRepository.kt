package com.savila.motoapp.data.sync

import android.database.sqlite.SQLiteConstraintException
import com.savila.motoapp.data.local.dao.PiezaDao
import com.savila.motoapp.data.local.dao.PlanDao
import com.savila.motoapp.data.local.dao.RegistroDao
import com.savila.motoapp.data.local.dao.VehiculoDao
import com.savila.motoapp.data.local.entity.PiezaEntity
import com.savila.motoapp.data.local.entity.PlanEntity
import com.savila.motoapp.data.local.entity.RegistroEntity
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
    private val planDao: PlanDao,
    private val registroDao: RegistroDao,
    private val piezaDao: PiezaDao,
    private val api: ApiClient,
    private val sesion: SesionStore
) {
    private val planes = MotorSync(EsquemaPlan)
    private val registros = MotorSync(EsquemaRegistro)
    private val piezas = MotorSync(EsquemaPieza)

    // Una sola sincronización a la vez (el botón, el trabajo en segundo plano y el periódico pueden coincidir).
    private val exclusion = Mutex()

    suspend fun sincronizar(): ResultadoSync = exclusion.withLock {
        try {
            // Si la base local cambió de esquema (versión 3: mantenimiento), se vuelve a pedir todo al servidor.
            sesion.prepararEsquema(ESQUEMA_ACTUAL)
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
        // Primero los padres y luego los hijos: moto → plan → registro → pieza.
        val (e1, r1) = enviarMotos()
        val (e2, r2) = enviarGenerico(planes, planDao.obtenerPendientes(), planDao::obtenerPorId, ::aplicarPlan)
        val (e3, r3) = enviarGenerico(registros, registroDao.obtenerPendientes(), registroDao::obtenerPorId, ::aplicarRegistro)
        val (e4, r4) = enviarGenerico(piezas, piezaDao.obtenerPendientes(), piezaDao::obtenerPorId, ::aplicarPieza)
        return (e1 + e2 + e3 + e4) to (r1 + r2 + r3 + r4)
    }

    private suspend fun <E : Sincronizable> enviarGenerico(
        motor: MotorSync<E>,
        pendientes: List<E>,
        porId: suspend (String) -> E?,
        aplicar: suspend (AccionSync<E>) -> Unit
    ): Pair<Int, Int> {
        var enviadas = 0
        var rechazadas = 0
        for (lote in pendientes.chunked(LOTE)) {
            val enviados = lote.associate { it.id to motor.cambiosParaEnviar(it) }
            val operaciones = lote.map {
                ApiJson.operacionGenerica(motor.entidad, it.id, it.versionServidor, it.eliminado, enviados.getValue(it.id))
            }
            for (resultado in api.pushGenerico(operaciones)) {
                // Se relee la fila: el usuario pudo editarla mientras se enviaba.
                aplicar(motor.alResultado(porId(resultado.id), enviados[resultado.id].orEmpty(), resultado))
                if (resultado is ResultadoGenerico.Rechazado) rechazadas++ else enviadas++
            }
        }
        return enviadas to rechazadas
    }

    private suspend fun <E : Sincronizable> aplicarGenerico(
        accion: AccionSync<E>,
        guardar: suspend (E) -> Unit,
        quitar: suspend (String) -> Unit
    ) {
        when (accion) {
            is AccionSync.Guardar -> try {
                guardar(accion.fila)
            } catch (e: SQLiteConstraintException) {
                // El padre ya no existe en este teléfono (por ejemplo, la moto se borró aquí): no hay dónde guardarlo.
            }
            is AccionSync.Quitar -> quitar(accion.id)
            AccionSync.Nada -> Unit
        }
    }

    private suspend fun aplicarPlan(accion: AccionSync<PlanEntity>) = aplicarGenerico(
        accion, { planDao.guardar(it) }, { id -> planDao.obtenerPorId(id)?.let { planDao.eliminar(it) } }
    )

    private suspend fun aplicarRegistro(accion: AccionSync<RegistroEntity>) = aplicarGenerico(
        accion, { registroDao.guardar(it) }, { id -> registroDao.obtenerPorId(id)?.let { registroDao.eliminar(it) } }
    )

    private suspend fun aplicarPieza(accion: AccionSync<PiezaEntity>) = aplicarGenerico(
        accion, { piezaDao.guardar(it) }, { id -> piezaDao.obtenerPorId(id)?.let { piezaDao.eliminar(it) } }
    )

    private suspend fun enviarMotos(): Pair<Int, Int> {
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
                when (cambio.entidad) {
                    "plan" -> aplicarPlan(planes.alCambioRemoto(planDao.obtenerPorId(cambio.id), cambio.eliminado, cambio.datos))
                    "record" -> aplicarRegistro(registros.alCambioRemoto(registroDao.obtenerPorId(cambio.id), cambio.eliminado, cambio.datos))
                    "part" -> aplicarPieza(piezas.alCambioRemoto(piezaDao.obtenerPorId(cambio.id), cambio.eliminado, cambio.datos))
                    else -> aplicar(SyncLogic.alCambioRemoto(dao.obtenerPorId(cambio.id), cambio))
                }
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

    companion object {
        /** Sube cuando cambia la base local de forma que hay que volver a descargar todo (v3 = mantenimiento). */
        const val ESQUEMA_ACTUAL = 3
        private const val LOTE = 50
    }
}
