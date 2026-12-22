package dev.veryue.citaoub.dungeon;

import dev.veryue.citaoub.worldgen.CastleTypes;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.TicketStorage;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.storage.DerivedLevelData;
import net.minecraft.world.level.storage.LevelStorageSource;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import org.jspecify.annotations.Nullable;

public class DungeonLevel extends ServerLevel {
    private static final TagKey<Block> ALLOWED = TagKey.create(Registries.BLOCK, CastleTypes.id("allowed_blocks"));
    private static final TagKey<Block> DISALLOWED = TagKey.create(Registries.BLOCK, CastleTypes.id("disallowed_blocks"));
    // Tagged blocks can update on both sides of a connection without making dungeon blocks removable.
    private static final TagKey<Block> ALLOWED_BLOCK_UPDATES =
            TagKey.create(Registries.BLOCK, CastleTypes.id("dungeon/allowed_block_updates"));
    private DungeonEntrance entrance;
    private DungeonReturn origin;
    private final Predicate<ServerLevel> restoring;
    private int idle;
    private DungeonReset failed;
    private boolean draining;
    private CompletableFuture<Void> pendingWrites;
    private DungeonShell installing;
    private BlockPos placement;
    private BlockState requested;
    private BlockPos breaking;
    private BlockState broken;

    public DungeonLevel(MinecraftServer server, Executor executor, LevelStorageSource.LevelStorageAccess storage,
                        ResourceKey<Level> key, LevelStem stem, Predicate<ServerLevel> restoring) {
        super(server, executor, storage, new DerivedLevelData(server.getWorldData(), server.getWorldData().overworldData()),
                key, stem, false, BiomeManager.obfuscateSeed(server.overworld().getSeed()), List.of(), false);
        this.restoring = restoring;
    }

    public @Nullable DungeonReturn origin() {
        return origin;
    }

    public @Nullable DungeonEntrance prepare(DungeonReturn origin, Identifier layout) {
        var room = DungeonEntrance.prepare(this, layout);
        if (room != null) {
            entrance = room;
            this.origin = origin;
        }
        return room;
    }

    public void install(DungeonShell target, Runnable action) {
        if (installing != null || entrance != null) throw new IllegalStateException("Dungeon already installing or active");
        installing = target;
        try {
            action.run();
        } finally {
            installing = null;
        }
    }

    public void failGeneration(DungeonReset reset) {
        failed = reset;
    }

    public @Nullable DungeonReset failedGeneration() {
        return failed;
    }

    public boolean draining() {
        return draining || pendingWrites != null && !pendingWrites.isDone();
    }

    public boolean drain() {
        draining = true;
        var chunks = getChunkSource();
        if (pendingWrites != null) {
            if (!pendingWrites.isDone()) return false;
            var completed = pendingWrites;
            pendingWrites = null;
            completed.join();
            if (!chunks.chunkMap.hasWork()) return players().isEmpty();
        }
        chunks.deactivateTicketsOnClosing();
        chunks.tick(() -> true, false);
        // Region writes can outlive the last ticket by seconds on synchronous storage.
        if (!chunks.chunkMap.hasWork()) {
            var saved = getDataStorage();
            saved.computeIfAbsent(TicketStorage.TYPE).setDirty();
            pendingWrites = CompletableFuture.allOf(chunks.chunkMap.synchronize(false), saved.scheduleSave());
        }
        return false;
    }

    public boolean ready() {
        return failed == null && entrance != null;
    }

    public @Nullable Vec3 recoveryPosition() {
        if (DungeonEntrance.clearLanding(this, DungeonEntrance.LANDING)) return DungeonEntrance.SPAWN;
        var backup = DungeonEntrance.LANDING.south();
        return DungeonEntrance.clearLanding(this, backup) ? Vec3.atBottomCenterOf(backup) : null;
    }

    public int idleTime() {
        return idle;
    }

    public int advanceIdleTime() {
        draining = false;
        return ++idle;
    }

    public void resume() {
        pendingWrites = null;
        draining = false;
        idle = 0;
    }

    public float entranceYaw() {
        return entrance.yaw();
    }

    public DungeonDebug debugSnapshot(DungeonDebugMode mode) {
        return entrance.snapshot(dimension(), mode);
    }

    public boolean inside(BlockPos pos) {
        return entrance != null && entrance.contains(pos);
    }

    public static boolean placeable(BlockState state) {
        if (state.hasBlockEntity() || !state.getFluidState().isEmpty() || state.getBlock() instanceof DungeonPortalBlock) return false;
        return state.is(ALLOWED) || (!state.is(DISALLOWED) && !(state.getBlock() instanceof FallingBlock));
    }

    private boolean buildSpace(BlockPos pos) {
        return inside(pos) && !DungeonEntrance.RESERVED.isInside(pos);
    }

    public boolean beginPlacement(BlockPos pos, BlockState state, @Nullable Entity player) {
        if (!(player instanceof ServerPlayer visitor) || !isVisitor(visitor)
                || placement != null || !placeable(state) || !buildSpace(pos)) return false;
        var old = getBlockState(pos);
        if (!old.isAir() && (!old.is(state.getBlock()) || !matches(pos, old.getBlock()))) return false;
        if (state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)) {
            var above = pos.above();
            if (state.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) != DoubleBlockHalf.LOWER
                    || !buildSpace(above) || !isEmptyBlock(above)
                    || !isUnobstructed(state.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER), above,
                    CollisionContext.empty())) return false;
        }
        placement = pos.immutable();
        requested = state;
        return true;
    }

    private boolean matches(BlockPos pos, Block block) {
        return entrance != null && entrance.matches(pos, block);
    }

    public boolean beginUpper(BlockPos lower, BlockState state) {
        if (placement != null || !state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)
                || state.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) != DoubleBlockHalf.LOWER
                || !matches(lower, state.getBlock())) return false;
        var above = lower.above();
        if (!buildSpace(above) || !isEmptyBlock(above)) return false;
        placement = above;
        requested = state.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER);
        return true;
    }

    public void endPlacement() {
        placement = null;
        requested = null;
    }

    public boolean isVisitor(ServerPlayer visitor) {
        return visitor.level() == this && !visitor.isSpectator()
                && getServer().getPlayerList().getPlayer(visitor.getUUID()) == visitor;
    }

    public boolean beginBreak(BlockPos pos) {
        if (breaking != null) return false;
        var state = getBlockState(pos);
        if (!matches(pos, state.getBlock())) return false;
        broken = state;
        breaking = pos.immutable();
        return true;
    }

    public void endBreak() {
        breaking = null;
        broken = null;
    }

    private boolean removable(BlockPos pos, BlockState state) {
        if (breaking == null || !matches(pos, state.getBlock())) return false;
        if (pos.equals(breaking) || !state.canSurvive(this, pos)) return true;
        return state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF) && pos.getX() == breaking.getX()
                && pos.getZ() == breaking.getZ() && broken.is(state.getBlock())
                && state.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) != broken.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF)
                && pos.getY() - breaking.getY() == (state.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.UPPER ? 1 : -1);
    }

    @Override
    public boolean destroyBlock(BlockPos pos, boolean drops, @Nullable Entity breaker, int limit) {
        return breaking != null && removable(pos, getBlockState(pos)) && super.destroyBlock(pos, drops, breaker, limit);
    }

    public boolean canWrite(BlockPos pos, BlockState before, BlockState after) {
        if (!getServer().isSameThread()) return false;
        if (installing != null) return installing.contains(pos);
        if (restoring.test(this)) return true;
        if (after.isAir()) return removable(pos, before);
        if (pos.equals(placement) && after == requested) return before.isAir()
                || (before.is(after.getBlock()) && matches(pos, before.getBlock()));
        if (!after.is(before.getBlock()) || after.getFluidState() != before.getFluidState()) return false;
        if (!before.is(ALLOWED_BLOCK_UPDATES)) return false;
        // Tagged containers may open and close without changing their facing or other properties.
        return !before.hasBlockEntity() || (before.hasProperty(BlockStateProperties.OPEN)
                && before.setValue(BlockStateProperties.OPEN, after.getValue(BlockStateProperties.OPEN)) == after);
    }

    public void changed(BlockPos pos, BlockState before, BlockState after) {
        if (entrance != null && !before.is(after.getBlock())) entrance.record(pos, after);
    }
}
