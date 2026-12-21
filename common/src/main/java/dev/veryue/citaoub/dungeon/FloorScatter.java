package dev.veryue.citaoub.dungeon;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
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
                           float edgeChance, float openChance) {
    private static final Codec<Float> PROBABILITY = Codec.floatRange(0, 1);
    public static final Codec<FloorScatter> CODEC = RecordCodecBuilder.create(i -> i.group(
            TagKey.hashedCodec(Registries.BLOCK).fieldOf("floor").forGetter(FloorScatter::floor),
            Identifier.CODEC.listOf(1, Integer.MAX_VALUE).fieldOf("templates").forGetter(FloorScatter::templates),
            PROBABILITY.fieldOf("wall_chance").forGetter(FloorScatter::wallChance),
            PROBABILITY.fieldOf("edge_chance").forGetter(FloorScatter::edgeChance),
            PROBABILITY.fieldOf("open_chance").forGetter(FloorScatter::openChance)
    ).apply(i, FloorScatter::new));

    public void place(ServerLevel level, DungeonRoom room, RandomSource random) {
        var piles = templates.stream().map(id -> RoomDecoration.load(level, id)).toList();
        var reserved = new HashSet<BlockPos>();
        for (var marker : room.markers()) reserved.add(marker.info().pos());
        var bounds = room.bounds();
        var available = new HashSet<BlockPos>();
        var chosen = new ArrayList<BlockPos>();
        // Only consider landing elevations. The same stone can occur on tables, shelves and vaults.
        for (int y : room.doors().stream().mapToInt(door -> door.pos().getY()).distinct().toArray()) {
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
            var pile = piles.get(random.nextInt(piles.size()));
            var rotation = Rotation.getRandom(random);
            var footprint = pile.getBoundingBox(new StructurePlaceSettings().setRotation(rotation), pos);
            if (footprint.getYSpan() != 1) throw new IllegalArgumentException("Expected a single layer of floor debris");
            // Reserve every cell in a rotated multi-block pile, including sparse corners.
            if (!BlockPos.betweenClosedStream(footprint).allMatch(available::contains)) continue;
            BlockPos.betweenClosedStream(footprint).forEach(available::remove);
            RoomDecoration.place(level, pile, pos, rotation, random);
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
