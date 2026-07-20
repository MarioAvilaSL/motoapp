package com.savila.controlaceite.data.local

import androidx.room.TypeConverter
import com.savila.controlaceite.data.local.entity.EstadoViaje
import com.savila.controlaceite.data.local.entity.TipoAceite
import com.savila.controlaceite.data.local.entity.TipoVehiculo

class Converters {

    @TypeConverter
    fun fromTipoVehiculo(valor: TipoVehiculo): String = valor.name

    @TypeConverter
    fun toTipoVehiculo(valor: String): TipoVehiculo = TipoVehiculo.valueOf(valor)

    @TypeConverter
    fun fromTipoAceite(valor: TipoAceite): String = valor.name

    @TypeConverter
    fun toTipoAceite(valor: String): TipoAceite = TipoAceite.valueOf(valor)

    @TypeConverter
    fun fromEstadoViaje(valor: EstadoViaje): String = valor.name

    @TypeConverter
    fun toEstadoViaje(valor: String): EstadoViaje = EstadoViaje.valueOf(valor)
}
