package goldenrose01.enchlib.mixin;

import goldenrose01.enchlib.Enchlib;
import goldenrose01.enchlib.client.SkillTreeBackgroundRenderer;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.puffish.skillsmod.client.config.ClientBackgroundConfig;
import net.puffish.skillsmod.client.data.ClientCategoryData;
import net.puffish.skillsmod.client.gui.SkillsScreen;
import net.puffish.skillsmod.util.Bounds2i;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Optional;

@Pseudo
@Mixin(value = SkillsScreen.class, remap = false)
public abstract class PuffishSkillsScreenMixin extends Screen {
    @Shadow
    private Optional<Identifier> optActiveCategoryId;

    @Shadow
    private Optional<ClientCategoryData> optActiveCategoryData;

    @Shadow
    private Bounds2i bounds;

    protected PuffishSkillsScreenMixin(Component title) {
        super(title);
    }

    @Inject(method = "drawBackground", at = @At("HEAD"), cancellable = true)
    private void enchlib$drawDynamicZoneBackground(
            GuiGraphicsExtractor gui,
            ClientBackgroundConfig background,
            CallbackInfo ci
    ) {
        if (optActiveCategoryId == null || optActiveCategoryId.isEmpty() || bounds == null) return;
        Identifier catId = optActiveCategoryId.get();
        if (!Enchlib.MOD_ID.equals(catId.getNamespace())) return;

        ClientCategoryData data = optActiveCategoryData != null ? optActiveCategoryData.orElse(null) : null;
        SkillTreeBackgroundRenderer.INSTANCE.render(gui, catId.getPath(), bounds, data, this.width, this.height);
        ci.cancel();
    }
}
