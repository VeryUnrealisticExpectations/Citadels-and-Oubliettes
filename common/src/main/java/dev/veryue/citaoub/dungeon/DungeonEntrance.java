package dev.veryue.citaoub.dungeon;

import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.veryue.citaoub.dungeon.encounter.EncounterParty;
import dev.veryue.citaoub.dungeon.encounter.ServerDifficultyProvider;
import dev.veryue.citaoub.worldgen.CastleTypes;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.JigsawBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public class DungeonEntrance extends SavedData {
    public static final BlockPos LANDING = new BlockPos(0, 65, 0);
    public static final BoundingBox RESERVED = BoundingBox.fromCorners(LANDING, LANDING.above().south());
    public static final Vec3 SPAWN = Vec3.atBottomCenterOf(LANDING);
    private static final Codec<DungeonEntrance> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.mapPair(DungeonShell.FIELDS, BlockPos.CODEC.fieldOf("arch")).codec()
                    .optionalFieldOf("shell").forGetter(e -> e.legacyShell),
            DungeonShell.CODEC.listOf().optionalFieldOf("shells", List.of()).forGetter(e -> e.shells),
            DungeonBuilds.CODEC.optionalFieldOf("builds").forGetter(e -> Optional.of(e.builds)),
            Direction.CODEC.fieldOf("facing").forGetter(e -> e.facing),
            BoundingBox.CODEC.listOf().optionalFieldOf("rooms", List.of()).forGetter(e -> e.legacyRooms),
            BlockPos.CODEC.listOf().optionalFieldOf("return_portal", List.of()).forGetter(e -> e.returnPortal),
            BlockPos.CODEC.listOf().optionalFieldOf("exit_portal", List.of()).forGetter(e -> e.exitPortal)
    ).apply(i, DungeonEntrance::new));
    public static final SavedDataType<DungeonEntrance> TYPE = new SavedDataType<>(CastleTypes.id("entrance"),
            () -> new DungeonEntrance(Optional.empty(), List.of(), Optional.empty(), Direction.NORTH, List.of(), List.of(), List.of()), CODEC,
            DataFixTypes.SAVED_DATA_COMMAND_STORAGE);

    private final Optional<Pair<DungeonShell, BlockPos>> legacyShell;
    private final List<DungeonShell> shells;
    private final DungeonBuilds builds;
    private final Direction facing;
    private final List<BoundingBox> legacyRooms;
    private final List<BlockPos> returnPortal;
    private final List<BlockPos> exitPortal;

    private DungeonEntrance(Optional<Pair<DungeonShell, BlockPos>> legacyShell, List<DungeonShell> shells, Optional<DungeonBuilds> builds,
                            Direction facing, List<BoundingBox> rooms, List<BlockPos> returnPortal, List<BlockPos> exitPortal) {
        this.legacyShell = legacyShell;
        this.shells = shells;
        this.builds = builds.orElseGet(DungeonBuilds::new);
        this.facing = facing;
        this.legacyRooms = rooms;
        this.returnPortal = returnPortal;
        this.exitPortal = exitPortal;
    }

    public float yaw() {
        return facing.toYRot();
    }

    public boolean contains(BlockPos pos) {
        return cell(pos) >= 0;
    }

    // Persist the order so an entrance-only save keeps its original visitor block indices.
    public int cell(BlockPos pos) {
        int offset = 0;
        for (var shell : shells) {
            int local = shell.cell(pos);
            if (local >= 0) return offset + local;
            offset += shell.cells().length * Long.SIZE;
        }
        return -1;
    }

    public boolean matches(BlockPos pos, Block block) {
        return builds.matches(cell(pos), block);
    }

    public void record(BlockPos pos, BlockState state) {
        int cell = cell(pos);
        if (state.isAir()) builds.remove(cell);
        else builds.add(cell, state.getBlock());
        setDirty();
    }

    public DungeonDebug snapshot(ResourceKey<Level> dimension, DungeonDebugMode mode) {
        return new DungeonDebug(dimension, mode, shells.stream().map(shell ->
                new DungeonShell(shell.bounds().moved(0, 0, 0), mode.showsShell() ? shell.cells().clone() : new long[0])).toList());
    }

    public BlockPos exitPosition() {
        return exitPortal.getFirst();
    }

    public boolean atExit(BlockPos pos) {
        return exitPortal.contains(pos);
    }

    public boolean atReturn(BlockPos pos) {
        return returnPortal.contains(pos);
    }

    public static @Nullable DungeonEntrance get(ServerLevel level) {
        return level.getDataStorage().get(TYPE);
    }

    public static boolean generated(ServerLevel level) {
        return get(level) != null;
    }

    public static @Nullable DungeonEntrance prepare(ServerLevel level, Identifier layoutId) {
        var saved = get(level);
        if (saved != null && !clearLanding(level, LANDING)) return null;
        if (saved != null && !saved.shells.isEmpty()) return saved;

        var random = RandomSource.create(level.getSeed() ^ level.dimension().identifier().toString().hashCode());
        var layout = level.registryAccess().lookupOrThrow(DungeonLayout.REGISTRY).getValue(layoutId);
        if (layout == null) throw new IllegalArgumentException("Missing dungeon layout " + layoutId);
        int tier = layout.rollDecay(random);
        var route = DungeonRoute.plan(level, random, layout, tier);
        var scatter = layout.scatterAt(tier);
        var shells = route.stream().map(room -> DungeonShell.create(room, layout.opening())).toList();
        var bounds = route.stream().map(DungeonRoom::bounds).toList();
        var entrance = route.getFirst();
        var exit = route.getLast();
        var facing = JigsawBlock.getFrontFacing(entrance.marker("player_spawn").state());
        var portal = BuiltInRegistries.BLOCK.getValue(DungeonPortalBlock.KEY);
        var back = entrance.blocks(portal);
        var finish = exit.blocks(portal);
        if (back.isEmpty() || finish.isEmpty()) {
            throw new IllegalArgumentException("Missing dungeon portal in " + layoutId);
        }

        // Older dimensions already have the first room, including player edits and the original encounter.
        if (saved != null && !saved.legacyRooms.isEmpty() && !saved.legacyRooms.equals(bounds)) {
            throw new IllegalStateException("Saved dungeon layout differs from planned rooms");
        }
        int start = saved == null ? 0 : Math.max(1, saved.legacyRooms.size());
        var fresh = route.subList(start, route.size());
        if (saved != null) {
            for (var room : fresh) room.checkVacant(level);
        }
        var cap = saved == null ? List.<BlockPos>of() : saved.legacyCap(level, entrance, shells.getFirst(), layout.opening());
        var pool = ServerDifficultyProvider.INSTANCE.resolve(level);
        var parties = new ArrayList<Optional<EncounterParty>>();
        for (var room : fresh) parties.add(room.roll(level, pool, random));
        if (!(level instanceof DungeonLevel dungeon)) throw new IllegalStateException("Expected a dungeon level");
        for (int i = start; i < route.size(); i++) {
            var room = route.get(i);
            dungeon.install(shells.get(i), () -> {
                room.place(level, level.getRandom());
                for (var decoration : room.module().decorations()) decoration.place(level, room, random, tier);
                scatter.ifPresent(debris -> debris.place(level, room, random));
                room.checkDoors(level, layout.opening());
            });
        }
        if (!cap.isEmpty()) {
            dungeon.install(shells.getFirst(), () -> {
                for (var pos : cap) level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            });
            entrance.checkDoors(level, layout.opening());
        }
        if (!clearLanding(level, LANDING)) return null;
        for (int i = 0; i < fresh.size(); i++) {
            var room = fresh.get(i);
            parties.get(i).ifPresent(party -> room.spawn(level, party));
        }
        var result = new DungeonEntrance(Optional.empty(), shells, Optional.ofNullable(saved).map(e -> e.builds),
                facing, List.of(), back, finish);
        level.getDataStorage().set(TYPE, result);
        return result;
    }

    // Only the single-room protection prototype installed a temporary cap. Earlier saves
    // have no proof that bricks in the opening belong to the generator.
    private List<BlockPos> legacyCap(ServerLevel level, DungeonRoom entrance, DungeonShell first, List<Integer> opening) {
        if (legacyShell.isEmpty()) return List.of();
        var old = legacyShell.get().getFirst();
        if (!first.bounds().equals(old.bounds()) || !Arrays.equals(first.cells(), old.cells())
                || !legacyShell.get().getSecond().equals(entrance.marker("connection/main").pos())
                || !opening.equals(List.of(4, 5, 5, 5, 4))) {
            throw new IllegalStateException("Cannot match saved crypt entrance to the new route");
        }
        var cap = entrance.openingCells(opening);
        for (var pos : cap) {
            if (!level.getBlockState(pos).is(Blocks.STONE_BRICKS) || builds.matches(old.cell(pos), Blocks.STONE_BRICKS)) {
                throw new IllegalStateException("Unexpected block in saved crypt cap at " + pos);
            }
        }
        return cap;
    }

    public static boolean clearLanding(ServerLevel level, BlockPos pos) {
        var floor = pos.below();
        return level.getBlockState(floor).isCollisionShapeFullBlock(level, floor)
                && level.isEmptyBlock(pos) && level.isEmptyBlock(pos.above());
    }
}
