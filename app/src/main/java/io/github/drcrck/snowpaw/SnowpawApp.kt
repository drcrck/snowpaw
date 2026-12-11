package io.github.drcrck.snowpaw

import android.app.Application
import io.github.drcrck.snowpaw.util.DiagLog
import org.osmdroid.config.Configuration
import java.io.File

class SnowpawApp : Application() {
    override fun onCreate() {
        super.onCreate()
        DiagLog.init(this)
        // osmdroid: user agent obbligatorio per i server OpenStreetMap; cache delle mappe nella cache
        // dell'app, così non serve il permesso di memoria e non finisce nel backup.
        Configuration.getInstance().apply {
            userAgentValue = packageName
            osmdroidBasePath = File(cacheDir, "osmdroid")
            osmdroidTileCache = File(cacheDir, "osmdroid/tiles")
        }
    }
}
