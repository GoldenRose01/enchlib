package goldenrose01.enchlib.api

import java.util.concurrent.ConcurrentHashMap

/**
 * Registro client-ready per indicatori HUD di incantamenti attivi (carica, cooldown, stato).
 */
object HudIndicatorRegistry {
    data class IndicatorState(
        val id: String,
        val label: String,
        val progress: Float, // 0.0f .. 1.0f
        val active: Boolean
    )

    private val indicators = ConcurrentHashMap<String, IndicatorState>()

    fun update(state: IndicatorState) {
        indicators[state.id] = state.copy(progress = state.progress.coerceIn(0f, 1f))
    }

    fun getAll(): Collection<IndicatorState> = indicators.values

    fun remove(id: String) {
        indicators.remove(id)
    }

    fun clear() {
        indicators.clear()
    }
}
