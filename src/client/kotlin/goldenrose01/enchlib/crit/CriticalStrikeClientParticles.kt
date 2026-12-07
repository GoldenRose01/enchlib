package goldenrose01.enchlib.crit

import goldenrose01.enchlib.config.EnchLibOverhaulConfig
import net.fabricmc.fabric.api.client.particle.v1.ParticleProviderRegistry
import net.minecraft.client.multiplayer.ClientLevel
import net.minecraft.client.particle.Particle
import net.minecraft.client.particle.ParticleProvider
import net.minecraft.client.particle.SingleQuadParticle
import net.minecraft.client.particle.SpriteSet
import net.minecraft.core.particles.SimpleParticleType
import net.minecraft.util.RandomSource

object CriticalStrikeClientParticles {
    fun register() {
        ParticleProviderRegistry.getInstance().register(CriticalStrikeModule.CRIT_SPARKLE) { sprites ->
            CritParticleProvider(sprites, Variant.SPARKLE)
        }
        ParticleProviderRegistry.getInstance().register(CriticalStrikeModule.CRIT_SKULL) { sprites ->
            CritParticleProvider(sprites, Variant.SKULL)
        }
        ParticleProviderRegistry.getInstance().register(CriticalStrikeModule.CRIT_CIRCLE) { sprites ->
            CritParticleProvider(sprites, Variant.CIRCLE)
        }
    }

    private enum class Variant { SPARKLE, SKULL, CIRCLE }

    private class CritParticleProvider(
        private val sprites: SpriteSet,
        private val variant: Variant
    ) : ParticleProvider<SimpleParticleType> {
        override fun createParticle(
            type: SimpleParticleType,
            level: ClientLevel,
            x: Double,
            y: Double,
            z: Double,
            xd: Double,
            yd: Double,
            zd: Double,
            random: RandomSource
        ): Particle = CritQuadParticle(level, x, y, z, xd, yd, zd, sprites, variant)
    }

    private class CritQuadParticle(
        level: ClientLevel,
        x: Double,
        y: Double,
        z: Double,
        xd: Double,
        yd: Double,
        zd: Double,
        sprites: SpriteSet,
        private val variant: Variant
    ) : SingleQuadParticle(level, x, y, z, xd, yd, zd, sprites.first()) {

        init {
            val cfg = EnchLibOverhaulConfig.get().criticalStrike
            val rgb = when (variant) {
                Variant.SPARKLE -> cfg.sparkleColor
                Variant.CIRCLE -> cfg.circleColor
                Variant.SKULL -> cfg.skullColor
            }
            this.rCol = ((rgb shr 16) and 0xFF) / 255f
            this.gCol = ((rgb shr 8) and 0xFF) / 255f
            this.bCol = (rgb and 0xFF) / 255f

            when (variant) {
                Variant.SPARKLE -> {
                    this.lifetime = 10 + random.nextInt(6)
                    this.quadSize = 0.14f
                    this.gravity = 0.25f
                }
                Variant.SKULL -> {
                    this.lifetime = 18
                    this.quadSize = 0.28f
                    this.xd = 0.0
                    this.yd = 0.06
                    this.zd = 0.0
                    this.gravity = 0.0f
                }
                Variant.CIRCLE -> {
                    this.lifetime = 10
                    this.quadSize = 0.35f
                    this.xd = 0.0
                    this.yd = 0.0
                    this.zd = 0.0
                    this.gravity = 0.0f
                }
            }
            this.setSpriteFromAge(sprites)
        }

        override fun tick() {
            super.tick()
            if (variant == Variant.CIRCLE) {
                this.quadSize += 0.08f
            }
            this.alpha = (1.0f - (age.toFloat() / lifetime.toFloat())).coerceIn(0f, 1f)
        }

        override fun getLayer(): SingleQuadParticle.Layer = SingleQuadParticle.Layer.TRANSLUCENT
    }
}
