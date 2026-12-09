package com.savila.motoapp.data.sync

import com.savila.motoapp.data.local.entity.VehiculoEntity
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
}
