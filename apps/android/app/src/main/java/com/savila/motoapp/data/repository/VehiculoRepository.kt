package com.savila.motoapp.data.repository

import com.savila.motoapp.data.local.dao.VehiculoDao
import com.savila.motoapp.data.local.entity.VehiculoEntity
import com.savila.motoapp.data.sync.CamposVehiculo
import kotlinx.coroutines.flow.Flow

/**
 * Cada cambio local anota qué campos quedan pendientes de enviar (`camposPendientes`); el motor de
 * sincronización (`SyncRepository`) los envía cuando hay red. La app nunca espera al servidor.
 */
class VehiculoRepository(
    private val dao: VehiculoDao,
    private val alCambiar: () -> Unit = {}
) {

    fun observarTodos(): Flow<List<VehiculoEntity>> = dao.observarTodos()

    fun observarPorId(id: String): Flow<VehiculoEntity?> = dao.observarPorId(id)

    suspend fun obtenerPorId(id: String): VehiculoEntity? = dao.obtenerPorId(id)

    /** Registra una moto nueva; queda pendiente de enviar completa. Devuelve su id. */
    suspend fun registrar(vehiculo: VehiculoEntity): String {
        val nueva = vehiculo.copy(
            versionServidor = 0,
            camposPendientes = CamposVehiculo.escribirPendientes(CamposVehiculo.TODOS.toSet()),
            eliminado = false,
            errorSync = null
        )
        dao.insertar(nueva)
        alCambiar()
        return nueva.id
    }

    suspend fun actualizar(vehiculo: VehiculoEntity) {
        val anterior = dao.obtenerPorId(vehiculo.id) ?: return
        val cambiados = CamposVehiculo.camposCambiados(anterior, vehiculo)
        if (cambiados.isEmpty()) return
        val pendientes = CamposVehiculo.leerPendientes(anterior.camposPendientes) + cambiados
        dao.actualizar(
            vehiculo.copy(
                versionServidor = anterior.versionServidor,
                camposPendientes = CamposVehiculo.escribirPendientes(pendientes),
                eliminado = anterior.eliminado,
                errorSync = null
            )
        )
        alCambiar()
    }

    /**
     * Una moto que el servidor nunca recibió se borra del todo (y su historial, en cascada).
     * Una ya sincronizada se marca como eliminada y se borra al confirmarlo el servidor.
     */
    suspend fun eliminar(vehiculo: VehiculoEntity) {
        val actual = dao.obtenerPorId(vehiculo.id) ?: return
        if (actual.versionServidor == 0) {
            dao.eliminar(actual)
        } else {
            dao.actualizar(actual.copy(eliminado = true, errorSync = null))
            alCambiar()
        }
    }

    /**
     * RNF11: el kilometraje registrado nunca debe ser inferior al ya registrado.
     * Devuelve true si la actualización se aplicó, false si fue rechazada.
     */
    suspend fun actualizarKilometraje(vehiculoId: String, nuevoKm: Double): Boolean {
        val vehiculo = dao.obtenerPorId(vehiculoId) ?: return false
        if (nuevoKm < vehiculo.kilometrajeActual) return false
        if (nuevoKm == vehiculo.kilometrajeActual) return true
        actualizar(vehiculo.copy(kilometrajeActual = nuevoKm))
        return true
    }
}
