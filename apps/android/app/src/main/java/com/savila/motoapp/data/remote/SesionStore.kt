package com.savila.motoapp.data.remote

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.sesionDataStore by preferencesDataStore(name = "sesion")

/** Lo que se muestra en la interfaz sobre la cuenta. */
data class EstadoSesion(
    val servidor: String,
    val email: String,
    val conSesion: Boolean,
    /** Última vez que se sincronizó correctamente (epoch ms), o 0. */
    val ultimaSync: Long
)

/** Datos de la cuenta en el teléfono. El refresh token se guarda cifrado (ver `CifradoLocal`). */
class SesionStore(private val context: Context) {

    private object Claves {
        val SERVIDOR = stringPreferencesKey("servidor")
        val EMAIL = stringPreferencesKey("email")
        val CUENTA_ID = stringPreferencesKey("cuenta_id")
        val REFRESH = stringPreferencesKey("refresh_cifrado")
        val CURSOR = longPreferencesKey("cursor")
        val ULTIMA_SYNC = longPreferencesKey("ultima_sync")
        val ESQUEMA_SYNC = longPreferencesKey("esquema_sync")
    }

    val estado: Flow<EstadoSesion> = context.sesionDataStore.data.map { p ->
        EstadoSesion(
            servidor = p[Claves.SERVIDOR].orEmpty(),
            email = p[Claves.EMAIL].orEmpty(),
            conSesion = !p[Claves.REFRESH].isNullOrEmpty(),
            ultimaSync = p[Claves.ULTIMA_SYNC] ?: 0L
        )
    }

    suspend fun servidor(): String = context.sesionDataStore.data.first()[Claves.SERVIDOR].orEmpty()

    suspend fun cuentaId(): String? = context.sesionDataStore.data.first()[Claves.CUENTA_ID]

    suspend fun refreshToken(): String? =
        context.sesionDataStore.data.first()[Claves.REFRESH]?.let { CifradoLocal.descifrar(it) }

    suspend fun cursor(): Long = context.sesionDataStore.data.first()[Claves.CURSOR] ?: 0L

    suspend fun guardarCursor(valor: Long) {
        context.sesionDataStore.edit { it[Claves.CURSOR] = valor }
    }

    /**
     * Si la base local cambió de esquema desde la última vez, el cursor se reinicia para volver a descargar todo
     * (lo ya conocido se ignora por su versión). Devuelve true si se reinició.
     */
    suspend fun prepararEsquema(actual: Int): Boolean {
        var reiniciado = false
        context.sesionDataStore.edit {
            if ((it[Claves.ESQUEMA_SYNC] ?: 0L) < actual) {
                it[Claves.CURSOR] = 0L
                it[Claves.ESQUEMA_SYNC] = actual.toLong()
                reiniciado = true
            }
        }
        return reiniciado
    }

    suspend fun marcarSincronizado(ahora: Long) {
        context.sesionDataStore.edit { it[Claves.ULTIMA_SYNC] = ahora }
    }

    suspend fun guardarRefresh(token: String) {
        context.sesionDataStore.edit { it[Claves.REFRESH] = CifradoLocal.cifrar(token) }
    }

    suspend fun guardarCuenta(servidor: String, email: String, cuentaId: String?, refresh: String) {
        context.sesionDataStore.edit {
            it[Claves.SERVIDOR] = servidor
            it[Claves.EMAIL] = email
            if (cuentaId != null) it[Claves.CUENTA_ID] = cuentaId
            it[Claves.REFRESH] = CifradoLocal.cifrar(refresh)
        }
    }

    /** Cierra la sesión pero conserva servidor, cuenta y cursor: al volver a entrar con la misma cuenta se continúa. */
    suspend fun cerrarSesion() {
        context.sesionDataStore.edit { it.remove(Claves.REFRESH) }
    }
}
