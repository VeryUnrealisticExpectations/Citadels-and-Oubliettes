package dev.veryue.citaoub.mixin.protection;

import dev.veryue.citaoub.dungeon.DungeonLevel;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ServerExplosion;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Prevents explosions from damaging dungeon blocks or starting fires while preserving damage and knockback. */
@Mixin(ServerExplosion.class)
public abstract class DungeonExplosionMixin {
    @Shadow @Final private ServerLevel level;

    @Inject(method = "calculateExplodedPositions", at = @At("HEAD"), cancellable = true)
    private void cit_a_oub$skipRays(CallbackInfoReturnable<List<BlockPos>> callback) {
        if (level instanceof DungeonLevel) callback.setReturnValue(new ArrayList<>());
    }

    // Other mods may add targets during the entity damage event.
    @Inject(method = {"interactWithBlocks", "createFire"}, at = @At("HEAD"), cancellable = true)
    private void cit_a_oub$protectBlocks(CallbackInfo callback) {
        if (level instanceof DungeonLevel) callback.cancel();
    }
}
