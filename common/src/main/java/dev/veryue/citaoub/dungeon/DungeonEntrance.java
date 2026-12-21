package dev.veryue.citaoub.dungeon;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.veryue.citaoub.dungeon.encounter.EncounterParty;
import dev.veryue.citaoub.dungeon.encounter.ServerDifficultyProvider;
import dev.veryue.citaoub.worldgen.CastleTypes;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.block.JigsawBlock;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public class DungeonEntrance extends SavedData {
    public static final BlockPos LANDING = new BlockPos(0, 65, 0);
    public static final Vec3 SPAWN = Vec3.atBottomCenterOf(LANDING);
    private static final Codec<DungeonEntrance> CODEC = RecordCodecBuilder.create(i -> i.group(
            Direction.CODEC.fieldOf("facing").forGetter(e -> e.facing),
            BoundingBox.CODEC.listOf().optionalFieldOf("rooms", List.of()).forGetter(e -> e.rooms),
            BlockPos.CODEC.listOf().optionalFieldOf("return_portal", List.of()).forGetter(e -> e.returnPortal),
            BlockPos.CODEC.listOf().optionalFieldOf("exit_portal", List.of()).forGetter(e -> e.exitPortal)
    ).apply(i, DungeonEntrance::new));
    private static final SavedDataType<DungeonEntrance> TYPE = new SavedDataType<>(CastleTypes.id("entrance"),
            () -> new DungeonEntrance(Direction.NORTH, List.of(), List.of(), List.of()), CODEC,
            DataFixTypes.SAVED_DATA_COMMAND_STORAGE);

    private final Direction facing;
    private final List<BoundingBox> rooms;
    private final List<BlockPos> returnPortal;
    private final List<BlockPos> exitPortal;

    private DungeonEntrance(Direction facing, List<BoundingBox> rooms, List<BlockPos> returnPortal, List<BlockPos> exitPortal) {
        this.facing = facing;
        this.rooms = rooms;
        this.returnPortal = returnPortal;
        this.exitPortal = exitPortal;
    }

    public float yaw() {
        return facing.toYRot();
    }

    public boolean contains(BlockPos pos) {
        for (var box : rooms) if (box.isInside(pos)) return true;
        return false;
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
        if (saved != null && !clearLanding(level)) return null;
        if (saved != null && !saved.rooms.isEmpty()) return saved;

        var random = RandomSource.create(level.getSeed() ^ level.dimension().identifier().toString().hashCode());
        var layout = level.registryAccess().lookupOrThrow(DungeonLayout.REGISTRY).getValue(layoutId);
        if (layout == null) throw new IllegalArgumentException("Missing dungeon layout " + layoutId);
        var route = DungeonRoute.plan(level, random, layout);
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
        var fresh = saved == null ? route : route.subList(1, route.size());
        if (saved != null) {
            for (var room : fresh) room.checkVacant(level);
        }
        var pool = ServerDifficultyProvider.INSTANCE.resolve(level);
        var parties = new ArrayList<Optional<EncounterParty>>();
        for (var room : fresh) parties.add(room.roll(level, pool, random));
        for (var room : fresh) {
            room.place(level, random);
            for (var decoration : room.module().decorations()) decoration.place(level, room, random);
            if (room.module().scatter()) layout.scatter().ifPresent(scatter -> scatter.place(level, room, random));
            room.checkDoors(level, layout.opening());
        }
        if (!clearLanding(level)) return null;
        for (int i = 0; i < fresh.size(); i++) {
            var room = fresh.get(i);
            parties.get(i).ifPresent(party -> room.spawn(level, party));
        }
        var result = new DungeonEntrance(facing, route.stream().map(DungeonRoom::bounds).toList(), back, finish);
        level.getDataStorage().set(TYPE, result);
        return result;
    }

    public static boolean clearLanding(ServerLevel level) {
        var floor = LANDING.below();
        return level.getBlockState(floor).isCollisionShapeFullBlock(level, floor)
                && level.isEmptyBlock(LANDING) && level.isEmptyBlock(LANDING.above());
    }
}
