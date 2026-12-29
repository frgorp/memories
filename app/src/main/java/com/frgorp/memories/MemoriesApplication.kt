package com.frgorp.memories

import android.app.Application
import com.frgorp.memories.di.AppContainer
import com.frgorp.memories.di.DefaultAppContainer

class MemoriesApplication : Application() {
    private var defaultContainer: DefaultAppContainer? = null

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        val created = DefaultAppContainer(applicationContext)
        defaultContainer = created
        container = created
    }

    override fun onTerminate() {
        defaultContainer?.close()
        super.onTerminate()
    }
}
