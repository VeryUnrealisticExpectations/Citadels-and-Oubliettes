package dev.veryue.citaoub.discovery;

import dev.veryue.citaoub.tomb.TombKind;
import dev.veryue.citaoub.tomb.TombPiece;
import dev.veryue.citaoub.tomb.TombStructure;
import dev.veryue.citaoub.worldgen.ModulePiece;
import dev.veryue.citaoub.worldgen.registry.CastleStructure;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundClearTitlesPacket;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import org.jspecify.annotations.Nullable;

public enum StructureDiscovery {
    CASTLE(0, "castle"),
    CITADEL(1, "citadel"),
    CRYPT(2, "crypt"),
    CAIRN(3, "cairn");

    private static final double RANGE = 100.0;
    private final int id;
    private final String name;

    StructureDiscovery(int id, String name) {
        this.id = id;
        this.name = name;
    }

    public int id() {
        return id;
    }

    public static void tick(MinecraftServer server) {
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            check(player);
        }
    }

    public static void check(ServerPlayer player) {
        if (!player.isAlive() || player.isChangingDimension() || player.getCamera() != player
                || !player.connection.isAcceptingMessages() || !player.connection.hasClientLoaded()) return;

        var start = find(player);
        if (start == null) return;
        var kind = kindOf(start);
        if (!DiscoveryHistory.markIfNew(player, kind, start.getChunkPos())) return;

        player.connection.send(new ClientboundClearTitlesPacket(true));
        player.connection.send(new ClientboundSetSubtitleTextPacket(Component.literal("a " + kind.name).withStyle(ChatFormatting.GOLD)));
        player.connection.send(new ClientboundSetTitleTextPacket(Component.literal("You have discovered")));
    }

    private static StructureDiscovery kindOf(StructureStart start) {
        if (start.getStructure() instanceof CastleStructure castle) {
            return castle.rules().hasKeep() ? CITADEL : CASTLE;
        }
        var tomb = (TombStructure) start.getStructure();
        return tomb.kind() == TombKind.CRYPT ? CRYPT : CAIRN;
    }

    public static @Nullable StructureStart find(ServerPlayer player) {
        var chunks = player.level().getChunkSource();
        var eye = player.getEyePosition();
        // Vanilla clipping excludes the far endpoint, so check the exact distance after clipping.
        var end = eye.add(player.getLookAngle().normalize().scale(RANGE + 1.0e-6)); // prevent missing block
        var ray = new ClipContext(eye, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player);
        var hit = BlockGetter.traverseBlocks(eye, end, ray,
                (context, pos) -> clip(chunks, context, pos), ignored -> null);
        if (hit == null || hit.getType() == HitResult.Type.MISS || eye.distanceToSqr(hit.getLocation()) > RANGE * RANGE)
            return null;

        var pos = hit.getBlockPos();
        var chunk = ChunkPos.containing(pos);
        if (!chunks.chunkMap.isChunkTracked(player, chunk.x(), chunk.z())) return null;
        var starts = player.level().structureManager().startsForStructure(chunk,
                structure -> structure instanceof CastleStructure || structure instanceof TombStructure);
        for (var start : starts) {
            for (var piece : start.getPieces()) {
                if (piece instanceof ModulePiece && piece.getBoundingBox().isInside(pos)) return start;
                if (piece instanceof TombPiece tomb && tomb.buildingBounds().isInside(pos)) return start;
            }
        }
        return null;
    }

    private static @Nullable BlockHitResult clip(ServerChunkCache chunks, ClipContext ray, BlockPos pos) {
        var chunk = chunks.getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
        if (chunk == null) return BlockHitResult.miss(ray.getFrom(), Direction.UP, pos);
        var state = chunk.getBlockState(pos);
        if (state.isAir()) return null;
        return ray.getBlockShape(state, chunk, pos).clip(ray.getFrom(), ray.getTo(), pos);
    }
}
