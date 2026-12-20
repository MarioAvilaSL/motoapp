package com.savila.motoapp.data.sync

import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.roundToLong

enum class EstadoPlan { AL_DIA, PROXIMO, VENCIDO, PAUSADO }

/** Qué regla decide el estado de un plan. */
enum class Motivo { KM, DIAS, FECHA }

data class PlanDatos(
    val id: String,
    val cadaKm: Double?,
    val cadaDias: Int?,
    val venceEl: String?,
    val avisoKm: Double,
    val avisoDias: Int,
    val activo: Boolean,
    val creadoEl: String
)

data class RegistroDatos(val id: String, val planId: String?, val fecha: String, val kilometraje: Double)

data class MotoDatos(val kmInicial: Double, val kmActual: Double, val adquiridaEl: String?)

data class EstadoDePlan(
    val planId: String,
    val estado: EstadoPlan,
    val motivo: Motivo?,
    val baseKm: Double,
    val baseFecha: String,
    val baseRegistroId: String?,
    val proximoKm: Double?,
    val proximaFecha: String?,
    val kmRestantes: Double?,
    val diasRestantes: Int?
)

/**
 * Cuándo toca cada plan. Es el mismo cálculo que hace la API (`apps/api/src/maintenance/status.ts`):
 * web y teléfono deben decir lo mismo. Nunca se guarda: se calcula con el kilometraje y la fecha de hoy.
 */
object CalculoPlan {

    private fun redondear(n: Double) = (n * 10).roundToLong() / 10.0

    private fun estadoDe(restante: Double, aviso: Double): EstadoPlan = when {
        restante <= 0 -> EstadoPlan.VENCIDO
        restante <= aviso -> EstadoPlan.PROXIMO
        else -> EstadoPlan.AL_DIA
    }

    private fun gravedad(e: EstadoPlan) = when (e) {
        EstadoPlan.AL_DIA -> 0
        EstadoPlan.PROXIMO -> 1
        EstadoPlan.VENCIDO -> 2
        EstadoPlan.PAUSADO -> -1
    }

    fun estado(plan: PlanDatos, registros: List<RegistroDatos>, moto: MotoDatos, hoy: String): EstadoDePlan {
        // El último registro del plan fija el punto de partida (más reciente por fecha y, si empatan, por km).
        val ultimo = registros.filter { it.planId == plan.id }
            .sortedWith(compareByDescending<RegistroDatos> { it.fecha }.thenByDescending { it.kilometraje })
            .firstOrNull()
        val baseKm = ultimo?.kilometraje ?: moto.kmInicial
        val baseFecha = ultimo?.fecha ?: (moto.adquiridaEl ?: plan.creadoEl)

        val proximoKm = plan.cadaKm?.let { redondear(baseKm + it) }
        val porDias = plan.cadaDias?.let { LocalDate.parse(baseFecha).plusDays(it.toLong()).toString() }
        val kmRestantes = proximoKm?.let { redondear(it - moto.kmActual) }
        val dias = { fecha: String -> ChronoUnit.DAYS.between(LocalDate.parse(hoy), LocalDate.parse(fecha)).toInt() }

        // Cada regla da su estado; vale el peor ("lo que ocurra primero").
        var estado = EstadoPlan.AL_DIA
        var motivo: Motivo? = null
        fun considerar(m: Motivo, e: EstadoPlan) {
            if (motivo == null || gravedad(e) > gravedad(estado)) {
                estado = e
                motivo = m
            }
        }
        if (plan.activo) {
            if (kmRestantes != null) considerar(Motivo.KM, estadoDe(kmRestantes, plan.avisoKm))
            if (porDias != null) considerar(Motivo.DIAS, estadoDe(dias(porDias).toDouble(), plan.avisoDias.toDouble()))
            if (plan.venceEl != null) considerar(Motivo.FECHA, estadoDe(dias(plan.venceEl).toDouble(), plan.avisoDias.toDouble()))
        } else {
            estado = EstadoPlan.PAUSADO
        }

        // La fecha que se muestra es la más cercana entre el intervalo de días y la fecha fija.
        val proximaFecha = listOfNotNull(porDias, plan.venceEl).minOrNull()
        return EstadoDePlan(
            planId = plan.id,
            estado = estado,
            motivo = if (estado == EstadoPlan.PAUSADO) null else motivo,
            baseKm = baseKm,
            baseFecha = baseFecha,
            baseRegistroId = ultimo?.id,
            proximoKm = proximoKm,
            proximaFecha = proximaFecha,
            kmRestantes = kmRestantes,
            diasRestantes = proximaFecha?.let { dias(it) }
        )
    }

    /** Frase corta: "Faltan 340 km", "Vencido hace 5 días", "Vence hoy". */
    fun describir(e: EstadoDePlan): String {
        fun n(v: Double) = if (v == Math.floor(v)) v.toLong().toString() else "%.1f".format(java.util.Locale.US, v)
        if (e.estado == EstadoPlan.PAUSADO) return "Plan pausado"
        if (e.motivo == Motivo.KM && e.kmRestantes != null) {
            val km = e.kmRestantes
            return when {
                km > 0 -> "Faltan ${n(km)} km"
                km == 0.0 -> "Toca ahora (km)"
                else -> "Pasado por ${n(-km)} km"
            }
        }
        val d = e.diasRestantes ?: return "Sin datos"
        return when {
            d > 0 -> "Faltan $d ${if (d == 1) "día" else "días"}"
            d == 0 -> "Vence hoy"
            else -> "Vencido hace ${-d} ${if (d == -1) "día" else "días"}"
        }
    }
}
