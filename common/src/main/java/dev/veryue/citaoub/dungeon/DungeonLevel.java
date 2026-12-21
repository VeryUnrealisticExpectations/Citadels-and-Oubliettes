package dev.veryue.citaoub.dungeon;

import dev.veryue.citaoub.worldgen.CastleTypes;
import java.util.List;
import java.util.concurrent.Executor;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.block.*;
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
    private DungeonEntrance entrance;
    private DungeonReturn origin;
    private final Predicate<ServerLevel> restoring;
    private DungeonShell shell;
    private int idle;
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

    public @Nullable DungeonEntrance prepare(DungeonReturn origin) {
        var room = DungeonEntrance.prepare(this);
        if (room != null) {
            shell = room.shell();
            entrance = room;
            this.origin = origin;
        }
        return room;
    }

    public boolean install(DungeonShell target, BooleanSupplier action) {
        if (installing != null || entrance != null) return false;
        installing = target;
        try {
            return action.getAsBoolean();
        } finally {
            installing = null;
        }
    }

    public boolean ready() {
        return shell != null;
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
        return ++idle;
    }

    public void resume() {
        idle = 0;
    }

    public float entranceYaw() {
        return entrance.yaw();
    }

    public DungeonDebug debugSnapshot(DungeonDebugMode mode) {
        return shell.snapshot(dimension(), mode);
    }

    public boolean inside(BlockPos pos) {
        return shell != null && shell.contains(pos.getX(), pos.getY(), pos.getZ());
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
        if (installing != null) return installing.contains(pos.getX(), pos.getY(), pos.getZ());
        if (restoring.test(this)) return true;
        if (after.isAir()) return removable(pos, before);
        if (pos.equals(placement) && after == requested) return before.isAir()
                || (before.is(after.getBlock()) && matches(pos, before.getBlock()));
        if (!after.is(before.getBlock()) || after.getFluidState() != before.getFluidState()) return false;
        var block = after.getBlock();
        if (block instanceof ButtonBlock || block instanceof LeverBlock || block instanceof BasePressurePlateBlock
                || block instanceof DoorBlock || block instanceof TrapDoorBlock || block instanceof FenceGateBlock) return true;
        return matches(pos, block) && (block instanceof StairBlock || block instanceof FenceBlock
                || block instanceof WallBlock || block instanceof IronBarsBlock || block instanceof RedStoneWireBlock);
    }

    public void changed(BlockPos pos, BlockState before, BlockState after) {
        if (entrance != null && !before.is(after.getBlock())) entrance.record(pos, after);
    }
}
