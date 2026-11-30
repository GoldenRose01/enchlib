package goldenrose01.enchlib.api

import net.fabricmc.fabric.api.event.Event
import net.fabricmc.fabric.api.event.EventFactory
import net.minecraft.core.Holder
import net.minecraft.world.entity.npc.villager.Villager
import net.minecraft.world.entity.player.Player
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.enchantment.Enchantment
import net.minecraft.world.item.trading.MerchantOffer

/**
 * Eventi pubblici esposti da EnchLib per le mod dipendenti.
 */
object EnchantmentEvents {

    fun interface OnApply {
        /**
         * Chiamato quando un incantamento sta per essere applicato a un ItemStack.
         * @return false per annullare l'applicazione, true per consentirla.
         */
        fun onApply(stack: ItemStack, enchantment: Holder<Enchantment>, level: Int, player: Player?): Boolean
    }

    fun interface OnRemove {
        fun onRemove(stack: ItemStack, enchantment: Holder<Enchantment>, previousLevel: Int, player: Player?)
    }

    fun interface OnAnvilCombine {
        /**
         * Chiamato durante la combinazione in incudine.
         * Restituisce il costo in livelli XP (o -1 per lasciare invariato, 0+ per sovrascrivere).
         */
        fun onCombine(left: ItemStack, right: ItemStack, output: ItemStack, baseCost: Int, player: Player?): Int
    }

    fun interface OnVillagerTradeGenerate {
        fun onTradeGenerate(villager: Villager, offer: MerchantOffer)
    }

    @JvmField
    val ON_APPLY: Event<OnApply> = EventFactory.createArrayBacked(OnApply::class.java) { listeners ->
        OnApply { stack, enchantment, level, player ->
            for (listener in listeners) {
                if (!listener.onApply(stack, enchantment, level, player)) {
                    return@OnApply false
                }
            }
            true
        }
    }

    @JvmField
    val ON_REMOVE: Event<OnRemove> = EventFactory.createArrayBacked(OnRemove::class.java) { listeners ->
        OnRemove { stack, enchantment, previousLevel, player ->
            for (listener in listeners) {
                listener.onRemove(stack, enchantment, previousLevel, player)
            }
        }
    }

    @JvmField
    val ON_ANVIL_COMBINE: Event<OnAnvilCombine> = EventFactory.createArrayBacked(OnAnvilCombine::class.java) { listeners ->
        OnAnvilCombine { left, right, output, baseCost, player ->
            var currentCost = baseCost
            for (listener in listeners) {
                val next = listener.onCombine(left, right, output, currentCost, player)
                if (next >= 0) currentCost = next
            }
            currentCost
        }
    }

    @JvmField
    val ON_VILLAGER_TRADE_GENERATE: Event<OnVillagerTradeGenerate> = EventFactory.createArrayBacked(OnVillagerTradeGenerate::class.java) { listeners ->
        OnVillagerTradeGenerate { villager, offer ->
            for (listener in listeners) {
                listener.onTradeGenerate(villager, offer)
            }
        }
    }
}
