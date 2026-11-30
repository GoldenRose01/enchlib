package goldenrose01.enchlib.api

import java.util.concurrent.ConcurrentHashMap
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Gestisce i pesi dinamici di comparsa degli incantamenti nel Tavolo degli Incantesimi.
 */
object EnchantingTableWeighting {
    private val weightOverrides = ConcurrentHashMap<String, Double>()

    fun setWeightMultiplier(enchantmentId: String, multiplier: Double) {
        weightOverrides[enchantmentId] = max(0.0, multiplier)
    }

    fun getAdjustedWeight(enchantmentId: String, baseWeight: Int): Int {
        val mult = weightOverrides[enchantmentId] ?: 1.0
        return max(0, (baseWeight * mult).roundToInt())
    }
}
