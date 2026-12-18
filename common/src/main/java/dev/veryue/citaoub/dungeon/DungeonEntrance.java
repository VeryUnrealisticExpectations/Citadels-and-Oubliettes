package dev.veryue.citaoub.dungeon;

import dev.veryue.citaoub.worldgen.CastleTypes;
import dev.veryue.citaoub.worldgen.registry.DungeonModule;
import dev.veryue.citaoub.worldgen.registry.ModuleDefinition;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.JigsawBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.structure.templatesystem.JigsawReplacementProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.LiquidSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public class DungeonEntrance extends SavedData {
    private static final Identifier MODULE = CastleTypes.id("crypt_entrance");
    private static final Identifier SPAWN_MARKER = CastleTypes.id("player_spawn");
    private static final BlockPos LANDING = new BlockPos(0, 65, 0);
    public static final Vec3 SPAWN = Vec3.atBottomCenterOf(LANDING);
    private static final SavedDataType<DungeonEntrance> TYPE = new SavedDataType<>(
            CastleTypes.id("entrance"), () -> new DungeonEntrance(Direction.NORTH),
            Direction.CODEC.fieldOf("facing").codec().xmap(DungeonEntrance::new, entry -> entry.facing),
            DataFixTypes.SAVED_DATA_COMMAND_STORAGE);

    private final Direction facing;

    private DungeonEntrance(Direction facing) {
        this.facing = facing;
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
        var entrance = saved == null ? place(level) : saved;
        var floor = LANDING.below();
        if (!level.getBlockState(floor).isCollisionShapeFullBlock(level, floor)
                || !level.isEmptyBlock(LANDING) || !level.isEmptyBlock(LANDING.above())) {
            return null;
        }
        if (saved == null) storage.set(TYPE, entrance);
        return entrance;
    }

    private static DungeonEntrance place(ServerLevel level) {
        var registry = level.registryAccess().lookupOrThrow(ModuleDefinition.REGISTRY);
        if (!(registry.getValue(MODULE) instanceof DungeonModule module)) {
            throw new IllegalStateException("Missing dungeon module " + MODULE);
        }
        var template = level.getServer().getStructureManager().get(module.template())
                .orElseThrow(() -> new IllegalStateException("Missing entrance template " + module.template()));
        var spawns = template.getJigsaws(BlockPos.ZERO, Rotation.NONE).stream()
                .filter(marker -> marker.name().equals(SPAWN_MARKER)).toList();
        if (spawns.size() != 1) throw new IllegalStateException("Expected one player_spawn in " + module.template());
        var spawn = spawns.getFirst().info();
        var facing = JigsawBlock.getFrontFacing(spawn.state());
        if (!facing.getAxis().isHorizontal()) throw new IllegalStateException("Vertical player_spawn in " + module.template());

        var origin = LANDING.subtract(spawn.pos());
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
        if (!template.placeInWorld(level, origin, LANDING, settings, level.getRandom(),
                Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE)) {
            throw new IllegalStateException("Failed to place " + module.template());
        }
        return new DungeonEntrance(facing);
    }
}
