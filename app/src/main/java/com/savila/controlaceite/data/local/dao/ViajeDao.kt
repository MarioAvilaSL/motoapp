package com.savila.controlaceite.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.savila.controlaceite.data.local.entity.EstadoViaje
import com.savila.controlaceite.data.local.entity.ViajeEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ViajeDao {

    @Insert
    suspend fun insertar(viaje: ViajeEntity): Long

    @Update
    suspend fun actualizar(viaje: ViajeEntity)

    @Query("SELECT * FROM viajes WHERE vehiculoId = :vehiculoId ORDER BY horaInicio DESC")
    fun observarPorVehiculo(vehiculoId: Long): Flow<List<ViajeEntity>>

    @Query("SELECT * FROM viajes WHERE vehiculoId = :vehiculoId AND estado = :estado LIMIT 1")
    suspend fun obtenerViajeActivo(
        vehiculoId: Long,
        estado: EstadoViaje = EstadoViaje.EN_CURSO
    ): ViajeEntity?

    @Query("SELECT * FROM viajes WHERE id = :id")
    suspend fun obtenerPorId(id: Long): ViajeEntity?
}
