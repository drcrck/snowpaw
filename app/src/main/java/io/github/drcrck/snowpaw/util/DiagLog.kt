package io.github.drcrck.snowpaw.util

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import io.github.drcrck.snowpaw.BuildConfig
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

/**
 * Log di diagnosi per la beta: cosa fa il servizio, com'è il GPS, cosa riconosce l'analisi, la batteria.
 *
 * - Resta nel telefono (file privato dell'app) finché l'utente non lo condivide: niente rete.
 * - Niente coordinate: solo precisione, quota, velocità e tempi. Il percorso è già nella giornata.
 * - Al massimo due file da [MAX_BYTES]: quando il primo è pieno diventa il "vecchio" e si ricomincia.
 * - Si scrive su un thread a parte, così il GPS non aspetta il disco.
 */
object DiagLog {
    private const val PREFS = "diag"
    private const val KEY_ENABLED = "enabled"
    private const val MAX_BYTES = 2L * 1024 * 1024

    private val writer = Executors.newSingleThreadExecutor { r -> Thread(r, "diag-log").apply { isDaemon = true } }
    private val time = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.ROOT)
    private lateinit var dir: File
    @Volatile private var enabled = false

    fun init(context: Context) {
        val app = context.applicationContext
        dir = File(app.filesDir, "diag").apply { mkdirs() }
        // beta: acceso di default (pesa pochissimo), l'utente può spegnerlo in Informazioni
        enabled = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_ENABLED, true)
        log("APP", "start ${BuildConfig.VERSION_NAME} (${BuildConfig.FLAVOR}) · ${deviceLine()}")
        // un crash finisce nel log prima che l'app si chiuda
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, e ->
            if (enabled) runCatching { append(line("CRASH", "${thread.name}: ${e.stackTraceToString()}")) }
            previous?.uncaughtException(thread, e)
        }
    }

    fun isEnabled() = enabled

    fun setEnabled(context: Context, value: Boolean) {
        if (value) enabled = true
        log("APP", if (value) "diagnostic log on" else "diagnostic log off")
        enabled = value
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_ENABLED, value).apply()
    }

    fun log(tag: String, message: String) {
        if (!enabled || !::dir.isInitialized) return
        val text = line(tag, message)
        writer.execute { runCatching { append(text) } }
    }

    /** Batteria e risparmio energetico adesso: livello, temperatura, in carica, ottimizzazione. */
    fun battery(context: Context) {
        if (!enabled) return
        val b = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = b?.let { it.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) * 100 / it.getIntExtra(BatteryManager.EXTRA_SCALE, 100) }
        val temp = b?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE)?.takeIf { it != Int.MIN_VALUE }?.let { it / 10.0 }
        val plugged = (b?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0) != 0
        val pm = context.getSystemService(PowerManager::class.java)
        log(
            "BATT",
            "level=$level% temp=${temp ?: "?"}°C plugged=$plugged powerSave=${pm.isPowerSaveMode} " +
                "unrestricted=${Battery.isUnrestricted(context)} idle=${pm.isDeviceIdleMode} screenOn=${pm.isInteractive}",
        )
    }

    /** Un solo file da condividere: intestazione col telefono, poi il vecchio e il nuovo log in ordine. */
    fun export(context: Context): File? {
        if (!::dir.isInitialized) return null
        battery(context)
        val out = File(File(context.cacheDir, "exports").apply { mkdirs() }, "snowpaw-log-${SimpleDateFormat("yyyy-MM-dd-HHmm", Locale.ROOT).format(Date())}.txt")
        // aspetta che le righe in coda siano scritte
        writer.submit {}.get()
        out.bufferedWriter().use { w ->
            w.write("Snowpaw ${BuildConfig.VERSION_NAME} (${BuildConfig.FLAVOR}) · ${deviceLine()}\n")
            w.write("Battery unrestricted: ${Battery.isUnrestricted(context)} · brand hint: ${Battery.brand}\n\n")
            listOf(File(dir, "log.1.txt"), File(dir, "log.txt")).filter { it.exists() }.forEach { f ->
                f.bufferedReader().use { it.copyTo(w) }
            }
        }
        return out
    }

    fun sizeBytes(): Long = if (::dir.isInitialized) listOf("log.txt", "log.1.txt").sumOf { File(dir, it).length() } else 0L

    fun clear() {
        if (!::dir.isInitialized) return
        writer.execute { listOf("log.txt", "log.1.txt").forEach { File(dir, it).delete() } }
    }

    private fun line(tag: String, message: String) = synchronized(time) { "${time.format(Date())} [$tag] $message\n" }

    private fun append(text: String) {
        val file = File(dir, "log.txt")
        if (file.length() > MAX_BYTES) {
            val old = File(dir, "log.1.txt")
            old.delete()
            file.renameTo(old)
        }
        file.appendText(text)
    }

    private fun deviceLine() =
        "${Build.MANUFACTURER} ${Build.MODEL} · Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})"
}
