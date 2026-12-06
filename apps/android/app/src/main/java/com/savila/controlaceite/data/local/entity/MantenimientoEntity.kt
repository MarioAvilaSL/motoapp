package com.savila.controlaceite.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "mantenimientos",
    foreignKeys = [
        ForeignKey(
            entity = VehiculoEntity::class,
            parentColumns = ["id"],
            childColumns = ["vehiculoId"],
            onDelete = ForeignKey.CASCADE // al eliminar vehículo, borra su historial (RF03)
        ),
        ForeignKey(
            entity = AceiteEntity::class,
            parentColumns = ["id"],
            childColumns = ["aceiteId"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [Index("vehiculoId"), Index("aceiteId")]
)
data class MantenimientoEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val vehiculoId: Long,
    val fecha: Long, // epoch millis
    val kilometraje: Double,
    val aceiteId: Long? = null,
    val cantidadUtilizada: Double, // litros
    val filtroCambiado: Boolean,
    val observaciones: String? = null,
    val proximoCambioKm: Double
)
