package goldenrose01.enchlib.mixin;

import goldenrose01.enchlib.crit.CriticalStrikeModule;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Player.class)
public abstract class CriticalStrikeAttributesMixin {
    @Inject(method = "createAttributes", at = @At("RETURN"))
    private static void enchlib$addCriticalAttributes(CallbackInfoReturnable<AttributeSupplier.Builder> cir) {
        cir.getReturnValue()
            .add(CriticalStrikeModule.CHANCE_ATTRIBUTE)
            .add(CriticalStrikeModule.DAMAGE_ATTRIBUTE);
    }
}
