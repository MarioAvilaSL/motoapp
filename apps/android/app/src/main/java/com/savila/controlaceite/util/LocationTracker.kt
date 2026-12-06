package com.savila.controlaceite.util

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * RF09/RF10: mide la distancia recorrida usando el GPS real del dispositivo.
 * RNF13: el GPS solo se activa mientras hay un viaje en curso (start/stop explícitos),
 * nunca en segundo plano de forma continua.
 */
class LocationTracker(context: Context) {

    private val fusedClient: FusedLocationProviderClient =
        LocationServices.getFusedLocationProviderClient(context.applicationContext)

    private var ultimaUbicacion: Location? = null

    private val _distanciaMetros = MutableStateFlow(0.0)
    val distanciaMetros: StateFlow<Double> = _distanciaMetros.asStateFlow()

    private val _rastreando = MutableStateFlow(false)
    val rastreando: StateFlow<Boolean> = _rastreando.asStateFlow()

    private val _velocidadActualKmh = MutableStateFlow(0.0)
    val velocidadActualKmh: StateFlow<Double> = _velocidadActualKmh.asStateFlow()

    private val callback = object : LocationCallback() {
        override fun onLocationResult(result: LocationResult) {
            val nueva = result.lastLocation ?: return
            ultimaUbicacion?.let { anterior ->
                // Ignora saltos de precisión pobre (ruido de GPS en interiores, etc.)
                if (nueva.accuracy <= 25f) {
                    val distanciaTramo = anterior.distanceTo(nueva) // metros
                    // Descarta micro-saltos por deriva del GPS estando detenido
                    if (distanciaTramo > 2f) {
                        _distanciaMetros.value += distanciaTramo
                    }
                }
            }
            ultimaUbicacion = nueva
            _velocidadActualKmh.value = (nueva.speed * 3.6).coerceAtLeast(0.0) // m/s -> km/h
        }
    }

    /** Requiere que el permiso ACCESS_FINE_LOCATION ya haya sido concedido. */
    @SuppressLint("MissingPermission")
    fun iniciar() {
        if (_rastreando.value) return
        _distanciaMetros.value = 0.0
        ultimaUbicacion = null
        _rastreando.value = true

        val solicitud = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 3000L)
            .setMinUpdateDistanceMeters(3f)
            .build()

        fusedClient.requestLocationUpdates(solicitud, callback, android.os.Looper.getMainLooper())
    }

    fun detener() {
        fusedClient.removeLocationUpdates(callback)
        _rastreando.value = false
        _velocidadActualKmh.value = 0.0
    }

    fun distanciaKmActual(): Double = _distanciaMetros.value / 1000.0
}
