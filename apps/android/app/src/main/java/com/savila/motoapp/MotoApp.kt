package com.savila.motoapp

import android.app.Application
import com.savila.motoapp.di.AppContainer
import com.savila.motoapp.util.AvisosWorker
import com.savila.motoapp.util.NotificationHelper

class MotoApp : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        NotificationHelper.crearCanal(this)
        container.syncScheduler.programarPeriodica()
        AvisosWorker.programar(this)
    }
}
