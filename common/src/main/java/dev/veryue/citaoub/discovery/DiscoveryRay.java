package dev.veryue.citaoub.discovery;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public class DiscoveryRay extends ClipContext {
    private final ServerChunkCache chunks;
    private @Nullable LevelChunk chunk;

    public DiscoveryRay(ServerPlayer player, Vec3 from, Vec3 to) {
        super(from, to, Block.OUTLINE, Fluid.NONE, player);
        chunks = player.level().getChunkSource();
    }

    public @Nullable BlockHitResult trace() {
        return BlockGetter.traverseBlocks(getFrom(), getTo(), this, DiscoveryRay::clip, ignored -> null);
    }

    private @Nullable BlockHitResult clip(BlockPos pos) {
        if (chunk == null || !chunk.getPos().contains(pos)) {
            chunk = chunks.getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
            if (chunk == null) return BlockHitResult.miss(getFrom(), Direction.UP, pos);
        }
        var state = chunk.getBlockState(pos);
        if (state.isAir()) return null;
        return getBlockShape(state, chunk, pos).clip(getFrom(), getTo(), pos);
    }
}
