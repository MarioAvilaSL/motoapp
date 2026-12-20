package com.savila.motoapp.data.sync

import com.savila.motoapp.data.local.entity.PlanEntity
import com.savila.motoapp.data.local.entity.RegistroEntity
import com.savila.motoapp.data.local.entity.VehiculoEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EstadosMantenimientoTest {
    private val hoy = "2026-12-10"
    private fun moto(km: Double) = VehiculoEntity(
        id = "m1", nombre = "Pulsar", marca = "Bajaj", modelo = "NS", kilometrajeInicial = 1000.0, kilometrajeActual = km,
        fechaAdquisicion = "2026-01-01"
    )
    private fun plan(id: String, nombre: String, cadaKm: Double) =
        PlanEntity(id = id, vehiculoId = "m1", nombre = nombre, cadaKm = cadaKm, creadoEl = "2026-02-01")

    @Test
    fun usaLosRegistrosDeLaMoto_ySaltaLosBorrados() {
        val planes = listOf(plan("p1", "Aceite", 3000.0))
        val registros = listOf(
            RegistroEntity(id = "r1", vehiculoId = "m1", planId = "p1", fecha = "2026-06-01", kilometraje = 5000.0),
            RegistroEntity(id = "r2", vehiculoId = "m1", planId = "p1", fecha = "2026-08-01", kilometraje = 7000.0, eliminado = true)
        )
        val e = EstadosMantenimiento.de(moto(5500.0), planes, registros, hoy).single().estado
        assertEquals(5000.0, e.baseKm, 0.0)
        assertEquals("r1", e.baseRegistroId)
    }

    @Test
    fun ordena_vencidoPrimero() {
        val planes = listOf(plan("a", "A al día", 100000.0), plan("b", "B vencido", 100.0), plan("c", "C próximo", 600.0))
        val lista = EstadosMantenimiento.de(moto(1500.0), planes, emptyList(), hoy)
        assertEquals(listOf("b", "c", "a"), EstadosMantenimiento.ordenar(lista).map { it.plan.id })
    }

    @Test
    fun avisos_unaVezPorEstado_yVuelvenTrasCumplirse() {
        val planes = listOf(plan("b", "Cadena", 100.0), plan("c", "Aceite", 600.0), plan("a", "Filtro", 100000.0))
        val lista = EstadosMantenimiento.de(moto(1500.0), planes, emptyList(), hoy)

        val primera = AvisosLogic.decidir("Pulsar", lista, emptySet())
        assertEquals(setOf("b", "c"), primera.avisos.map { it.planId }.toSet())
        assertEquals(setOf("b:VENCIDO", "c:PROXIMO"), primera.avisados)
        assertTrue(primera.avisos.first { it.planId == "b" }.titulo.contains("vencido"))
        assertTrue(primera.avisos.first { it.planId == "b" }.texto.startsWith("Pulsar: Cadena."))

        // Segunda pasada sin cambios: no repite.
        assertTrue(AvisosLogic.decidir("Pulsar", lista, primera.avisados).avisos.isEmpty())

        // El próximo pasa a vencido: avisa otra vez, solo ese.
        val despues = EstadosMantenimiento.de(moto(1700.0), planes, emptyList(), hoy)
        val escalada = AvisosLogic.decidir("Pulsar", despues, primera.avisados)
        assertEquals(listOf("c"), escalada.avisos.map { it.planId })

        // Se hizo el mantenimiento de "b": sale de la lista de avisados y volverá a avisar la próxima vez.
        // (el plan "b" se cambió a cada 1000 km para que tras el registro quede al día)
        val planesAhora = planes.map { if (it.id == "b") it.copy(cadaKm = 1000.0) else it }
        val cumplido = EstadosMantenimiento.de(moto(1500.0), planesAhora, listOf(RegistroEntity(id = "r", vehiculoId = "m1", planId = "b", fecha = hoy, kilometraje = 1500.0)), hoy)
        assertEquals(setOf("c:PROXIMO"), AvisosLogic.decidir("Pulsar", cumplido, primera.avisados).avisados)
    }
}
