package com.savila.motoapp.data.sync

import com.savila.motoapp.data.local.entity.VehiculoEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncLogicTest {

    private fun moto(
        version: Int = 3,
        pendientes: String = "",
        nombre: String = "Mi moto",
        km: Double = 100.0,
        eliminado: Boolean = false
    ) = VehiculoEntity(
        id = "m1", nombre = nombre, marca = "Yamaha", modelo = "MT-03", kilometrajeInicial = 50.0,
        kilometrajeActual = km, versionServidor = version, camposPendientes = pendientes, eliminado = eliminado
    )

    private fun registro(version: Int = 4, name: String = "Mi moto", km: Double = 100.0) = VehiculoServidor(
        id = "m1", version = version, name = name, vehicleType = "motorcycle", brand = "Yamaha", model = "MT-03",
        year = null, engineCc = null, plate = null, acquiredOn = null, initialKm = 50.0, currentKm = km,
        recommendedOil = null, oilCapacityL = null, notes = null
    )

    private fun guardada(accion: Accion): VehiculoEntity = (accion as Accion.Guardar).moto

    // ---- Resultado de un envío ----

    @Test
    fun envioAplicado_dejaLaMotoAlDia() {
        val local = moto(pendientes = "name", nombre = "Nuevo nombre")
        val enviados = mapOf<String, Any?>("name" to "Nuevo nombre")
        val r = ResultadoOp.Aplicado("m1", registro(name = "Nuevo nombre"), fusionado = false)
        val resultado = guardada(SyncLogic.alResultado(local, enviados, r))
        assertEquals("", resultado.camposPendientes)
        assertEquals(4, resultado.versionServidor)
    }

    @Test
    fun envioAplicado_noPisaUnCampoQueSeVolvioACambiarMientrasTanto() {
        val local = moto(pendientes = "name", nombre = "Segunda edición")
        val enviados = mapOf<String, Any?>("name" to "Primera edición")
        val r = ResultadoOp.Aplicado("m1", registro(name = "Primera edición"), fusionado = false)
        val resultado = guardada(SyncLogic.alResultado(local, enviados, r))
        assertEquals("Segunda edición", resultado.nombre)
        assertEquals("name", resultado.camposPendientes)
    }

    @Test
    fun envioFusionado_adoptaLoQueElServidorYaTenia() {
        val local = moto(pendientes = "notes")
        val enviados = mapOf<String, Any?>("notes" to null)
        val r = ResultadoOp.Aplicado("m1", registro(version = 6, name = "Nombre hecho en la web"), fusionado = true)
        val resultado = guardada(SyncLogic.alResultado(local, enviados, r))
        assertEquals("Nombre hecho en la web", resultado.nombre)
        assertEquals(6, resultado.versionServidor)
    }

    @Test
    fun envioRechazado_dejaElMotivoYNoReintenta() {
        val local = moto(pendientes = "plate")
        val r = ResultadoOp.Rechazado("m1", "plate_in_use", "Ya tienes otra motocicleta con esa placa.")
        val resultado = guardada(SyncLogic.alResultado(local, emptyMap(), r))
        assertEquals("Ya tienes otra motocicleta con esa placa.", resultado.errorSync)
        assertEquals("plate", resultado.camposPendientes)
    }

    @Test
    fun envioEliminado_quitaLaMotoLocal() {
        val accion = SyncLogic.alResultado(moto(eliminado = true), emptyMap(), ResultadoOp.Eliminado("m1"))
        assertEquals(Accion.Quitar("m1"), accion)
    }

    @Test
    fun resultadoDeUnaMotoQueYaNoExiste_noHaceNada() {
        val accion = SyncLogic.alResultado(null, emptyMap(), ResultadoOp.Eliminado("m1"))
        assertEquals(Accion.Nada, accion)
    }

    // ---- Cambios recibidos ----

    @Test
    fun cambioRemoto_deUnaMotoDesconocida_laCrea() {
        val cambio = CambioPull("m1", 1, false, registro())
        assertEquals("m1", guardada(SyncLogic.alCambioRemoto(null, cambio)).id)
    }

    @Test
    fun cambioRemoto_conVersionYaConocida_seIgnora() {
        val cambio = CambioPull("m1", 1, false, registro(version = 3))
        assertEquals(Accion.Nada, SyncLogic.alCambioRemoto(moto(version = 3), cambio))
        assertEquals(Accion.Nada, SyncLogic.alCambioRemoto(moto(version = 5), cambio))
    }

    @Test
    fun cambioRemoto_masNuevo_seTomaPeroSeRespetanLosCambiosLocalesPendientes() {
        val local = moto(pendientes = "name", nombre = "Cambio local")
        val cambio = CambioPull("m1", 9, false, registro(version = 7, name = "Cambio remoto", km = 400.0))
        val resultado = guardada(SyncLogic.alCambioRemoto(local, cambio))
        assertEquals("Cambio local", resultado.nombre)
        assertEquals(400.0, resultado.kilometrajeActual, 0.0)
        assertEquals(7, resultado.versionServidor)
        assertEquals("name", resultado.camposPendientes)
    }

    @Test
    fun cambioRemoto_deBorrado_quitaLaMoto() {
        val cambio = CambioPull("m1", 9, true, null)
        assertEquals(Accion.Quitar("m1"), SyncLogic.alCambioRemoto(moto(), cambio))
        assertEquals(Accion.Nada, SyncLogic.alCambioRemoto(null, cambio))
    }

    @Test
    fun cambioRemoto_noQuitaLaMarcaDeEliminadaLocal() {
        val local = moto(eliminado = true)
        val resultado = guardada(SyncLogic.alCambioRemoto(local, CambioPull("m1", 9, false, registro(version = 8))))
        assertTrue(resultado.eliminado)
    }

    // ---- Dirección del servidor ----

    @Test
    fun normalizarUrl() {
        assertEquals("http://192.168.1.10:3000", SyncLogic.normalizarUrl("  192.168.1.10:3000/ "))
        assertEquals("https://motos.example.com", SyncLogic.normalizarUrl("https://motos.example.com/api/"))
        assertEquals("http://10.0.2.2:3000", SyncLogic.normalizarUrl("http://10.0.2.2:3000"))
        assertEquals("", SyncLogic.normalizarUrl("   "))
        assertNull(null as String?)
    }
}
