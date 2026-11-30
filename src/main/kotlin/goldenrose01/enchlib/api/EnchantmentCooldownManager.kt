package goldenrose01.enchlib.api

import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Gestore centralizzato dei cooldown per incantamenti e abilità attive.
 */
object EnchantmentCooldownManager {
    private val cooldowns = ConcurrentHashMap<Pair<UUID, String>, Long>()

    fun setCooldown(playerId: UUID, abilityId: String, durationMillis: Long) {
        cooldowns[playerId to abilityId] = System.currentTimeMillis() + durationMillis
    }

    fun isOnCooldown(playerId: UUID, abilityId: String): Boolean {
        val expiry = cooldowns[playerId to abilityId] ?: return false
        if (System.currentTimeMillis() >= expiry) {
            cooldowns.remove(playerId to abilityId)
            return false
        }
        return true
    }

    fun getRemainingMillis(playerId: UUID, abilityId: String): Long {
        val expiry = cooldowns[playerId to abilityId] ?: return 0L
        val remaining = expiry - System.currentTimeMillis()
        if (remaining <= 0L) {
            cooldowns.remove(playerId to abilityId)
            return 0L
        }
        return remaining
    }

    fun clearPlayer(playerId: UUID) {
        cooldowns.keys.removeIf { it.first == playerId }
    }
}
