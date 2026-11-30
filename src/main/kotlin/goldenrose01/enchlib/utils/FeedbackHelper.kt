package goldenrose01.enchlib.utils

import net.minecraft.core.BlockPos
import net.minecraft.core.particles.ParticleOptions
import net.minecraft.core.particles.ParticleTypes
import net.minecraft.server.level.ServerLevel
import net.minecraft.sounds.SoundEvent
import net.minecraft.sounds.SoundEvents
import net.minecraft.sounds.SoundSource

/**
 * Helper per riprodurre feedback visivi (particelle) e sonori standardizzati.
 */
object FeedbackHelper {

    fun playEnchantActivation(
        level: ServerLevel,
        pos: BlockPos,
        particle: ParticleOptions = ParticleTypes.ENCHANT,
        sound: SoundEvent = SoundEvents.ENCHANTMENT_TABLE_USE,
        count: Int = 12
    ) {
        val x = pos.x + 0.5
        val y = pos.y + 0.5
        val z = pos.z + 0.5
        level.sendParticles(particle, x, y, z, count, 0.35, 0.35, 0.35, 0.05)
        level.playSound(null, pos, sound, SoundSource.PLAYERS, 0.7f, 1.0f)
    }
}
