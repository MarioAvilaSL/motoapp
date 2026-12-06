package com.savila.controlaceite.data.repository

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "configuracion")

class ConfiguracionRepository(private val context: Context) {

    private object Keys {
        val VEHICULO_ACTIVO_ID = longPreferencesKey("vehiculo_activo_id")
        val KM_ENTRE_CAMBIOS = doublePreferencesKey("km_entre_cambios")
        val KM_AVISO_RECORDATORIO = doublePreferencesKey("km_aviso_recordatorio")
    }

    // RF05: vehículo actualmente seleccionado
    val vehiculoActivoId: Flow<Long?> = context.dataStore.data.map { it[Keys.VEHICULO_ACTIVO_ID] }

    suspend fun setVehiculoActivo(id: Long) {
        context.dataStore.edit { it[Keys.VEHICULO_ACTIVO_ID] = id }
    }

    // RF16: km por defecto entre cambios de aceite
    val kmEntreCambios: Flow<Double> = context.dataStore.data.map {
        it[Keys.KM_ENTRE_CAMBIOS] ?: 5000.0
    }

    suspend fun setKmEntreCambios(valor: Double) {
        context.dataStore.edit { it[Keys.KM_ENTRE_CAMBIOS] = valor }
    }

    // RF16 / RF13: distancia antes del próximo cambio para emitir recordatorio
    val kmAvisoRecordatorio: Flow<Double> = context.dataStore.data.map {
        it[Keys.KM_AVISO_RECORDATORIO] ?: 500.0
    }

    suspend fun setKmAvisoRecordatorio(valor: Double) {
        context.dataStore.edit { it[Keys.KM_AVISO_RECORDATORIO] = valor }
    }
}
