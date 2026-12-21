package dev.veryue.citaoub.mixin.protection;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.veryue.citaoub.dungeon.DungeonLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayerGameMode;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/** Limits mining to recorded visitor placements so players can remove shared builds without damaging the dungeon. */
@Mixin(ServerPlayerGameMode.class)
public abstract class DungeonMiningMixin {
    @Shadow protected ServerLevel level;
    @Shadow @Final protected ServerPlayer player;

    @WrapMethod(method = "destroyBlock")
    private boolean cit_a_oub$mine(BlockPos pos, Operation<Boolean> original) {
        if (!(level instanceof DungeonLevel dungeon)) return original.call(pos);
        if (!dungeon.isVisitor(player) || !dungeon.beginBreak(pos)) return false;
        try {
            return original.call(pos);
        } finally {
            dungeon.endBreak();
        }
    }
}
