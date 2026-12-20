package com.savila.motoapp.ui.cuenta

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.savila.motoapp.data.local.dao.PiezaDao
import com.savila.motoapp.data.local.dao.PlanDao
import com.savila.motoapp.data.local.dao.RegistroDao
import com.savila.motoapp.data.local.dao.VehiculoDao
import com.savila.motoapp.data.remote.ApiClient
import com.savila.motoapp.data.remote.ApiException
import com.savila.motoapp.data.remote.EstadoSesion
import com.savila.motoapp.data.remote.SesionStore
import com.savila.motoapp.data.sync.ResultadoSync
import com.savila.motoapp.data.sync.SyncLogic
import com.savila.motoapp.data.sync.SyncRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.IOException

data class CuentaFormState(
    val servidor: String = "",
    val email: String = "",
    val clave: String = "",
    val trabajando: Boolean = false,
    /** Resultado de la última acción, para mostrar debajo de los botones. */
    val mensaje: String? = null,
    val esError: Boolean = false
)

class CuentaViewModel(
    private val sesion: SesionStore,
    private val api: ApiClient,
    private val sync: SyncRepository,
    dao: VehiculoDao,
    planDao: PlanDao,
    registroDao: RegistroDao,
    piezaDao: PiezaDao
) : ViewModel() {

    val estadoSesion: StateFlow<EstadoSesion> = sesion.estado
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), EstadoSesion("", "", false, 0L))

    // Se cuentan motos, planes, registros y piezas.
    val pendientes: StateFlow<Int> = combine(
        dao.observarCantidadPendientes(), planDao.observarCantidadPendientes(),
        registroDao.observarCantidadPendientes(), piezaDao.observarCantidadPendientes()
    ) { a, b, c, d -> a + b + c + d }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val conError: StateFlow<Int> = combine(
        dao.observarCantidadConError(), planDao.observarCantidadConError(),
        registroDao.observarCantidadConError(), piezaDao.observarCantidadConError()
    ) { a, b, c, d -> a + b + c + d }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    var form by mutableStateOf(CuentaFormState())
        private set

    init {
        // Recuerda la dirección y el correo usados la última vez.
        viewModelScope.launch {
            val servidor = sesion.servidor()
            val email = sesion.estado.first().email
            form = form.copy(servidor = servidor, email = email)
        }
    }

    fun actualizar(cambio: (CuentaFormState) -> CuentaFormState) {
        form = cambio(form).copy(mensaje = null)
    }

    fun iniciarSesion() = entrar(crearCuenta = false)

    fun crearCuenta() = entrar(crearCuenta = true)

    private fun entrar(crearCuenta: Boolean) {
        val actual = form
        val servidor = SyncLogic.normalizarUrl(actual.servidor)
        if (servidor.isEmpty() || actual.email.isBlank() || actual.clave.isEmpty()) {
            form = actual.copy(mensaje = "Escribe la dirección del servidor, tu correo y tu contraseña.", esError = true)
            return
        }
        form = actual.copy(servidor = servidor, trabajando = true, mensaje = null)
        viewModelScope.launch {
            form = try {
                val cuentaAnterior = sesion.cuentaId()
                val cuentaNueva = api.iniciarSesion(servidor, actual.email, actual.clave, crearCuenta)
                if (cuentaAnterior != null && cuentaNueva != null && cuentaAnterior != cuentaNueva) {
                    // Los datos locales pertenecen a otra cuenta: no se mezclan.
                    api.cerrarSesion()
                    form.copy(
                        trabajando = false, clave = "", esError = true,
                        mensaje = "Esta app ya tiene datos de otra cuenta. Borra los datos de la app (Ajustes de Android) para usar una distinta."
                    )
                } else {
                    form.copy(trabajando = false, clave = "", esError = false, mensaje = "Sesión iniciada.")
                }
            } catch (e: ApiException) {
                form.copy(trabajando = false, esError = true, mensaje = e.message)
            } catch (e: IOException) {
                form.copy(trabajando = false, esError = true, mensaje = "No se pudo conectar con $servidor. ¿Está encendida la API y estás en la misma red?")
            } catch (e: IllegalArgumentException) {
                form.copy(trabajando = false, esError = true, mensaje = "Respuesta inesperada del servidor.")
            }
            if (!form.esError) sincronizarAhora()
        }
    }

    fun sincronizarAhora() {
        form = form.copy(trabajando = true, mensaje = null)
        viewModelScope.launch {
            val resultado = sync.sincronizar()
            form = when (resultado) {
                is ResultadoSync.Listo -> form.copy(
                    trabajando = false, esError = false,
                    mensaje = "Sincronizado: ${resultado.enviadas} enviados, ${resultado.recibidas} recibidos" +
                        if (resultado.rechazadas > 0) ", ${resultado.rechazadas} rechazados." else "."
                )
                is ResultadoSync.SinSesion -> form.copy(trabajando = false, esError = true, mensaje = resultado.mensaje)
                is ResultadoSync.Fallo -> form.copy(trabajando = false, esError = true, mensaje = resultado.mensaje)
            }
        }
    }

    fun cerrarSesion() {
        viewModelScope.launch {
            api.cerrarSesion()
            form = form.copy(mensaje = "Sesión cerrada. Tus datos siguen en este teléfono.", esError = false)
        }
    }
}
