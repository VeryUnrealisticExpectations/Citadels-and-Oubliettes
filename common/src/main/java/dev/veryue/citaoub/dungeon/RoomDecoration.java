package dev.veryue.citaoub.dungeon;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

public record RoomDecoration(Identifier template, BlockPos offset, Rotation rotation) {
    public static final Codec<RoomDecoration> CODEC = RecordCodecBuilder.create(i -> i.group(
            Identifier.CODEC.fieldOf("template").forGetter(RoomDecoration::template),
            BlockPos.CODEC.fieldOf("offset").forGetter(RoomDecoration::offset),
            Rotation.CODEC.optionalFieldOf("rotation", Rotation.NONE).forGetter(RoomDecoration::rotation)
    ).apply(i, RoomDecoration::new));

    public void place(ServerLevel level, DungeonRoom room, RandomSource random) {
        var pos = room.marker("anchor").pos().offset(offset.rotate(room.rotation()));
        var asset = load(level, template);
        var turn = room.rotation().getRotated(rotation);
        var bounds = asset.getBoundingBox(new StructurePlaceSettings().setRotation(turn), pos);
        if (!room.bounds().isInside(bounds.minX(), bounds.minY(), bounds.minZ())
                || !room.bounds().isInside(bounds.maxX(), bounds.maxY(), bounds.maxZ())) {
            throw new IllegalArgumentException("Decoration " + template + " extends outside " + room.id());
        }
        place(level, asset, pos, turn, random);
    }

    public static StructureTemplate load(ServerLevel level, Identifier template) {
        return level.getServer().getStructureManager().get(template)
                .orElseThrow(() -> new IllegalArgumentException("Missing decoration " + template));
    }

    public static void place(ServerLevel level, StructureTemplate asset, BlockPos pos, Rotation rotation, RandomSource random) {
        var settings = new StructurePlaceSettings().setIgnoreEntities(true).setKnownShape(true).setRotation(rotation);
        if (!asset.placeInWorld(level, pos, pos, settings, random, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE)) {
            throw new IllegalStateException("Failed to place decoration at " + pos);
        }
    }
}
