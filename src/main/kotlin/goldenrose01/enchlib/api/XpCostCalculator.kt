package goldenrose01.enchlib.api

import kotlin.math.ceil
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Calcolatore centralizzato per costi XP e limiti dell'incudine/tavolo degli incantesimi.
 */
object XpCostCalculator {

    @Volatile
    var anvilMaxCostCap: Int = 39 // Vanilla default prima di "Too Expensive!" (40)

    @Volatile
    var removeTooExpensiveCap: Boolean = false

    private val rarityMultipliers = mapOf(
        "common" to 1.0,
        "uncommon" to 1.25,
        "rare" to 1.6,
        "very_rare" to 2.0,
        "epic" to 2.5,
        "legendary" to 3.0
    )

    /**
     * Calcola il costo in livelli XP per un incantamento in base a livello e rarità.
     */
    fun calculateLevelCost(baseCost: Int, level: Int, rarityId: String = "common"): Int {
        val mult = rarityMultipliers[rarityId.lowercase()] ?: 1.0
        val raw = (baseCost * max(1, level) * mult).roundToInt()
        val curved = max(1, logarithmicCost(raw))
        return if (removeTooExpensiveCap) curved else min(curved, anvilMaxCostCap)
    }

    /**
     * Logarithmic cost curve, the same one the BetterVanilla+ easy anvils use: every level costs more than the
     * previous one, but the increase shrinks as the cost grows. Computes ceil(10 * ln(1 + raw / 10)).
     */
    fun logarithmicCost(raw: Int): Int {
        if (raw <= 0) return raw
        return ceil(10.0 * ln(1.0 + raw / 10.0)).toInt()
    }

    /**
     * Verifica se un costo supera il limite dell'incudine.
     */
    fun isTooExpensive(cost: Int): Boolean {
        if (removeTooExpensiveCap) return false
        return cost > anvilMaxCostCap
    }
}
