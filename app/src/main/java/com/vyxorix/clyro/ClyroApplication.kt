package com.vyxorix.clyro

import android.app.Application
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Application entry point deferring container creation and storage warmup off the main thread.
 */
class ClyroApplication : Application() {

    private var _container = CompletableDeferred<AppContainer>()
    val containerDeferred: Deferred<AppContainer> get() = _container

    @Volatile
    private var initializedContainer: AppContainer? = null
    val appContainerOrNull: AppContainer? get() = initializedContainer

    private val warmupScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        // Construct DefaultAppContainer and warm DataStore/Room off the main thread during cold launch.
        warmupScope.launch {
            val container = DefaultAppContainer(applicationContext)
            runCatching { container.userPreferencesRepository.userPreferences.first() }
            runCatching { container.database.openHelper.writableDatabase }
            runCatching { container.vaultSessionManager.isConfigured }
            if (initializedContainer == null) {
                initializedContainer = container
                _container.complete(container)
            }
        }
    }

    internal fun setAppContainerForTest(container: AppContainer) {
        initializedContainer = container
        _container = CompletableDeferred(container)
    }
}
