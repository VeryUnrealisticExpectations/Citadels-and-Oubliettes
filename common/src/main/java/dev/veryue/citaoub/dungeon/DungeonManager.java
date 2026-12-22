package dev.veryue.citaoub.dungeon;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.logging.LogUtils;
import dev.veryue.citaoub.tomb.TombPiece;
import dev.veryue.citaoub.tomb.TombStructure;
import dev.veryue.citaoub.worldgen.CastleTypes;
import java.io.IOException;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.Executor;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerConfigurationPacketListenerImpl;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.levelgen.FlatLevelSource;
import net.minecraft.world.level.levelgen.flat.FlatLevelGeneratorSettings;
import net.minecraft.world.level.storage.LevelStorageSource;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;

public class DungeonManager {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final int IDLE_TIMEOUT_TICKS = 5 * 60 * 20; // 5 minutes
    private final MinecraftServer server;
    private final Executor executor;
    private final LevelStorageSource.LevelStorageAccess storage;
    private final Map<ResourceKey<Level>, ServerLevel> levels;
    private final List<DungeonLevel> active = new ArrayList<>();
    private final Map<UUID, PortalTravel> transitions = new HashMap<>();
    private final Set<ResourceKey<Level>> failedCloses = new HashSet<>();
    private long resetInterval;
    private int nextToken;
    private Predicate<ServerLevel> restoring = level -> false;
    private final DungeonData data;
    private Consumer<ServerLevel> loaded = level -> {};
    private Consumer<ServerLevel> unloading = level -> {};

    public DungeonManager(MinecraftServer server, Executor executor, LevelStorageSource.LevelStorageAccess storage,
                          Map<ResourceKey<Level>, ServerLevel> levels) {
        this.server = server;
        this.executor = executor;
        this.storage = storage;
        this.levels = levels;
        data = server.getDataStorage().computeIfAbsent(DungeonData.TYPE);
    }

    public static DungeonManager get(MinecraftServer server) {
        return ((DungeonHost) server).cit_a_oub$dungeons();
    }

    public void start(Path configDirectory, Consumer<ServerLevel> loaded, Consumer<ServerLevel> unloading) {
        resetInterval = 24_000L * DungeonConfig.resetDays(configDirectory);
        data.migrate(server.overworld().getOverworldClockTime());
        if (data.isDirty()) server.getDataStorage().scheduleSave();
        this.loaded = loaded;
        this.unloading = unloading;
    }

    public void snapshotRestoration(Predicate<ServerLevel> restoring) {
        this.restoring = restoring;
    }

    public void changedLevel(ServerPlayer player, ResourceKey<Level> from) {
        if (player.level().dimension().equals(from)) return;
        // A recall or teleport mod can bring a visitor directly into an already open tomb.
        if (player.level() instanceof DungeonLevel dungeon && dungeon.origin() != null) {
            data.remember(player.getUUID(), dungeon.origin());
        } else if (levels.get(from) instanceof DungeonLevel) {
            data.forget(player.getUUID());
        }
    }

    public static void registerCommands(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("dungeon").then(DungeonDebug.command()).then(Commands.literal("leave").executes(context -> {
            var source = context.getSource();
            if (get(source.getServer()).leave(source.getPlayerOrException())) return 1;
            source.sendFailure(Component.literal("You have no active dungeon to leave."));
            return 0;
        })));
    }

    public void tick(CommonEvents events) {
        for (int index = active.size() - 1; index >= 0; index--) {
            var level = active.get(index);
            var visitors = level.players();
            for (int i = visitors.size() - 1; i >= 0; i--) {
                var player = visitors.get(i);
                if (!level.inside(player.blockPosition()) && player.isAlive()) recover(player, level);
            }
            if (visitors.isEmpty()) {
                if (level.advanceIdleTime() >= IDLE_TIMEOUT_TICKS || level.failedGeneration() != null) {
                    try {
                        if (level.drain()) close(level);
                    } catch (IOException | RuntimeException failure) {
                        LOGGER.error("Could not close dungeon {}", level.dimension(), failure);
                    }
                }
            } else level.resume();
        }
        if (transitions.isEmpty()) return;
        var pending = transitions.entrySet().iterator();
        while (pending.hasNext()) {
            var entry = pending.next();
            var player = server.getPlayerList().getPlayer(entry.getKey());
            var travel = entry.getValue();
            if (player == null || player.hasDisconnected() || player.getId() != travel.playerId) {
                pending.remove();
                continue;
            }
            if (!travel.finished()) {
                boolean valid = eligible(player) && player.level().dimension().equals(travel.source);
                if (valid && travel.waiting()) continue;
                try {
                    if (valid && travel.canTravel(player)) {
                        if (travel.tomb == null) {
                            if (!leave(player)) unavailable(player);
                        } else if (!processEntry(player, travel, events)) {
                            if (!travel.timedOut()) continue;
                            unavailable(player);
                        }
                    }
                } catch (IOException | RuntimeException failure) {
                    LOGGER.error("Dungeon travel failed at {} in {}", travel.pos, travel.source, failure);
                    unavailable(player);
                }
                travel.finish(player);
            }
            // A failed attempt stays latched only while the player is in the doorway.
            if (!travel.inside(player)) pending.remove();
        }
    }

    private void recover(ServerPlayer player, DungeonLevel level) {
        var travel = transitions.remove(player.getUUID());
        if (travel != null && !travel.finished()) travel.finish(player);
        player.stopRiding();
        var landing = level.recoveryPosition();
        if (landing == null || !teleport(player, level, landing, level.entranceYaw(), 22)) leave(player);
    }

    private boolean eligible(ServerPlayer player) {
        return player.isAlive() && !player.isChangingDimension() && !player.isRemoved()
                && !player.isSpectator() && !player.isPassenger() && !player.isVehicle();
    }

    private void unavailable(ServerPlayer player) {
        player.sendSystemMessage(Component.literal("Dungeon portal unavailable. Step out of the portal to retry."));
    }

    public void touchPortal(ServerPlayer player, BlockPos pos, BlockState state) {
        var uuid = player.getUUID();
        if (transitions.containsKey(uuid) || !eligible(player)) return;
        PortalTravel travel;
        if (player.level() == server.overworld()) {
            travel = entryTravel(player, pos, state);
            if (travel == null) return;
        } else {
            var back = data.entrance(uuid);
            if (back == null || !player.level().dimension().equals(key(back.dungeon()))) return;
            var dungeon = DungeonEntrance.get(player.level());
            if (dungeon == null || !(dungeon.atExit(pos) || dungeon.atReturn(pos))) return;
            travel = new PortalTravel(++nextToken, player, pos, new AABB(pos), player.getDirection(), null, null);
        }
        transitions.put(uuid, travel);
        PortalFade.send(player, travel.token, true);
    }

    public void portalReady(ServerPlayer player, int token) {
        var travel = transitions.get(player.getUUID());
        if (travel != null && travel.playerId == player.getId()) travel.acknowledge(token);
    }

    // False keeps the fade pending for one more tick while an empty level drains.
    private boolean processEntry(ServerPlayer player, PortalTravel travel, CommonEvents events) throws IOException {
        var tomb = travel.tomb;
        var previous = data.instance(tomb);
        long now = server.overworld().getOverworldClockTime();
        var id = previous == null ? UUID.randomUUID() : previous.id();
        var dimension = key(id);
        if (failedCloses.contains(dimension)) throw new IOException("Dungeon close failed " + dimension);
        var existing = (DungeonLevel) levels.get(dimension);
        if (existing != null && (existing.failedGeneration() != null || existing.draining())) return false;
        boolean reset = previous != null && previous.due(now, resetInterval)
                && (existing == null || existing.players().isEmpty() && !reconnecting(previous));
        var origin = new DungeonReturn(id, travel.center, travel.facing);
        if (origin.landing(server.overworld()) == null) {
            unavailable(player);
            return true;
        }
        if (reset && existing != null) {
            if (!existing.drain()) return false;
            close(existing);
        }

        var type = previous == null ? DungeonEntryType.FIRST_GENERATION
                : reset ? DungeonEntryType.REGENERATION : DungeonEntryType.REPEATED_JOIN;
        var entry = new DungeonEntry(player, type, tomb, dimension, DungeonEntrance.SPAWN);
        events.enterDungeon(entry);
        var instance = previous == null || reset ? new DungeonInstance(id, server.overworld().getOverworldClockTime()) : previous;
        origin = new DungeonReturn(id, origin.position(), origin.rotation(), instance.generatedAt());
        DungeonReset replacement = null;
        if (existing == null || reset) {
            replacement = new DungeonReset(storage.getDimensionPath(dimension), previous);
            replacement.recover();
            if (reset) replacement.begin();
        }
        DungeonLevel level;
        DungeonEntrance room;
        try {
            level = open(dimension);
            room = level.prepare(origin, travel.layout);
            if (room == null) {
                if (reset || previous == null) throw new IOException("Obstructed new dungeon " + tomb);
                unavailable(player);
                return true;
            }
            if (reset) replacement.commit(server, level, data, tomb, instance);
            else if (previous == null) data.register(tomb, instance);
        } catch (IOException | RuntimeException failure) {
            if (reset) data.register(tomb, previous);
            if ((reset || previous == null) && levels.get(dimension) instanceof DungeonLevel failed) {
                failed.failGeneration(replacement);
            }
            throw failure;
        }
        if (!teleport(player, level, entry.spawnPosition(), room.yaw(), 22) || player.level() != level) {
            unavailable(player);
            return true;
        }
        if (data.entrance(player.getUUID()) == null) data.remember(player.getUUID(), origin);
        level.resume();
        server.getDataStorage().scheduleSave();
        return true;
    }

    // PrepareSpawnTask holds a level before the visitor appears in level.players().
    private boolean reconnecting(DungeonInstance instance) {
        var connections = server.getConnection().getConnections();
        synchronized (connections) {
            for (var connection : connections) {
                if (connection.getPacketListener() instanceof ServerConfigurationPacketListenerImpl listener) {
                    var back = data.entrance(listener.getOwner().id());
                    if (back != null && back.dungeon().equals(instance.id())
                            && back.generatedAt() == instance.generatedAt()) return true;
                }
            }
        }
        return false;
    }

    private @Nullable PortalTravel entryTravel(ServerPlayer player, BlockPos pos, BlockState state) {
        var chunk = ChunkPos.containing(pos);
        for (var start : server.overworld().structureManager().startsForStructure(chunk, s -> s instanceof TombStructure)) {
            for (var piece : start.getPieces()) {
                if (!(piece instanceof TombPiece tomb)) continue;
                var doorway = tomb.portalAt(pos, state);
                if (doorway == null) continue;
                var structure = (TombStructure) start.getStructure();
                var id = structure.kind().getSerializedName() + "/" + start.getChunkPos().pack();
                return new PortalTravel(++nextToken, player, pos, doorway, tomb.outward(), id, structure.dungeon());
            }
        }
        return null;
    }

    private ResourceKey<Level> key(UUID id) {
        return ResourceKey.create(Registries.DIMENSION, CastleTypes.id("dungeon/" + id));
    }

    private DungeonLevel open(ResourceKey<Level> dimension) {
        var existing = levels.get(dimension);
        if (existing != null) return (DungeonLevel) existing;

        var overworld = server.overworld();
        var biome = server.registryAccess().getOrThrow(Biomes.THE_VOID);
        var settings = new FlatLevelGeneratorSettings(Optional.of(HolderSet.direct()), biome, List.of());
        settings.updateLayers();
        var stem = new LevelStem(overworld.dimensionTypeRegistration(), new FlatLevelSource(settings));
        var level = new DungeonLevel(server, executor, storage, dimension, stem, restoring);
        level.getWorldBorder().setAbsoluteMaxSize(server.getAbsoluteMaxWorldSize());
        server.getPlayerList().addWorldborderListener(level);
        levels.put(dimension, level);
        active.add(level);
        loaded.accept(level);
        return level;
    }

    private void close(DungeonLevel level) throws IOException {
        active.remove(level);
        try {
            // ServerLevel.close flushes chunks, saved data and entities after the unload event.
            unloading.accept(level);
            levels.remove(level.dimension());
            level.close();
        } catch (IOException | RuntimeException failure) {
            failedCloses.add(level.dimension());
            throw failure;
        }
        var failed = level.failedGeneration();
        if (failed != null) failed.rollback();
    }

    public void joined(ServerPlayer player) {
        if (!(player.level() instanceof DungeonLevel)) data.forget(player.getUUID());
    }

    public boolean leave(ServerPlayer player) {
        var back = data.entrance(player.getUUID());
        if (back == null || !player.level().dimension().equals(key(back.dungeon()))) return false;
        var world = server.overworld();
        var pos = back.landing(world);
        if (pos == null) {
            pos = Vec3.atBottomCenterOf(player.adjustSpawnLocation(world, world.getRespawnData().pos()));
        }
        if (!teleport(player, world, pos, back.rotation().x, back.rotation().y) || player.level() != world) return false;
        data.forget(player.getUUID());
        return true;
    }

    private boolean teleport(ServerPlayer player, ServerLevel target, Vec3 pos, float yaw, float pitch) {
        target.getChunkAt(BlockPos.containing(pos));
        if (!player.teleportTo(target, pos.x, pos.y, pos.z, Set.of(), yaw, pitch, true)) return false;
        player.setDeltaMovement(Vec3.ZERO);
        player.resetFallDistance();
        return true;
    }

    // PrepareSpawnTask reads the level and coordinates before the player exists.
    public CompoundTag login(UUID player, CompoundTag original) {
        var back = data.entrance(player);
        if (back == null) return original;
        var dimension = key(back.dungeon());
        var savedDimension = original.getStringOr("Dimension", "");
        if (!dimension.identifier().toString().equals(savedDimension)) {
            data.forget(player);
            return original;
        }
        if (!failedCloses.contains(dimension) && levels.get(dimension) instanceof DungeonLevel level
                && level.idleTime() < IDLE_TIMEOUT_TICKS && level.ready() && level.origin() != null && level.origin().generatedAt() == back.generatedAt()) {
            level.resume();
            var pos = original.read("Pos", Vec3.CODEC).orElse(null);
            if (pos != null && level.inside(BlockPos.containing(pos))) return original;
            var landing = level.recoveryPosition();
            if (landing != null) {
                var safe = original.copy();
                safe.store("Pos", Vec3.CODEC, landing);
                safe.store("Motion", Vec3.CODEC, Vec3.ZERO);
                safe.putDouble("fall_distance", 0);
                safe.remove("RootVehicle");
                return safe;
            }
        }
        var tag = original.copy();
        tag.store("Dimension", Level.RESOURCE_KEY_CODEC, Level.OVERWORLD);
        var landing = back.landing(server.overworld());
        if (landing == null) tag.remove("Pos");
        else tag.store("Pos", Vec3.CODEC, landing);
        tag.store("Rotation", Vec2.CODEC, back.rotation());
        tag.store("Motion", Vec3.CODEC, Vec3.ZERO);
        tag.putDouble("fall_distance", 0);
        tag.remove("RootVehicle");
        return tag;
    }
}
