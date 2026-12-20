package com.savila.motoapp.data.sync

import com.savila.motoapp.data.local.entity.VehiculoEntity
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ApiJsonTest {

    private val registroJson = """
        {"id":"m1","name":"Mi moto","vehicleType":"motorcycle","brand":"Yamaha","model":"MT-03","year":2022,
         "engineCc":321,"plate":"ABC-123","acquiredOn":"2026-11-20","initialKm":10.5,"currentKm":120,
         "recommendedOil":"10W-40","oilCapacityL":1.9,"notes":null,"version":4,
         "createdAt":"2026-12-01T10:00:00.000Z","updatedAt":"2026-12-02T10:00:00.000Z"}
    """.trimIndent()

    @Test
    fun paginaPull_leeCambiosYBorrados() {
        val texto = """{"changes":[
            {"entity":"motorcycle","id":"m1","seq":7,"version":4,"deleted":false,"record":$registroJson},
            {"entity":"motorcycle","id":"m2","seq":8,"version":2,"deleted":true,"record":null}
          ],"cursor":8,"hasMore":true}"""
        val pagina = ApiJson.paginaPull(texto)
        assertEquals(8L, pagina.cursor)
        assertTrue(pagina.hayMas)
        assertEquals(2, pagina.cambios.size)
        val primero = pagina.cambios[0]
        assertFalse(primero.eliminado)
        assertEquals("ABC-123", primero.registro!!.plate)
        assertEquals(321, primero.registro!!.engineCc)
        assertEquals(10.5, primero.registro!!.initialKm, 0.0)
        assertEquals(120.0, primero.registro!!.currentKm, 0.0)
        assertNull(primero.registro!!.notes)
        assertEquals(4, primero.registro!!.version)
        assertTrue(pagina.cambios[1].eliminado)
        assertNull(pagina.cambios[1].registro)
    }

    @Test
    fun resultadosPush_interpretaCadaEstado() {
        val texto = """{"results":[
            {"id":"a","status":"applied","record":$registroJson},
            {"id":"b","status":"merged","record":$registroJson},
            {"id":"c","status":"unchanged","record":$registroJson},
            {"id":"d","status":"deleted","record":null},
            {"id":"e","status":"rejected","record":null,"code":"validation_error","message":"Datos inválidos",
             "errors":[{"field":"brand","message":"Obligatorio"}]},
            {"id":"f","status":"rejected","record":null,"code":"plate_in_use","message":"Ya tienes otra motocicleta con esa placa."}
        ]}"""
        val r = ApiJson.resultadosPush(texto)
        assertFalse((r[0] as ResultadoOp.Aplicado).fusionado)
        assertTrue((r[1] as ResultadoOp.Aplicado).fusionado)
        assertFalse((r[2] as ResultadoOp.Aplicado).fusionado)
        assertEquals(ResultadoOp.Eliminado("d"), r[3])
        val rechazo = r[4] as ResultadoOp.Rechazado
        assertEquals("validation_error", rechazo.codigo)
        assertEquals("Datos inválidos (brand: Obligatorio)", rechazo.mensaje)
        assertEquals("Ya tienes otra motocicleta con esa placa.", (r[5] as ResultadoOp.Rechazado).mensaje)
    }

    @Test
    fun operacion_deMotoNueva_llevaTodosLosCampos() {
        val moto = VehiculoEntity(
            id = "m1", nombre = "Mi moto", marca = "Yamaha", modelo = "MT-03", anio = 2022,
            kilometrajeInicial = 10.0, kilometrajeActual = 10.0, camposPendientes = "name"
        )
        val op = ApiJson.operacion(moto).toString()
        val o = Json.parseToJsonElement(op).jsonObject
        assertEquals("upsert", o["kind"]!!.jsonPrimitive.content)
        assertEquals("m1", o["id"]!!.jsonPrimitive.content)
        assertEquals(0, o["baseVersion"]!!.jsonPrimitive.content.toInt())
        val cambios = o["changes"]!!.jsonObject
        assertEquals(13, cambios.size)
        assertEquals("motorcycle", cambios["vehicleType"]!!.jsonPrimitive.content)
        assertEquals(2022, cambios["year"]!!.jsonPrimitive.content.toInt())
        assertEquals(JsonNull, cambios["plate"])
    }

    @Test
    fun operacion_deMotoYaEnviada_llevaSoloLosPendientes() {
        val moto = VehiculoEntity(
            id = "m1", nombre = "Otro nombre", marca = "Yamaha", modelo = "MT-03",
            kilometrajeInicial = 10.0, kilometrajeActual = 55.5, versionServidor = 4, camposPendientes = "name,currentKm"
        )
        val cambios = ApiJson.operacion(moto)["changes"]!!.jsonObject
        assertEquals(setOf("name", "currentKm"), cambios.keys)
        assertEquals(55.5, cambios["currentKm"]!!.jsonPrimitive.content.toDouble(), 0.0)
    }

    @Test
    fun operacion_deMotoEliminada_esUnBorrado() {
        val moto = VehiculoEntity(
            id = "m1", nombre = "x", marca = "y", modelo = "z", kilometrajeInicial = 0.0, kilometrajeActual = 0.0,
            versionServidor = 4, eliminado = true
        )
        val o = ApiJson.operacion(moto)
        assertEquals("delete", o["kind"]!!.jsonPrimitive.content)
        assertNull(o["changes"])
    }

    @Test
    fun cuerpoPush_agrupaLasOperaciones() {
        val moto = VehiculoEntity(id = "m1", nombre = "x", marca = "y", modelo = "z", kilometrajeInicial = 0.0, kilometrajeActual = 0.0, eliminado = true, versionServidor = 2)
        val cuerpo = Json.parseToJsonElement(ApiJson.cuerpoPush(listOf(ApiJson.operacion(moto)))).jsonObject
        assertEquals(1, cuerpo["ops"]!!.jsonArray.size)
    }

    @Test
    fun tokens_leeLaRespuestaDeInicioDeSesion() {
        val t = ApiJson.tokens("""{"user":{"id":"u1","email":"a@b.com"},"accessToken":"acc","refreshToken":"ref"}""")
        assertEquals("acc", t.acceso)
        assertEquals("ref", t.refresco)
        assertEquals("u1", t.usuarioId)
        assertEquals("a@b.com", t.email)
    }

    @Test
    fun mensajeDeError_ignoraCuerposRaros() {
        assertEquals("Credenciales inválidas", ApiJson.mensajeDeError("""{"code":"x","message":"Credenciales inválidas"}"""))
        assertNull(ApiJson.mensajeDeError("<html>502</html>"))
    }

    @Test
    fun pull_mezclaMotosYEntidadesDeMantenimiento() {
        val pagina = ApiJson.paginaPull(
            """{"changes":[
              {"entity":"motorcycle","id":"m1","seq":1,"version":1,"deleted":false,"record":{"id":"m1","version":1,"name":"M","vehicleType":"motorcycle","brand":"B","model":"X","initialKm":0,"currentKm":10}},
              {"entity":"plan","id":"p1","seq":2,"version":1,"deleted":false,"record":{"id":"p1","version":1,"motorcycleId":"m1","name":"Aceite","everyKm":3000,"everyDays":null,"warnKm":200,"warnDays":15,"active":true,"createdAt":"2026-12-02T15:00:00.000Z","updatedAt":"2026-12-02T15:00:00.000Z"}},
              {"entity":"part","id":"x1","seq":3,"version":2,"deleted":true,"record":null}
            ],"cursor":3,"hasMore":false}"""
        )
        assertEquals(listOf("motorcycle", "plan", "part"), pagina.cambios.map { it.entidad })
        assertNotNull(pagina.cambios[0].registro)
        assertNull(pagina.cambios[0].datos)
        val plan = pagina.cambios[1].datos!!
        assertNull(pagina.cambios[1].registro)
        assertEquals("2026-12-02", plan.creadoEl)
        assertEquals(3000L, plan.campos["everyKm"])
        assertEquals(true, plan.campos["active"])
        assertNull(plan.campos["everyDays"])
        assertFalse(plan.campos.containsKey("updatedAt"))
        assertTrue(pagina.cambios[2].eliminado)
    }

    @Test
    fun push_operacionGenerica_ySusResultados() {
        val op = ApiJson.operacionGenerica("record", "r1", 0, false, mapOf("kind" to "routine", "cost" to null, "odometerKm" to 100.5))
        val cuerpo = Json.parseToJsonElement(ApiJson.cuerpoPush(listOf(op))).jsonObject["ops"]!!.jsonArray[0].jsonObject
        assertEquals("record", cuerpo["entity"]!!.jsonPrimitive.content)
        assertEquals("upsert", cuerpo["kind"]!!.jsonPrimitive.content)
        assertEquals(JsonNull, cuerpo["changes"]!!.jsonObject["cost"])
        val borrar = ApiJson.operacionGenerica("part", "x1", 4, true, emptyMap())
        assertEquals("delete", borrar["kind"]!!.jsonPrimitive.content)
        assertNull(borrar["changes"])

        val r = ApiJson.resultadosPushGenericos(
            """{"results":[
              {"id":"r1","status":"applied","record":{"id":"r1","version":1,"kind":"routine","odometerKm":100.5}},
              {"id":"x1","status":"deleted"},
              {"id":"p9","status":"rejected","code":"parent_missing","message":"La moto no existe."}
            ]}"""
        )
        assertEquals(100.5, (r[0] as ResultadoGenerico.Aplicado).registro.campos["odometerKm"])
        assertEquals(ResultadoGenerico.Eliminado("x1"), r[1])
        assertEquals("parent_missing", (r[2] as ResultadoGenerico.Rechazado).codigo)
    }
}
