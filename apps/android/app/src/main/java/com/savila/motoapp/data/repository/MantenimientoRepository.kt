package com.savila.motoapp.data.repository

import com.savila.motoapp.data.local.dao.MantenimientoDao
import com.savila.motoapp.data.local.entity.MantenimientoEntity
import kotlinx.coroutines.flow.Flow

class MantenimientoRepository(
    private val dao: MantenimientoDao,
    private val vehiculoRepository: VehiculoRepository
) {

    fun observarPorVehiculo(vehiculoId: String): Flow<List<MantenimientoEntity>> =
        dao.observarPorVehiculo(vehiculoId)

    fun observarUltimo(vehiculoId: String): Flow<MantenimientoEntity?> =
        dao.observarUltimo(vehiculoId)

    suspend fun contarPorVehiculo(vehiculoId: String): Int = dao.contarPorVehiculo(vehiculoId)

    /**
     * Registra un mantenimiento (RF06) y, si el kilometraje reportado es mayor
     * al actual del vehículo, actualiza también el kilometraje del vehículo (RNF11).
     */
    suspend fun registrar(mantenimiento: MantenimientoEntity): String {
        dao.insertar(mantenimiento)
        vehiculoRepository.actualizarKilometraje(mantenimiento.vehiculoId, mantenimiento.kilometraje)
        return mantenimiento.id
    }

    suspend fun actualizar(mantenimiento: MantenimientoEntity) = dao.actualizar(mantenimiento)

    suspend fun eliminar(mantenimiento: MantenimientoEntity) = dao.eliminar(mantenimiento)

    suspend fun obtenerPorId(id: String): MantenimientoEntity? = dao.obtenerPorId(id)
}
