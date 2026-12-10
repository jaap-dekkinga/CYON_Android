package com.dekidea.cyon

import android.app.Application
import android.content.ComponentCallbacks2
import com.dekidea.cyon.tuneurl.SdkFingerprintEngine

class CyonApplication : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        SdkFingerprintEngine.warmUp()
    }

    @Suppress("DEPRECATION")
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        // iOS clears the feed cache on memory warnings
        if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW) container.catalog.clearCache()
    }
}
