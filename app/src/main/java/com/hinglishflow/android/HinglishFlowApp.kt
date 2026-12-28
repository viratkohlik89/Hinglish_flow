package com.hinglishflow.android

import android.app.Application
import com.hinglishflow.android.data.AppConfig
import com.hinglishflow.android.data.SettingsRepository
import com.hinglishflow.android.engine.TranslationEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import okhttp3.ConnectionPool
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

class HinglishFlowApp : Application() {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    lateinit var settingsRepository: SettingsRepository
        private set

    lateinit var translationEngine: TranslationEngine
        private set

    private val sharedHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectionPool(ConnectionPool(5, 5, TimeUnit.MINUTES))
            .retryOnConnectionFailure(true)
            .build()
    }

    private val _currentConfig = MutableStateFlow(AppConfig())
    val currentConfig: StateFlow<AppConfig> = _currentConfig.asStateFlow()

    override fun onCreate() {
        super.onCreate()
        settingsRepository = SettingsRepository(this)
        translationEngine = TranslationEngine(AppConfig(), httpClient = sharedHttpClient)

        appScope.launch {
            settingsRepository.configFlow.collect { cfg ->
                _currentConfig.value = cfg
                translationEngine.updateConfig(cfg)
            }
        }
    }
}
