package com.vyxorix.clyro

import android.app.Application
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Application entry point initializing CLYRO's local container and warming storage on IO.
 */
class ClyroApplication : Application() {

    lateinit var appContainer: AppContainer
        private set

    private val warmupScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        val container = DefaultAppContainer(this)
        appContainer = container

        // Warm DataStore and Room SQLite off the main thread during cold launch.
        warmupScope.launch {
            runCatching { container.userPreferencesRepository.userPreferences.first() }
            runCatching { container.database.openHelper.writableDatabase }
            runCatching { container.vaultSessionManager.isConfigured }
        }
    }

    internal fun setAppContainerForTest(container: AppContainer) {
        appContainer = container
    }
}
