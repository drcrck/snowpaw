package io.github.drcrck.snowpaw.util

import java.text.NumberFormat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Formattazione all'italiana di velocità, distanze, quote e durate. */
object Format {
    private val locale = Locale.ITALY
    private val zone: ZoneId get() = ZoneId.systemDefault()
    private val dayFormat = DateTimeFormatter.ofPattern("EEEE d MMMM yyyy", locale)
    private val shortDayFormat = DateTimeFormatter.ofPattern("EEE d MMM", locale)
    private val timeFormat = DateTimeFormatter.ofPattern("HH:mm", locale)

    private fun int(n: Double): String = NumberFormat.getIntegerInstance(locale).format(Math.round(n))

    /** m/s → "54 km/h" */
    fun speed(ms: Double): String = "${int(ms * 3.6)} km/h"

    /** Metri → "850 m" o "12,4 km" */
    fun distance(m: Double): String =
        if (m < 1000) "${int(m)} m" else String.format(locale, "%.1f km", m / 1000)

    /** Metri di quota o dislivello → "2.340 m" */
    fun meters(m: Double?): String = if (m == null) "–" else "${int(m)} m"

    /** "1 discesa", "3 discese" */
    fun runs(n: Int): String = if (n == 1) "1 discesa" else "$n discese"

    /** "1:02:03" o "12:05" */
    fun duration(ms: Long): String {
        val total = (ms / 1000).coerceAtLeast(0)
        val h = total / 3600
        val m = (total % 3600) / 60
        val s = total % 60
        return if (h > 0) String.format(locale, "%d:%02d:%02d", h, m, s) else String.format(locale, "%d:%02d", m, s)
    }

    fun day(time: Long): String =
        dayFormat.format(Instant.ofEpochMilli(time).atZone(zone)).replaceFirstChar { it.titlecase(locale) }

    fun shortDay(time: Long): String =
        shortDayFormat.format(Instant.ofEpochMilli(time).atZone(zone)).replaceFirstChar { it.titlecase(locale) }

    fun time(time: Long): String = timeFormat.format(Instant.ofEpochMilli(time).atZone(zone))

    /** Stagione sciistica: da luglio a giugno. Restituisce l'anno di inizio. */
    fun seasonStartYear(time: Long): Int {
        val d = Instant.ofEpochMilli(time).atZone(zone)
        return if (d.monthValue >= 7) d.year else d.year - 1
    }

    fun seasonLabel(startYear: Int): String = String.format(locale, "%d/%02d", startYear, (startYear + 1) % 100)
}
