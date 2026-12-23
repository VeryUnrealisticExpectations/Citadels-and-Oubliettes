package dev.veryue.citaoub.dungeon;

import dev.veryue.citaoub.dungeon.encounter.Encounter;
import dev.veryue.citaoub.dungeon.encounter.EncounterParty;
import dev.veryue.citaoub.worldgen.CastleTypes;
import dev.veryue.citaoub.worldgen.registry.DungeonModule;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.JigsawBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.JigsawReplacementProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.LiquidSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate.JigsawBlockInfo;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate.StructureBlockInfo;
import org.jspecify.annotations.Nullable;

public record DungeonRoom(Identifier id, DungeonModule module, StructureTemplate template, BlockPos origin,
                        Rotation rotation, BoundingBox bounds, List<JigsawBlockInfo> markers) {
    private static final Identifier MOB = CastleTypes.id("mob_spawn/");
    private static final Identifier CONNECTION = CastleTypes.id("connection/");
    private static final Identifier RUBBLE = CastleTypes.id("rubble/");

    public static DungeonRoom align(ServerLevel level, Identifier id, DungeonModule module,
                                    @Nullable StructureBlockInfo previousDoor) {
        var template = level.getServer().getStructureManager().get(module.template())
                .orElseThrow(() -> new IllegalStateException("Missing " + module.template() + " for " + id));
        var local = template.getJigsaws(BlockPos.ZERO, Rotation.NONE);
        var target = DungeonEntrance.LANDING;
        var rotation = Rotation.NONE;
        StructureBlockInfo anchor;
        if (previousDoor == null) {
            anchor = find(local, "player_spawn", id);
        } else {
            anchor = find(local, "connection/in", id);
            var incoming = JigsawBlock.getFrontFacing(anchor.state());
            var outward = JigsawBlock.getFrontFacing(previousDoor.state());
            target = previousDoor.pos().relative(outward);
            rotation = Arrays.stream(Rotation.values()).filter(r -> r.rotate(incoming) == outward.getOpposite())
                    .findFirst().orElseThrow(() -> new IllegalArgumentException("Misaligned door in " + id));
        }
        var origin = target.subtract(anchor.pos().rotate(rotation));
        var bounds = template.getBoundingBox(new StructurePlaceSettings().setRotation(rotation), origin);
        return new DungeonRoom(id, module, template, origin, rotation, bounds, template.getJigsaws(origin, rotation));
    }

    private static StructureBlockInfo find(List<JigsawBlockInfo> markers, String path, Identifier id) {
        var key = CastleTypes.id(path);
        var matches = markers.stream().filter(m -> m.name().equals(key)).toList();
        if (matches.size() != 1) throw new IllegalArgumentException("Expected one " + key + " in " + id);
        var info = matches.getFirst().info();
        if (!JigsawBlock.getFrontFacing(info.state()).getAxis().isHorizontal()) {
            throw new IllegalArgumentException("Vertical " + key + " in " + id);
        }
        return info;
    }

    public StructureBlockInfo marker(String path) {
        return find(markers, path, id);
    }

    private static boolean matches(Identifier name, Identifier prefix) {
        return name.getNamespace().equals(prefix.getNamespace()) && name.getPath().startsWith(prefix.getPath());
    }

    public List<StructureBlockInfo> doors() {
        return markers.stream().filter(m -> matches(m.name(), CONNECTION)).map(JigsawBlockInfo::info).toList();
    }

    public List<BlockPos> rubbleSites() {
        // Assign seeded rolls by marker name even when an editor reorders the NBT.
        return markers.stream().filter(m -> matches(m.name(), RUBBLE))
                .sorted(Comparator.comparing(m -> m.name().getPath())).map(m -> m.info().pos()).toList();
    }

    public List<BlockPos> openingCells(List<Integer> opening) {
        var cells = new ArrayList<BlockPos>();
        for (var door : doors()) {
            var across = JigsawBlock.getFrontFacing(door.state()).getClockWise();
            for (int column = 0; column < opening.size(); column++) {
                var base = door.pos().relative(across, column - opening.size() / 2);
                for (int y = 0; y < opening.get(column); y++) cells.add(base.above(y));
            }
        }
        return cells;
    }

    public void checkDoors(ServerLevel level, List<Integer> opening) {
        for (var door : doors()) {
            var outward = JigsawBlock.getFrontFacing(door.state());
            for (int column = 0; column < opening.size(); column++) {
                int i = column - opening.size() / 2;
                var pos = door.pos().relative(outward.getClockWise(), i);
                if (bounds.isInside(pos.relative(outward)) || !level.getBlockState(pos.below())
                        .isFaceSturdy(level, pos.below(), Direction.UP)) {
                    throw new IllegalStateException("Invalid threshold at " + pos + " in " + id);
                }
                for (int h = 0; h < opening.get(column); h++) {
                    if (!level.isEmptyBlock(pos.above(h))) {
                        throw new IllegalStateException("Blocked arch at " + pos.above(h) + " in " + id);
                    }
                }
            }
        }
    }

    public List<BlockPos> blocks(Block block) {
        return template.filterBlocks(origin, new StructurePlaceSettings().setRotation(rotation), block)
                .stream().map(StructureBlockInfo::pos).toList();
    }

    public void checkVacant(ServerLevel level) {
        for (var pos : BlockPos.betweenClosed(bounds.minX(), bounds.minY(), bounds.minZ(),
                bounds.maxX(), bounds.maxY(), bounds.maxZ())) {
            if (!level.isEmptyBlock(pos)) {
                throw new IllegalStateException("Cannot extend old crypt over existing blocks at " + pos);
            }
        }
    }

    public void place(ServerLevel level, RandomSource random) {
        for (int x = bounds.minX() >> 4; x <= bounds.maxX() >> 4; x++) {
            for (int z = bounds.minZ() >> 4; z <= bounds.maxZ() >> 4; z++) level.getChunk(x, z);
        }
        var settings = new StructurePlaceSettings().setRotation(rotation).setIgnoreEntities(true).setKnownShape(true)
                .setLiquidSettings(LiquidSettings.IGNORE_WATERLOGGING).addProcessor(JigsawReplacementProcessor.INSTANCE);
        if (!template.placeInWorld(level, origin, origin, settings, random, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE)) {
            throw new IllegalStateException("Failed to place " + module.template());
        }
    }

    public Optional<EncounterParty> roll(ServerLevel level, Optional<Identifier> pool, RandomSource random) {
        var names = new HashSet<Identifier>();
        var positions = new HashSet<BlockPos>();
        for (var marker : markers) {
            var name = marker.name();
            if (!matches(name, MOB)) continue;
            var pos = marker.info().pos();
            var nbt = marker.info().nbt();
            if (name.equals(MOB) || !names.add(name) || !positions.add(pos) || pos.equals(DungeonEntrance.LANDING)
                    || nbt == null || !"minecraft:air".equals(nbt.getStringOr("final_state", ""))) {
                throw new IllegalArgumentException("Invalid spawn marker " + name + " at " + pos + " in " + id);
            }
        }
        return module.encounter().flatMap(key -> {
            var table = level.registryAccess().lookupOrThrow(Encounter.REGISTRY).getValue(key);
            if (table == null) throw new IllegalArgumentException("Missing encounter " + key + " in " + id);
            if (table.requiredMarkers() > positions.size()) {
                throw new IllegalArgumentException("Too few spawn markers for " + key + " in " + id);
            }
            return pool.map(difficulty -> table.roll(difficulty, random));
        });
    }

    public void spawn(ServerLevel level, EncounterParty party) {
        var sites = markers.stream().filter(m -> matches(m.name(), MOB)).map(m -> m.info().pos()).toList();
        party.spawn(level, sites, id, module.encounter().orElseThrow());
    }
}
