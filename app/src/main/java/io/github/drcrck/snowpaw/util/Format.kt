package io.github.drcrck.snowpaw.util

import java.text.NumberFormat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/** Formattazione di velocità, distanze, quote, durate e date nella lingua del telefono. */
object Format {
    private val locale: Locale get() = Locale.getDefault()
    private val zone: ZoneId get() = ZoneId.systemDefault()

    private fun int(n: Double): String = NumberFormat.getIntegerInstance(locale).format(Math.round(n))

    /** m/s → "54 km/h" */
    fun speed(ms: Double): String = "${int(ms * 3.6)} km/h"

    /** Metri → "850 m" o "12.4 km" */
    fun distance(m: Double): String =
        if (m < 1000) "${int(m)} m" else String.format(locale, "%.1f km", m / 1000)

    /** Metri di quota o dislivello → "2,340 m" */
    fun meters(m: Double?): String = if (m == null) "–" else "${int(m)} m"

    /** "1:02:03" o "12:05" */
    /** Tempo trascorso per un'occhiata: "2 h 14 min", "38 min". Niente secondi che scorrono. */
    fun elapsed(ms: Long): String {
        // "0 min" sembrerebbe un errore (es. tempo sugli sci mentre si sta sciando)
        if (ms in 1 until 60_000) return "< 1 min"
        val minutes = (ms / 60_000).coerceAtLeast(0)
        val h = minutes / 60
        val m = minutes % 60
        return if (h > 0) String.format(locale, "%d h %02d min", h, m) else String.format(locale, "%d min", m)
    }

    fun duration(ms: Long): String {
        val total = (ms / 1000).coerceAtLeast(0)
        val h = total / 3600
        val m = (total % 3600) / 60
        val s = total % 60
        return if (h > 0) String.format(locale, "%d:%02d:%02d", h, m, s) else String.format(locale, "%d:%02d", m, s)
    }

    /** "Thursday 10 December 2026" / "giovedì 10 dicembre 2026", con l'iniziale maiuscola. */
    fun day(time: Long): String =
        DateTimeFormatter.ofPattern("EEEE d MMMM yyyy", locale)
            .format(Instant.ofEpochMilli(time).atZone(zone))
            .replaceFirstChar { it.titlecase(locale) }

    fun shortDay(time: Long): String =
        DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale)
            .format(Instant.ofEpochMilli(time).atZone(zone))

    fun time(time: Long): String =
        DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale)
            .format(Instant.ofEpochMilli(time).atZone(zone))

    /** Stagione sciistica: da luglio a giugno. Restituisce l'anno di inizio. */
    fun seasonStartYear(time: Long): Int {
        val d = Instant.ofEpochMilli(time).atZone(zone)
        return if (d.monthValue >= 7) d.year else d.year - 1
    }

    fun seasonLabel(startYear: Int): String = String.format(Locale.ROOT, "%d/%02d", startYear, (startYear + 1) % 100)
}
