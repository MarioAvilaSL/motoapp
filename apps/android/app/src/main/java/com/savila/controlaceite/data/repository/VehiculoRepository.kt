package com.savila.controlaceite.data.repository

import com.savila.controlaceite.data.local.dao.VehiculoDao
import com.savila.controlaceite.data.local.entity.VehiculoEntity
import kotlinx.coroutines.flow.Flow

class VehiculoRepository(private val dao: VehiculoDao) {

    fun observarTodos(): Flow<List<VehiculoEntity>> = dao.observarTodos()

    fun observarPorId(id: Long): Flow<VehiculoEntity?> = dao.observarPorId(id)

    suspend fun obtenerPorId(id: Long): VehiculoEntity? = dao.obtenerPorId(id)

    suspend fun registrar(vehiculo: VehiculoEntity): Long = dao.insertar(vehiculo)

    suspend fun actualizar(vehiculo: VehiculoEntity) = dao.actualizar(vehiculo)

    suspend fun eliminar(vehiculo: VehiculoEntity) = dao.eliminar(vehiculo)

    /**
     * RNF11: el kilometraje registrado nunca debe ser inferior al ya registrado.
     * Devuelve true si la actualización se aplicó, false si fue rechazada.
     */
    suspend fun actualizarKilometraje(vehiculoId: Long, nuevoKm: Double): Boolean {
        val vehiculo = dao.obtenerPorId(vehiculoId) ?: return false
        if (nuevoKm < vehiculo.kilometrajeActual) return false
        dao.actualizarKilometraje(vehiculoId, nuevoKm)
        return true
    }
}
