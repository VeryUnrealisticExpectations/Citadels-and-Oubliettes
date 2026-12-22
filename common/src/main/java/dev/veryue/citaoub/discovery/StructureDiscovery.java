package dev.veryue.citaoub.discovery;

import com.mojang.logging.LogUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundClearTitlesPacket;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.phys.HitResult;
import org.jspecify.annotations.Nullable;

public class StructureDiscovery {
    private static final double RANGE = 100.0;

    public void validate(MinecraftServer server) {
        var access = server.registryAccess();
        var pools = access.lookupOrThrow(DiscoveryNamePool.REGISTRY);
        for (var entry : access.lookupOrThrow(Registries.STRUCTURE).entrySet()) {
            var id = entry.getKey().identifier();
            if (entry.getValue() instanceof Discoverable && pools.getValue(id) == null) {
                LogUtils.getLogger().warn("Missing discovery_names pool for {}, using {}", id, DiscoveryNamePool.fallback(id));
            }
        }
    }

    public void tick(MinecraftServer server) {
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            check(player);
        }
    }

    public void check(ServerPlayer player) {
        if (!player.isAlive() || player.isChangingDimension() || player.getCamera() != player
                || !player.connection.isAcceptingMessages() || !player.connection.hasClientLoaded()) return;

        var start = find(player);
        if (start == null) return;
        var structure = (Discoverable) start.getStructure();
        var level = player.level();
        var id = level.registryAccess().lookupOrThrow(Registries.STRUCTURE).getKey(start.getStructure());
        if (id == null) return;
        var history = level.getDataStorage().computeIfAbsent(DiscoveryHistory.TYPE);
        if (!history.markIfNew(player.getUUID(), id, start)) return;

        var pos = start.getChunkPos();
        var holder = structure.nameHolder(start);
        String name;
        if (holder == null) {
            LogUtils.getLogger().warn("No name holder in {} at {}", id, pos);
            name = DiscoveryNamePool.fallback(id);
        } else {
            name = holder.discoveryName();
            if (name == null) {
                // Pre-upgrade starts may live in a different chunk from the piece under the crosshair.
                name = DiscoveryNamePool.generate(level.registryAccess(), id, level.getSeed(), pos);
                holder.assignDiscoveryName(name);
                level.getChunk(pos.x(), pos.z(), ChunkStatus.STRUCTURE_STARTS).markUnsaved();
            }
        }
        player.connection.send(new ClientboundClearTitlesPacket(true));
        player.connection.send(new ClientboundSetSubtitleTextPacket(Component.literal(name).withStyle(ChatFormatting.GOLD)));
        player.connection.send(new ClientboundSetTitleTextPacket(Component.literal("You have discovered")));
    }

    public @Nullable StructureStart find(ServerPlayer player) {
        var eye = player.getEyePosition();
        // Vanilla clipping excludes the far endpoint, so check the exact distance after clipping.
        var end = eye.add(player.getLookAngle().normalize().scale(RANGE + 1.0e-6));
        var hit = new DiscoveryRay(player, eye, end).trace();
        if (hit == null || hit.getType() == HitResult.Type.MISS || eye.distanceToSqr(hit.getLocation()) > RANGE * RANGE)
            return null;

        var pos = hit.getBlockPos();
        var chunk = ChunkPos.containing(pos);
        if (!player.level().getChunkSource().chunkMap.isChunkTracked(player, chunk.x(), chunk.z())) return null;
        var starts = player.level().structureManager().startsForStructure(chunk,
                structure -> structure instanceof Discoverable);
        for (var start : starts) {
            if (!start.getBoundingBox().isInside(pos)) continue;
            var discoverable = (Discoverable) start.getStructure();
            var pieces = start.getPieces();
            for (int i = 0; i < pieces.size(); i++) {
                if (discoverable.isDiscoveryHit(pieces.get(i), pos)) return start;
            }
        }
        return null;
    }
}
