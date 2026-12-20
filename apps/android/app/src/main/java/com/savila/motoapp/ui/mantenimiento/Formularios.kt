package com.savila.motoapp.ui.mantenimiento

import com.savila.motoapp.data.local.entity.PiezaEntity
import com.savila.motoapp.data.local.entity.PlanEntity
import com.savila.motoapp.data.local.entity.RegistroEntity
import java.time.LocalDate
import java.time.format.DateTimeParseException
import java.util.UUID

/** Número tolerante a la coma decimal ("1,9"). Vacío da null; texto no numérico da NaN. */
fun leerNumero(texto: String): Double? {
    val limpio = texto.trim().replace(',', '.')
    return if (limpio.isEmpty()) null else limpio.toDoubleOrNull() ?: Double.NaN
}

private fun String.oNulo(): String? = trim().ifEmpty { null }

private fun fechaValida(texto: String): Boolean = try {
    LocalDate.parse(texto.trim()); true
} catch (e: DateTimeParseException) {
    false
}

// ---------------- Plan ----------------

/** Todo el formulario se maneja como texto; se convierte a números solo al guardar. */
data class PlanForm(
    val nombre: String = "",
    val descripcion: String = "",
    val categoria: String = "engine",
    val consumible: String = "",
    val cadaKm: String = "",
    val cadaDias: String = "",
    val venceEl: String = "",
    val avisoKm: String = "200",
    val avisoDias: String = "15",
    val activo: Boolean = true
) {
    companion object {
        fun de(plan: PlanEntity) = PlanForm(
            nombre = plan.nombre,
            descripcion = plan.descripcion.orEmpty(),
            categoria = plan.categoria,
            consumible = plan.consumible.orEmpty(),
            cadaKm = plan.cadaKm?.let { quitarCeros(it) }.orEmpty(),
            cadaDias = plan.cadaDias?.toString().orEmpty(),
            venceEl = plan.venceEl.orEmpty(),
            avisoKm = quitarCeros(plan.avisoKm),
            avisoDias = plan.avisoDias.toString(),
            activo = plan.activo
        )
    }
}

fun quitarCeros(valor: Double): String = if (valor == Math.floor(valor) && Math.abs(valor) < 1e12) valor.toLong().toString() else valor.toString()

object ValidacionPlan {
    /** Primer problema del formulario, o null si está bien. */
    fun validar(f: PlanForm): String? {
        if (f.nombre.isBlank()) return "El nombre es obligatorio."
        if (f.nombre.trim().length > 120) return "El nombre admite hasta 120 caracteres."
        val km = leerNumero(f.cadaKm)
        val dias = leerNumero(f.cadaDias)
        if (km != null && (km.isNaN() || km <= 0 || km > 999_999)) return "\"Cada (km)\" debe estar entre 1 y 999 999."
        if (dias != null && (dias.isNaN() || dias != Math.floor(dias) || dias < 1 || dias > 36_500)) {
            return "\"Cada (días)\" debe ser un número entero de días, mínimo 1."
        }
        if (f.venceEl.isNotBlank() && !fechaValida(f.venceEl)) return "La fecha fija debe tener el formato AAAA-MM-DD."
        if (km == null && dias == null && f.venceEl.isBlank()) {
            return "Define al menos una regla: cada N km, cada N días o una fecha."
        }
        val avisoKm = leerNumero(f.avisoKm)
        val avisoDias = leerNumero(f.avisoDias)
        if (avisoKm == null || avisoKm.isNaN() || avisoKm < 0 || avisoKm > 99_999) return "Avisar con (km): entre 0 y 99 999."
        if (avisoDias == null || avisoDias.isNaN() || avisoDias != Math.floor(avisoDias) || avisoDias < 0 || avisoDias > 3_650) {
            return "Avisar con (días): número entero entre 0 y 3 650."
        }
        if (f.descripcion.trim().length > 1000) return "La descripción admite hasta 1000 caracteres."
        return null
    }

    /** Plan listo para guardar (el formulario ya debe estar validado). `base` conserva el id y la fecha de creación al editar. */
    fun aEntidad(f: PlanForm, vehiculoId: String, base: PlanEntity?, hoy: String): PlanEntity {
        val km = leerNumero(f.cadaKm)
        val dias = leerNumero(f.cadaDias)
        return PlanEntity(
            id = base?.id ?: UUID.randomUUID().toString(),
            vehiculoId = vehiculoId,
            nombre = f.nombre.trim(),
            descripcion = f.descripcion.oNulo(),
            categoria = f.categoria,
            consumible = f.consumible.oNulo(),
            cadaKm = km,
            cadaDias = dias?.toInt(),
            venceEl = f.venceEl.oNulo(),
            avisoKm = leerNumero(f.avisoKm) ?: 200.0,
            avisoDias = leerNumero(f.avisoDias)?.toInt() ?: 15,
            activo = f.activo,
            creadoEl = base?.creadoEl ?: hoy
        )
    }
}

// ---------------- Registro con piezas ----------------

data class PiezaForm(
    /** Id de la pieza si ya existe; null si es nueva. */
    val id: String? = null,
    val tipo: String = "consumable",
    val marca: String = "",
    val nombre: String = "",
    val viscosidad: String = "",
    val tipoAceite: String = "",
    val cantidad: String = "",
    val unidad: String = "",
    val costo: String = ""
) {
    companion object {
        fun de(p: PiezaEntity) = PiezaForm(
            id = p.id, tipo = p.tipo, marca = p.marca.orEmpty(), nombre = p.nombre, viscosidad = p.viscosidad.orEmpty(),
            tipoAceite = p.tipoAceite.orEmpty(), cantidad = p.cantidad?.let { quitarCeros(it) }.orEmpty(),
            unidad = p.unidad.orEmpty(), costo = p.costo?.let { quitarCeros(it) }.orEmpty()
        )
    }
}

data class RegistroForm(
    val planId: String = "",
    val tipo: String = "routine",
    val fecha: String = "",
    val kilometraje: String = "",
    val costo: String = "",
    val problema: String = "",
    val trabajo: String = "",
    val notas: String = "",
    val piezas: List<PiezaForm> = emptyList()
) {
    companion object {
        fun de(r: RegistroEntity, piezas: List<PiezaEntity>) = RegistroForm(
            planId = r.planId.orEmpty(), tipo = r.tipo, fecha = r.fecha, kilometraje = quitarCeros(r.kilometraje),
            costo = r.costo?.let { quitarCeros(it) }.orEmpty(), problema = r.problema.orEmpty(),
            trabajo = r.trabajo.orEmpty(), notas = r.notas.orEmpty(), piezas = piezas.map { PiezaForm.de(it) }
        )
    }
}

object ValidacionRegistro {
    fun validar(f: RegistroForm): String? {
        if (!fechaValida(f.fecha)) return "Indica la fecha con el formato AAAA-MM-DD."
        val km = leerNumero(f.kilometraje) ?: return "Indica el kilometraje al que se hizo."
        if (km.isNaN() || km < 0 || km > 9_999_999) return "El kilometraje debe estar entre 0 y 9 999 999."
        val costo = leerNumero(f.costo)
        if (costo != null && (costo.isNaN() || costo < 0)) return "El costo no puede ser negativo."
        for (campo in listOf(f.problema, f.trabajo, f.notas)) {
            if (campo.trim().length > 2000) return "Los textos admiten hasta 2000 caracteres."
        }
        f.piezas.forEachIndexed { i, p ->
            if (p.nombre.isBlank()) return "La pieza ${i + 1} necesita nombre."
            val cantidad = leerNumero(p.cantidad)
            if (cantidad != null && (cantidad.isNaN() || cantidad <= 0)) return "La cantidad de la pieza ${i + 1} debe ser mayor que 0."
            val costoPieza = leerNumero(p.costo)
            if (costoPieza != null && (costoPieza.isNaN() || costoPieza < 0)) return "El costo de la pieza ${i + 1} no puede ser negativo."
        }
        return null
    }

    /** Registro y piezas listos para guardar (el formulario ya debe estar validado). */
    fun aEntidades(f: RegistroForm, vehiculoId: String, base: RegistroEntity?): Pair<RegistroEntity, List<PiezaEntity>> {
        val registro = RegistroEntity(
            id = base?.id ?: UUID.randomUUID().toString(),
            vehiculoId = vehiculoId,
            planId = f.planId.oNulo(),
            tipo = f.tipo,
            fecha = f.fecha.trim(),
            kilometraje = leerNumero(f.kilometraje) ?: 0.0,
            costo = leerNumero(f.costo),
            problema = f.problema.oNulo(),
            trabajo = f.trabajo.oNulo(),
            notas = f.notas.oNulo()
        )
        val piezas = f.piezas.map { p ->
            PiezaEntity(
                id = p.id ?: UUID.randomUUID().toString(),
                registroId = registro.id,
                tipo = p.tipo,
                marca = p.marca.oNulo(),
                nombre = p.nombre.trim(),
                viscosidad = p.viscosidad.oNulo(),
                tipoAceite = p.tipoAceite.oNulo(),
                cantidad = leerNumero(p.cantidad),
                unidad = p.unidad.oNulo(),
                costo = leerNumero(p.costo)
            )
        }
        return registro to piezas
    }
}
