package com.savila.controlaceite.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.savila.controlaceite.data.local.entity.VehiculoEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface VehiculoDao {

    @Insert
    suspend fun insertar(vehiculo: VehiculoEntity): Long

    @Update
    suspend fun actualizar(vehiculo: VehiculoEntity)

    @Delete
    suspend fun eliminar(vehiculo: VehiculoEntity)

    @Query("SELECT * FROM vehiculos ORDER BY nombre ASC")
    fun observarTodos(): Flow<List<VehiculoEntity>>

    @Query("SELECT * FROM vehiculos WHERE id = :id")
    fun observarPorId(id: Long): Flow<VehiculoEntity?>

    @Query("SELECT * FROM vehiculos WHERE id = :id")
    suspend fun obtenerPorId(id: Long): VehiculoEntity?

    // RNF11: el kilometraje nunca debe retroceder; esto se valida en el repositorio
    // antes de llamar a este update de kilometraje.
    @Query("UPDATE vehiculos SET kilometrajeActual = :nuevoKm WHERE id = :vehiculoId")
    suspend fun actualizarKilometraje(vehiculoId: Long, nuevoKm: Double)
}
