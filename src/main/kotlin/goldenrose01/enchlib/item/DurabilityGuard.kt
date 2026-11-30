package goldenrose01.enchlib.item

import net.minecraft.world.item.ItemStack

/**
 * Helper per prevenire la rottura definitiva di uno strumento lasciandolo a 1 di durabilità.
 */
object DurabilityGuard {

    fun isBrokenOrGuarded(stack: ItemStack): Boolean {
        if (!stack.isDamageableItem) return false
        return stack.damageValue >= stack.maxDamage - 1
    }

    /**
     * Applica danno all'oggetto fermandosi a 1 di durabilità residua.
     * Restituisce true se il danno è stato applicato, false se era già al limite.
     */
    fun damageGuarded(stack: ItemStack, amount: Int = 1): Boolean {
        if (!stack.isDamageableItem || isBrokenOrGuarded(stack)) return false
        val maxAllowed = stack.maxDamage - 1
        stack.damageValue = (stack.damageValue + amount).coerceAtMost(maxAllowed)
        return true
    }
}
