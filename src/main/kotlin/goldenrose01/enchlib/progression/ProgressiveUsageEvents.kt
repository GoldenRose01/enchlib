package goldenrose01.enchlib.progression

import goldenrose01.enchlib.compat.PuffishSkillsCompat
import goldenrose01.enchlib.config.EnchLibOverhaulConfig
import goldenrose01.enchlib.skills.EnchantmentAdvancementGenerator
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents
import net.fabricmc.fabric.api.event.player.AttackEntityCallback
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.server.level.ServerPlayer
import net.minecraft.tags.DamageTypeTags
import net.minecraft.tags.EntityTypeTags
import net.minecraft.tags.ItemTags
import net.minecraft.world.InteractionResult
import net.minecraft.world.entity.EquipmentSlot
import net.minecraft.world.entity.projectile.Projectile
import net.minecraft.world.item.Items
import kotlin.math.roundToInt

object ProgressiveUsageEvents {
    fun register() {
        AttackEntityCallback.EVENT.register { player, _, _, _, _ ->
            if (player is ServerPlayer) {
                val xp = EnchLibOverhaulConfig.get().progressiveEnchanting.xpPerAttack
                val mainHand = player.mainHandItem
                ItemEnchantmentSync.awardUsageXpForStack(player, mainHand, xp) { p, _, _ ->
                    onThresholdReached(p, xp)
                }
                PlayerEnchantmentProgression.incrementObjective(player, "tool_uses", 1)
                PlayerEnchantmentProgression.incrementObjective(player, "melee_hits", 1)
                EnchantmentAdvancementGenerator.checkObjectiveThresholds(player)
            }
            InteractionResult.PASS
        }

        ServerLivingEntityEvents.AFTER_DEATH.register { victim, damageSource ->
            val killer = damageSource.entity
            if (killer is ServerPlayer) {
                val xp = EnchLibOverhaulConfig.get().progressiveEnchanting.xpPerKill
                val mainHand = killer.mainHandItem
                ItemEnchantmentSync.awardUsageXpForStack(killer, mainHand, xp) { p, _, _ ->
                    onThresholdReached(p, xp)
                }
                PlayerEnchantmentProgression.incrementObjective(killer, "total_mob_kills", 1)
                if (mainHand.isEmpty) {
                    PlayerEnchantmentProgression.incrementObjective(killer, "unarmed_kills", 1)
                }
                val victimHolder = BuiltInRegistries.ENTITY_TYPE.wrapAsHolder(victim.type)
                if (victimHolder.`is`(EntityTypeTags.UNDEAD)) {
                    PlayerEnchantmentProgression.incrementObjective(killer, "undead_kills", 1)
                }
                if (mainHand.`is`(ItemTags.SWORDS)) {
                    PlayerEnchantmentProgression.incrementObjective(killer, "sword_kills", 1)
                } else if (mainHand.`is`(ItemTags.AXES)) {
                    PlayerEnchantmentProgression.incrementObjective(killer, "axe_kills", 1)
                    if (victimHolder.`is`(EntityTypeTags.UNDEAD)) {
                        PlayerEnchantmentProgression.incrementObjective(killer, "undead_axe_kills", 1)
                    } else if (victimHolder.`is`(EntityTypeTags.ARTHROPOD)) {
                        PlayerEnchantmentProgression.incrementObjective(killer, "arthropod_axe_kills", 1)
                    }
                }
                if (damageSource.directEntity is Projectile) {
                    PlayerEnchantmentProgression.incrementObjective(killer, "bow_kills", 1)
                    if (killer.experienceLevel >= 30) {
                        PlayerEnchantmentProgression.incrementObjective(killer, "bow_kill_at_lv30", 1)
                    }
                }
                if (victim.isOnFire || damageSource.`is`(DamageTypeTags.IS_FIRE)) {
                    PlayerEnchantmentProgression.incrementObjective(killer, "fire_kills", 1)
                }
                EnchantmentAdvancementGenerator.checkObjectiveThresholds(killer)
            }
        }

        PlayerBlockBreakEvents.AFTER.register { _, player, _, state, _ ->
            if (player is ServerPlayer) {
                val xp = EnchLibOverhaulConfig.get().progressiveEnchanting.xpPerBlockBreak
                ItemEnchantmentSync.awardUsageXpForStack(player, player.mainHandItem, xp) { p, _, _ ->
                    onThresholdReached(p, xp)
                }
                PlayerEnchantmentProgression.incrementObjective(player, "tool_uses", 1)
                PlayerEnchantmentProgression.incrementObjective(player, "blocks_mined", 1)
                val blockPath = BuiltInRegistries.BLOCK.getKey(state.block).path
                if (blockPath.endsWith("_ore") || blockPath == "ancient_debris") {
                    PlayerEnchantmentProgression.incrementObjective(player, "ore_mined", 1)
                    val category = blockPath.removePrefix("deepslate_").removePrefix("nether_").removeSuffix("_ore")
                    PlayerEnchantmentProgression.recordOreCategoryMined(player, category)
                } else {
                    PlayerEnchantmentProgression.incrementObjective(player, "stone_mined", 1)
                }
                EnchantmentAdvancementGenerator.checkObjectiveThresholds(player)
            }
        }

        ServerLivingEntityEvents.AFTER_DAMAGE.register { entity, damageSource, baseDamage, damageTaken, _ ->
            val attacker = damageSource.entity
            if (attacker is ServerPlayer && attacker != entity) {
                val dmgInt = damageTaken.roundToInt().coerceAtLeast(1)
                if (damageSource.directEntity is Projectile) {
                    PlayerEnchantmentProgression.incrementObjective(attacker, "bow_shots", 1)
                    PlayerEnchantmentProgression.incrementObjective(attacker, "ranged_hits", 1)
                    if (entity.isOnFire) {
                        PlayerEnchantmentProgression.incrementObjective(attacker, "flame_hits", 1)
                    }
                } else if (attacker.mainHandItem.`is`(ItemTags.SWORDS)) {
                    PlayerEnchantmentProgression.incrementObjective(attacker, "sword_damage", dmgInt)
                }
                EnchantmentAdvancementGenerator.checkObjectiveThresholds(attacker)
            }

            if (entity is ServerPlayer) {
                val xp = EnchLibOverhaulConfig.get().progressiveEnchanting.xpPerDamageTaken
                EquipmentSlot.entries.filter { it.type == EquipmentSlot.Type.HUMANOID_ARMOR }.forEach { slot ->
                    ItemEnchantmentSync.awardUsageXpForStack(entity, entity.getItemBySlot(slot), xp) { p, _, _ ->
                        onThresholdReached(p, xp)
                    }
                }
                val dmgInt = baseDamage.roundToInt().coerceAtLeast(1)
                PlayerEnchantmentProgression.incrementObjective(entity, "armor_damage_taken", dmgInt)
                PlayerEnchantmentProgression.incrementObjective(entity, "armor_hits_taken", 1)
                if (damageSource.`is`(DamageTypeTags.IS_FALL) && baseDamage >= 4.0f) {
                    PlayerEnchantmentProgression.incrementObjective(entity, "fall_survived", 1)
                }
                EnchantmentAdvancementGenerator.checkObjectiveThresholds(entity)
            }
        }

        ServerTickEvents.END_SERVER_TICK.register { server ->
            if (server.tickCount % 20 != 0) return@register
            for (player in server.playerList.players) {
                PlayerEnchantmentProgression.updateMaxXpLevel(player)
                for (i in 0 until player.inventory.containerSize) {
                    val stack = player.inventory.getItem(i)
                    if (stack.isEmpty) continue
                    if (stack.`is`(ItemTags.PICKAXES)) PlayerEnchantmentProgression.recordCraftedItem(player, "pickaxe")
                    if (stack.`is`(Items.BOW)) PlayerEnchantmentProgression.recordCraftedItem(player, "bow")
                    if (stack.`is`(Items.CROSSBOW)) PlayerEnchantmentProgression.recordCraftedItem(player, "crossbow")
                    if (stack.`is`(ItemTags.SWORDS)) PlayerEnchantmentProgression.recordCraftedItem(player, "sword")
                    if (stack.`is`(ItemTags.AXES)) PlayerEnchantmentProgression.recordCraftedItem(player, "axe")
                    if (stack.isDamageableItem && stack.maxDamage > 1 && stack.damageValue >= stack.maxDamage - 1) {
                        val itemId = BuiltInRegistries.ITEM.getKey(stack.item).toString()
                        PlayerEnchantmentProgression.recordToolAtOneDurability(player, "$itemId#$i")
                    }
                }
            }
        }
    }

    private fun onThresholdReached(player: ServerPlayer, xpAmount: Int) {
        PlayerEnchantmentProgression.incrementObjective(player, "usage_xp_total", xpAmount.coerceAtLeast(10))
        PuffishSkillsCompat.awardUsageExperience(player, 15)
        EnchantmentAdvancementGenerator.checkObjectiveThresholds(player)
    }
}
