package com.savila.motoapp.data.sync

import com.savila.motoapp.data.local.entity.TipoVehiculo
import com.savila.motoapp.data.local.entity.VehiculoEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CamposVehiculoTest {

    private fun moto(
        km: Double = 100.0,
        version: Int = 3,
        pendientes: String = ""
    ) = VehiculoEntity(
        id = "m1", nombre = "Mi moto", marca = "Yamaha", modelo = "MT-03", anio = 2022,
        kilometrajeInicial = 50.0, kilometrajeActual = km, versionServidor = version, camposPendientes = pendientes
    )

    private fun servidor(
        version: Int = 4,
        name: String = "Mi moto",
        currentKm: Double = 100.0,
        notes: String? = null
    ) = VehiculoServidor(
        id = "m1", version = version, name = name, vehicleType = "motorcycle", brand = "Yamaha", model = "MT-03",
        year = 2022, engineCc = null, plate = null, acquiredOn = null, initialKm = 50.0, currentKm = currentKm,
        recommendedOil = null, oilCapacityL = null, notes = notes
    )

    @Test
    fun camposCambiados_detectaSoloLoQueDifiere() {
        val antes = moto()
        val despues = antes.copy(nombre = "Otra", kilometrajeActual = 120.0, placa = "ABC-123")
        assertEquals(setOf("name", "currentKm", "plate"), CamposVehiculo.camposCambiados(antes, despues))
        assertTrue(CamposVehiculo.camposCambiados(antes, antes.copy()).isEmpty())
    }

    @Test
    fun tipo_seTraduceEnAmbosSentidos() {
        assertEquals("motorcycle", CamposVehiculo.tipoApi(TipoVehiculo.MOTOCICLETA))
        assertEquals("car", CamposVehiculo.tipoApi(TipoVehiculo.AUTOMOVIL))
        assertEquals(TipoVehiculo.AUTOMOVIL, CamposVehiculo.tipoLocal("car"))
        assertEquals(TipoVehiculo.MOTOCICLETA, CamposVehiculo.tipoLocal("motorcycle"))
    }

    @Test
    fun pendientes_sonEstablesAunqueCambieElOrden() {
        val texto = CamposVehiculo.escribirPendientes(setOf("notes", "name", "currentKm"))
        assertEquals("name,currentKm,notes", texto)
        assertEquals(setOf("name", "currentKm", "notes"), CamposVehiculo.leerPendientes(texto))
        assertTrue(CamposVehiculo.leerPendientes("").isEmpty())
    }

    @Test
    fun cambiosParaEnviar_motoNuncaEnviadaLlevaTodosLosCampos() {
        val cambios = CamposVehiculo.cambiosParaEnviar(moto(version = 0))
        assertEquals(CamposVehiculo.TODOS, cambios.keys.toList())
        assertEquals("Mi moto", cambios["name"])
        assertNull(cambios["plate"])
    }

    @Test
    fun cambiosParaEnviar_motoYaEnviadaLlevaSoloLosPendientes() {
        val cambios = CamposVehiculo.cambiosParaEnviar(moto(pendientes = "name,plate"))
        assertEquals(listOf("name", "plate"), cambios.keys.toList())
        assertTrue(cambios.containsKey("plate"))
        assertNull(cambios["plate"]) // un null se envía: así se puede borrar la placa
    }

    @Test
    fun aplicarServidor_tomaLosValoresDelServidorYLimpiaLoPendiente() {
        val local = moto(pendientes = "notes")
        val resultado = CamposVehiculo.aplicarServidor(local, servidor(name = "Nombre del servidor", notes = "n"), conservar = emptySet())
        assertEquals("Nombre del servidor", resultado.nombre)
        assertEquals("n", resultado.notas)
        assertEquals(4, resultado.versionServidor)
        assertEquals("", resultado.camposPendientes)
    }

    @Test
    fun aplicarServidor_conservaLoQueElUsuarioVolvioACambiarMientrasSeEnviaba() {
        val local = moto().copy(nombre = "Cambio local")
        val resultado = CamposVehiculo.aplicarServidor(local, servidor(name = "Del servidor", notes = "n"), conservar = setOf("name"))
        assertEquals("Cambio local", resultado.nombre)
        assertEquals("n", resultado.notas)
        assertEquals("name", resultado.camposPendientes)
    }

    @Test
    fun aplicarServidor_elKilometrajeNuncaRetrocede() {
        val local = moto(km = 500.0)
        val resultado = CamposVehiculo.aplicarServidor(local, servidor(currentKm = 300.0), conservar = emptySet())
        assertEquals(500.0, resultado.kilometrajeActual, 0.0)
        assertEquals("currentKm", resultado.camposPendientes) // se reenvía para que el servidor lo suba
    }

    @Test
    fun aplicarServidor_siElServidorTieneMasKilometrosSeAdopta() {
        val resultado = CamposVehiculo.aplicarServidor(moto(km = 100.0), servidor(currentKm = 250.0), conservar = emptySet())
        assertEquals(250.0, resultado.kilometrajeActual, 0.0)
        assertFalse("currentKm" in CamposVehiculo.leerPendientes(resultado.camposPendientes))
    }

    @Test
    fun desdeServidor_creaLaMotoCompletaYAlDia() {
        val s = servidor().copy(engineCc = 321, plate = "ABC-123", oilCapacityL = 1.9)
        val moto = CamposVehiculo.desdeServidor(s)
        assertEquals("m1", moto.id)
        assertEquals(321, moto.cilindrada)
        assertEquals("ABC-123", moto.placa)
        assertEquals(1.9, moto.capacidadAceiteL!!, 0.0)
        assertEquals(4, moto.versionServidor)
        assertEquals("", moto.camposPendientes)
        assertFalse(moto.eliminado)
    }
}
