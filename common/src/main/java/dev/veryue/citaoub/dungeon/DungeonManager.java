package dev.veryue.citaoub.dungeon;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.logging.LogUtils;
import dev.veryue.citaoub.tomb.TombPiece;
import dev.veryue.citaoub.tomb.TombStructure;
import dev.veryue.citaoub.worldgen.CastleTypes;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.Executor;
import java.util.function.Consumer;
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
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.levelgen.FlatLevelSource;
import net.minecraft.world.level.levelgen.flat.FlatLevelGeneratorSettings;
import net.minecraft.world.level.storage.DerivedLevelData;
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
    private final Map<ResourceKey<Level>, Integer> idleTicks = new HashMap<>();
    private final Map<UUID, PortalTravel> transitions = new HashMap<>();
    private int nextToken;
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

    public void levelEvents(Consumer<ServerLevel> loaded, Consumer<ServerLevel> unloading) {
        this.loaded = loaded;
        this.unloading = unloading;
    }

    public static void registerCommands(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("dungeon").then(Commands.literal("leave").executes(context -> {
            var source = context.getSource();
            if (get(source.getServer()).leave(source.getPlayerOrException())) return 1;
            source.sendFailure(Component.literal("You have no active dungeon to leave."));
            return 0;
        })));
    }

    public void tick(CommonEvents events) {
        Iterator<Map.Entry<ResourceKey<Level>, Integer>> iterator = idleTicks.entrySet().iterator();
        while (iterator.hasNext()) {
            var entry = iterator.next();
            var level = levels.get(entry.getKey());
            if (!level.players().isEmpty()) recoverVisitors(level);
            int ticks = level.players().isEmpty() ? Math.min(entry.getValue() + 1, IDLE_TIMEOUT_TICKS) : 0;
            entry.setValue(ticks);
            if (ticks == IDLE_TIMEOUT_TICKS && close(level)) iterator.remove();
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
                        boolean moved = travel.tomb == null ? leave(player)
                                : enter(player, travel, events);
                        if (!moved) unavailable(player);
                    }
                } catch (RuntimeException failure) {
                    LOGGER.error("Dungeon travel failed at {} in {}", travel.pos, travel.source, failure);
                    unavailable(player);
                } finally {
                    travel.finish(player);
                }
            }
            // A failed attempt stays latched only while the player is in the doorway.
            if (!travel.inside(player)) pending.remove();
        }
    }

    private void recoverVisitors(ServerLevel level) {
        var dungeon = DungeonEntrance.get(level);
        if (dungeon == null) return;
        for (var player : List.copyOf(level.players())) {
            if (!eligible(player) || dungeon.contains(player.blockPosition())) continue;
            var travel = transitions.remove(player.getUUID());
            if (travel != null && !travel.finished()) travel.finish(player);
            if (!returnToLanding(player, dungeon)) leave(player);
        }
    }

    private boolean returnToLanding(ServerPlayer player, DungeonEntrance dungeon) {
        return DungeonEntrance.clearLanding(player.level())
                && teleport(player, player.level(), DungeonEntrance.SPAWN, dungeon.yaw(), 22);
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

    private boolean enter(ServerPlayer player, PortalTravel travel, CommonEvents events) {
        var tomb = travel.tomb;
        var savedId = data.dungeon(tomb);
        boolean firstGeneration = savedId == null;
        var id = firstGeneration ? UUID.randomUUID() : savedId;
        var dimension = key(id);
        var type = firstGeneration ? DungeonEntryType.FIRST_GENERATION : DungeonEntryType.REPEATED_JOIN;
        var entry = new DungeonEntry(player, type, tomb, dimension, DungeonEntrance.SPAWN);
        var origin = new DungeonReturn(id, travel.center, travel.facing);
        if (origin.landing(server.overworld()) == null) return false;
        events.enterDungeon(entry);
        var level = open(dimension);
        if (firstGeneration) data.register(tomb, id);
        var room = DungeonEntrance.prepare(level, travel.layout);
        if (room == null || !teleport(player, level, entry.spawnPosition(), room.yaw(), 22)) return false;
        data.remember(player.getUUID(), origin);
        idleTicks.put(level.dimension(), 0);
        server.getDataStorage().scheduleSave();
        return true;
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

    private ServerLevel open(ResourceKey<Level> dimension) {
        var existing = levels.get(dimension);
        if (existing != null) return existing;

        var overworld = server.overworld();
        var biome = server.registryAccess().getOrThrow(Biomes.THE_VOID);
        var settings = new FlatLevelGeneratorSettings(Optional.of(HolderSet.direct()), biome, List.of());
        settings.updateLayers();
        var stem = new LevelStem(overworld.dimensionTypeRegistration(), new FlatLevelSource(settings));
        var world = server.getWorldData();
        var level = new ServerLevel(server, executor, storage, new DerivedLevelData(world, world.overworldData()),
                dimension, stem, false, BiomeManager.obfuscateSeed(overworld.getSeed()), List.of(), false);
        level.getWorldBorder().setAbsoluteMaxSize(server.getAbsoluteMaxWorldSize());
        server.getPlayerList().addWorldborderListener(level);
        levels.put(dimension, level);
        idleTicks.put(dimension, 0);
        loaded.accept(level);
        return level;
    }

    private boolean close(ServerLevel level) {
        var chunks = level.getChunkSource();
        chunks.deactivateTicketsOnClosing();
        chunks.tick(() -> true, false);
        if (chunks.chunkMap.hasWork()) return false;
        level.save(null, true, false);
        unloading.accept(level);
        levels.remove(level.dimension());
        try {
            level.close();
        } catch (IOException ex) {
            LOGGER.error("Could not close dungeon {}", level.dimension(), ex);
        }
        return true;
    }

    public boolean leave(ServerPlayer player) {
        var back = data.entrance(player.getUUID());
        if (back == null || !player.level().dimension().equals(key(back.dungeon()))) return false;
        var world = server.overworld();
        var pos = back.landing(world);
        if (pos == null) {
            pos = Vec3.atBottomCenterOf(player.adjustSpawnLocation(world, world.getRespawnData().pos()));
        }
        if (!teleport(player, world, pos, back.rotation().x, back.rotation().y)) return false;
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
            if (Level.OVERWORLD.identifier().toString().equals(savedDimension)) data.forget(player);
            return original;
        }
        var idle = idleTicks.get(dimension);
        if (idle != null && idle < IDLE_TIMEOUT_TICKS && DungeonEntrance.generated(levels.get(dimension))) {
            idleTicks.put(dimension, 0);
            return original;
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
