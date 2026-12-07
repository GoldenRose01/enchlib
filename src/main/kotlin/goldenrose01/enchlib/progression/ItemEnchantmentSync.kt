package goldenrose01.enchlib.progression

import goldenrose01.enchlib.config.EnchLibOverhaulConfig
import net.minecraft.core.component.DataComponents
import net.minecraft.core.registries.Registries
import net.minecraft.nbt.CompoundTag
import net.minecraft.resources.Identifier
import net.minecraft.server.MinecraftServer
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.entity.EquipmentSlot
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.component.CustomData
import net.minecraft.world.item.enchantment.EnchantmentHelper
import net.minecraft.world.item.enchantment.ItemEnchantments

object ItemEnchantmentSync {
    const val SOURCE_ENCHANTS_TAG = "enchlib_source_enchants"

    fun tickServer(server: MinecraftServer) {
        if (!EnchLibOverhaulConfig.get().progressiveEnchanting.enabled) return
        if (server.tickCount % 10 != 0) return

        for (player in server.playerList.players) {
            syncPlayerEquipment(player)
        }
    }

    fun syncPlayerEquipment(player: ServerPlayer) {
        for (slot in EquipmentSlot.entries) {
            val stack = player.getItemBySlot(slot)
            if (!stack.isEmpty) {
                syncStack(player, stack)
            }
        }
    }

    fun syncStack(player: ServerPlayer, stack: ItemStack) {
        val current = EnchantmentHelper.getEnchantmentsForCrafting(stack)
        val customTag = stack.get(DataComponents.CUSTOM_DATA)?.copyTag() ?: CompoundTag()
        val sourceTag = customTag.getCompound(SOURCE_ENCHANTS_TAG).orElseGet { CompoundTag() }

        var sourceChanged = false
        for (entry in current.entrySet()) {
            val id = entry.key.unwrapKey().orElse(null)?.identifier()?.toString() ?: continue
            val storedLevel = entry.intValue
            val existingSource = sourceTag.getInt(id).orElse(0)
            if (storedLevel > existingSource) {
                sourceTag.putInt(id, storedLevel)
                sourceChanged = true
            }
        }

        if (sourceTag.isEmpty) return

        if (sourceChanged) {
            customTag.put(SOURCE_ENCHANTS_TAG, sourceTag)
            stack.set(DataComponents.CUSTOM_DATA, CustomData.of(customTag))
        }

        val registry = player.level().registryAccess().lookupOrThrow(Registries.ENCHANTMENT)
        val mutable = ItemEnchantments.Mutable(current)
        var changed = false

        for (id in sourceTag.keySet()) {
            val sourceLevel = sourceTag.getInt(id).orElse(0)
            if (sourceLevel <= 0) continue
            val ident = Identifier.tryParse(id) ?: continue
            val holder = registry.listElements().filter { it.key().identifier() == ident }.findFirst().orElse(null) ?: continue

            val effective = PlayerEnchantmentProgression.resolveEffectiveLevel(player, id, sourceLevel)
            val currentLevel = mutable.getLevel(holder)
            if (currentLevel != effective) {
                mutable.set(holder, effective)
                changed = true
            }
        }

        if (changed) {
            EnchantmentHelper.setEnchantments(stack, mutable.toImmutable())
        }
    }

    fun awardUsageXpForStack(player: ServerPlayer, stack: ItemStack, baseAmount: Int, onThreshold: ((ServerPlayer, String, Int) -> Unit)? = null) {
        if (stack.isEmpty || baseAmount <= 0) return
        val enchants = EnchantmentHelper.getEnchantmentsForCrafting(stack)
        for (entry in enchants.entrySet()) {
            val id = entry.key.unwrapKey().orElse(null)?.identifier()?.toString() ?: continue
            PlayerEnchantmentProgression.addUsageXp(player, id, baseAmount, onThreshold)
        }
    }
}
