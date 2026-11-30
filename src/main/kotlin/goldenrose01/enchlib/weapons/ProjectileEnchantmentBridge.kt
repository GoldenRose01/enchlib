package goldenrose01.enchlib.weapons

import net.fabricmc.fabric.api.event.Event
import net.fabricmc.fabric.api.event.EventFactory
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.projectile.Projectile
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.enchantment.EnchantmentHelper
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Bridge per propagare gli incantamenti dell'arma (arco, balestra, tridente) al proiettile
 * ed esporre eventi di impatto puliti alle mod dipendenti.
 */
object ProjectileEnchantmentBridge {
    private val projectileEnchants = ConcurrentHashMap<UUID, Map<String, Int>>()

    fun interface OnProjectileHitEntity {
        fun onHit(projectile: Projectile, target: Entity, enchants: Map<String, Int>)
    }

    @JvmField
    val ON_HIT_ENTITY: Event<OnProjectileHitEntity> = EventFactory.createArrayBacked(OnProjectileHitEntity::class.java) { listeners ->
        OnProjectileHitEntity { projectile, target, enchants ->
            for (listener in listeners) {
                listener.onHit(projectile, target, enchants)
            }
        }
    }

    fun attachFromWeapon(projectile: Projectile, weapon: ItemStack) {
        val map = EnchantmentHelper.getEnchantmentsForCrafting(weapon).entrySet()
            .associate { (holder, lvl) -> holder.registeredName to lvl }
        if (map.isNotEmpty()) {
            projectileEnchants[projectile.uuid] = map
        }
    }

    fun getEnchantments(projectile: Projectile): Map<String, Int> =
        projectileEnchants[projectile.uuid] ?: emptyMap()

    fun notifyHitEntity(projectile: Projectile, target: Entity) {
        val enchants = projectileEnchants[projectile.uuid] ?: return
        ON_HIT_ENTITY.invoker().onHit(projectile, target, enchants)
    }

    fun clear(projectileId: UUID) {
        projectileEnchants.remove(projectileId)
    }
}
