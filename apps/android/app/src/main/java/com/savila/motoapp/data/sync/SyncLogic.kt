package com.savila.motoapp.data.sync

import com.savila.motoapp.data.local.entity.VehiculoEntity

/** Qué hacer en la base local con una respuesta del servidor. */
sealed interface Accion {
    data class Guardar(val moto: VehiculoEntity) : Accion
    data class Quitar(val id: String) : Accion
    data object Nada : Accion
}

/** Reglas para aplicar lo que dice el servidor. Kotlin puro: se prueba sin Android. */
object SyncLogic {

    /**
     * Resultado de una operación enviada.
     * `enviados` son los valores que se mandaron: si el usuario cambió un campo otra vez mientras tanto
     * (su valor actual ya no coincide con lo enviado), ese campo sigue pendiente y no se pisa.
     */
    fun alResultado(local: VehiculoEntity?, enviados: Map<String, Any?>, resultado: ResultadoOp): Accion {
        if (local == null) return Accion.Nada
        return when (resultado) {
            is ResultadoOp.Aplicado -> {
                val conservar = CamposVehiculo.leerPendientes(local.camposPendientes).filter { campo ->
                    campo !in enviados || CamposVehiculo.valor(local, campo) != enviados[campo]
                }.toSet()
                Accion.Guardar(CamposVehiculo.aplicarServidor(local, resultado.registro, conservar))
            }
            is ResultadoOp.Eliminado -> Accion.Quitar(local.id)
            // Se deja pendiente, con el motivo a la vista. No se reintenta hasta que el usuario lo corrija.
            is ResultadoOp.Rechazado -> Accion.Guardar(local.copy(errorSync = resultado.mensaje))
        }
    }

    /**
     * Cambio recibido del servidor.
     * - Borrado en el servidor: gana el borrado.
     * - Versión que ya tenemos o más vieja: se ignora.
     * - Versión más nueva: se toma, salvo los campos con cambios locales pendientes (se enviarán encima).
     */
    fun alCambioRemoto(local: VehiculoEntity?, cambio: CambioPull): Accion {
        if (cambio.eliminado) return if (local != null) Accion.Quitar(local.id) else Accion.Nada
        val registro = cambio.registro ?: return Accion.Nada
        if (local == null) return Accion.Guardar(CamposVehiculo.desdeServidor(registro))
        if (registro.version <= local.versionServidor) return Accion.Nada
        val pendientes = CamposVehiculo.leerPendientes(local.camposPendientes)
        return Accion.Guardar(CamposVehiculo.aplicarServidor(local, registro, pendientes))
    }

    /** Normaliza la dirección del servidor que escribe el usuario: agrega http:// si falta y quita las barras finales. */
    fun normalizarUrl(texto: String): String {
        var url = texto.trim()
        if (url.isEmpty()) return ""
        if (!url.startsWith("http://") && !url.startsWith("https://")) url = "http://$url"
        url = url.trimEnd('/')
        if (url.endsWith("/api")) url = url.removeSuffix("/api")
        return url
    }
}
