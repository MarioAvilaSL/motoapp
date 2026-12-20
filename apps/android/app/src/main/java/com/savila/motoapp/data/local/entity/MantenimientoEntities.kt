package com.savila.motoapp.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.savila.motoapp.data.sync.Sincronizable
import java.util.UUID

/** Valores que entiende la API (se guardan tal cual, así no hace falta traducirlos al sincronizar). */
object Categoria {
    val TODAS = listOf("engine", "brakes", "transmission", "tires", "electrical", "suspension", "body", "other")
    fun etiqueta(valor: String) = when (valor) {
        "engine" -> "Motor"
        "brakes" -> "Frenos"
        "transmission" -> "Transmisión"
        "tires" -> "Llantas"
        "electrical" -> "Eléctrico"
        "suspension" -> "Suspensión"
        "body" -> "Carrocería"
        else -> "Otro"
    }
}

object Consumible {
    val TODOS = listOf(
        "oil", "oil_filter", "air_filter", "spark_plug", "chain", "brake_pads", "brake_fluid",
        "coolant", "tire", "battery", "other"
    )
    fun etiqueta(valor: String) = when (valor) {
        "oil" -> "Aceite"
        "oil_filter" -> "Filtro de aceite"
        "air_filter" -> "Filtro de aire"
        "spark_plug" -> "Bujía"
        "chain" -> "Cadena"
        "brake_pads" -> "Pastillas de freno"
        "brake_fluid" -> "Líquido de frenos"
        "coolant" -> "Refrigerante"
        "tire" -> "Llanta"
        "battery" -> "Batería"
        else -> "Otro"
    }
}

object TipoRegistro {
    val TODOS = listOf("routine", "consumable_change", "repair", "initial")
    fun etiqueta(valor: String) = when (valor) {
        "routine" -> "Rutina"
        "consumable_change" -> "Cambio de consumible"
        "repair" -> "Reparación"
        "initial" -> "Inicial"
        else -> valor
    }
}

/**
 * Plan de mantenimiento: cuándo toca algo (cada N km, cada N días o en una fecha; lo que ocurra primero).
 * Los nombres de campo van en español; `data/sync/EsquemasSync` los traduce a los de la API.
 */
@Entity(
    tableName = "planes",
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
data class PlanEntity(
    @PrimaryKey
    override val id: String = UUID.randomUUID().toString(),
    val vehiculoId: String,
    val nombre: String,
    val descripcion: String? = null,
    val categoria: String = "engine",
    val consumible: String? = null,
    val cadaKm: Double? = null,
    val cadaDias: Int? = null,
    /** Fecha fija `AAAA-MM-DD`. */
    val venceEl: String? = null,
    val avisoKm: Double = 200.0,
    val avisoDias: Int = 15,
    val activo: Boolean = true,
    /** Día en que se creó (`AAAA-MM-DD`); punto de partida si la moto no tiene fecha de adquisición. No se sincroniza. */
    val creadoEl: String,

    override val versionServidor: Int = 0,
    override val camposPendientes: String = "",
    override val eliminado: Boolean = false,
    override val errorSync: String? = null
) : Sincronizable

/** Un mantenimiento hecho: fecha, kilometraje, costo total y, opcionalmente, el plan que cumple. */
@Entity(
    tableName = "registros",
    foreignKeys = [
        ForeignKey(
            entity = VehiculoEntity::class,
            parentColumns = ["id"],
            childColumns = ["vehiculoId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("vehiculoId"), Index("planId")]
)
data class RegistroEntity(
    @PrimaryKey
    override val id: String = UUID.randomUUID().toString(),
    val vehiculoId: String,
    /** Sin clave foránea a propósito: el plan puede borrarse o llegar después, y el registro se conserva. */
    val planId: String? = null,
    val tipo: String = "routine",
    /** `AAAA-MM-DD`. */
    val fecha: String,
    val kilometraje: Double,
    /** Costo total del trabajo: es el único que cuentan las estadísticas. */
    val costo: Double? = null,
    val problema: String? = null,
    val trabajo: String? = null,
    val notas: String? = null,

    override val versionServidor: Int = 0,
    override val camposPendientes: String = "",
    override val eliminado: Boolean = false,
    override val errorSync: String? = null
) : Sincronizable

/** Pieza o consumible usado en un registro (aceite, filtro, bujía…). Su costo es solo informativo. */
@Entity(
    tableName = "piezas",
    foreignKeys = [
        ForeignKey(
            entity = RegistroEntity::class,
            parentColumns = ["id"],
            childColumns = ["registroId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("registroId")]
)
data class PiezaEntity(
    @PrimaryKey
    override val id: String = UUID.randomUUID().toString(),
    val registroId: String,
    /** `consumable` o `part`. */
    val tipo: String = "consumable",
    val marca: String? = null,
    val nombre: String,
    val viscosidad: String? = null,
    /** `mineral`, `semi_synthetic` o `synthetic`. */
    val tipoAceite: String? = null,
    val cantidad: Double? = null,
    /** `l`, `ml` o `unit`. */
    val unidad: String? = null,
    val costo: Double? = null,

    override val versionServidor: Int = 0,
    override val camposPendientes: String = "",
    override val eliminado: Boolean = false,
    override val errorSync: String? = null
) : Sincronizable
