package io.github.drcrck.snowpaw.util

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.content.edit

/**
 * Alcuni produttori chiudono anche i servizi in primo piano quando lo schermo è spento.
 * Prima della prima registrazione si suggerisce di togliere le restrizioni sulla batteria.
 */
object Battery {
    private const val PREFS = "battery"
    private const val KEY_WARNED = "warned"

    /** Marche note per chiudere le app in background (vedi dontkillmyapp.com). */
    enum class Brand { XIAOMI, HUAWEI, SAMSUNG, OTHER }

    val brand: Brand
        get() = when (Build.MANUFACTURER.lowercase()) {
            "xiaomi", "redmi", "poco" -> Brand.XIAOMI
            "huawei", "honor" -> Brand.HUAWEI
            "samsung" -> Brand.SAMSUNG
            else -> Brand.OTHER
        }

    fun isUnrestricted(context: Context): Boolean =
        context.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(context.packageName)

    /** Vero se l'avviso non è ancora stato mostrato e la batteria è ancora ottimizzata. */
    fun shouldWarn(context: Context): Boolean =
        !isUnrestricted(context) && !prefs(context).getBoolean(KEY_WARNED, false)

    fun markWarned(context: Context) = prefs(context).edit { putBoolean(KEY_WARNED, true) }

    /** Apre la scheda dell'app nelle impostazioni, da cui si arriva a "Batteria". */
    fun openSettings(context: Context) {
        val details = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(details)
        } catch (_: ActivityNotFoundException) {
            context.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
