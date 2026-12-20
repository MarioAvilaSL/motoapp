package com.savila.motoapp.data.sync

import com.savila.motoapp.data.local.entity.VehiculoEntity
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

/** Un cambio que el servidor entrega en `GET /sync/pull`. `registro` es null cuando `eliminado` es true. */
data class CambioPull(
    val id: String,
    val seq: Long,
    val eliminado: Boolean,
    val registro: VehiculoServidor?,
    /** `motorcycle`, `plan`, `record` o `part`. */
    val entidad: String = "motorcycle",
    /** Para las entidades que no son motos: sus campos por nombre de la API. */
    val datos: RegistroServidor? = null
)

data class PaginaPull(val cambios: List<CambioPull>, val cursor: Long, val hayMas: Boolean)

/** Respuesta del servidor a una operación enviada con `POST /sync/push`. */
sealed interface ResultadoOp {
    val id: String

    /** Aplicada (`fusionado` = el servidor tenía cambios más nuevos y solo se escribieron los campos enviados). */
    data class Aplicado(override val id: String, val registro: VehiculoServidor, val fusionado: Boolean) : ResultadoOp

    /** La moto está borrada en el servidor. */
    data class Eliminado(override val id: String) : ResultadoOp

    data class Rechazado(override val id: String, val codigo: String, val mensaje: String) : ResultadoOp
}

/** Conversión entre el JSON de la API y los modelos de la app. Kotlin puro: se prueba sin Android. */
object ApiJson {

    private val json = Json { ignoreUnknownKeys = true }

    /** Operación de `push` para una moto con cambios locales. */
    fun operacion(moto: VehiculoEntity): JsonObject = buildJsonObject {
        put("entity", "motorcycle")
        put("id", moto.id)
        if (moto.eliminado) {
            put("kind", "delete")
            put("baseVersion", moto.versionServidor)
        } else {
            put("kind", "upsert")
            put("baseVersion", moto.versionServidor)
            put("changes", cambios(CamposVehiculo.cambiosParaEnviar(moto)))
        }
    }

    /** Operación de `push` para una entidad que no es moto (plan, registro o pieza). */
    fun operacionGenerica(entidad: String, id: String, version: Int, eliminada: Boolean, valores: Map<String, Any?>): JsonObject =
        buildJsonObject {
            put("entity", entidad)
            put("id", id)
            put("baseVersion", version)
            if (eliminada) {
                put("kind", "delete")
            } else {
                put("kind", "upsert")
                put("changes", cambios(valores))
            }
        }

    /** Campos de un registro del servidor por nombre de la API. Los números llegan como Long o Double. */
    fun registroServidor(o: JsonObject): RegistroServidor {
        val reservados = setOf("id", "version", "createdAt", "updatedAt")
        val campos = o.filterKeys { it !in reservados }.mapValues { (_, valor) -> valorSimple(valor) }
        return RegistroServidor(
            id = o.texto("id")!!,
            version = o.getValue("version").jsonPrimitive().intOrNull ?: 1,
            campos = campos,
            creadoEl = o.texto("createdAt")?.take(10)
        )
    }

    private fun valorSimple(e: JsonElement): Any? {
        if (e is JsonNull || e !is JsonPrimitive) return null
        if (e.isString) return e.content
        e.booleanOrNull?.let { return it }
        return e.longOrNull ?: e.doubleOrNull
    }

    fun resultadosPushGenericos(texto: String): List<ResultadoGenerico> =
        json.parseToJsonElement(texto).jsonObject.getValue("results").jsonArray.map { elemento ->
            val r = elemento.jsonObject
            val id = r.texto("id")!!
            val registro = (r["record"] as? JsonObject)?.let { registroServidor(it) }
            when (val estado = r.texto("status")) {
                "applied", "merged", "unchanged" ->
                    if (registro != null) ResultadoGenerico.Aplicado(id, registro, fusionado = estado == "merged")
                    else ResultadoGenerico.Rechazado(id, "respuesta_invalida", "El servidor no devolvió el registro.")
                "deleted" -> ResultadoGenerico.Eliminado(id)
                else -> ResultadoGenerico.Rechazado(id, r.texto("code") ?: "rechazada", mensajeDeRechazo(r))
            }
        }

    fun cuerpoPush(operaciones: List<JsonObject>): String =
        buildJsonObject { put("ops", JsonArray(operaciones)) }.toString()

    private fun cambios(valores: Map<String, Any?>): JsonObject = buildJsonObject {
        for ((campo, valor) in valores) {
            when (valor) {
                null -> put(campo, JsonNull)
                is String -> put(campo, valor)
                is Int -> put(campo, valor)
                is Double -> put(campo, valor)
                is Boolean -> put(campo, valor)
                else -> throw IllegalArgumentException("Tipo no soportado para $campo: ${valor::class}")
            }
        }
    }

    fun paginaPull(texto: String): PaginaPull {
        val raiz = json.parseToJsonElement(texto).jsonObject
        val cambios = raiz.getValue("changes").jsonArray.map { elemento ->
            val c = elemento.jsonObject
            val eliminado = c.getValue("deleted").jsonPrimitive().booleanOrNull ?: false
            val entidad = c.texto("entity") ?: "motorcycle"
            val registro = if (eliminado) null else c.getValue("record").jsonObject
            CambioPull(
                id = c.texto("id")!!,
                seq = c.getValue("seq").jsonPrimitive().longOrNull ?: 0L,
                eliminado = eliminado,
                registro = if (registro != null && entidad == "motorcycle") vehiculoServidor(registro) else null,
                entidad = entidad,
                datos = if (registro != null && entidad != "motorcycle") registroServidor(registro) else null
            )
        }
        return PaginaPull(
            cambios = cambios,
            cursor = raiz.getValue("cursor").jsonPrimitive().longOrNull ?: 0L,
            hayMas = raiz.getValue("hasMore").jsonPrimitive().booleanOrNull ?: false
        )
    }

    fun resultadosPush(texto: String): List<ResultadoOp> =
        json.parseToJsonElement(texto).jsonObject.getValue("results").jsonArray.map { elemento ->
            val r = elemento.jsonObject
            val id = r.texto("id")!!
            val registro = (r["record"] as? JsonObject)?.let { vehiculoServidor(it) }
            when (val estado = r.texto("status")) {
                "applied", "merged", "unchanged" ->
                    if (registro != null) ResultadoOp.Aplicado(id, registro, fusionado = estado == "merged")
                    else ResultadoOp.Rechazado(id, "respuesta_invalida", "El servidor no devolvió la moto.")
                "deleted" -> ResultadoOp.Eliminado(id)
                else -> ResultadoOp.Rechazado(id, r.texto("code") ?: "rechazada", mensajeDeRechazo(r))
            }
        }

    private fun mensajeDeRechazo(r: JsonObject): String {
        val base = r.texto("message") ?: "El servidor rechazó el cambio."
        val detalles = ((r["errors"] as? JsonArray) ?: JsonArray(emptyList())).mapNotNull { elemento ->
            val e = elemento as? JsonObject ?: return@mapNotNull null
            val mensaje = e.texto("message") ?: return@mapNotNull null
            val campo = e.texto("field")
            if (campo.isNullOrEmpty()) mensaje else "$campo: $mensaje"
        }
        return if (detalles.isEmpty()) base else "$base (${detalles.joinToString("; ")})"
    }

    fun vehiculoServidor(o: JsonObject) = VehiculoServidor(
        id = o.texto("id")!!,
        version = o.getValue("version").jsonPrimitive().intOrNull ?: 1,
        name = o.texto("name").orEmpty(),
        vehicleType = o.texto("vehicleType") ?: "motorcycle",
        brand = o.texto("brand").orEmpty(),
        model = o.texto("model").orEmpty(),
        year = o.entero("year"),
        engineCc = o.entero("engineCc"),
        plate = o.texto("plate"),
        acquiredOn = o.texto("acquiredOn"),
        initialKm = o.decimal("initialKm") ?: 0.0,
        currentKm = o.decimal("currentKm") ?: 0.0,
        recommendedOil = o.texto("recommendedOil"),
        oilCapacityL = o.decimal("oilCapacityL"),
        notes = o.texto("notes")
    )

    /** `accessToken`, `refreshToken` e id de usuario de las respuestas de login, registro y refresh. */
    data class Tokens(val acceso: String, val refresco: String?, val usuarioId: String?, val email: String?)

    fun tokens(texto: String): Tokens {
        val o = json.parseToJsonElement(texto).jsonObject
        val usuario = o["user"] as? JsonObject
        return Tokens(
            acceso = o.texto("accessToken") ?: throw IllegalArgumentException("Respuesta sin accessToken"),
            refresco = o.texto("refreshToken"),
            usuarioId = usuario?.texto("id"),
            email = usuario?.texto("email")
        )
    }

    /** Mensaje de error de la API (`message`), o null si el cuerpo no es el esperado. */
    fun mensajeDeError(texto: String): String? = try {
        json.parseToJsonElement(texto).jsonObject.texto("message")
    } catch (e: Exception) {
        null
    }

    private fun JsonElement.jsonPrimitive(): JsonPrimitive = this as? JsonPrimitive
        ?: throw IllegalArgumentException("Se esperaba un valor simple")

    private fun JsonObject.texto(clave: String): String? = (this[clave] as? JsonPrimitive)?.contentOrNull
    private fun JsonObject.entero(clave: String): Int? = (this[clave] as? JsonPrimitive)?.intOrNull
    private fun JsonObject.decimal(clave: String): Double? = (this[clave] as? JsonPrimitive)?.doubleOrNull
}
