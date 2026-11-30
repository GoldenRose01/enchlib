package goldenrose01.enchlib.api

import net.fabricmc.fabric.api.event.Event
import net.fabricmc.fabric.api.event.EventFactory
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.entity.player.Player
import net.minecraft.world.item.ItemStack

/**
 * Registro centralizzato di trigger condizionali riutilizzabili da altre mod (es. Eldrich Surge)
 * per evitare mixin duplicati su eventi di combattimento.
 */
object ActivationTriggers {

    fun interface OnCriticalHit {
        fun onCriticalHit(attacker: Player, target: LivingEntity, weapon: ItemStack, damage: Float)
    }

    fun interface OnBlockParry {
        fun onParry(defender: Player, attacker: LivingEntity?, shield: ItemStack, blockedDamage: Float)
    }

    fun interface OnLowHealth {
        fun onLowHealth(entity: LivingEntity, healthRatio: Float)
    }

    fun interface OnKillStreak {
        fun onKillStreak(killer: Player, target: LivingEntity, streakCount: Int)
    }

    @JvmField
    val ON_CRITICAL_HIT: Event<OnCriticalHit> = EventFactory.createArrayBacked(OnCriticalHit::class.java) { listeners ->
        OnCriticalHit { attacker, target, weapon, damage ->
            for (listener in listeners) listener.onCriticalHit(attacker, target, weapon, damage)
        }
    }

    @JvmField
    val ON_BLOCK_PARRY: Event<OnBlockParry> = EventFactory.createArrayBacked(OnBlockParry::class.java) { listeners ->
        OnBlockParry { defender, attacker, shield, blockedDamage ->
            for (listener in listeners) listener.onParry(defender, attacker, shield, blockedDamage)
        }
    }

    @JvmField
    val ON_LOW_HEALTH: Event<OnLowHealth> = EventFactory.createArrayBacked(OnLowHealth::class.java) { listeners ->
        OnLowHealth { entity, healthRatio ->
            for (listener in listeners) listener.onLowHealth(entity, healthRatio)
        }
    }

    @JvmField
    val ON_KILL_STREAK: Event<OnKillStreak> = EventFactory.createArrayBacked(OnKillStreak::class.java) { listeners ->
        OnKillStreak { killer, target, streakCount ->
            for (listener in listeners) listener.onKillStreak(killer, target, streakCount)
        }
    }
}
