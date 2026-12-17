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
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.levelgen.FlatLevelSource;
import net.minecraft.world.level.levelgen.flat.FlatLevelGeneratorSettings;
import net.minecraft.world.level.storage.DerivedLevelData;
import net.minecraft.world.level.storage.LevelStorageSource;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;

public class DungeonManager {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final int IDLE_TIMEOUT_TICKS = 5 * 60 * 20; // 5 minutes
    private static final int FLOOR = 64;
    private static final Vec3 SPAWN = new Vec3(0.5, FLOOR + 1, 0.5);
    private final MinecraftServer server;
    private final Executor executor;
    private final LevelStorageSource.LevelStorageAccess storage;
    private final Map<ResourceKey<Level>, ServerLevel> levels;
    private final Map<ResourceKey<Level>, Integer> idleTicks = new HashMap<>();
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
            int ticks = level.players().isEmpty() ? Math.min(entry.getValue() + 1, IDLE_TIMEOUT_TICKS) : 0;
            entry.setValue(ticks);
            if (ticks == IDLE_TIMEOUT_TICKS && close(level)) iterator.remove();
        }
        for (var player : server.getPlayerList().getPlayers()) {
            if (!player.isAlive() || player.isChangingDimension() || player.isRemoved()) continue;
            if (idleTicks.containsKey(player.level().dimension())) {
                if (player.getY() < FLOOR - 2) leave(player);
            } else if (player.level() == server.overworld() && !player.isSpectator() && !player.isPassenger()) {
                checkEntry(player, events);
            }
        }
    }

    private void checkEntry(ServerPlayer player, CommonEvents events) {
        var chunk = ChunkPos.containing(player.blockPosition());
        var loadedChunk = player.level().getChunkSource().getChunkNow(chunk.x(), chunk.z());
        if (loadedChunk == null) return;
        var entrance = data.entrance(player.getUUID());
        var tomb = loadedChunk.getAllReferences().isEmpty() ? null : tombAt(player, chunk);
        if (tomb == null) {
            if (entrance != null) data.forget(player.getUUID());
            return;
        }
        var savedId = data.dungeon(tomb);
        // Returning puts the player inside this same box. Rearm only after they step outside.
        if (entrance != null && entrance.dungeon().equals(savedId)) return;
        boolean firstGeneration = savedId == null;
        var id = firstGeneration ? UUID.randomUUID() : savedId;
        var dimension = key(id);
        var type = firstGeneration ? DungeonEntryType.FIRST_GENERATION : DungeonEntryType.REPEATED_JOIN;
        var entry = new DungeonEntry(player, type, tomb, dimension, SPAWN);
        var origin = new DungeonReturn(id, player);
        events.enterDungeon(entry);
        var level = open(dimension);
        if (firstGeneration) {
            data.register(tomb, id);
        }
        boolean entered = teleport(player, level, SPAWN, 0, 0);
        if (entered) {
            data.remember(player.getUUID(), origin);
            idleTicks.put(level.dimension(), 0);
        }
        if (firstGeneration || entered) server.getDataStorage().scheduleSave();
    }

    private @Nullable String tombAt(ServerPlayer player, ChunkPos chunk) {
        var level = player.level();
        var pos = player.blockPosition();
        for (var start : level.structureManager().startsForStructure(chunk, s -> s instanceof TombStructure)) {
            for (var piece : start.getPieces()) {
                if (piece instanceof TombPiece tomb && tomb.buildingBounds().isInside(pos)) {
                    return ((TombStructure) start.getStructure()).kind().getSerializedName() + "/" + start.getChunkPos().pack();
                }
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
        generatePlatform(level);
        return level;
    }

    private static void generatePlatform(ServerLevel level) {
        var pos = new BlockPos.MutableBlockPos();
        for (int x = -16; x <= 16; x++) {
            for (int z = -16; z <= 16; z++) {
                level.setBlock(pos.set(x, FLOOR, z), Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
            }
        }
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
        return teleport(player, server.overworld(), back.position(), back.rotation().x, back.rotation().y);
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
        if (!dimension.identifier().toString().equals(original.getStringOr("Dimension", ""))) return original;
        var idle = idleTicks.get(dimension);
        if (idle != null && idle < IDLE_TIMEOUT_TICKS) {
            idleTicks.put(dimension, 0);
            return original;
        }
        var tag = original.copy();
        tag.store("Dimension", Level.RESOURCE_KEY_CODEC, Level.OVERWORLD);
        tag.store("Pos", Vec3.CODEC, back.position());
        tag.store("Rotation", Vec2.CODEC, back.rotation());
        tag.store("Motion", Vec3.CODEC, Vec3.ZERO);
        tag.putDouble("fall_distance", 0);
        tag.remove("RootVehicle");
        return tag;
    }
}
