package dev.veryue.citaoub.mixin.protection;

import dev.veryue.citaoub.dungeon.DungeonLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.PositionMoveRotation;
import net.minecraft.world.level.portal.TeleportTransition;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Checks teleport destinations against the dungeon shell so shortcuts cannot strand players outside it. */
@Mixin(ServerPlayer.class)
public abstract class DungeonTravelMixin {
    @Inject(method = "teleport(Lnet/minecraft/world/level/portal/TeleportTransition;)Lnet/minecraft/server/level/ServerPlayer;",
            at = @At("HEAD"), cancellable = true)
    private void cit_a_oub$checkArrival(TeleportTransition move, CallbackInfoReturnable<ServerPlayer> callback) {
        if (!(move.newLevel() instanceof DungeonLevel level)) return;
        var target = move.position();
        if (!move.relatives().isEmpty()) {
            var current = PositionMoveRotation.of((ServerPlayer) (Object) this);
            target = PositionMoveRotation.calculateAbsolute(current, PositionMoveRotation.of(move), move.relatives()).position();
        }
        if (!level.inside(BlockPos.containing(target))) callback.setReturnValue(null);
    }
}
