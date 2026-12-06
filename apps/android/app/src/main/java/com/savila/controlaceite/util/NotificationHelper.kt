package com.savila.controlaceite.util

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.savila.controlaceite.R

object NotificationHelper {

    const val CANAL_ALERTAS_ID = "alertas_mantenimiento"

    fun crearCanal(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val canal = NotificationChannel(
                CANAL_ALERTAS_ID,
                "Alertas de mantenimiento",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Avisos de próximo cambio de aceite (RF13)"
            }
            val manager = context.getSystemService(NotificationManager::class.java)
            manager?.createNotificationChannel(canal)
        }
    }

    /** RF13: notifica cuando falta poco o se venció el cambio de aceite. */
    fun notificarAlerta(context: Context, vehiculoNombre: String, estado: EstadoAlerta, kmRestantes: Double) {
        val tienePermiso = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        if (!tienePermiso) return

        val (titulo, cuerpo) = when (estado) {
            EstadoAlerta.VENCIDO -> "Mantenimiento vencido" to
                "$vehiculoNombre superó el kilometraje programado para el cambio de aceite."
            EstadoAlerta.PROXIMO -> "Cambio de aceite próximo" to
                "A $vehiculoNombre le faltan ${"%.0f".format(kmRestantes)} km para su próximo cambio."
            EstadoAlerta.OK -> return
        }

        val notificacion = NotificationCompat.Builder(context, CANAL_ALERTAS_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(titulo)
            .setContentText(cuerpo)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .build()

        NotificationManagerCompat.from(context).notify(vehiculoNombre.hashCode(), notificacion)
    }
}
