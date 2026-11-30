package goldenrose01.enchlib.config

import net.minecraft.server.level.ServerPlayer
import java.util.concurrent.ConcurrentHashMap

/**
 * Condizioni dinamiche (Predicate/Context) per valutare se un incantamento
 * può essere applicato o attivato in un determinato contesto di gioco.
 */
data class EnchantmentContextRule(
    val enchantmentId: String,
    val allowedDimensions: Set<String> = emptySet(),
    val blockedDimensions: Set<String> = emptySet(),
    val requiredPlayerTags: Set<String> = emptySet()
)

object EnchantmentConditionManager {

    private val rules = ConcurrentHashMap<String, EnchantmentContextRule>()

    fun registerRule(rule: EnchantmentContextRule) {
        rules[rule.enchantmentId] = rule
    }

    fun getRule(enchantmentId: String): EnchantmentContextRule? = rules[enchantmentId]

    fun clear() {
        rules.clear()
    }

    /**
     * Valuta se l'incantamento è consentito per il giocatore nel contesto attuale.
     */
    fun isAllowed(enchantmentId: String, player: ServerPlayer?): Boolean {
        val rule = rules[enchantmentId] ?: return true
        if (player == null) return true

        val dimId = player.level().dimension().identifier().toString()
        if (rule.allowedDimensions.isNotEmpty() && dimId !in rule.allowedDimensions) {
            return false
        }
        if (dimId in rule.blockedDimensions) {
            return false
        }
        if (rule.requiredPlayerTags.isNotEmpty() && !rule.requiredPlayerTags.all { it in player.entityTags() }) {
            return false
        }
        return true
    }
}
