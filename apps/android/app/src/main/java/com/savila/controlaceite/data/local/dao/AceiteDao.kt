package com.savila.controlaceite.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.savila.controlaceite.data.local.entity.AceiteEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface AceiteDao {

    @Insert
    suspend fun insertar(aceite: AceiteEntity): Long

    @Update
    suspend fun actualizar(aceite: AceiteEntity)

    @Delete
    suspend fun eliminar(aceite: AceiteEntity)

    @Query("SELECT * FROM aceites ORDER BY marca ASC")
    fun observarTodos(): Flow<List<AceiteEntity>>

    @Query("SELECT * FROM aceites WHERE id = :id")
    suspend fun obtenerPorId(id: Long): AceiteEntity?
}
