package com.savila.motoapp.data.repository

import androidx.room.RoomDatabase
import androidx.room.withTransaction
import com.savila.motoapp.data.local.dao.PiezaDao
import com.savila.motoapp.data.local.dao.PlanDao
import com.savila.motoapp.data.local.dao.RegistroDao
import com.savila.motoapp.data.local.entity.PiezaEntity
import com.savila.motoapp.data.local.entity.PlanEntity
import com.savila.motoapp.data.local.entity.RegistroEntity
import com.savila.motoapp.data.sync.EsquemaPieza
import com.savila.motoapp.data.sync.EsquemaPlan
import com.savila.motoapp.data.sync.EsquemaRegistro
import com.savila.motoapp.data.sync.MotorSync
import kotlinx.coroutines.flow.Flow

/**
 * Planes, registros y piezas de mantenimiento. Igual que con las motos, cada cambio queda anotado como pendiente
 * y el motor de sincronización lo envía cuando hay red: la app nunca espera al servidor.
 */
class MantenimientoRepository(
    private val db: RoomDatabase,
    private val planDao: PlanDao,
    private val registroDao: RegistroDao,
    private val piezaDao: PiezaDao,
    private val vehiculoRepository: VehiculoRepository,
    private val alCambiar: () -> Unit = {}
) {
    private val planes = MotorSync(EsquemaPlan)
    private val registros = MotorSync(EsquemaRegistro)
    private val piezas = MotorSync(EsquemaPieza)

    fun observarPlanes(vehiculoId: String): Flow<List<PlanEntity>> = planDao.observarPorVehiculo(vehiculoId)

    fun observarRegistros(vehiculoId: String): Flow<List<RegistroEntity>> = registroDao.observarPorVehiculo(vehiculoId)

    fun observarPiezas(vehiculoId: String): Flow<List<PiezaEntity>> = piezaDao.observarPorVehiculo(vehiculoId)

    suspend fun obtenerPlan(id: String): PlanEntity? = planDao.obtenerPorId(id)

    suspend fun obtenerRegistro(id: String): RegistroEntity? = registroDao.obtenerPorId(id)

    suspend fun piezasDe(registroId: String): List<PiezaEntity> =
        piezaDao.obtenerPorRegistro(registroId).filter { !it.eliminado }

    // ---------------- Planes ----------------

    suspend fun crearPlan(plan: PlanEntity): String {
        planDao.insertar(planes.comoNueva(plan))
        alCambiar()
        return plan.id
    }

    suspend fun editarPlan(plan: PlanEntity) {
        val anterior = planDao.obtenerPorId(plan.id) ?: return
        val editado = planes.comoEditada(anterior, plan.copy(creadoEl = anterior.creadoEl)) ?: return
        planDao.actualizar(editado)
        alCambiar()
    }

    /**
     * Un plan que el servidor nunca recibió se borra del todo; uno ya sincronizado se marca para borrarlo allá.
     * Los registros hechos se conservan, pero dejan de apuntar al plan.
     */
    suspend fun eliminarPlan(plan: PlanEntity) = db.withTransaction {
        val actual = planDao.obtenerPorId(plan.id) ?: return@withTransaction
        for (registro in registroDao.obtenerPorPlan(actual.id)) {
            registros.comoEditada(registro, registro.copy(planId = null))?.let { registroDao.actualizar(it) }
        }
        if (actual.versionServidor == 0) planDao.eliminar(actual)
        else planDao.actualizar(actual.copy(eliminado = true, errorSync = null))
        alCambiar()
    }

    // ---------------- Registros con sus piezas ----------------

    /** Registra un mantenimiento con sus piezas y, si su kilometraje supera el de la moto, lo sube (nunca lo baja). */
    suspend fun registrar(registro: RegistroEntity, piezasNuevas: List<PiezaEntity>): String {
        db.withTransaction {
            registroDao.insertar(registros.comoNueva(registro))
            for (pieza in piezasNuevas) piezaDao.insertar(piezas.comoNueva(pieza.copy(registroId = registro.id)))
        }
        vehiculoRepository.actualizarKilometraje(registro.vehiculoId, registro.kilometraje)
        alCambiar()
        return registro.id
    }

    /**
     * Edita un registro. `piezasFinales` es la lista completa: las que ya existían (mismo id) se editan,
     * las nuevas se crean y las que faltan se borran.
     */
    suspend fun editarRegistro(registro: RegistroEntity, piezasFinales: List<PiezaEntity>) {
        val anterior = registroDao.obtenerPorId(registro.id) ?: return
        db.withTransaction {
            registros.comoEditada(anterior, registro)?.let { registroDao.actualizar(it) }
            val existentes = piezaDao.obtenerPorRegistro(registro.id).filter { !it.eliminado }.associateBy { it.id }
            for (pieza in piezasFinales) {
                val previa = existentes[pieza.id]
                if (previa == null) {
                    piezaDao.insertar(piezas.comoNueva(pieza.copy(registroId = registro.id)))
                } else {
                    piezas.comoEditada(previa, pieza.copy(registroId = previa.registroId))?.let { piezaDao.actualizar(it) }
                }
            }
            val quedan = piezasFinales.map { it.id }.toSet()
            for (previa in existentes.values) if (previa.id !in quedan) borrarPieza(previa)
        }
        vehiculoRepository.actualizarKilometraje(registro.vehiculoId, registro.kilometraje)
        alCambiar()
    }

    suspend fun eliminarRegistro(registro: RegistroEntity) {
        val actual = registroDao.obtenerPorId(registro.id) ?: return
        // Las piezas se van con el registro (en la base local, en cascada; en el servidor, también).
        if (actual.versionServidor == 0) registroDao.eliminar(actual)
        else registroDao.actualizar(actual.copy(eliminado = true, errorSync = null))
        alCambiar()
    }

    private suspend fun borrarPieza(pieza: PiezaEntity) {
        if (pieza.versionServidor == 0) piezaDao.eliminar(pieza)
        else piezaDao.actualizar(pieza.copy(eliminado = true, errorSync = null))
    }
}
