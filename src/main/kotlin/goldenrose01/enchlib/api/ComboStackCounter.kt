package goldenrose01.enchlib.api

import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Contatore generico di combo e cariche per giocatore/abilità con reset automatico dopo [decayMillis].
 */
object ComboStackCounter {
    private data class ComboState(val count: Int, val lastUpdateMillis: Long)

    private val states = ConcurrentHashMap<Pair<UUID, String>, ComboState>()

    fun increment(playerId: UUID, key: String, maxStacks: Int = Int.MAX_VALUE, decayMillis: Long = 5000L): Int {
        val now = System.currentTimeMillis()
        val mapKey = playerId to key
        val updated = states.compute(mapKey) { _, current ->
            val base = if (current == null || now - current.lastUpdateMillis > decayMillis) 0 else current.count
            val next = (base + 1).coerceAtMost(maxStacks)
            ComboState(next, now)
        }!!
        return updated.count
    }

    fun getStacks(playerId: UUID, key: String, decayMillis: Long = 5000L): Int {
        val state = states[playerId to key] ?: return 0
        if (System.currentTimeMillis() - state.lastUpdateMillis > decayMillis) {
            states.remove(playerId to key)
            return 0
        }
        return state.count
    }

    fun reset(playerId: UUID, key: String) {
        states.remove(playerId to key)
    }
}
