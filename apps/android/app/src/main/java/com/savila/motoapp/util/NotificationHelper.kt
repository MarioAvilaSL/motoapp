package com.savila.motoapp.util

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.savila.motoapp.R
import com.savila.motoapp.data.sync.AvisosLogic

object NotificationHelper {

    const val CANAL_ALERTAS_ID = "alertas_mantenimiento"

    fun crearCanal(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val canal = NotificationChannel(
                CANAL_ALERTAS_ID,
                "Alertas de mantenimiento",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Avisos de mantenimientos próximos o vencidos"
            }
            val manager = context.getSystemService(NotificationManager::class.java)
            manager?.createNotificationChannel(canal)
        }
    }

    fun tienePermiso(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED

    /** Muestra el aviso de un plan. Una notificación por plan: si el estado empeora, reemplaza a la anterior. */
    fun notificar(context: Context, aviso: AvisosLogic.Aviso) {
        if (!tienePermiso(context)) return
        val notificacion = NotificationCompat.Builder(context, CANAL_ALERTAS_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(aviso.titulo)
            .setContentText(aviso.texto)
            .setStyle(NotificationCompat.BigTextStyle().bigText(aviso.texto))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(context).notify(aviso.planId.hashCode(), notificacion)
    }
}
