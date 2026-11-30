package goldenrose01.enchlib.api

import net.fabricmc.fabric.api.event.Event
import net.fabricmc.fabric.api.event.EventFactory
import net.minecraft.world.entity.player.Player
import net.minecraft.world.item.ItemStack

/**
 * Hook per la mola (Grindstone): personalizza XP restituita o estrazione su libro.
 */
object GrindstoneHooks {
    fun interface OnDisenchant {
        fun onDisenchant(input: ItemStack, player: Player?, baseXp: Int): Int
    }

    @JvmField
    val ON_DISENCHANT: Event<OnDisenchant> = EventFactory.createArrayBacked(OnDisenchant::class.java) { listeners ->
        OnDisenchant { input, player, baseXp ->
            var xp = baseXp
            for (listener in listeners) {
                val next = listener.onDisenchant(input, player, xp)
                if (next >= 0) xp = next
            }
            xp
        }
    }
}
