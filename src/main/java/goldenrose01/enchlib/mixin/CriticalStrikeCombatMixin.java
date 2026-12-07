package goldenrose01.enchlib.mixin;

import goldenrose01.enchlib.config.EnchLibOverhaulConfig;
import goldenrose01.enchlib.crit.CriticalStrikeModule;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(LivingEntity.class)
public abstract class CriticalStrikeCombatMixin {
    @ModifyVariable(method = "hurtServer", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private float enchlib$applyCriticalStrike(float amount, ServerLevel level, DamageSource source) {
        if (!EnchLibOverhaulConfig.get().getCriticalStrike().getEnabled()) {
            return amount;
        }
        if (source.getEntity() instanceof LivingEntity attacker && attacker != (Object) this) {
            boolean isRanged = source.getDirectEntity() instanceof Projectile;
            return CriticalStrikeModule.rollAndApplyCrit(attacker, (LivingEntity) (Object) this, amount, isRanged);
        }
        return amount;
    }
}
