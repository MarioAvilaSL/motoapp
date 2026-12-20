package com.savila.motoapp.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import androidx.room.Upsert
import com.savila.motoapp.data.local.entity.RegistroEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface RegistroDao {
    @Insert
    suspend fun insertar(registro: RegistroEntity)

    @Update
    suspend fun actualizar(registro: RegistroEntity)

    @Upsert
    suspend fun guardar(registro: RegistroEntity)

    @Delete
    suspend fun eliminar(registro: RegistroEntity)

    @Query(
        "SELECT * FROM registros WHERE vehiculoId = :vehiculoId AND eliminado = 0 " +
            "ORDER BY fecha DESC, kilometraje DESC"
    )
    fun observarPorVehiculo(vehiculoId: String): Flow<List<RegistroEntity>>

    @Query(
        "SELECT r.* FROM registros r INNER JOIN vehiculos v ON v.id = r.vehiculoId " +
            "WHERE r.eliminado = 0 AND v.eliminado = 0"
    )
    suspend fun obtenerTodos(): List<RegistroEntity>

    @Query("SELECT * FROM registros WHERE planId = :planId")
    suspend fun obtenerPorPlan(planId: String): List<RegistroEntity>

    @Query("SELECT * FROM registros WHERE id = :id")
    suspend fun obtenerPorId(id: String): RegistroEntity?

    @Query("SELECT * FROM registros WHERE (camposPendientes != '' OR eliminado = 1) AND errorSync IS NULL")
    suspend fun obtenerPendientes(): List<RegistroEntity>

    @Query("SELECT COUNT(*) FROM registros WHERE camposPendientes != '' OR eliminado = 1")
    fun observarCantidadPendientes(): Flow<Int>

    @Query("SELECT COUNT(*) FROM registros WHERE errorSync IS NOT NULL")
    fun observarCantidadConError(): Flow<Int>
}
