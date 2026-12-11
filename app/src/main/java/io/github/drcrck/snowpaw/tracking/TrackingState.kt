package io.github.drcrck.snowpaw.tracking

import io.github.drcrck.snowpaw.analysis.SessionStats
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
    val pointCount: Int = 0,
    /** Punti salvati fino all'ultima analisi: gli indici di [stats] si riferiscono a questa lista. */
    val track: List<TrackPoint> = emptyList(),
    val stats: SessionStats = SessionStats.EMPTY,
)

object TrackingState {
    private val _state = MutableStateFlow(LiveState())
    val state: StateFlow<LiveState> = _state.asStateFlow()

    internal fun set(value: LiveState) { _state.value = value }
    internal fun update(transform: (LiveState) -> LiveState) = _state.update(transform)
}
