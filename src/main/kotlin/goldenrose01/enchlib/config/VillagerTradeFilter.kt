package goldenrose01.enchlib.config

import java.util.concurrent.ConcurrentHashMap

/**
 * Filtro per i commerci dei Villager (bibliotecari) per bioma o livello minimo.
 */
object VillagerTradeFilter {
    data class TradeRestriction(
        val enchantmentId: String,
        val allowedBiomes: Set<String> = emptySet(),
        val minVillagerLevel: Int = 1
    )

    private val restrictions = ConcurrentHashMap<String, TradeRestriction>()

    fun registerRestriction(restriction: TradeRestriction) {
        restrictions[restriction.enchantmentId] = restriction
    }

    fun isTradeAllowed(enchantmentId: String, biomeId: String, villagerLevel: Int): Boolean {
        val rule = restrictions[enchantmentId] ?: return true
        if (villagerLevel < rule.minVillagerLevel) return false
        if (rule.allowedBiomes.isNotEmpty() && biomeId !in rule.allowedBiomes) return false
        return true
    }
}
