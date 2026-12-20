package com.savila.motoapp.data.repository

import com.savila.motoapp.data.local.dao.AceiteDao
import com.savila.motoapp.data.local.entity.AceiteEntity
import kotlinx.coroutines.flow.Flow

class AceiteRepository(private val dao: AceiteDao) {

    fun observarTodos(): Flow<List<AceiteEntity>> = dao.observarTodos()

    suspend fun registrar(aceite: AceiteEntity): String {
        dao.insertar(aceite)
        return aceite.id
    }

    suspend fun actualizar(aceite: AceiteEntity) = dao.actualizar(aceite)

    suspend fun eliminar(aceite: AceiteEntity) = dao.eliminar(aceite)

    suspend fun obtenerPorId(id: String): AceiteEntity? = dao.obtenerPorId(id)
}
