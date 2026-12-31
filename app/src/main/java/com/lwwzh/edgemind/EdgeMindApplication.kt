package com.lwwzh.edgemind

import android.app.Application
import com.lwwzh.edgemind.di.AppContainer

class EdgeMindApplication : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
