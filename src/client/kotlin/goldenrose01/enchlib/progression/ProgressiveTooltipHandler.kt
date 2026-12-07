package goldenrose01.enchlib.progression

import goldenrose01.enchlib.config.EnchLibOverhaulConfig
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback
import net.minecraft.ChatFormatting
import net.minecraft.client.Minecraft
import net.minecraft.core.component.DataComponents
import net.minecraft.core.registries.Registries
import net.minecraft.network.chat.Component
import net.minecraft.resources.Identifier

object ProgressiveTooltipHandler {
    fun register() {
        ItemTooltipCallback.EVENT.register { stack, _, _, lines ->
            val cfg = EnchLibOverhaulConfig.get().progressiveEnchanting
            if (!cfg.enabled || !cfg.grayOutLockedTooltips) return@register
            val client = Minecraft.getInstance()
            val player = client.player ?: return@register
            val level = client.level ?: return@register
            val customTag = stack.get(DataComponents.CUSTOM_DATA)?.copyTag() ?: return@register
            val sourceTag = customTag.getCompound(ItemEnchantmentSync.SOURCE_ENCHANTS_TAG).orElse(null) ?: return@register
            if (sourceTag.isEmpty) return@register

            val registry = level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT)
            for (id in sourceTag.keySet()) {
                val sourceLevel = sourceTag.getInt(id).orElse(0)
                if (sourceLevel <= 0) continue
                val skillLevel = PlayerEnchantmentProgression.getUnlockedLevel(player, id)
                val ident = Identifier.tryParse(id) ?: continue
                val holder = registry.listElements().filter { it.key().identifier() == ident }.findFirst().orElse(null) ?: continue
                val name = holder.value().description().string

                if (skillLevel <= 0) {
                    lines.add(
                        Component.literal("$name $sourceLevel [Bloccato - Skill Tree]")
                            .withStyle(ChatFormatting.DARK_GRAY)
                    )
                } else if (sourceLevel > skillLevel) {
                    lines.add(
                        Component.literal("$name [Cappato a Lv.$skillLevel / $sourceLevel]")
                            .withStyle(ChatFormatting.GRAY)
                    )
                }
            }
        }
    }
}
