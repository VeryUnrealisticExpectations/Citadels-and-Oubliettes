package dev.veryue.citaoub.mixin;

import dev.veryue.citaoub.client.PortalFadeOverlay;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.state.GameRenderState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
public abstract class PortalFadeMixin {
    @Shadow @Final private Minecraft minecraft;
    @Shadow @Final private GameRenderState gameRenderState;

    @Inject(method = "extractGui", at = @At("TAIL"))
    private void cit_a_oub$fade(CallbackInfo ci) {
        PortalFadeOverlay.extract(minecraft, gameRenderState.guiRenderState);
    }

    @Inject(method = "render", at = @At("TAIL"))
    private void cit_a_oub$confirmBlack(CallbackInfo ci) {
        PortalFadeOverlay.afterRender();
    }
}
