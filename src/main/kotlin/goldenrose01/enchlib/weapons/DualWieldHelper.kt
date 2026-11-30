package goldenrose01.enchlib.weapons

import net.minecraft.world.InteractionHand
import net.minecraft.world.entity.player.Player
import net.minecraft.world.item.ItemStack

/**
 * Helper per gestire meccaniche di combattimento Dual Wield (mano secondaria).
 */
object DualWieldHelper {

    fun isDualWielding(player: Player): Boolean {
        val main = player.getItemInHand(InteractionHand.MAIN_HAND)
        val off = player.getItemInHand(InteractionHand.OFF_HAND)
        return !main.isEmpty && !off.isEmpty
    }

    fun getOffhandWeapon(player: Player): ItemStack? {
        val off = player.getItemInHand(InteractionHand.OFF_HAND)
        return if (off.isEmpty) null else off
    }
}
