package goldenrose01.enchlib.utils

import net.minecraft.ChatFormatting
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.MutableComponent

/**
 * Helper per formattare i tooltip degli incantamenti in base a rarità e livello massimo.
 */
object TooltipFormatter {

    fun colorForRarity(rarityId: String): ChatFormatting = when (rarityId.lowercase()) {
        "common" -> ChatFormatting.GRAY
        "uncommon" -> ChatFormatting.GREEN
        "rare" -> ChatFormatting.AQUA
        "very_rare" -> ChatFormatting.LIGHT_PURPLE
        "epic" -> ChatFormatting.GOLD
        "legendary" -> ChatFormatting.RED
        else -> ChatFormatting.GRAY
    }

    fun formatEnchantmentLine(name: Component, level: Int, maxLevel: Int, rarityId: String): MutableComponent {
        val color = colorForRarity(rarityId)
        val suffix = if (maxLevel > 0) " ($level/$maxLevel)" else " ($level)"
        return Component.empty()
            .append(name.copy().withStyle(color))
            .append(Component.literal(suffix).withStyle(ChatFormatting.DARK_GRAY))
    }
}
