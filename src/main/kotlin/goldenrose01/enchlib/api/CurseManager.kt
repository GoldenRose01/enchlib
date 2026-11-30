package goldenrose01.enchlib.api

import net.minecraft.world.entity.player.Player
import net.minecraft.world.item.ItemStack
import java.util.concurrent.ConcurrentHashMap

/**
 * Gestisce maledizioni personalizzate e regole di rimozione condizionale.
 */
object CurseManager {
    data class CurseRule(
        val enchantmentId: String,
        val keepOnDeath: Boolean = false,
        val removableWithGrindstone: Boolean = false
    )

    private val curses = ConcurrentHashMap<String, CurseRule>()

    fun registerCurse(rule: CurseRule) {
        curses[rule.enchantmentId] = rule
    }

    fun isCurse(enchantmentId: String): Boolean = curses.containsKey(enchantmentId)

    fun canRemoveInGrindstone(enchantmentId: String): Boolean =
        curses[enchantmentId]?.removableWithGrindstone ?: false

    fun shouldKeepOnDeath(enchantmentId: String, stack: ItemStack, player: Player): Boolean =
        curses[enchantmentId]?.keepOnDeath ?: false
}
