package com.savila.motoapp.ui.mantenimiento

import com.savila.motoapp.data.local.entity.PlanEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FormulariosTest {

    private val planOk = PlanForm(nombre = "Aceite", cadaKm = "3000")

    @Test
    fun plan_exigeNombreYAlMenosUnaRegla() {
        assertNotNull(ValidacionPlan.validar(PlanForm()))
        assertTrue(ValidacionPlan.validar(PlanForm(nombre = "x"))!!.contains("al menos una regla"))
        assertNull(ValidacionPlan.validar(planOk))
        assertNull(ValidacionPlan.validar(PlanForm(nombre = "x", venceEl = "2026-12-20")))
        assertNull(ValidacionPlan.validar(PlanForm(nombre = "x", cadaDias = "180")))
    }

    @Test
    fun plan_rechazaValoresRaros() {
        assertNotNull(ValidacionPlan.validar(planOk.copy(cadaKm = "-5")))
        assertNotNull(ValidacionPlan.validar(planOk.copy(cadaKm = "abc")))
        assertNotNull(ValidacionPlan.validar(planOk.copy(cadaDias = "1.5")))
        assertNotNull(ValidacionPlan.validar(planOk.copy(venceEl = "20/12/2026")))
        assertNotNull(ValidacionPlan.validar(planOk.copy(avisoKm = "")))
        assertNotNull(ValidacionPlan.validar(planOk.copy(avisoDias = "-1")))
    }

    @Test
    fun plan_aceptaComaDecimal_yConvierte() {
        val f = planOk.copy(cadaKm = "3000,5", cadaDias = "90", avisoKm = "150,5", descripcion = "  ")
        assertNull(ValidacionPlan.validar(f))
        val p = ValidacionPlan.aEntidad(f, "m1", null, "2026-12-11")
        assertEquals(3000.5, p.cadaKm!!, 0.0)
        assertEquals(90, p.cadaDias)
        assertEquals(150.5, p.avisoKm, 0.0)
        assertNull(p.descripcion)
        assertEquals("2026-12-11", p.creadoEl)
    }

    @Test
    fun plan_alEditar_conservaIdYFechaDeCreacion() {
        val base = PlanEntity(id = "p9", vehiculoId = "m1", nombre = "Viejo", cadaKm = 1000.0, creadoEl = "2026-01-05")
        val p = ValidacionPlan.aEntidad(PlanForm.de(base).copy(nombre = "Nuevo"), "m1", base, "2026-12-11")
        assertEquals("p9", p.id)
        assertEquals("2026-01-05", p.creadoEl)
        assertEquals("Nuevo", p.nombre)
        assertEquals("1000", PlanForm.de(base).cadaKm)
    }

    private val registroOk = RegistroForm(fecha = "2026-12-01", kilometraje = "4500")

    @Test
    fun registro_validaFechaYKilometraje() {
        assertNull(ValidacionRegistro.validar(registroOk))
        assertNotNull(ValidacionRegistro.validar(registroOk.copy(fecha = "ayer")))
        assertNotNull(ValidacionRegistro.validar(registroOk.copy(kilometraje = "")))
        assertNotNull(ValidacionRegistro.validar(registroOk.copy(kilometraje = "-1")))
        assertNotNull(ValidacionRegistro.validar(registroOk.copy(costo = "-3")))
    }

    @Test
    fun registro_validaCadaPieza() {
        assertTrue(ValidacionRegistro.validar(registroOk.copy(piezas = listOf(PiezaForm(nombre = "A"), PiezaForm())))!!.contains("pieza 2"))
        assertNotNull(ValidacionRegistro.validar(registroOk.copy(piezas = listOf(PiezaForm(nombre = "A", cantidad = "0")))))
        assertNull(ValidacionRegistro.validar(registroOk.copy(piezas = listOf(PiezaForm(nombre = "A", cantidad = "1,9", costo = "5")))))
    }

    @Test
    fun registro_aEntidades_enlazaLasPiezasConElRegistro() {
        val f = registroOk.copy(
            costo = "25,5", trabajo = " Cambio de aceite ",
            piezas = listOf(PiezaForm(nombre = "Aceite 5100", cantidad = "1,9", unidad = "l"), PiezaForm(id = "x1", nombre = "Filtro", tipo = "part"))
        )
        val (r, piezas) = ValidacionRegistro.aEntidades(f, "m1", null)
        assertEquals("m1", r.vehiculoId)
        assertEquals(25.5, r.costo!!, 0.0)
        assertEquals("Cambio de aceite", r.trabajo)
        assertNull(r.planId)
        assertEquals(listOf(r.id, r.id), piezas.map { it.registroId })
        assertEquals(1.9, piezas[0].cantidad!!, 0.0)
        assertEquals("x1", piezas[1].id) // conserva el id de una pieza existente
        assertTrue(piezas[0].id.isNotEmpty() && piezas[0].id != "x1")
    }
}
