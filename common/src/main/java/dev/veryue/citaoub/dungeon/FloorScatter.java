package dev.veryue.citaoub.dungeon;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;

public record FloorScatter(TagKey<Block> floor, List<Identifier> templates, float wallChance,
                           float edgeChance, float openChance, List<Identifier> piles, float pileChance) {
    private static final Codec<Float> PROBABILITY = Codec.floatRange(0, 1);
    public static final Codec<FloorScatter> CODEC = RecordCodecBuilder.create(i -> i.group(
            TagKey.hashedCodec(Registries.BLOCK).fieldOf("floor").forGetter(FloorScatter::floor),
            Identifier.CODEC.listOf(1, Integer.MAX_VALUE).fieldOf("templates").forGetter(FloorScatter::templates),
            PROBABILITY.fieldOf("wall_chance").forGetter(FloorScatter::wallChance),
            PROBABILITY.fieldOf("edge_chance").forGetter(FloorScatter::edgeChance),
            PROBABILITY.fieldOf("open_chance").forGetter(FloorScatter::openChance),
            Identifier.CODEC.listOf().optionalFieldOf("piles", List.of()).forGetter(FloorScatter::piles),
            PROBABILITY.optionalFieldOf("pile_chance", 0f).forGetter(FloorScatter::pileChance)
    ).apply(i, FloorScatter::new));

    public FloorScatter scaled(DungeonDecay decay) {
        var fragments = templates.subList(0, Math.min(templates.size(), decay.fragmentLimit()));
        var large = piles.subList(0, Math.min(piles.size(), decay.pileLimit()));
        float scale = decay.scatterScale();
        return new FloorScatter(floor, fragments, Math.min(1, wallChance * scale), Math.min(1, edgeChance * scale),
                Math.min(1, openChance * scale), large, decay.pileChance());
    }

    public void place(ServerLevel level, DungeonRoom room, RandomSource random) {
        var reserved = new HashSet<BlockPos>();
        for (var marker : room.markers()) reserved.add(marker.info().pos());
        if (!piles.isEmpty()) placePiles(level, room, random, reserved);
        if (!room.module().scatter()) return;
        var fragments = templates.stream().map(id -> RoomDecoration.load(level, id)).toList();
        var bounds = room.bounds();
        var available = new HashSet<BlockPos>();
        var chosen = new ArrayList<BlockPos>();
        // Only consider landing elevations. The same stone can occur on tables, shelves and vaults.
        var elevations = room.module().scatterLevels();
        int[] levels = elevations.isEmpty()
                ? room.doors().stream().mapToInt(door -> door.pos().getY()).distinct().toArray()
                : elevations.stream().mapToInt(y -> room.marker("anchor").pos().getY() + y).distinct().toArray();
        for (int y : levels) {
            if (y <= bounds.minY() || y + 2 > bounds.maxY()) continue;
            for (var pos : BlockPos.betweenClosed(bounds.minX() + 2, y, bounds.minZ() + 2,
                    bounds.maxX() - 2, y, bounds.maxZ() - 2)) {
                if (reserved.contains(pos) || !level.getBlockState(pos.below()).is(floor)
                        || !level.isEmptyBlock(pos) || !level.isEmptyBlock(pos.above())
                        || !level.isEmptyBlock(pos.above(2))) continue;
                float probability = probability(level, pos);
                if (probability <= 0) continue;
                available.add(pos.immutable());
                if (random.nextFloat() < probability) chosen.add(pos.immutable());
            }
        }

        for (var pos : chosen) {
            var pile = fragments.get(random.nextInt(fragments.size()));
            var rotation = Rotation.getRandom(random);
            var footprint = pile.getBoundingBox(new StructurePlaceSettings().setRotation(rotation), pos);
            if (footprint.getYSpan() != 1) throw new IllegalArgumentException("Expected a single layer of floor debris");
            // Reserve every cell in a rotated multi-block pile, including sparse corners.
            if (!BlockPos.betweenClosedStream(footprint).allMatch(available::contains)) continue;
            BlockPos.betweenClosedStream(footprint).forEach(available::remove);
            RoomDecoration.place(level, pile, pos, rotation, random);
        }
    }

    private void placePiles(ServerLevel level, DungeonRoom room, RandomSource random, Set<BlockPos> reserved) {
        for (var origin : room.rubbleSites()) {
            if (random.nextFloat() >= pileChance) continue;
            var pile = RoomDecoration.load(level, piles.get(random.nextInt(piles.size())));
            // The marker is the local minimum corner. Rotate the entire footprint with the room.
            var box = pile.getBoundingBox(new StructurePlaceSettings().setRotation(room.rotation()), origin);
            if (BlockPos.betweenClosedStream(box).anyMatch(pos -> !room.bounds().isInside(pos)
                    || !level.isEmptyBlock(pos) || (!pos.equals(origin) && reserved.contains(pos))
                    || (pos.getY() == box.minY() && !level.getBlockState(pos.below()).is(floor)))) continue;
            BlockPos.betweenClosedStream(box).map(BlockPos::immutable).forEach(reserved::add);
            RoomDecoration.place(level, pile, origin, room.rotation(), random);
        }
    }

    private float probability(ServerLevel level, BlockPos pos) {
        boolean wall = false;
        boolean edge = false;
        for (var side : Direction.Plane.HORIZONTAL) {
            var neighbor = pos.relative(side);
            var state = level.getBlockState(neighbor);
            var base = level.getBlockState(neighbor.below()).getBlock();
            if (state.getBlock() instanceof StairBlock || state.getBlock() instanceof SlabBlock
                    || base instanceof StairBlock || base instanceof SlabBlock) return 0;
            wall |= state.isCollisionShapeFullBlock(level, neighbor);
            edge |= !level.isEmptyBlock(neighbor.relative(side));
        }
        return wall ? wallChance : edge ? edgeChance : openChance;
    }
}
