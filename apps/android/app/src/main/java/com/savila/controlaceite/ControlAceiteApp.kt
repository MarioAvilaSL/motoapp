package com.savila.controlaceite

import android.app.Application
import com.savila.controlaceite.di.AppContainer
import com.savila.controlaceite.util.NotificationHelper

class ControlAceiteApp : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        NotificationHelper.crearCanal(this)
    }
}
