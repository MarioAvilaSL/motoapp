package com.savila.motoapp.data.sync

import com.savila.motoapp.data.local.entity.PlanEntity
import com.savila.motoapp.data.local.entity.RegistroEntity
import com.savila.motoapp.data.local.entity.VehiculoEntity

/** Un plan junto con su estado calculado. */
data class PlanConEstado(val plan: PlanEntity, val estado: EstadoDePlan)

/** Puente entre las entidades de Room y el cálculo (que es Kotlin puro). */
object EstadosMantenimiento {

    fun de(moto: VehiculoEntity, planes: List<PlanEntity>, registros: List<RegistroEntity>, hoy: String): List<PlanConEstado> {
        val datosMoto = MotoDatos(moto.kilometrajeInicial, moto.kilometrajeActual, moto.fechaAdquisicion)
        val datosRegistros = registros.filter { it.vehiculoId == moto.id && !it.eliminado }
            .map { RegistroDatos(it.id, it.planId, it.fecha, it.kilometraje) }
        return planes.filter { it.vehiculoId == moto.id && !it.eliminado }.map { plan ->
            val datos = PlanDatos(plan.id, plan.cadaKm, plan.cadaDias, plan.venceEl, plan.avisoKm, plan.avisoDias, plan.activo, plan.creadoEl)
            PlanConEstado(plan, CalculoPlan.estado(datos, datosRegistros, datosMoto, hoy))
        }
    }

    /** Orden de pantalla: primero lo vencido, luego lo próximo, luego lo demás; por nombre dentro de cada grupo. */
    fun ordenar(lista: List<PlanConEstado>): List<PlanConEstado> {
        fun rango(e: EstadoPlan) = when (e) {
            EstadoPlan.VENCIDO -> 0
            EstadoPlan.PROXIMO -> 1
            EstadoPlan.AL_DIA -> 2
            EstadoPlan.PAUSADO -> 3
        }
        return lista.sortedWith(compareBy<PlanConEstado> { rango(it.estado.estado) }.thenBy { it.plan.nombre.lowercase() })
    }
}

/** Qué avisar por notificación: cada plan se avisa una vez al pasar a "próximo" y otra al pasar a "vencido". */
object AvisosLogic {

    data class Aviso(val clave: String, val planId: String, val titulo: String, val texto: String)

    data class Decision(val avisos: List<Aviso>, val avisados: Set<String>)

    /**
     * `yaAvisados` son las claves (`planId:ESTADO`) de la vez anterior. Un plan que vuelve a estar al día deja de
     * figurar en `avisados`, así que su próximo aviso volverá a sonar.
     */
    fun decidir(vehiculo: String, estados: List<PlanConEstado>, yaAvisados: Set<String>): Decision {
        val vigentes = mutableSetOf<String>()
        val avisos = mutableListOf<Aviso>()
        for (p in estados) {
            val e = p.estado.estado
            if (e != EstadoPlan.PROXIMO && e != EstadoPlan.VENCIDO) continue
            val clave = "${p.plan.id}:${e.name}"
            vigentes += clave
            if (clave in yaAvisados) continue
            val titulo = if (e == EstadoPlan.VENCIDO) "Mantenimiento vencido" else "Mantenimiento próximo"
            avisos += Aviso(clave, p.plan.id, titulo, "$vehiculo: ${p.plan.nombre}. ${CalculoPlan.describir(p.estado)}.")
        }
        return Decision(avisos, vigentes)
    }
}
