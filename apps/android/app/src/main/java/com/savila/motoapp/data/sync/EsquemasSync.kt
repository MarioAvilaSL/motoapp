package com.savila.motoapp.data.sync

import com.savila.motoapp.data.local.entity.PiezaEntity
import com.savila.motoapp.data.local.entity.PlanEntity
import com.savila.motoapp.data.local.entity.RegistroEntity
import java.time.LocalDate

private fun Any?.texto(): String? = this as? String
private fun Any?.decimal(): Double? = (this as? Number)?.toDouble()
private fun Any?.entero(): Int? = (this as? Number)?.toInt()
private fun Any?.logico(): Boolean? = this as? Boolean

object EsquemaPlan : EsquemaSync<PlanEntity> {
    override val entidad = "plan"
    override val campos = listOf(
        "motorcycleId", "name", "description", "category", "consumableType",
        "everyKm", "everyDays", "dueOn", "warnKm", "warnDays", "active"
    )

    override fun valores(fila: PlanEntity): Map<String, Any?> = mapOf(
        "motorcycleId" to fila.vehiculoId,
        "name" to fila.nombre,
        "description" to fila.descripcion,
        "category" to fila.categoria,
        "consumableType" to fila.consumible,
        "everyKm" to fila.cadaKm,
        "everyDays" to fila.cadaDias,
        "dueOn" to fila.venceEl,
        "warnKm" to fila.avisoKm,
        "warnDays" to fila.avisoDias,
        "active" to fila.activo
    )

    override fun construir(id: String, base: PlanEntity?, valores: Map<String, Any?>, creadoEl: String?): PlanEntity {
        val v = valores
        return PlanEntity(
            id = id,
            vehiculoId = v["motorcycleId"].texto() ?: base?.vehiculoId.orEmpty(),
            nombre = v["name"].texto().orEmpty(),
            descripcion = v["description"].texto(),
            categoria = v["category"].texto() ?: "other",
            consumible = v["consumableType"].texto(),
            cadaKm = v["everyKm"].decimal(),
            cadaDias = v["everyDays"].entero(),
            venceEl = v["dueOn"].texto(),
            avisoKm = v["warnKm"].decimal() ?: 200.0,
            avisoDias = v["warnDays"].entero() ?: 15,
            activo = v["active"].logico() ?: true,
            creadoEl = creadoEl ?: base?.creadoEl ?: LocalDate.now().toString()
        )
    }

    override fun conSync(fila: PlanEntity, version: Int, pendientes: String, eliminado: Boolean, error: String?) =
        fila.copy(versionServidor = version, camposPendientes = pendientes, eliminado = eliminado, errorSync = error)
}

object EsquemaRegistro : EsquemaSync<RegistroEntity> {
    override val entidad = "record"
    override val campos = listOf(
        "motorcycleId", "planId", "kind", "performedOn", "odometerKm", "cost", "problem", "workDone", "notes"
    )

    override fun valores(fila: RegistroEntity): Map<String, Any?> = mapOf(
        "motorcycleId" to fila.vehiculoId,
        "planId" to fila.planId,
        "kind" to fila.tipo,
        "performedOn" to fila.fecha,
        "odometerKm" to fila.kilometraje,
        "cost" to fila.costo,
        "problem" to fila.problema,
        "workDone" to fila.trabajo,
        "notes" to fila.notas
    )

    override fun construir(id: String, base: RegistroEntity?, valores: Map<String, Any?>, creadoEl: String?): RegistroEntity {
        val v = valores
        return RegistroEntity(
            id = id,
            vehiculoId = v["motorcycleId"].texto() ?: base?.vehiculoId.orEmpty(),
            planId = v["planId"].texto(),
            tipo = v["kind"].texto() ?: "routine",
            fecha = v["performedOn"].texto() ?: base?.fecha ?: LocalDate.now().toString(),
            kilometraje = v["odometerKm"].decimal() ?: 0.0,
            costo = v["cost"].decimal(),
            problema = v["problem"].texto(),
            trabajo = v["workDone"].texto(),
            notas = v["notes"].texto()
        )
    }

    override fun conSync(fila: RegistroEntity, version: Int, pendientes: String, eliminado: Boolean, error: String?) =
        fila.copy(versionServidor = version, camposPendientes = pendientes, eliminado = eliminado, errorSync = error)
}

object EsquemaPieza : EsquemaSync<PiezaEntity> {
    override val entidad = "part"
    override val campos = listOf(
        "recordId", "kind", "brand", "name", "viscosity", "oilType", "quantity", "unit", "cost"
    )

    override fun valores(fila: PiezaEntity): Map<String, Any?> = mapOf(
        "recordId" to fila.registroId,
        "kind" to fila.tipo,
        "brand" to fila.marca,
        "name" to fila.nombre,
        "viscosity" to fila.viscosidad,
        "oilType" to fila.tipoAceite,
        "quantity" to fila.cantidad,
        "unit" to fila.unidad,
        "cost" to fila.costo
    )

    override fun construir(id: String, base: PiezaEntity?, valores: Map<String, Any?>, creadoEl: String?): PiezaEntity {
        val v = valores
        return PiezaEntity(
            id = id,
            registroId = v["recordId"].texto() ?: base?.registroId.orEmpty(),
            tipo = v["kind"].texto() ?: "consumable",
            marca = v["brand"].texto(),
            nombre = v["name"].texto().orEmpty(),
            viscosidad = v["viscosity"].texto(),
            tipoAceite = v["oilType"].texto(),
            cantidad = v["quantity"].decimal(),
            unidad = v["unit"].texto(),
            costo = v["cost"].decimal()
        )
    }

    override fun conSync(fila: PiezaEntity, version: Int, pendientes: String, eliminado: Boolean, error: String?) =
        fila.copy(versionServidor = version, camposPendientes = pendientes, eliminado = eliminado, errorSync = error)
}
