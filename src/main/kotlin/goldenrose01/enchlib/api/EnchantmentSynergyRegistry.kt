package goldenrose01.enchlib.api

import java.util.concurrent.ConcurrentHashMap

/**
 * Registro per definire sinergie tra due o più incantamenti presenti sullo stesso oggetto o set.
 */
object EnchantmentSynergyRegistry {
    data class Synergy(
        val id: String,
        val requiredEnchantments: Set<String>,
        val bonusMultiplier: Double = 1.25,
        val description: String = ""
    )

    private val synergies = ConcurrentHashMap<String, Synergy>()

    fun register(synergy: Synergy) {
        synergies[synergy.id] = synergy
    }

    fun findActiveSynergies(presentEnchantments: Set<String>): List<Synergy> =
        synergies.values.filter { synergy ->
            synergy.requiredEnchantments.all { it in presentEnchantments }
        }

    fun clear() {
        synergies.clear()
    }
}
