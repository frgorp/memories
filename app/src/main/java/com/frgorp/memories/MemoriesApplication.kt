package com.frgorp.memories

import android.app.Application
import com.frgorp.memories.di.AppContainer
import com.frgorp.memories.di.DefaultAppContainer

class MemoriesApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = DefaultAppContainer(applicationContext)
    }
}
