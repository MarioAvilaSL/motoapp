package com.savila.controlaceite.data.repository

import com.savila.controlaceite.data.local.dao.AceiteDao
import com.savila.controlaceite.data.local.entity.AceiteEntity
import kotlinx.coroutines.flow.Flow

class AceiteRepository(private val dao: AceiteDao) {

    fun observarTodos(): Flow<List<AceiteEntity>> = dao.observarTodos()

    suspend fun registrar(aceite: AceiteEntity): Long = dao.insertar(aceite)

    suspend fun actualizar(aceite: AceiteEntity) = dao.actualizar(aceite)

    suspend fun eliminar(aceite: AceiteEntity) = dao.eliminar(aceite)

    suspend fun obtenerPorId(id: Long): AceiteEntity? = dao.obtenerPorId(id)
}
