package io.github.drcrck.snowpaw.tracking

import io.github.drcrck.snowpaw.analysis.SessionStats
import io.github.drcrck.snowpaw.data.FinishResult
import io.github.drcrck.snowpaw.analysis.TrackPoint
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** Stato della registrazione in corso, condiviso tra il servizio e l'interfaccia. */
data class LiveState(
    val recording: Boolean = false,
    val sessionId: Long? = null,
    val startTime: Long = 0L,
    /** Ultimo fix GPS ricevuto (anche se scartato perché impreciso). */
    val lastFix: TrackPoint? = null,
    /** Ora (orologio del telefono) in cui è arrivato [lastFix]: dice se il segnale GPS c'è ancora. */
    val lastFixAt: Long = 0L,
    val pointCount: Int = 0,
    /** In pausa (pranzo in baita): GPS a basso ritmo, riprende da solo appena ci si allontana. */
    val paused: Boolean = false,
    val pausedSince: Long = 0L,
    /** Quando la pausa è finita da sola (ci si è mossi): la notifica lo dice per qualche minuto. */
    val autoResumedAt: Long = 0L,
    /** Tempo di pausa già concluso, escluso dal tempo attivo. */
    val pausedTotalMs: Long = 0L,
    /** Punti salvati fino all'ultima analisi: gli indici di [stats] si riferiscono a questa lista. */
    val track: List<TrackPoint> = emptyList(),
    val stats: SessionStats = SessionStats.EMPTY,
) {
    /** Tempo di registrazione senza le pause. */
    fun activeMs(now: Long): Long =
        (now - startTime - pausedTotalMs - if (paused) now - pausedSince else 0L).coerceAtLeast(0L)
}


object TrackingState {
    private val _state = MutableStateFlow(LiveState())
    val state: StateFlow<LiveState> = _state.asStateFlow()

    private val _finished = MutableStateFlow<FinishResult?>(null)
    /** L'interfaccia lo mostra una volta e poi lo consuma con [consumeFinished]. */
    val finished: StateFlow<FinishResult?> = _finished.asStateFlow()
    internal fun finished(day: FinishResult) { _finished.value = day }
    fun consumeFinished() { _finished.value = null }

    private val _finishRequested = MutableStateFlow(false)
    /** "Termina la giornata" toccato nella notifica: l'app apre il dialogo di conferma. */
    val finishRequested: StateFlow<Boolean> = _finishRequested.asStateFlow()
    fun requestFinish() { _finishRequested.value = true }
    fun consumeFinishRequest() { _finishRequested.value = false }

    internal fun set(value: LiveState) { _state.value = value }
    internal fun update(transform: (LiveState) -> LiveState) = _state.update(transform)
}
