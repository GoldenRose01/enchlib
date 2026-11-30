package goldenrose01.enchlib.mining

import net.minecraft.server.level.ServerLevel
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.crafting.RecipeType
import net.minecraft.world.item.crafting.SingleRecipeInput

/**
 * Sistema centralizzato per Telekinesis (drop diretto in inventario) e Auto-Smelt.
 */
object DropInterceptor {

    /**
     * Processa una lista di drop applicando opzionalmente Auto-Smelt e Telekinesis.
     * Restituisce i drop rimanenti che non sono entrati nell'inventario.
     */
    fun processDrops(
        level: ServerLevel,
        player: ServerPlayer,
        drops: List<ItemStack>,
        autoSmelt: Boolean,
        telekinesis: Boolean
    ): List<ItemStack> {
        val processed = drops.map { stack ->
            if (autoSmelt) trySmelt(level, stack) else stack
        }

        if (!telekinesis) return processed

        val leftover = mutableListOf<ItemStack>()
        for (stack in processed) {
            val copy = stack.copy()
            if (!player.inventory.add(copy) && !copy.isEmpty) {
                leftover.add(copy)
            }
        }
        return leftover
    }

    private fun trySmelt(level: ServerLevel, stack: ItemStack): ItemStack {
        if (stack.isEmpty) return stack
        val input = SingleRecipeInput(stack)
        val recipe = level.recipeAccess().getRecipeFor(RecipeType.SMELTING, input, level).orElse(null)
            ?: return stack
        val result = recipe.value().assemble(input)
        if (result.isEmpty) return stack
        result.count = result.count * stack.count
        return result
    }
}
