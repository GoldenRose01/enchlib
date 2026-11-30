package goldenrose01.enchlib.api

import java.util.concurrent.ConcurrentHashMap
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Moltiplicatore dei drop dei mob per categoria (integrabile con MobCategory).
 */
object MobDropMultiplier {
    private val categoryMultipliers = ConcurrentHashMap<String, Double>()

    fun setCategoryMultiplier(category: String, multiplier: Double) {
        categoryMultipliers[category.lowercase()] = max(0.0, multiplier)
    }

    fun scaleDropCount(category: String, baseCount: Int): Int {
        val mult = categoryMultipliers[category.lowercase()] ?: 1.0
        return max(0, (baseCount * mult).roundToInt())
    }
}
