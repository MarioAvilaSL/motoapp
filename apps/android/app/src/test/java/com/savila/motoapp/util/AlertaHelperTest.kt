package com.savila.motoapp.util

import org.junit.Assert.assertEquals
import org.junit.Test

class AlertaHelperTest {

    private fun calcular(actual: Double) = AlertaHelper.calcular(
        kilometrajeActual = actual,
        proximoCambioKm = 3000.0,
        umbralAvisoKm = 500.0
    )

    @Test
    fun lejosDelCambio_estaAlDia() {
        assertEquals(EstadoAlerta.OK, calcular(2000.0).estado)
        assertEquals(1000.0, calcular(2000.0).kmRestantes, 0.001)
    }

    @Test
    fun enElUmbral_estaProximo() {
        assertEquals(EstadoAlerta.PROXIMO, calcular(2500.0).estado)
    }

    @Test
    fun alcanzadoOSuperado_estaVencido() {
        assertEquals(EstadoAlerta.VENCIDO, calcular(3000.0).estado)
        assertEquals(EstadoAlerta.VENCIDO, calcular(3100.0).estado)
    }
}
