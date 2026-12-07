package goldenrose01.enchlib.crit

import goldenrose01.enchlib.Enchlib
import goldenrose01.enchlib.config.EnchLibOverhaulConfig
import goldenrose01.enchlib.progression.PlayerEnchantmentProgression
import goldenrose01.enchlib.skills.EnchantmentAdvancementGenerator
import net.minecraft.server.level.ServerPlayer
import net.fabricmc.fabric.api.particle.v1.FabricParticleTypes
import net.minecraft.core.Holder
import net.minecraft.core.Registry
import net.minecraft.core.particles.SimpleParticleType
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.resources.Identifier
import net.minecraft.server.level.ServerLevel
import net.minecraft.sounds.SoundEvent
import net.minecraft.sounds.SoundSource
import net.minecraft.world.effect.MobEffect
import net.minecraft.world.effect.MobEffectCategory
import net.minecraft.world.effect.MobEffectInstance
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.entity.ai.attributes.Attribute
import net.minecraft.world.entity.ai.attributes.AttributeModifier
import net.minecraft.world.entity.ai.attributes.RangedAttribute
import net.minecraft.world.item.Items
import net.minecraft.world.item.alchemy.Potion
import net.minecraft.world.item.alchemy.Potions
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

object CriticalStrikeModule {
    val CHANCE_ID: Identifier = Identifier.fromNamespaceAndPath(Enchlib.MOD_ID, "critical_chance")
    val DAMAGE_ID: Identifier = Identifier.fromNamespaceAndPath(Enchlib.MOD_ID, "critical_damage")
    val SOUND_CRIT_ID: Identifier = Identifier.fromNamespaceAndPath(Enchlib.MOD_ID, "critical_hit")

    @JvmField
    val CHANCE_ATTRIBUTE: Holder<Attribute> = Registry.registerForHolder(
        BuiltInRegistries.ATTRIBUTE,
        CHANCE_ID,
        RangedAttribute("attribute.name.enchlib.critical_chance", 0.05, 0.0, 10.0).setSyncable(true)
    )

    @JvmField
    val DAMAGE_ATTRIBUTE: Holder<Attribute> = Registry.registerForHolder(
        BuiltInRegistries.ATTRIBUTE,
        DAMAGE_ID,
        RangedAttribute("attribute.name.enchlib.critical_damage", 1.5, 0.0, 100.0).setSyncable(true)
    )

    @JvmField
    val CRITICAL_HIT_SOUND: SoundEvent = Registry.register(
        BuiltInRegistries.SOUND_EVENT,
        SOUND_CRIT_ID,
        SoundEvent.createVariableRangeEvent(SOUND_CRIT_ID)
    )

    @JvmField
    val CRIT_SPARKLE: SimpleParticleType = Registry.register(
        BuiltInRegistries.PARTICLE_TYPE,
        Identifier.fromNamespaceAndPath(Enchlib.MOD_ID, "crit_sparkle"),
        FabricParticleTypes.simple()
    )

    @JvmField
    val CRIT_SKULL: SimpleParticleType = Registry.register(
        BuiltInRegistries.PARTICLE_TYPE,
        Identifier.fromNamespaceAndPath(Enchlib.MOD_ID, "crit_skull"),
        FabricParticleTypes.simple()
    )

    @JvmField
    val CRIT_CIRCLE: SimpleParticleType = Registry.register(
        BuiltInRegistries.PARTICLE_TYPE,
        Identifier.fromNamespaceAndPath(Enchlib.MOD_ID, "crit_circle"),
        FabricParticleTypes.simple()
    )

    private class CritMobEffect(category: MobEffectCategory, color: Int) : MobEffect(category, color)

    @JvmField
    val CRITICAL_CHANCE_EFFECT: Holder<MobEffect> = Registry.registerForHolder(
        BuiltInRegistries.MOB_EFFECT,
        Identifier.fromNamespaceAndPath(Enchlib.MOD_ID, "critical_chance"),
        CritMobEffect(MobEffectCategory.BENEFICIAL, 0xFFD93D)
            .addAttributeModifier(
                CHANCE_ATTRIBUTE,
                Identifier.fromNamespaceAndPath(Enchlib.MOD_ID, "effect_critical_chance"),
                0.10,
                AttributeModifier.Operation.ADD_VALUE
            )
    )

    @JvmField
    val CRITICAL_DAMAGE_EFFECT: Holder<MobEffect> = Registry.registerForHolder(
        BuiltInRegistries.MOB_EFFECT,
        Identifier.fromNamespaceAndPath(Enchlib.MOD_ID, "critical_damage"),
        CritMobEffect(MobEffectCategory.BENEFICIAL, 0xFF5533)
            .addAttributeModifier(
                DAMAGE_ATTRIBUTE,
                Identifier.fromNamespaceAndPath(Enchlib.MOD_ID, "effect_critical_damage"),
                0.25,
                AttributeModifier.Operation.ADD_VALUE
            )
    )

    @JvmField
    val CRITICAL_CHANCE_POTION: Holder<Potion> = Registry.registerForHolder(
        BuiltInRegistries.POTION,
        Identifier.fromNamespaceAndPath(Enchlib.MOD_ID, "critical_chance"),
        Potion("critical_chance", MobEffectInstance(CRITICAL_CHANCE_EFFECT, 3600, 0))
    )

    @JvmField
    val CRITICAL_DAMAGE_POTION: Holder<Potion> = Registry.registerForHolder(
        BuiltInRegistries.POTION,
        Identifier.fromNamespaceAndPath(Enchlib.MOD_ID, "critical_damage"),
        Potion("critical_damage", MobEffectInstance(CRITICAL_DAMAGE_EFFECT, 3600, 0))
    )

    private data class CachedStats(val gameTime: Long, val chance: Double, val damageMultiplier: Double)
    private val perTickCache = ConcurrentHashMap<UUID, CachedStats>()

    fun register() {
        // Accessing object fields ensures static registry initialization during ModInitializer
    }

    @JvmStatic
    fun getCritStats(entity: LivingEntity): Pair<Double, Double> {
        val cfg = EnchLibOverhaulConfig.get().criticalStrike
        val gameTime = entity.level().gameTime
        if (cfg.enableCachePerTick) {
            perTickCache[entity.uuid]?.let { cached ->
                if (cached.gameTime == gameTime) return cached.chance to cached.damageMultiplier
            }
        }
        val chance = entity.getAttribute(CHANCE_ATTRIBUTE)?.value ?: cfg.baseCritChance
        val damage = entity.getAttribute(DAMAGE_ATTRIBUTE)?.value ?: cfg.baseCritDamage
        val clampedChance = chance.coerceIn(0.0, 1.0)
        val clampedDamage = damage.coerceAtLeast(1.0)
        if (cfg.enableCachePerTick) {
            perTickCache[entity.uuid] = CachedStats(gameTime, clampedChance, clampedDamage)
        }
        return clampedChance to clampedDamage
    }

    @JvmStatic
    fun rollAndApplyCrit(attacker: LivingEntity, target: Entity, baseDamage: Float, isRanged: Boolean): Float {
        val cfg = EnchLibOverhaulConfig.get().criticalStrike
        if (!cfg.enabled || baseDamage <= 0f) return baseDamage
        val (chance, damageMult) = getCritStats(attacker)
        if (attacker.random.nextDouble() >= chance) return baseDamage

        val level = attacker.level()
        val finalDamage = (baseDamage * damageMult).toFloat()
        if (level is ServerLevel) {
            playCritFx(level, target, isRanged)
            if (attacker is ServerPlayer) {
                PlayerEnchantmentProgression.incrementObjective(attacker, "crit_hits", 1)
                PlayerEnchantmentProgression.incrementObjective(attacker, "crit_damage", finalDamage.toInt().coerceAtLeast(1))
                EnchantmentAdvancementGenerator.checkObjectiveThresholds(attacker)
            }
        }
        return finalDamage
    }

    @JvmStatic
    fun playCritFx(level: ServerLevel, target: Entity, isRanged: Boolean) {
        val cfg = EnchLibOverhaulConfig.get().criticalStrike
        val x = target.x
        val y = target.y + target.bbHeight * 0.55
        val z = target.z

        if (cfg.particlesEnabled) {
            level.sendParticles(CRIT_CIRCLE, x, y, z, 1, 0.0, 0.0, 0.0, 0.0)
            level.sendParticles(CRIT_SKULL, x, y + 0.3, z, 2, 0.15, 0.15, 0.15, 0.02)
            level.sendParticles(CRIT_SPARKLE, x, y, z, 12, 0.35, 0.35, 0.35, 0.15)
        }

        val volume = if (isRanged) cfg.rangedSoundVolume else cfg.meleeSoundVolume
        if (volume > 0f) {
            val pitch = 0.9f + level.random.nextFloat() * 0.25f
            level.playSound(null, x, y, z, CRITICAL_HIT_SOUND, SoundSource.PLAYERS, volume, pitch)
        }
    }

    fun clearPlayer(uuid: UUID) {
        perTickCache.remove(uuid)
    }
}
