package dev.veryue.citaoub.dungeon;

import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.veryue.citaoub.dungeon.encounter.Encounter;
import dev.veryue.citaoub.dungeon.encounter.ServerDifficultyProvider;
import dev.veryue.citaoub.worldgen.CastleTypes;
import dev.veryue.citaoub.worldgen.registry.DungeonModule;
import dev.veryue.citaoub.worldgen.registry.ModuleDefinition;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.JigsawBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.JigsawReplacementProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.LiquidSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public class DungeonEntrance extends SavedData {
    private static final Identifier MODULE = CastleTypes.id("crypt_entrance");
    private static final Identifier SPAWN_MARKER = CastleTypes.id("player_spawn");
    private static final Identifier MOB_MARKER = CastleTypes.id("mob_spawn/");
    public static final BlockPos LANDING = new BlockPos(0, 65, 0);
    public static final BoundingBox RESERVED = BoundingBox.fromCorners(LANDING, LANDING.above().south());
    public static final Vec3 SPAWN = Vec3.atBottomCenterOf(LANDING);
    private static final SavedDataType<DungeonEntrance> TYPE = new SavedDataType<>(
            CastleTypes.id("entrance"), () -> new DungeonEntrance(Direction.NORTH, Optional.empty(), new DungeonBuilds()),
            RecordCodecBuilder.create(i -> i.group(
                    Direction.CODEC.fieldOf("facing").forGetter(e -> e.facing),
                    DungeonShell.CODEC.optionalFieldOf("shell").forGetter(e -> Optional.ofNullable(e.shell)),
                    DungeonBuilds.CODEC.optionalFieldOf("builds").forGetter(e -> Optional.of(e.builds))
            ).apply(i, (facing, shell, builds) -> new DungeonEntrance(facing, shell, builds.orElseGet(DungeonBuilds::new)))),
            DataFixTypes.SAVED_DATA_COMMAND_STORAGE);

    private final Direction facing;
    private final @Nullable DungeonShell shell;
    private final DungeonBuilds builds;

    private DungeonEntrance(Direction facing, Optional<DungeonShell> shell, DungeonBuilds builds) {
        this.builds = builds;
        this.facing = facing;
        this.shell = shell.orElse(null);
    }

    public DungeonShell shell() {
        return Objects.requireNonNull(shell);
    }

    public boolean matches(BlockPos pos, Block block) {
        return builds.matches(shell().cell(pos), block);
    }

    public void record(BlockPos pos, BlockState state) {
        int cell = shell().cell(pos);
        if (state.isAir()) builds.remove(cell);
        else builds.add(cell, state.getBlock());
        setDirty();
    }

    public float yaw() {
        return facing.toYRot();
    }

    // The dimension owns this record. A tomb UUID alone does not prove its room exists.
    public static boolean generated(ServerLevel level) {
        return level.getDataStorage().get(TYPE) != null;
    }

    public static @Nullable DungeonEntrance prepare(ServerLevel level) {
        var storage = level.getDataStorage();
        var saved = storage.get(TYPE);
        if (saved != null && !clearLanding(level, LANDING)) return null;
        if (saved != null && saved.shell != null) return saved;
        var entrance = place(level, saved);
        if (entrance != null) storage.set(TYPE, entrance);
        return entrance;
    }

    public static boolean clearLanding(ServerLevel level, BlockPos pos) {
        var floor = pos.below();
        return level.getBlockState(floor).isCollisionShapeFullBlock(level, floor)
                && level.isEmptyBlock(pos) && level.isEmptyBlock(pos.above());
    }

    private static @Nullable DungeonEntrance place(ServerLevel level, @Nullable DungeonEntrance saved) {
        var pool = ServerDifficultyProvider.INSTANCE.resolve(level);
        var registry = level.registryAccess().lookupOrThrow(ModuleDefinition.REGISTRY);
        if (!(registry.getValue(MODULE) instanceof DungeonModule module)) {
            throw new IllegalStateException("Missing dungeon module " + MODULE);
        }
        var template = level.getServer().getStructureManager().get(module.template())
                .orElseThrow(() -> new IllegalStateException("Missing entrance template " + module.template()));
        var markers = template.getJigsaws(BlockPos.ZERO, Rotation.NONE);
        var spawns = markers.stream().filter(marker -> marker.name().equals(SPAWN_MARKER)).toList();
        if (spawns.size() != 1) throw new IllegalStateException("Expected one player_spawn in " + module.template());
        var spawn = spawns.getFirst().info();
        var facing = JigsawBlock.getFrontFacing(spawn.state());
        if (!facing.getAxis().isHorizontal()) throw new IllegalStateException("Vertical player_spawn in " + module.template());

        var origin = LANDING.subtract(spawn.pos());
        var connector = markers.stream().filter(marker -> marker.name().equals(CastleTypes.id("connection/main")))
                .findFirst().orElseThrow().info().pos();
        var shell = DungeonShell.create(template, origin, connector);
        if (saved != null) {
            if (!(level instanceof DungeonLevel dungeon) || !dungeon.install(shell, () -> shell.seal(level)))
                throw new IllegalStateException("Existing build obstructs crypt arch");
            return new DungeonEntrance(saved.facing, Optional.of(shell), new DungeonBuilds());
        }
        var positions = mobPositions(markers, origin);
        var party = module.encounter().flatMap(id -> {
            var table = level.registryAccess().lookupOrThrow(Encounter.REGISTRY).getValue(id);
            if (table == null) throw new IllegalArgumentException("Missing encounter " + id + " in module " + MODULE);
            if (table.requiredMarkers() > positions.size()) {
                throw new IllegalArgumentException("Too few spawn markers for " + id
                        + " in module " + MODULE + " (" + positions.size() + " markers)");
            }
            return pool.map(key -> table.roll(key, level.getRandom()));
        });
        var settings = new StructurePlaceSettings().setIgnoreEntities(true).setKnownShape(true)
                .setLiquidSettings(LiquidSettings.IGNORE_WATERLOGGING).addProcessor(JigsawReplacementProcessor.INSTANCE);
        var bounds = template.getBoundingBox(settings, origin);
        if (bounds.minY() < level.getMinY() || bounds.maxY() > level.getMaxY()) {
            throw new IllegalStateException("Entrance exceeds build height " + module.template());
        }
        // todo; see how possible it is to do this async it's all self contained so i dont see why not, but
        for (int x = bounds.minX() >> 4; x <= bounds.maxX() >> 4; x++) {
            for (int z = bounds.minZ() >> 4; z <= bounds.maxZ() >> 4; z++) {
                level.getChunk(x, z);
            }
        }
        if (!(level instanceof DungeonLevel dungeon) || !dungeon.install(shell, () ->
                template.placeInWorld(level, origin, LANDING, settings, level.getRandom(),
                        Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE) && shell.seal(level))) {
            throw new IllegalStateException("Failed to place " + module.template());
        }
        if (!clearLanding(level, LANDING)) return null;
        party.ifPresent(group -> group.spawn(level, positions, MODULE, module.encounter().orElseThrow()));
        return new DungeonEntrance(facing, Optional.of(shell), new DungeonBuilds());
    }

    private static List<BlockPos> mobPositions(List<StructureTemplate.JigsawBlockInfo> markers, BlockPos origin) {
        var names = new HashSet<Identifier>();
        var positions = new ArrayList<BlockPos>();
        for (var marker : markers) {
            var name = marker.name();
            if (!name.getNamespace().equals(MOB_MARKER.getNamespace())
                    || !name.getPath().startsWith(MOB_MARKER.getPath())) continue;
            var pos = marker.info().pos().offset(origin);
            var nbt = marker.info().nbt();
            if (name.equals(MOB_MARKER) || !names.add(name) || positions.contains(pos) || pos.equals(LANDING)
                    || nbt == null || !"minecraft:air".equals(nbt.getStringOr("final_state", ""))) {
                throw new IllegalArgumentException("Invalid spawn marker " + name + " at " + pos + " in " + MODULE);
            }
            positions.add(pos);
        }
        return positions;
    }
}
