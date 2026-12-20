package com.savila.motoapp.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import androidx.room.Upsert
import com.savila.motoapp.data.local.entity.VehiculoEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface VehiculoDao {

    @Insert
    suspend fun insertar(vehiculo: VehiculoEntity)

    @Update
    suspend fun actualizar(vehiculo: VehiculoEntity)

    /** Inserta o actualiza sin borrar la fila (un REPLACE borraría en cascada su historial). */
    @Upsert
    suspend fun guardar(vehiculo: VehiculoEntity)

    @Delete
    suspend fun eliminar(vehiculo: VehiculoEntity)

    // Las motos marcadas como eliminadas esperan a que el servidor lo confirme y no se muestran.
    @Query("SELECT * FROM vehiculos WHERE eliminado = 0 ORDER BY nombre ASC")
    fun observarTodos(): Flow<List<VehiculoEntity>>

    @Query("SELECT * FROM vehiculos WHERE eliminado = 0")
    suspend fun obtenerVisibles(): List<VehiculoEntity>

    @Query("SELECT * FROM vehiculos WHERE id = :id AND eliminado = 0")
    fun observarPorId(id: String): Flow<VehiculoEntity?>

    @Query("SELECT * FROM vehiculos WHERE id = :id")
    suspend fun obtenerPorId(id: String): VehiculoEntity?

    /** Lo que hay que enviar. Las motos que el servidor rechazó (errorSync) esperan a que el usuario las corrija. */
    @Query("SELECT * FROM vehiculos WHERE (camposPendientes != '' OR eliminado = 1) AND errorSync IS NULL")
    suspend fun obtenerPendientes(): List<VehiculoEntity>

    /** Cantidad de motos con cambios sin enviar (para el indicador de la interfaz). */
    @Query("SELECT COUNT(*) FROM vehiculos WHERE camposPendientes != '' OR eliminado = 1")
    fun observarCantidadPendientes(): Flow<Int>

    @Query("SELECT COUNT(*) FROM vehiculos WHERE errorSync IS NOT NULL")
    fun observarCantidadConError(): Flow<Int>
}
