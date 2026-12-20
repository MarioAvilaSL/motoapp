package com.savila.motoapp.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import androidx.room.Upsert
import com.savila.motoapp.data.local.entity.PlanEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface PlanDao {
    @Insert
    suspend fun insertar(plan: PlanEntity)

    @Update
    suspend fun actualizar(plan: PlanEntity)

    /** Inserta o actualiza sin borrar la fila. */
    @Upsert
    suspend fun guardar(plan: PlanEntity)

    @Delete
    suspend fun eliminar(plan: PlanEntity)

    @Query("SELECT * FROM planes WHERE vehiculoId = :vehiculoId AND eliminado = 0 ORDER BY nombre ASC")
    fun observarPorVehiculo(vehiculoId: String): Flow<List<PlanEntity>>

    /** Todos los planes visibles de motos no borradas (para las notificaciones). */
    @Query(
        "SELECT p.* FROM planes p INNER JOIN vehiculos v ON v.id = p.vehiculoId " +
            "WHERE p.eliminado = 0 AND v.eliminado = 0"
    )
    suspend fun obtenerTodos(): List<PlanEntity>

    @Query("SELECT * FROM planes WHERE id = :id")
    suspend fun obtenerPorId(id: String): PlanEntity?

    @Query("SELECT * FROM planes WHERE (camposPendientes != '' OR eliminado = 1) AND errorSync IS NULL")
    suspend fun obtenerPendientes(): List<PlanEntity>

    @Query("SELECT COUNT(*) FROM planes WHERE camposPendientes != '' OR eliminado = 1")
    fun observarCantidadPendientes(): Flow<Int>

    @Query("SELECT COUNT(*) FROM planes WHERE errorSync IS NOT NULL")
    fun observarCantidadConError(): Flow<Int>
}
