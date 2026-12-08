package com.savila.motoapp.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.savila.motoapp.data.local.entity.MantenimientoEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface MantenimientoDao {

    @Insert
    suspend fun insertar(mantenimiento: MantenimientoEntity): Long

    @Update
    suspend fun actualizar(mantenimiento: MantenimientoEntity)

    @Delete
    suspend fun eliminar(mantenimiento: MantenimientoEntity)

    @Query("SELECT * FROM mantenimientos WHERE vehiculoId = :vehiculoId ORDER BY fecha DESC")
    fun observarPorVehiculo(vehiculoId: String): Flow<List<MantenimientoEntity>>

    @Query("SELECT * FROM mantenimientos WHERE vehiculoId = :vehiculoId ORDER BY fecha DESC LIMIT 1")
    fun observarUltimo(vehiculoId: String): Flow<MantenimientoEntity?>

    @Query("SELECT * FROM mantenimientos WHERE id = :id")
    suspend fun obtenerPorId(id: String): MantenimientoEntity?

    @Query("SELECT COUNT(*) FROM mantenimientos WHERE vehiculoId = :vehiculoId")
    suspend fun contarPorVehiculo(vehiculoId: String): Int
}
