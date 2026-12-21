package dev.veryue.citaoub.mixin.protection;

import dev.veryue.citaoub.dungeon.DungeonLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Suppresses void damage in dungeons so the server can safely return fallen players to the entrance. */
@Mixin(LivingEntity.class)
public abstract class DungeonVoidMixin {
    @Inject(method = "onBelowWorld", at = @At("HEAD"), cancellable = true)
    private void cit_a_oub$preventVoidDamage(CallbackInfo callback) {
        if ((Object) this instanceof ServerPlayer player && player.level() instanceof DungeonLevel) callback.cancel();
    }
}
