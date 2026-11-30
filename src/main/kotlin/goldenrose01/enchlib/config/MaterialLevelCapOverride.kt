package goldenrose01.enchlib.config

import java.util.concurrent.ConcurrentHashMap
import kotlin.math.max

/**
 * Override del livello massimo di incantamento per singolo item o materiale (es. oro > ferro).
 */
object MaterialLevelCapOverride {
    private val itemBonusLevels = ConcurrentHashMap<String, Int>()

    fun setItemLevelBonus(itemId: String, bonus: Int) {
        itemBonusLevels[itemId] = bonus
    }

    fun getEffectiveMaxLevel(itemId: String, baseMaxLevel: Int): Int {
        val bonus = itemBonusLevels[itemId] ?: 0
        return max(1, baseMaxLevel + bonus)
    }
}
