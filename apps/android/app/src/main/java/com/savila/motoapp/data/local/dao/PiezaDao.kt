package com.savila.motoapp.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import androidx.room.Upsert
import com.savila.motoapp.data.local.entity.PiezaEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface PiezaDao {
    @Insert
    suspend fun insertar(pieza: PiezaEntity)

    @Update
    suspend fun actualizar(pieza: PiezaEntity)

    @Upsert
    suspend fun guardar(pieza: PiezaEntity)

    @Delete
    suspend fun eliminar(pieza: PiezaEntity)

    /** Piezas visibles de los registros visibles de una moto. */
    @Query(
        "SELECT p.* FROM piezas p INNER JOIN registros r ON r.id = p.registroId " +
            "WHERE r.vehiculoId = :vehiculoId AND r.eliminado = 0 AND p.eliminado = 0 ORDER BY p.nombre ASC"
    )
    fun observarPorVehiculo(vehiculoId: String): Flow<List<PiezaEntity>>

    @Query("SELECT * FROM piezas WHERE registroId = :registroId")
    suspend fun obtenerPorRegistro(registroId: String): List<PiezaEntity>

    @Query("SELECT * FROM piezas WHERE id = :id")
    suspend fun obtenerPorId(id: String): PiezaEntity?

    /** Las piezas de un registro ya borrado no se envían: el servidor las borra junto con el registro. */
    @Query(
        "SELECT p.* FROM piezas p INNER JOIN registros r ON r.id = p.registroId " +
            "WHERE (p.camposPendientes != '' OR p.eliminado = 1) AND p.errorSync IS NULL AND r.eliminado = 0"
    )
    suspend fun obtenerPendientes(): List<PiezaEntity>

    @Query("SELECT COUNT(*) FROM piezas WHERE camposPendientes != '' OR eliminado = 1")
    fun observarCantidadPendientes(): Flow<Int>

    @Query("SELECT COUNT(*) FROM piezas WHERE errorSync IS NOT NULL")
    fun observarCantidadConError(): Flow<Int>
}
