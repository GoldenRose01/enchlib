package goldenrose01.enchlib.progression

import goldenrose01.enchlib.compat.PuffishSkillsCompat
import goldenrose01.enchlib.config.EnchLibOverhaulConfig
import goldenrose01.enchlib.skills.EnchantmentAdvancementGenerator
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents
import net.fabricmc.fabric.api.event.player.AttackEntityCallback
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.InteractionResult
import net.minecraft.world.entity.EquipmentSlot

object ProgressiveUsageEvents {
    fun register() {
        AttackEntityCallback.EVENT.register { player, _, _, _, _ ->
            if (player is ServerPlayer) {
                val xp = EnchLibOverhaulConfig.get().progressiveEnchanting.xpPerAttack
                ItemEnchantmentSync.awardUsageXpForStack(player, player.mainHandItem, xp) { p, _, _ ->
                    onThresholdReached(p)
                }
            }
            InteractionResult.PASS
        }

        ServerLivingEntityEvents.AFTER_DEATH.register { _, damageSource ->
            val killer = damageSource.entity
            if (killer is ServerPlayer) {
                val xp = EnchLibOverhaulConfig.get().progressiveEnchanting.xpPerKill
                ItemEnchantmentSync.awardUsageXpForStack(killer, killer.mainHandItem, xp) { p, _, _ ->
                    onThresholdReached(p)
                }
            }
        }

        PlayerBlockBreakEvents.AFTER.register { _, player, _, _, _ ->
            if (player is ServerPlayer) {
                val xp = EnchLibOverhaulConfig.get().progressiveEnchanting.xpPerBlockBreak
                ItemEnchantmentSync.awardUsageXpForStack(player, player.mainHandItem, xp) { p, _, _ ->
                    onThresholdReached(p)
                }
            }
        }

        ServerLivingEntityEvents.AFTER_DAMAGE.register { entity, _, _, _, _ ->
            if (entity is ServerPlayer) {
                val xp = EnchLibOverhaulConfig.get().progressiveEnchanting.xpPerDamageTaken
                EquipmentSlot.entries.filter { it.type == EquipmentSlot.Type.HUMANOID_ARMOR }.forEach { slot ->
                    ItemEnchantmentSync.awardUsageXpForStack(entity, entity.getItemBySlot(slot), xp) { p, _, _ ->
                        onThresholdReached(p)
                    }
                }
            }
        }
    }

    private fun onThresholdReached(player: ServerPlayer) {
        PuffishSkillsCompat.awardUsageExperience(player, 15)
        EnchantmentAdvancementGenerator.grantObjective(player, "enchlib:enchant_progression/generic_mastery")
    }
}
