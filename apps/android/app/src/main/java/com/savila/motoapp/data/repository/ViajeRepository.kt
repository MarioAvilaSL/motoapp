package com.savila.motoapp.data.repository

import com.savila.motoapp.data.local.dao.ViajeDao
import com.savila.motoapp.data.local.entity.EstadoViaje
import com.savila.motoapp.data.local.entity.ViajeEntity
import kotlinx.coroutines.flow.Flow

class ViajeRepository(
    private val dao: ViajeDao,
    private val vehiculoRepository: VehiculoRepository
) {

    fun observarPorVehiculo(vehiculoId: String): Flow<List<ViajeEntity>> =
        dao.observarPorVehiculo(vehiculoId)

    suspend fun obtenerViajeActivo(vehiculoId: String): ViajeEntity? =
        dao.obtenerViajeActivo(vehiculoId)

    /** RF09: inicia un recorrido para el vehículo indicado. */
    suspend fun iniciarViaje(vehiculoId: String): String {
        val viaje = ViajeEntity(
            vehiculoId = vehiculoId,
            horaInicio = System.currentTimeMillis(),
            estado = EstadoViaje.EN_CURSO
        )
        dao.insertar(viaje)
        return viaje.id
    }

    /**
     * RF10: finaliza el recorrido, guarda la distancia recorrida (medida por GPS)
     * y actualiza automáticamente el kilometraje total del vehículo.
     */
    suspend fun finalizarViaje(viajeId: String, distanciaKm: Double) {
        val viaje = dao.obtenerPorId(viajeId) ?: return
        val vehiculo = vehiculoRepository.obtenerPorId(viaje.vehiculoId) ?: return

        val actualizado = viaje.copy(
            horaFin = System.currentTimeMillis(),
            distanciaKm = distanciaKm,
            estado = EstadoViaje.FINALIZADO
        )
        dao.actualizar(actualizado)

        val nuevoKm = vehiculo.kilometrajeActual + distanciaKm
        vehiculoRepository.actualizarKilometraje(vehiculo.id, nuevoKm)
    }

    /**
     * RF11: registra un recorrido con la distancia ingresada manualmente,
     * como alternativa al seguimiento automático por GPS.
     */
    suspend fun registrarViajeManual(vehiculoId: String, distanciaKm: Double) {
        val ahora = System.currentTimeMillis()
        val viaje = ViajeEntity(
            vehiculoId = vehiculoId,
            horaInicio = ahora,
            horaFin = ahora,
            distanciaKm = distanciaKm,
            estado = EstadoViaje.FINALIZADO
        )
        dao.insertar(viaje)

        val vehiculo = vehiculoRepository.obtenerPorId(vehiculoId) ?: return
        vehiculoRepository.actualizarKilometraje(vehiculo.id, vehiculo.kilometrajeActual + distanciaKm)
    }
}
