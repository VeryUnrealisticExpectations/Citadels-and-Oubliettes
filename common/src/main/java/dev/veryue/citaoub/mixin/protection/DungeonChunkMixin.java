package dev.veryue.citaoub.mixin.protection;

import dev.veryue.citaoub.dungeon.DungeonLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Checks writes at the chunk boundary so direct edits by mods cannot bypass dungeon protection. */
@Mixin(LevelChunk.class)
public abstract class DungeonChunkMixin {
    @Shadow @Final private Level level;

    @Redirect(method = "setBlockState", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/chunk/LevelChunkSection;setBlockState(IIILnet/minecraft/world/level/block/state/BlockState;)Lnet/minecraft/world/level/block/state/BlockState;"))
    private BlockState cit_a_oub$write(LevelChunkSection section, int x, int y, int z, BlockState state,
                                        BlockPos pos, BlockState requested, int flags) {
        if (!(level instanceof DungeonLevel dungeon)) return section.setBlockState(x, y, z, state);
        var before = section.getBlockState(x, y, z);
        // LevelChunk treats an identical return value as a no-op, before lighting and neighbor effects.
        if (before == state || !dungeon.canWrite(pos, before, state)) return state;
        var previous = section.setBlockState(x, y, z, state);
        dungeon.changed(pos, previous, state);
        return previous;
    }
}
