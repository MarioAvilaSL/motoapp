package com.savila.controlaceite.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

enum class TipoVehiculo {
    AUTOMOVIL,
    MOTOCICLETA
}

@Entity(tableName = "vehiculos")
data class VehiculoEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val nombre: String,
    val tipo: TipoVehiculo,
    val marca: String,
    val modelo: String,
    val anio: Int,
    val placa: String? = null,
    val kilometrajeInicial: Double,
    // Kilometraje acumulado actual: se actualiza con viajes y registros manuales.
    val kilometrajeActual: Double
)
