package dev.goodwy.rphone

import android.app.Application
import dev.goodwy.rphone.controller.util.DialpadT9
import dev.goodwy.core.controller.util.PreferenceManager
import dev.goodwy.rphone.feature.AppFeatures
import dev.goodwy.rphone.view.screen.settings.applyIcon
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.koin.android.ext.koin.androidContext
import org.koin.core.KoinApplication
import org.koin.core.context.startKoin
import kotlin.time.Duration.Companion.milliseconds

class RillApp : Application() {

    private lateinit var koinApp: KoinApplication
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        AppFeatures.init(this)
        koinApp = startKoin {
            androidContext(this@RillApp)
            modules(appModule)
        }
        restoreSavedAppIcon()
        DialpadT9.init(this)
    }

    private fun restoreSavedAppIcon() {
        appScope.launch {
            try {
                val prefs: PreferenceManager = koinApp.koin.get()
                val (iconKey, nameKey) = withTimeoutOrNull(3_000.milliseconds) {
                    prefs.getIconAndNameSuspend()
                } ?: ("default" to "default")
                applyIcon(this@RillApp, iconKey, nameKey)
            } catch (_: Throwable) {}
        }
    }
}
