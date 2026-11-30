package goldenrose01.enchlib.item

import net.minecraft.world.entity.EquipmentSlot
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.item.enchantment.EnchantmentHelper

/**
 * Rileva se un'entità indossa un set completo di armatura con un determinato incantamento.
 */
object ArmorSetTracker {
    private val armorSlots = listOf(
        EquipmentSlot.HEAD,
        EquipmentSlot.CHEST,
        EquipmentSlot.LEGS,
        EquipmentSlot.FEET
    )

    fun hasFullSetEnchantment(entity: LivingEntity, enchantmentId: String, minLevel: Int = 1): Boolean {
        return armorSlots.all { slot ->
            val stack = entity.getItemBySlot(slot)
            if (stack.isEmpty) return@all false
            val enchants = EnchantmentHelper.getEnchantmentsForCrafting(stack)
            enchants.entrySet().any { (holder, lvl) ->
                holder.registeredName == enchantmentId && lvl >= minLevel
            }
        }
    }

    fun getTotalSetEnchantmentLevel(entity: LivingEntity, enchantmentId: String): Int {
        return armorSlots.sumOf { slot ->
            val stack = entity.getItemBySlot(slot)
            if (stack.isEmpty) 0
            else EnchantmentHelper.getEnchantmentsForCrafting(stack).entrySet()
                .firstOrNull { (holder, _) -> holder.registeredName == enchantmentId }
                ?.value ?: 0
        }
    }
}
