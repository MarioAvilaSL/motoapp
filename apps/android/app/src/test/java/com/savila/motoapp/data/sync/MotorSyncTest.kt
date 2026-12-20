package com.savila.motoapp.data.sync

import com.savila.motoapp.data.local.entity.PiezaEntity
import com.savila.motoapp.data.local.entity.PlanEntity
import com.savila.motoapp.data.local.entity.RegistroEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MotorSyncTest {
    private val planes = MotorSync(EsquemaPlan)
    private val registros = MotorSync(EsquemaRegistro)
    private val piezas = MotorSync(EsquemaPieza)

    private fun plan(
        version: Int = 2, pendientes: String = "", nombre: String = "Aceite", cadaKm: Double? = 3000.0
    ) = PlanEntity(
        id = "p1", vehiculoId = "m1", nombre = nombre, cadaKm = cadaKm, creadoEl = "2026-12-01",
        versionServidor = version, camposPendientes = pendientes
    )

    private fun servidorPlan(version: Int = 3, nombre: String = "Aceite", cadaKm: Number? = 3000L, activo: Boolean = true) =
        RegistroServidor(
            id = "p1", version = version, creadoEl = "2026-12-02",
            campos = mapOf(
                "motorcycleId" to "m1", "name" to nombre, "description" to null, "category" to "engine",
                "consumableType" to null, "everyKm" to cadaKm, "everyDays" to null, "dueOn" to null,
                "warnKm" to 200L, "warnDays" to 15L, "active" to activo
            )
        )

    private fun guardada(a: AccionSync<PlanEntity>) = (a as AccionSync.Guardar<PlanEntity>).fila

    // ---- Qué se envía ----

    @Test
    fun filaNueva_enviaTodosLosCampos() {
        val nueva = planes.comoNueva(plan(version = 0))
        assertEquals(EsquemaPlan.campos.toSet(), planes.leerPendientes(nueva.camposPendientes))
        val cambios = planes.cambiosParaEnviar(nueva)
        assertEquals(EsquemaPlan.campos, cambios.keys.toList())
        assertEquals("m1", cambios["motorcycleId"])
        assertNull(cambios["everyDays"]) // un null se envía como null
        assertEquals(true, cambios["active"])
    }

    @Test
    fun filaEditada_enviaSoloLoCambiado_yAcumula() {
        val enviada = plan(version = 2)
        val editada = planes.comoEditada(enviada, enviada.copy(nombre = "Aceite y filtro"))!!
        assertEquals("name", editada.camposPendientes)
        assertEquals(2, editada.versionServidor)
        assertEquals(mapOf<String, Any?>("name" to "Aceite y filtro"), planes.cambiosParaEnviar(editada))
        val otra = planes.comoEditada(editada, editada.copy(cadaKm = null))!!
        assertEquals("everyKm,name".split(',').sortedBy { EsquemaPlan.campos.indexOf(it) }.joinToString(","), otra.camposPendientes)
        assertNull(planes.comoEditada(enviada, enviada))
    }

    // ---- Resultado de un envío ----

    @Test
    fun envioAplicado_dejaLaFilaAlDia() {
        val local = plan(pendientes = "name", nombre = "Nuevo")
        val r = ResultadoGenerico.Aplicado("p1", servidorPlan(version = 3, nombre = "Nuevo"), fusionado = false)
        val res = guardada(planes.alResultado(local, mapOf("name" to "Nuevo"), r))
        assertEquals("", res.camposPendientes)
        assertEquals(3, res.versionServidor)
        assertEquals("Nuevo", res.nombre)
        assertEquals("2026-12-02", res.creadoEl) // tomó la fecha de creación del servidor
    }

    @Test
    fun siElUsuarioVolvioAEditarMientrasSeEnviaba_elCampoSigueSiendoSuyo() {
        val local = plan(pendientes = "name", nombre = "Segunda edición")
        val r = ResultadoGenerico.Aplicado("p1", servidorPlan(nombre = "Primera edición"), fusionado = false)
        val res = guardada(planes.alResultado(local, mapOf("name" to "Primera edición"), r))
        assertEquals("Segunda edición", res.nombre)
        assertEquals("name", res.camposPendientes)
    }

    @Test
    fun envioFusionado_traeLoDeLaWebSalvoLoPendiente() {
        val local = plan(pendientes = "name", nombre = "Mi nombre")
        val servidor = servidorPlan(version = 6, nombre = "Mi nombre", cadaKm = 4000L)
        val res = guardada(planes.alResultado(local, mapOf("name" to "Mi nombre"), ResultadoGenerico.Aplicado("p1", servidor, true)))
        assertEquals(4000.0, res.cadaKm!!, 0.0) // cambio hecho en la web
        assertEquals(6, res.versionServidor)
        assertEquals("", res.camposPendientes)
    }

    @Test
    fun rechazo_dejaLaFilaPendienteConElMotivo() {
        val local = plan(pendientes = "name")
        val res = guardada(planes.alResultado(local, emptyMap(), ResultadoGenerico.Rechazado("p1", "validation_error", "Nombre inválido")))
        assertEquals("Nombre inválido", res.errorSync)
        assertEquals("name", res.camposPendientes)
    }

    @Test
    fun borradoEnElServidor_quitaLaFila() {
        assertEquals(AccionSync.Quitar("p1"), planes.alResultado(plan(), emptyMap(), ResultadoGenerico.Eliminado("p1")))
        assertEquals(AccionSync.Nada, planes.alResultado(null, emptyMap(), ResultadoGenerico.Eliminado("p1")))
    }

    // ---- Cambios recibidos ----

    @Test
    fun cambioRemoto_filaNueva() {
        val res = guardada(planes.alCambioRemoto(null, false, servidorPlan()))
        assertEquals("p1", res.id)
        assertEquals("m1", res.vehiculoId)
        assertEquals(3000.0, res.cadaKm!!, 0.0)
        assertEquals(15, res.avisoDias)
        assertEquals(3, res.versionServidor)
        assertTrue(res.activo)
    }

    @Test
    fun cambioRemoto_versionVieja_seIgnora() {
        assertEquals(AccionSync.Nada, planes.alCambioRemoto(plan(version = 3), false, servidorPlan(version = 3)))
        assertEquals(AccionSync.Nada, planes.alCambioRemoto(plan(version = 3), false, servidorPlan(version = 2)))
    }

    @Test
    fun cambioRemoto_noPisaLoPendiente() {
        val local = plan(version = 2, pendientes = "name", nombre = "Local")
        val res = guardada(planes.alCambioRemoto(local, false, servidorPlan(version = 5, nombre = "Web", cadaKm = 3500L)))
        assertEquals("Local", res.nombre)
        assertEquals(3500.0, res.cadaKm!!, 0.0)
        assertEquals("name", res.camposPendientes)
        assertEquals(5, res.versionServidor)
    }

    @Test
    fun cambioRemoto_borrado() {
        assertEquals(AccionSync.Quitar("p1"), planes.alCambioRemoto(plan(), true, null))
        assertEquals(AccionSync.Nada, planes.alCambioRemoto(null, true, null))
    }

    // ---- Registros y piezas ----

    @Test
    fun registro_ida_y_vuelta() {
        val r = RegistroEntity(
            id = "r1", vehiculoId = "m1", planId = "p1", tipo = "consumable_change", fecha = "2026-12-01",
            kilometraje = 4500.5, costo = 25.5, trabajo = "Cambio de aceite"
        )
        val nueva = registros.comoNueva(r)
        val cambios = registros.cambiosParaEnviar(nueva)
        assertEquals("consumable_change", cambios["kind"])
        assertEquals(4500.5, cambios["odometerKm"])
        assertNull(cambios["problem"])
        // El servidor lo devuelve: los números pueden llegar como enteros.
        val servidor = RegistroServidor("r1", 1, cambios.mapValues { (k, v) -> if (k == "odometerKm") 4500.5 else v }, "2026-12-01")
        val vuelta = (registros.alResultado(nueva, cambios, ResultadoGenerico.Aplicado("r1", servidor, false)) as AccionSync.Guardar<RegistroEntity>).fila
        assertEquals(r.copy(versionServidor = 1), vuelta)
    }

    @Test
    fun pieza_conEnteroDelServidor_seLeeComoDecimal() {
        val servidor = RegistroServidor(
            "x1", 1, creadoEl = null,
            campos = mapOf("recordId" to "r1", "kind" to "consumable", "brand" to "Motul", "name" to "Aceite 5100",
                "viscosity" to "10W-40", "oilType" to "semi_synthetic", "quantity" to 2L, "unit" to "l", "cost" to 18L)
        )
        val pieza = (piezas.alCambioRemoto(null, false, servidor) as AccionSync.Guardar<PiezaEntity>).fila
        assertEquals(2.0, pieza.cantidad!!, 0.0)
        assertEquals(18.0, pieza.costo!!, 0.0)
        assertEquals("r1", pieza.registroId)
        assertNotNull(pieza.tipoAceite)
    }
}
