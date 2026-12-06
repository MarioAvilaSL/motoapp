package com.savila.controlaceite.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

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
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val vehiculoId: Long,
    val horaInicio: Long,
    val horaFin: Long? = null,
    val distanciaKm: Double = 0.0,
    val estado: EstadoViaje = EstadoViaje.EN_CURSO
)
