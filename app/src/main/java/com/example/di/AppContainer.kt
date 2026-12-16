package com.example.di

import android.content.Context
import coil.ImageLoader
import com.example.data.db.UmbraDatabase
import com.example.data.prefs.VaultPreferences
import com.example.data.vault.MediaExporter
import com.example.data.vault.MediaImporter
import com.example.data.vault.VaultRepository
import com.example.data.vault.VaultShieldMigrator
import com.example.data.vault.VaultStorageManager
import com.example.data.vault.buildUmbraImageLoader

class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val database: UmbraDatabase by lazy { UmbraDatabase.getInstance(appContext) }
    val dao by lazy { database.umbraDao() }
    val prefs: VaultPreferences by lazy { VaultPreferences(appContext) }
    val storageManager: VaultStorageManager by lazy { VaultStorageManager(appContext) }
    val mediaImporter: MediaImporter by lazy { MediaImporter(appContext, dao, storageManager, prefs) }
    val mediaExporter: MediaExporter by lazy { MediaExporter(appContext, dao, storageManager) }
    val vaultShieldMigrator: VaultShieldMigrator by lazy {
        VaultShieldMigrator(dao, storageManager.fileAccess, storageManager, prefs)
    }
    val repository: VaultRepository by lazy {
        VaultRepository(appContext, dao, storageManager, prefs, mediaImporter, mediaExporter)
    }
    val imageLoader: ImageLoader by lazy { buildUmbraImageLoader(appContext, storageManager, prefs) }
}
