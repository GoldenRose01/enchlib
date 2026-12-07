package goldenrose01.enchlib.mixin;

import goldenrose01.enchlib.config.EnchLibOverhaulConfig;
import goldenrose01.enchlib.menu.ProgressiveEnchantmentMenu;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.EnchantingTableBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(EnchantingTableBlock.class)
public abstract class EnchantingTableBlockMixin {
    @Inject(method = "getMenuProvider", at = @At("HEAD"), cancellable = true)
    private void enchlib$replaceEnchantingMenu(BlockState state, Level level, BlockPos pos, CallbackInfoReturnable<MenuProvider> cir) {
        if (!EnchLibOverhaulConfig.get().getTableRework().getEnabled()) {
            return;
        }
        cir.setReturnValue(new SimpleMenuProvider(
            (id, inv, player) -> new ProgressiveEnchantmentMenu(id, inv, ContainerLevelAccess.create(level, pos)),
            Component.translatable("container.enchlib.progressive_enchanting")
        ));
    }
}
