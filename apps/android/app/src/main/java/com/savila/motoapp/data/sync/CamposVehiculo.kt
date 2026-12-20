package com.savila.motoapp.data.sync

import com.savila.motoapp.data.local.entity.TipoVehiculo
import com.savila.motoapp.data.local.entity.VehiculoEntity

/**
 * Una moto tal como la entrega el servidor. Es Kotlin puro (sin Android) para poder probar la
 * lógica de fusión con pruebas unitarias normales.
 */
data class VehiculoServidor(
    val id: String,
    val version: Int,
    val name: String,
    val vehicleType: String,
    val brand: String,
    val model: String,
    val year: Int?,
    val engineCc: Int?,
    val plate: String?,
    val acquiredOn: String?,
    val initialKm: Double,
    val currentKm: Double,
    val recommendedOil: String?,
    val oilCapacityL: Double?,
    val notes: String?
)

/** Traducción entre los campos de la moto en Android (español) y los de la API (inglés), y reglas de fusión. */
object CamposVehiculo {

    /** Nombres de campo de la API, en un orden fijo. */
    val TODOS: List<String> = listOf(
        "name", "vehicleType", "brand", "model", "year", "engineCc", "plate", "acquiredOn",
        "initialKm", "currentKm", "recommendedOil", "oilCapacityL", "notes"
    )

    fun tipoApi(tipo: TipoVehiculo): String = if (tipo == TipoVehiculo.AUTOMOVIL) "car" else "motorcycle"

    fun tipoLocal(api: String): TipoVehiculo = if (api == "car") TipoVehiculo.AUTOMOVIL else TipoVehiculo.MOTOCICLETA

    /** Valor local de un campo, con el tipo que espera la API. */
    fun valor(moto: VehiculoEntity, campo: String): Any? = when (campo) {
        "name" -> moto.nombre
        "vehicleType" -> tipoApi(moto.tipo)
        "brand" -> moto.marca
        "model" -> moto.modelo
        "year" -> moto.anio
        "engineCc" -> moto.cilindrada
        "plate" -> moto.placa
        "acquiredOn" -> moto.fechaAdquisicion
        "initialKm" -> moto.kilometrajeInicial
        "currentKm" -> moto.kilometrajeActual
        "recommendedOil" -> moto.aceiteRecomendado
        "oilCapacityL" -> moto.capacidadAceiteL
        "notes" -> moto.notas
        else -> throw IllegalArgumentException("Campo desconocido: $campo")
    }

    /** Campos cuyo valor difiere entre dos versiones de la misma moto. */
    fun camposCambiados(antes: VehiculoEntity, despues: VehiculoEntity): Set<String> =
        TODOS.filter { valor(antes, it) != valor(despues, it) }.toSet()

    fun leerPendientes(csv: String): Set<String> =
        csv.split(',').map { it.trim() }.filter { it.isNotEmpty() }.toSet()

    /** Se guarda en el orden fijo de `TODOS`, para que el mismo conjunto dé siempre el mismo texto. */
    fun escribirPendientes(campos: Set<String>): String = TODOS.filter { it in campos }.joinToString(",")

    /**
     * Lo que se envía al servidor: una moto nunca enviada lleva todos sus campos; una ya enviada, solo los cambiados.
     * Un valor nulo se envía como null (así se puede borrar, por ejemplo, la placa).
     */
    fun cambiosParaEnviar(moto: VehiculoEntity): Map<String, Any?> {
        val campos = if (moto.versionServidor == 0) TODOS.toSet() else leerPendientes(moto.camposPendientes)
        return TODOS.filter { it in campos }.associateWith { valor(moto, it) }
    }

    /**
     * Mezcla el estado que devuelve el servidor con la moto local.
     * - Los campos que el usuario volvió a cambiar mientras se enviaba (`conservar`) siguen con su valor local y pendientes.
     * - El kilometraje actual nunca retrocede: si el local es mayor, se conserva y se vuelve a enviar.
     */
    fun aplicarServidor(local: VehiculoEntity, servidor: VehiculoServidor, conservar: Set<String>): VehiculoEntity {
        val pendientes = conservar.toMutableSet()
        val kmActual = if (servidor.currentKm >= local.kilometrajeActual) {
            servidor.currentKm
        } else {
            pendientes += "currentKm"
            local.kilometrajeActual
        }
        fun <T> elegir(campo: String, delServidor: T, delLocal: T): T = if (campo in conservar) delLocal else delServidor
        return local.copy(
            nombre = elegir("name", servidor.name, local.nombre),
            tipo = elegir("vehicleType", tipoLocal(servidor.vehicleType), local.tipo),
            marca = elegir("brand", servidor.brand, local.marca),
            modelo = elegir("model", servidor.model, local.modelo),
            anio = elegir("year", servidor.year, local.anio),
            cilindrada = elegir("engineCc", servidor.engineCc, local.cilindrada),
            placa = elegir("plate", servidor.plate, local.placa),
            fechaAdquisicion = elegir("acquiredOn", servidor.acquiredOn, local.fechaAdquisicion),
            kilometrajeInicial = elegir("initialKm", servidor.initialKm, local.kilometrajeInicial),
            kilometrajeActual = if ("currentKm" in conservar) maxOf(local.kilometrajeActual, servidor.currentKm) else kmActual,
            aceiteRecomendado = elegir("recommendedOil", servidor.recommendedOil, local.aceiteRecomendado),
            capacidadAceiteL = elegir("oilCapacityL", servidor.oilCapacityL, local.capacidadAceiteL),
            notas = elegir("notes", servidor.notes, local.notas),
            versionServidor = servidor.version,
            camposPendientes = escribirPendientes(pendientes),
            errorSync = null
        )
    }

    /** Moto nueva a partir de lo que el servidor tiene y este teléfono no. */
    fun desdeServidor(servidor: VehiculoServidor): VehiculoEntity = aplicarServidor(
        VehiculoEntity(
            id = servidor.id, nombre = servidor.name, marca = servidor.brand, modelo = servidor.model,
            kilometrajeInicial = servidor.initialKm, kilometrajeActual = servidor.currentKm
        ),
        servidor,
        conservar = emptySet()
    )
}
