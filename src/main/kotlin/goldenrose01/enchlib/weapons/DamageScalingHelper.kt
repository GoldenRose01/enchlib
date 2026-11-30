package goldenrose01.enchlib.weapons

import kotlin.math.ln
import kotlin.math.max

/**
 * Helper generico per calcolare danni aggiuntivi, danni secondari e curve logaritmiche
 * basate sul livello dell'incantamento.
 */
object DamageScalingHelper {

    fun logarithmicBonus(level: Int, base: Double, scale: Double): Double {
        if (level <= 0) return 0.0
        return base + scale * ln(level.toDouble() + 1.0)
    }

    fun linearBonus(level: Int, perLevel: Double, flatBase: Double = 0.0): Double {
        if (level <= 0) return 0.0
        return flatBase + (perLevel * level)
    }

    fun applyDamageMultiplier(baseDamage: Float, multiplier: Double): Float {
        return max(0.0, baseDamage * multiplier).toFloat()
    }
}
