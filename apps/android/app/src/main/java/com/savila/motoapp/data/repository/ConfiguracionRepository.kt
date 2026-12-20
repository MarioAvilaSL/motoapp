package com.savila.motoapp.data.repository

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "configuracion")

class ConfiguracionRepository(private val context: Context) {

    private object Keys {
        // Clave nueva: la anterior guardaba un número, y ahora el id es un UUID (texto).
        val VEHICULO_ACTIVO_ID = stringPreferencesKey("vehiculo_activo_uuid")
        val KM_ENTRE_CAMBIOS = doublePreferencesKey("km_entre_cambios")
        val KM_AVISO_RECORDATORIO = doublePreferencesKey("km_aviso_recordatorio")
        val AVISADOS = stringSetPreferencesKey("planes_avisados")
    }

    /** Avisos de mantenimiento ya notificados (`planId:ESTADO`), para no repetir la notificación. */
    suspend fun obtenerAvisados(): Set<String> = context.dataStore.data.first()[Keys.AVISADOS].orEmpty()

    suspend fun guardarAvisados(claves: Set<String>) {
        context.dataStore.edit { it[Keys.AVISADOS] = claves }
    }

    // RF05: vehículo actualmente seleccionado
    val vehiculoActivoId: Flow<String?> = context.dataStore.data.map { it[Keys.VEHICULO_ACTIVO_ID] }

    suspend fun setVehiculoActivo(id: String) {
        context.dataStore.edit { it[Keys.VEHICULO_ACTIVO_ID] = id }
    }

    // RF16: km por defecto entre cambios de aceite
    val kmEntreCambios: Flow<Double> = context.dataStore.data.map {
        it[Keys.KM_ENTRE_CAMBIOS] ?: 5000.0
    }

    suspend fun kmEntreCambiosActual(): Double = kmEntreCambios.first()

    suspend fun kmAvisoActual(): Double = kmAvisoRecordatorio.first()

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
