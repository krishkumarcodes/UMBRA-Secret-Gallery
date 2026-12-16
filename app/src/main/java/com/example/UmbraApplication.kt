package com.example

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import com.example.data.vault.TrashPurgeWorker
import com.example.di.AppContainer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class UmbraApplication : Application(), ImageLoaderFactory {

    val container: AppContainer by lazy { AppContainer(this) }

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        // Keep cold start lean: run expired trash cleanup and schedule offline daily WorkManager task lazily
        appScope.launch {
            runCatching { container.repository.purgeExpiredTrash() }
            runCatching { TrashPurgeWorker.scheduleDaily(this@UmbraApplication) }
        }
    }

    override fun newImageLoader(): ImageLoader = container.imageLoader

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= TRIM_MEMORY_UI_HIDDEN) {
            container.imageLoader.memoryCache?.clear()
        }
    }
}
