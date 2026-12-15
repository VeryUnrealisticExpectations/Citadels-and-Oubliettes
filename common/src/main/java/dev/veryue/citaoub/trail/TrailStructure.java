package dev.veryue.citaoub.trail;

import com.mojang.serialization.MapCodec;
import dev.veryue.citaoub.trail.model.TrailCell;
import dev.veryue.citaoub.trail.model.TrailPlan;
import dev.veryue.citaoub.worldgen.CastleTypes;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePiecesBuilder;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;

public class TrailStructure extends Structure {
    public static final Identifier ID = CastleTypes.id("mountain_path");
    public static final Identifier TILE_ID = CastleTypes.id("trail_ground");
    public static final Identifier MARKER_ID = CastleTypes.id("trail_marker");
    public static final MapCodec<TrailStructure> CODEC = simpleCodec(TrailStructure::new);
    public static final StructureType<TrailStructure> TYPE = () -> CODEC;
    public static final StructurePieceType PIECE = TrailPiece::new;
    public static final StructurePieceType MARKER = TrailMarker::new;

    public TrailStructure(StructureSettings settings) {
        super(settings);
    }

    @Override
    public StructureType<?> type() {
        return TYPE;
    }

    @Override
    public Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
        var pos = context.chunkPos();
        int x = pos.getMinBlockX() + 8, z = pos.getMinBlockZ() + 8;
        var sampler = context.randomState().sampler();
        if (!context.validBiome().test(context.biomeSource().getNoiseBiome(x >> 2, 28, z >> 2, sampler)))
            return Optional.empty();
        var survey = new TrailSurvey(context, x, z);
        int y = survey.applyAsInt(0, 0);
        if (y < context.chunkGenerator().getSeaLevel() + 8
                || !context.validBiome().test(context.biomeSource().getNoiseBiome(x >> 2, y >> 2, z >> 2, sampler)))
            return Optional.empty();
        var start = new BlockPos(x, y, z);
        long seed = context.seed() ^ pos.pack() * 0x9E3779B97F4A7C15L;
        int size = Math.floorMod(TrailPlanner.hash(seed, -3), 10);
        int width = TrailPlanner.widthForEntrance(size + 1);
        var forward = survey.downhill(y);
        return TrailPlanner.plan(seed, width, y, survey, survey::exposed).map(plan ->
                new GenerationStub(start, builder -> assemble(builder, context.structureTemplateManager(),
                        start, forward, seed, plan)));
    }

    public static void assemble(StructurePiecesBuilder builder, StructureTemplateManager templates,
                                BlockPos landing, Direction forward, long seed, TrailPlan plan) {
        if (!forward.getAxis().isHorizontal()) throw new IllegalArgumentException("Expected a horizontal approach");
        var tiles = new LinkedHashMap<ChunkPos, List<TrailCell>>();
        var markers = new ArrayList<TrailMarker>();
        for (var c : plan.cells()) {
            int x = landing.getX() + c.z() * forward.getStepX() + c.x() * forward.getStepZ();
            int z = landing.getZ() + c.z() * forward.getStepZ() - c.x() * forward.getStepX();
            var cell = new TrailCell(x, c.y(), z, c.tunnel(), c.post(), c.brazier());
            tiles.computeIfAbsent(new ChunkPos(x >> 4, z >> 4), k -> new ArrayList<>()).add(cell);
            if (cell.post()) markers.add(new TrailMarker(templates, cell));
        }
        var floors = new HashMap<Long, Integer>();
        for (var tile : tiles.values()) {
            for (var c : tile) floors.put(ChunkPos.pack(c.x(), c.z()), c.y());
        }
        for (var tile : tiles.values()) builder.addPiece(new TrailPiece(tile, seed, stairs(tile, floors, markers)));
        markers.forEach(builder::addPiece);
    }

    // Resolve treads against the entire route so a chunk seam cannot interrupt a flight.
    private static byte[] stairs(List<TrailCell> tile, Map<Long, Integer> floors, List<TrailMarker> markers) {
        byte[] result = new byte[tile.size()];
        for (int i = 0; i < tile.size(); i++) {
            var cell = tile.get(i);
            if (markers.stream().anyMatch(m -> m.getBoundingBox().isInside(cell.x(), cell.y() + 1, cell.z()))) continue;
            for (var dir : Direction.Plane.HORIZONTAL) {
                int x = cell.x(), z = cell.z(), dx = dir.getStepX(), dz = dir.getStepZ();
                if (floors.getOrDefault(ChunkPos.pack(x - dx, z - dz), cell.y()) == cell.y() - 1
                        && floors.getOrDefault(ChunkPos.pack(x + dx, z + dz), cell.y() - 1) >= cell.y()) {
                    result[i] = (byte) (dir.get2DDataValue() + 1);
                    break;
                }
            }
        }
        return result;
    }
}
