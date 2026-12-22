package dev.veryue.citaoub.dungeon;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import org.jspecify.annotations.Nullable;

public class PortalTravel {
    public final int token;
    public final int playerId;
    public final ResourceKey<Level> source;
    public final BlockPos pos;
    public final Direction facing;
    public final BlockPos center;
    public final @Nullable String tomb;
    public final @Nullable Identifier layout;
    private final AABB doorway;
    private int ticks;
    private boolean ready;
    private boolean finished;

    public PortalTravel(int token, ServerPlayer player, BlockPos pos, AABB doorway, Direction facing,
                        @Nullable String tomb, @Nullable Identifier layout) {
        this.token = token;
        this.playerId = player.getId();
        this.source = player.level().dimension();
        this.pos = pos.immutable();
        this.facing = facing;
        this.doorway = doorway;
        var middle = doorway.getCenter();
        this.center = BlockPos.containing(middle.x, doorway.minY, middle.z);
        this.tomb = tomb;
        this.layout = layout;
    }

    public void acknowledge(int token) {
        if (token == this.token) ready = true;
    }

    public boolean waiting() {
        ticks++;
        return !timedOut() && (!ready || ticks < PortalFade.TICKS);
    }

    public boolean timedOut() {
        return ticks >= (ready ? 240 : 100);
    }

    public boolean canTravel(ServerPlayer player) {
        if (!ready || ticks < PortalFade.TICKS || !player.level().dimension().equals(source)
                || doorway.distanceToSqr(player.position()) > 16) return false;
        return player.level().getBlockState(pos).getBlock() instanceof DungeonPortalBlock;
    }

    public void finish(ServerPlayer player) {
        finished = true;
        PortalFade.send(player, token, false);
    }

    public boolean finished() {
        return finished;
    }

    public boolean inside(ServerPlayer player) {
        return player.level().dimension().equals(source) && doorway.intersects(player.getBoundingBox());
    }
}
