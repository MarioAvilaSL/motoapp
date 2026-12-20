package com.savila.motoapp.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.util.UUID

enum class TipoVehiculo {
    AUTOMOVIL,
    MOTOCICLETA
}

/**
 * Perfil de la moto. Los nombres de campo van en español; `data/sync/CamposVehiculo` los traduce a los de la API.
 *
 * El `id` es un UUID creado en el teléfono: no hace falta el servidor para tener identificador sin conexión.
 */
@Entity(tableName = "vehiculos")
data class VehiculoEntity(
    @PrimaryKey
    val id: String = UUID.randomUUID().toString(),
    val nombre: String,
    val tipo: TipoVehiculo = TipoVehiculo.MOTOCICLETA,
    val marca: String,
    val modelo: String,
    val anio: Int? = null,
    val cilindrada: Int? = null,
    val placa: String? = null,
    /** Fecha de adquisición, `AAAA-MM-DD`. */
    val fechaAdquisicion: String? = null,
    val kilometrajeInicial: Double,
    // Kilometraje acumulado actual: se actualiza con viajes y registros manuales. Nunca retrocede (RNF11).
    val kilometrajeActual: Double,
    val aceiteRecomendado: String? = null,
    val capacidadAceiteL: Double? = null,
    val notas: String? = null,

    // --- Estado de sincronización ---
    /** Versión que tiene el servidor de esta moto; 0 = todavía no se ha enviado. */
    val versionServidor: Int = 0,
    /** Campos (nombres de la API, separados por coma) cambiados aquí y aún no enviados. Vacío = al día. */
    val camposPendientes: String = "",
    /** Borrada aquí, pendiente de avisar al servidor. Se oculta en la app y se elimina del todo al confirmarse. */
    val eliminado: Boolean = false,
    /** Último motivo por el que el servidor rechazó un cambio (placa repetida, datos inválidos…). */
    val errorSync: String? = null
)
