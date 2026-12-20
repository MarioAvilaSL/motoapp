package com.savila.motoapp.data.remote

import com.savila.motoapp.data.sync.ApiJson
import com.savila.motoapp.data.sync.PaginaPull
import com.savila.motoapp.data.sync.ResultadoGenerico
import com.savila.motoapp.data.sync.ResultadoOp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit

/** La API respondió con un error. `status` 0 = no se pudo interpretar la respuesta. */
class ApiException(val status: Int, mensaje: String) : Exception(mensaje)

/** No hay sesión iniciada, o el servidor ya no la acepta: hay que entrar de nuevo. */
class SinSesionException(mensaje: String = "Inicia sesión para sincronizar.") : Exception(mensaje)

/**
 * Cliente de la API. Guarda el token de acceso (15 min) en memoria y lo renueva solo con el refresh token
 * cuando el servidor responde 401. Los errores de red salen como `IOException`.
 */
class ApiClient(
    private val sesion: SesionStore,
    private val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()
) {
    private val json = "application/json; charset=utf-8".toMediaType()
    private val renovando = Mutex()

    @Volatile
    private var tokenAcceso: String? = null

    /** Devuelve el id del usuario. */
    suspend fun iniciarSesion(servidor: String, email: String, clave: String, crearCuenta: Boolean): String? {
        val ruta = if (crearCuenta) "/api/auth/register" else "/api/auth/login"
        val cuerpo = buildJsonObject {
            put("email", email.trim())
            put("password", clave)
            put("client", "mobile")
        }.toString()
        val respuesta = ejecutar(Request.Builder().url(servidor + ruta).post(cuerpo.toRequestBody(json)).build())
        val tokens = ApiJson.tokens(respuesta.cuerpo)
        val refresco = tokens.refresco ?: throw ApiException(0, "El servidor no devolvió el token de sesión.")
        tokenAcceso = tokens.acceso
        sesion.guardarCuenta(servidor, tokens.email ?: email.trim().lowercase(), tokens.usuarioId, refresco)
        return tokens.usuarioId
    }

    suspend fun cerrarSesion() {
        val servidor = sesion.servidor()
        val refresco = sesion.refreshToken()
        tokenAcceso = null
        sesion.cerrarSesion()
        if (refresco != null && servidor.isNotEmpty()) {
            // Avisa al servidor para que revoque la sesión; si no hay red, la sesión local ya está cerrada.
            try {
                val cuerpo = buildJsonObject { put("refreshToken", refresco) }.toString()
                ejecutar(Request.Builder().url("$servidor/api/auth/logout").post(cuerpo.toRequestBody(json)).build())
            } catch (e: Exception) {
                // Ignorado a propósito.
            }
        }
    }

    suspend fun pull(desde: Long, limite: Int = 200): PaginaPull {
        val respuesta = autenticada { servidor ->
            Request.Builder().url("$servidor/api/sync/pull?since=$desde&limit=$limite").get()
        }
        return ApiJson.paginaPull(respuesta)
    }

    suspend fun push(operaciones: List<JsonObject>): List<ResultadoOp> {
        val cuerpo = ApiJson.cuerpoPush(operaciones)
        val respuesta = autenticada { servidor ->
            Request.Builder().url("$servidor/api/sync/push").post(cuerpo.toRequestBody(json))
        }
        return ApiJson.resultadosPush(respuesta)
    }

    /** Igual que `push`, para planes, registros y piezas. */
    suspend fun pushGenerico(operaciones: List<JsonObject>): List<ResultadoGenerico> {
        val cuerpo = ApiJson.cuerpoPush(operaciones)
        val respuesta = autenticada { servidor ->
            Request.Builder().url("$servidor/api/sync/push").post(cuerpo.toRequestBody(json))
        }
        return ApiJson.resultadosPushGenericos(respuesta)
    }

    // --- Internos ---

    private class Respuesta(val status: Int, val cuerpo: String)

    private suspend fun ejecutar(peticion: Request): Respuesta = withContext(Dispatchers.IO) {
        http.newCall(peticion).execute().use { r ->
            val texto = r.body?.string().orEmpty()
            if (!r.isSuccessful) {
                throw ApiException(r.code, ApiJson.mensajeDeError(texto) ?: "Error del servidor (${r.code}).")
            }
            Respuesta(r.code, texto)
        }
    }

    /** Hace la petición con el token de acceso; si el servidor responde 401, renueva la sesión y reintenta una vez. */
    private suspend fun autenticada(construir: (String) -> Request.Builder): String {
        val servidor = sesion.servidor()
        if (servidor.isEmpty()) throw SinSesionException()
        if (tokenAcceso == null) renovarSesion(servidor, null)
        try {
            return enviar(construir, servidor)
        } catch (e: ApiException) {
            if (e.status != 401) throw e
        }
        renovarSesion(servidor, tokenAcceso)
        try {
            return enviar(construir, servidor)
        } catch (e: ApiException) {
            if (e.status == 401) throw SinSesionException("La sesión caducó. Inicia sesión de nuevo.")
            throw e
        }
    }

    private suspend fun enviar(construir: (String) -> Request.Builder, servidor: String): String {
        val peticion = construir(servidor).header("Authorization", "Bearer ${tokenAcceso.orEmpty()}").build()
        return ejecutar(peticion).cuerpo
    }

    /**
     * Cambia el refresh token por uno nuevo. Solo una renovación a la vez: el servidor rota el token en cada
     * uso, así que dos renovaciones simultáneas harían que la segunda usara un token ya gastado.
     * `tokenUsado` es el token de acceso que falló; si otro ya lo renovó mientras esperábamos, no se repite.
     */
    private suspend fun renovarSesion(servidor: String, tokenUsado: String?) {
        renovando.withLock {
            if (tokenAcceso != null && tokenAcceso != tokenUsado) return
            val refresco = sesion.refreshToken() ?: throw SinSesionException()
            val cuerpo = buildJsonObject { put("refreshToken", refresco) }.toString()
            try {
                val respuesta = ejecutar(
                    Request.Builder().url("$servidor/api/auth/refresh").post(cuerpo.toRequestBody(json)).build()
                )
                val tokens = ApiJson.tokens(respuesta.cuerpo)
                tokenAcceso = tokens.acceso
                tokens.refresco?.let { sesion.guardarRefresh(it) }
            } catch (e: ApiException) {
                if (e.status == 401) {
                    tokenAcceso = null
                    sesion.cerrarSesion()
                    throw SinSesionException("La sesión caducó. Inicia sesión de nuevo.")
                }
                throw e
            }
        }
    }
}
