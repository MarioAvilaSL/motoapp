package com.savila.motoapp.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import java.util.UUID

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
    @PrimaryKey
    val id: String = UUID.randomUUID().toString(),
    val vehiculoId: String,
    val fecha: Long, // epoch millis
    val kilometraje: Double,
    val aceiteId: String? = null,
    val cantidadUtilizada: Double, // litros
    val filtroCambiado: Boolean,
    val observaciones: String? = null,
    val proximoCambioKm: Double
)
