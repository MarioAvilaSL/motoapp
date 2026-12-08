package com.savila.motoapp.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import java.util.UUID

enum class EstadoViaje {
    EN_CURSO,
    FINALIZADO
}

@Entity(
    tableName = "viajes",
    foreignKeys = [
        ForeignKey(
            entity = VehiculoEntity::class,
            parentColumns = ["id"],
            childColumns = ["vehiculoId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("vehiculoId")]
)
data class ViajeEntity(
    @PrimaryKey
    val id: String = UUID.randomUUID().toString(),
    val vehiculoId: String,
    val horaInicio: Long,
    val horaFin: Long? = null,
    val distanciaKm: Double = 0.0,
    val estado: EstadoViaje = EstadoViaje.EN_CURSO
)
