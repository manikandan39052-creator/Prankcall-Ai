package com.prankcallai.app

import android.app.Application
import com.prankcallai.app.data.local.AppDatabase
import com.prankcallai.app.data.local.UserPreferencesRepository
import com.prankcallai.app.data.repository.PrankCallRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class PrankCallApplication : Application() {
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val database: AppDatabase by lazy { AppDatabase.getInstance(this) }
    val preferencesRepository: UserPreferencesRepository by lazy { UserPreferencesRepository(this) }
    val repository: PrankCallRepository by lazy {
        PrankCallRepository(database = database, preferencesRepository = preferencesRepository)
    }

    override fun onCreate() {
        super.onCreate()
        appScope.launch {
            repository.seedCharactersIfNeeded()
        }
    }
}
