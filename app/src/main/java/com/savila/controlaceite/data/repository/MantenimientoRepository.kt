package com.savila.controlaceite.data.repository

import com.savila.controlaceite.data.local.dao.MantenimientoDao
import com.savila.controlaceite.data.local.entity.MantenimientoEntity
import kotlinx.coroutines.flow.Flow

class MantenimientoRepository(
    private val dao: MantenimientoDao,
    private val vehiculoRepository: VehiculoRepository
) {

    fun observarPorVehiculo(vehiculoId: Long): Flow<List<MantenimientoEntity>> =
        dao.observarPorVehiculo(vehiculoId)

    fun observarUltimo(vehiculoId: Long): Flow<MantenimientoEntity?> =
        dao.observarUltimo(vehiculoId)

    suspend fun contarPorVehiculo(vehiculoId: Long): Int = dao.contarPorVehiculo(vehiculoId)

    /**
     * Registra un mantenimiento (RF06) y, si el kilometraje reportado es mayor
     * al actual del vehículo, actualiza también el kilometraje del vehículo (RNF11).
     */
    suspend fun registrar(mantenimiento: MantenimientoEntity): Long {
        val id = dao.insertar(mantenimiento)
        vehiculoRepository.actualizarKilometraje(mantenimiento.vehiculoId, mantenimiento.kilometraje)
        return id
    }

    suspend fun actualizar(mantenimiento: MantenimientoEntity) = dao.actualizar(mantenimiento)

    suspend fun eliminar(mantenimiento: MantenimientoEntity) = dao.eliminar(mantenimiento)

    suspend fun obtenerPorId(id: Long): MantenimientoEntity? = dao.obtenerPorId(id)
}
