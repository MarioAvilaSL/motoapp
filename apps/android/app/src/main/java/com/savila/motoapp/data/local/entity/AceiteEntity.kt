package com.savila.motoapp.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.util.UUID

enum class TipoAceite {
    MINERAL,
    SEMISINTETICO,
    SINTETICO
}

@Entity(tableName = "aceites")
data class AceiteEntity(
    @PrimaryKey
    val id: String = UUID.randomUUID().toString(),
    val tipo: TipoAceite,
    val marca: String,
    val viscosidad: String // ej. "5W30", "10W40"
)
