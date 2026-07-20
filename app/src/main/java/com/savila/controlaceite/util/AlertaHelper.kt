package com.savila.controlaceite.util

enum class EstadoAlerta {
    OK,        // faltan más km que el umbral de aviso
    PROXIMO,   // faltan menos km que el umbral de aviso (RF13: <500 km por defecto)
    VENCIDO    // se alcanzó o sobrepasó el km programado
}

data class EstadoMantenimiento(
    val kmRestantes: Double,
    val estado: EstadoAlerta
)

object AlertaHelper {

    /**
     * RF12: calcula automáticamente los km restantes para el siguiente cambio.
     * RF13: determina el estado (OK / PROXIMO / VENCIDO) según el umbral configurado.
     */
    fun calcular(
        kilometrajeActual: Double,
        proximoCambioKm: Double,
        umbralAvisoKm: Double
    ): EstadoMantenimiento {
        val restantes = proximoCambioKm - kilometrajeActual
        val estado = when {
            restantes <= 0 -> EstadoAlerta.VENCIDO
            restantes <= umbralAvisoKm -> EstadoAlerta.PROXIMO
            else -> EstadoAlerta.OK
        }
        return EstadoMantenimiento(kmRestantes = restantes, estado = estado)
    }
}
