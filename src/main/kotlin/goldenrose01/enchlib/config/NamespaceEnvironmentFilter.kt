package goldenrose01.enchlib.config

import net.minecraft.world.level.Level
import java.util.concurrent.ConcurrentHashMap

/**
 * Filtro per namespace/incantamento in base a dimensione e condizioni meteo (es. pioggia).
 * Utile per saltare subito calcoli costosi quando l'incantamento non è attivo in quel contesto.
 */
object NamespaceEnvironmentFilter {
    data class EnvironmentRule(
        val targetIdOrNamespace: String,
        val allowedDimensions: Set<String> = emptySet(),
        val blockedDimensions: Set<String> = emptySet(),
        val requireRaining: Boolean = false,
        val requireThundering: Boolean = false
    )

    private val rules = ConcurrentHashMap<String, EnvironmentRule>()

    fun register(rule: EnvironmentRule) {
        rules[rule.targetIdOrNamespace] = rule
    }

    fun shouldEvaluate(enchantmentId: String, level: Level): Boolean {
        val namespace = enchantmentId.substringBefore(':', "")
        val rule = rules[enchantmentId] ?: rules[namespace] ?: return true

        val dimId = level.dimension().identifier().toString()
        if (rule.allowedDimensions.isNotEmpty() && dimId !in rule.allowedDimensions) return false
        if (dimId in rule.blockedDimensions) return false
        if (rule.requireRaining && !level.isRaining) return false
        if (rule.requireThundering && !level.isThundering) return false
        return true
    }

    fun clear() {
        rules.clear()
    }
}
