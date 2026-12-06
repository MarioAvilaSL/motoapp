package com.savila.controlaceite.di

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.CreationExtras

/**
 * Fábrica genérica: recibe una función constructora que sabe cómo crear
 * el ViewModel a partir del AppContainer. Evita escribir una Factory por cada VM.
 */
class GenericViewModelFactory<T : ViewModel>(
    private val crear: (AppContainer) -> T
) : ViewModelProvider.Factory {

    @Suppress("UNCHECKED_CAST")
    override fun <VM : ViewModel> create(modelClass: Class<VM>, extras: CreationExtras): VM {
        val app = extras[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY]
                as com.savila.controlaceite.ControlAceiteApp
        return crear(app.container) as VM
    }
}
