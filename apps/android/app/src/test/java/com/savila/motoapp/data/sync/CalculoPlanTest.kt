package com.savila.motoapp.data.sync

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Son los mismos casos que `apps/api/test/status.test.ts`: web, API y teléfono deben coincidir. */
class CalculoPlanTest {
    private val hoy = "2026-12-10"

    private fun moto(km: Double, adquirida: String? = "2026-01-01") = MotoDatos(1000.0, km, adquirida)
    private fun plan(
        cadaKm: Double? = 3000.0, cadaDias: Int? = null, venceEl: String? = null,
        activo: Boolean = true, creadoEl: String = "2026-02-01"
    ) = PlanDatos("p1", cadaKm, cadaDias, venceEl, 200.0, 15, activo, creadoEl)
    private fun registro(id: String = "r1", planId: String? = "p1", fecha: String = "2026-06-01", km: Double = 5000.0) =
        RegistroDatos(id, planId, fecha, km)

    @Test
    fun sinRegistros_cuentaDesdeElKilometrajeInicial() {
        val s = CalculoPlan.estado(plan(), emptyList(), moto(1500.0), hoy)
        assertEquals(1000.0, s.baseKm, 0.0)
        assertEquals(4000.0, s.proximoKm!!, 0.0)
        assertEquals(2500.0, s.kmRestantes!!, 0.0)
        assertEquals(EstadoPlan.AL_DIA, s.estado)
        assertNull(s.baseRegistroId)
    }

    @Test
    fun conRegistros_cuentaDesdeElUltimoDelPlan() {
        val registros = listOf(
            registro("a", km = 4000.0, fecha = "2026-03-01"),
            registro("b", km = 5000.0),
            registro("c", planId = "otro", km = 9000.0, fecha = "2026-11-01")
        )
        val s = CalculoPlan.estado(plan(), registros, moto(5500.0), hoy)
        assertEquals(5000.0, s.baseKm, 0.0)
        assertEquals("b", s.baseRegistroId)
        assertEquals(8000.0, s.proximoKm!!, 0.0)
    }

    @Test
    fun proximoYVencidoPorKilometros() {
        val r = listOf(registro())
        assertEquals(EstadoPlan.AL_DIA, CalculoPlan.estado(plan(), r, moto(7700.0), hoy).estado)
        assertEquals(EstadoPlan.PROXIMO, CalculoPlan.estado(plan(), r, moto(7800.0), hoy).estado)
        assertEquals(EstadoPlan.PROXIMO, CalculoPlan.estado(plan(), r, moto(7999.9), hoy).estado)
        val vencido = CalculoPlan.estado(plan(), r, moto(8000.0), hoy)
        assertEquals(EstadoPlan.VENCIDO, vencido.estado)
        assertEquals(Motivo.KM, vencido.motivo)
        assertEquals(-400.0, CalculoPlan.estado(plan(), r, moto(8400.0), hoy).kmRestantes!!, 0.0)
    }

    @Test
    fun porDias() {
        val p = plan(cadaKm = null, cadaDias = 180)
        val r = listOf(registro(fecha = "2026-06-20"))
        val s = CalculoPlan.estado(p, r, moto(5100.0), "2026-12-10")
        assertEquals("2026-12-17", s.proximaFecha)
        assertEquals(7, s.diasRestantes)
        assertEquals(EstadoPlan.PROXIMO, s.estado)
        assertEquals(Motivo.DIAS, s.motivo)
        assertEquals(EstadoPlan.VENCIDO, CalculoPlan.estado(p, r, moto(5100.0), "2026-12-17").estado)
        assertEquals(EstadoPlan.AL_DIA, CalculoPlan.estado(p, r, moto(5100.0), "2026-11-01").estado)
    }

    @Test
    fun fechaFija() {
        val p = plan(cadaKm = null, venceEl = "2026-12-20")
        val s = CalculoPlan.estado(p, emptyList(), moto(1000.0), hoy)
        assertEquals(Motivo.FECHA, s.motivo)
        assertEquals(10, s.diasRestantes)
        assertEquals(EstadoPlan.PROXIMO, s.estado)
        assertEquals(EstadoPlan.VENCIDO, CalculoPlan.estado(p, emptyList(), moto(1000.0), "2026-12-21").estado)
    }

    @Test
    fun combinado_vale_loQueOcurraPrimero() {
        val p = plan(cadaKm = 3000.0, cadaDias = 90)
        val porDias = CalculoPlan.estado(p, listOf(registro(fecha = "2026-09-01")), moto(5200.0), hoy)
        assertEquals(EstadoPlan.VENCIDO, porDias.estado)
        assertEquals(Motivo.DIAS, porDias.motivo)
        val porKm = CalculoPlan.estado(p, listOf(registro(fecha = "2026-12-01")), moto(8100.0), hoy)
        assertEquals(EstadoPlan.VENCIDO, porKm.estado)
        assertEquals(Motivo.KM, porKm.motivo)
    }

    @Test
    fun planPausado_noAvisa() {
        val s = CalculoPlan.estado(plan(activo = false), emptyList(), moto(99999.0), hoy)
        assertEquals(EstadoPlan.PAUSADO, s.estado)
        assertNull(s.motivo)
    }

    @Test
    fun sinFechaDeAdquisicion_usaLaCreacionDelPlan() {
        val p = plan(cadaKm = null, cadaDias = 30, creadoEl = "2026-11-20")
        val s = CalculoPlan.estado(p, emptyList(), moto(1000.0, adquirida = null), hoy)
        assertEquals("2026-11-20", s.baseFecha)
        assertEquals("2026-12-20", s.proximaFecha)
    }

    @Test
    fun redondeaAUnDecimal() {
        val s = CalculoPlan.estado(plan(cadaKm = 1000.25), emptyList(), moto(1000.1), hoy)
        assertEquals(2000.3, s.proximoKm!!, 0.0)
        assertEquals(1000.2, s.kmRestantes!!, 0.0)
    }

    @Test
    fun frasesCortas() {
        fun frase(p: PlanDatos, km: Double, r: List<RegistroDatos> = emptyList(), dia: String = hoy) =
            CalculoPlan.describir(CalculoPlan.estado(p, r, moto(km), dia))
        assertEquals("Faltan 2500 km", frase(plan(), 1500.0))
        assertEquals("Pasado por 400 km", frase(plan(), 8400.0, listOf(registro())))
        assertEquals("Vence hoy", frase(plan(cadaKm = null, venceEl = hoy), 1000.0))
        assertEquals("Faltan 1 día", frase(plan(cadaKm = null, venceEl = "2026-12-11"), 1000.0))
        assertEquals("Vencido hace 5 días", frase(plan(cadaKm = null, venceEl = "2026-12-05"), 1000.0))
        assertEquals("Plan pausado", frase(plan(activo = false), 1000.0))
    }
}
