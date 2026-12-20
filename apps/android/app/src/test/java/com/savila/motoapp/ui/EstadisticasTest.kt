package com.savila.motoapp.ui

import com.savila.motoapp.data.local.entity.RegistroEntity
import com.savila.motoapp.data.local.entity.VehiculoEntity
import com.savila.motoapp.ui.estadisticas.CalculoEstadisticas
import org.junit.Assert.assertEquals
import org.junit.Test

class EstadisticasTest {
    private val moto = VehiculoEntity(id = "m", nombre = "M", marca = "B", modelo = "X", kilometrajeInicial = 1000.0, kilometrajeActual = 6000.0)
    private fun r(fecha: String, km: Double, costo: Double? = null, eliminado: Boolean = false) =
        RegistroEntity(vehiculoId = "m", fecha = fecha, kilometraje = km, costo = costo, eliminado = eliminado)

    @Test
    fun sinRegistros() {
        val e = CalculoEstadisticas.calcular(moto, emptyList())
        assertEquals(5000.0, e.kmTotalesRecorridos, 0.0)
        assertEquals(0, e.numeroMantenimientos)
        assertEquals(0.0, e.gastoTotal, 0.0)
        assertEquals(emptyList<Double>(), e.intervalosKm)
    }

    @Test
    fun intervalosPromedioYGasto_ignoranLosBorrados() {
        val e = CalculoEstadisticas.calcular(
            moto,
            listOf(r("2026-09-01", 4000.0, 20.0), r("2026-03-01", 2500.0, 15.5), r("2026-05-01", 9999.0, 99.0, eliminado = true))
        )
        assertEquals(listOf(1500.0, 1500.0), e.intervalosKm)
        assertEquals(1500.0, e.kmPromedioEntreMantenimientos, 0.0)
        assertEquals(2, e.numeroMantenimientos)
        assertEquals(35.5, e.gastoTotal, 1e-9)
    }
}
