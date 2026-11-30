package goldenrose01.enchlib.api

import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Calcola il costo di riparazione in incudine senza far esplodere la penalità di lavoro precedente.
 */
object AnvilRepairScaler {
    @Volatile
    var flatRepairPenalty: Boolean = false

    @Volatile
    var materialRepairMultiplier: Double = 1.0

    fun calculateRepairCost(baseCost: Int, priorWorkPenalty: Int, materialsUsed: Int): Int {
        val penalty = if (flatRepairPenalty) 1 else priorWorkPenalty
        val raw = (baseCost + penalty) * max(1, materialsUsed) * materialRepairMultiplier
        return max(1, raw.roundToInt())
    }
}
