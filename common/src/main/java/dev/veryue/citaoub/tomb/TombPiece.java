package dev.veryue.citaoub.tomb;

import dev.veryue.citaoub.discovery.DiscoveryNameHolder;
import dev.veryue.citaoub.terrain.TerrainPiece;
import dev.veryue.citaoub.worldgen.CastleTypes;
import dev.veryue.citaoub.worldgen.ModulePiece;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.levelgen.structure.templatesystem.JigsawReplacementProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.LiquidSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import net.minecraft.world.phys.AABB;
import org.jspecify.annotations.Nullable;

public class TombPiece extends StructurePiece implements TerrainPiece, DiscoveryNameHolder {
    private final TombKind kind;
    private final BlockPos entrance;
    private final StructureTemplate template;
    private @Nullable String discoveryName;
    private final BlockPos origin;
    private final Rotation turn;
    private final BoundingBox buildingBounds;

    public TombPiece(StructureTemplateManager templates, TombKind kind, TombSite site) {
        var template = load(templates, kind);
        var entrance = site.entrance();
        var turn = rotation(site.outward());
        var origin = origin(template, entrance, turn);
        var bounds = template.getBoundingBox(origin, turn, BlockPos.ZERO, Mirror.NONE);
        var apron = entrance.relative(site.outward(), 4).below(8);
        super(TombStructure.PIECE, 0, BoundingBox.encapsulating(bounds, BoundingBox.fromCorners(apron, apron)));
        this.kind = kind;
        this.entrance = entrance;
        this.template = template;
        this.turn = turn;
        this.origin = origin;
        this.buildingBounds = bounds;
    }

    public TombPiece(StructurePieceSerializationContext context, CompoundTag tag) {
        super(TombStructure.PIECE, tag);
        discoveryName = tag.getString("DiscoveryName").orElse(null);
        kind = TombKind.valueOf(tag.getString("Kind").orElseThrow());
        entrance = new BlockPos(tag.getInt("X").orElseThrow(), tag.getInt("Y").orElseThrow(),
                tag.getInt("Z").orElseThrow());
        turn = Rotation.valueOf(tag.getString("Turn").orElseThrow());
        template = load(context.structureTemplateManager(), kind);
        origin = origin(template, entrance, turn);
        buildingBounds = template.getBoundingBox(origin, turn, BlockPos.ZERO, Mirror.NONE);
    }

    private static StructureTemplate load(StructureTemplateManager templates, TombKind kind) {
        return ModulePiece.load(templates, "tomb/" + kind.getSerializedName());
    }

    public BoundingBox buildingBounds() {
        return buildingBounds;
    }

    public Direction outward() {
        return turn.rotate(Direction.SOUTH);
    }

    public @Nullable AABB portalAt(BlockPos pos, BlockState state) {
        if (!buildingBounds.isInside(pos)) return null;
        var settings = new StructurePlaceSettings().setRotation(turn);
        var cells = template.filterBlocks(origin, settings, state.getBlock());
        if (cells.isEmpty()) return null;
        boolean matches = false;
        var first = cells.getFirst().pos();
        int x0 = first.getX(), y0 = first.getY(), z0 = first.getZ();
        int x1 = x0, y1 = y0, z1 = z0;
        for (var cell : cells) {
            var p = cell.pos();
            matches |= p.equals(pos);
            x0 = Math.min(x0, p.getX());
            y0 = Math.min(y0, p.getY());
            z0 = Math.min(z0, p.getZ());
            x1 = Math.max(x1, p.getX());
            y1 = Math.max(y1, p.getY());
            z1 = Math.max(z1, p.getZ());
        }
        return matches ? new AABB(x0, y0, z0, x1 + 1, y1 + 1, z1 + 1) : null;
    }

    private static Rotation rotation(Direction outward) {
        return switch (outward) {
            case SOUTH -> Rotation.NONE;
            case WEST -> Rotation.CLOCKWISE_90;
            case NORTH -> Rotation.CLOCKWISE_180;
            case EAST -> Rotation.COUNTERCLOCKWISE_90;
            default -> throw new IllegalArgumentException("Vertical tomb entrance");
        };
    }

    private static BlockPos origin(StructureTemplate template, BlockPos entrance, Rotation turn) {
        var anchor = template.getJigsaws(BlockPos.ZERO, turn).stream()
                .filter(j -> j.name().equals(CastleTypes.id("anchor"))).findFirst().orElseThrow();
        return entrance.subtract(anchor.info().pos());
    }

    @Override
    public @Nullable String discoveryName() {
        return discoveryName;
    }

    @Override
    public void assignDiscoveryName(String name) {
        if (discoveryName == null) discoveryName = name;
    }

    @Override
    public void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
        if (discoveryName != null) tag.putString("DiscoveryName", discoveryName);
        tag.putString("Kind", kind.name());
        tag.putString("Turn", turn.name());
        tag.putInt("X", entrance.getX());
        tag.putInt("Y", entrance.getY());
        tag.putInt("Z", entrance.getZ());
    }

    @Override
    public void afterCarvers(WorldGenLevel level, ChunkGenerator generator, BoundingBox clip) {
        var dir = turn.rotate(Direction.SOUTH);
        int grade = entrance.getY();
        var cursor = new BlockPos.MutableBlockPos();
        for (int x = Math.max(clip.minX(), boundingBox.minX()); x <= Math.min(clip.maxX(), boundingBox.maxX()); x++) {
            for (int z = Math.max(clip.minZ(), boundingBox.minZ()); z <= Math.min(clip.maxZ(), boundingBox.maxZ()); z++) {
                int dx = x - entrance.getX(), dz = z - entrance.getZ();
                int side = Math.abs(dx * dir.getStepZ() - dz * dir.getStepX());
                int depth = -dx * dir.getStepX() - dz * dir.getStepZ();
                if (depth < 0) {
                    if (side > 6 + depth) continue;
                    // Taper the approach into existing rock even when there is no trail.
                    for (int y = grade + 9 + depth; y > grade; y--) {
                        var old = level.getBlockState(cursor.set(x, y, z));
                        if (!old.isAir() && !old.hasBlockEntity() && !old.is(Blocks.BEDROCK))
                            level.setBlock(cursor, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
                    }
                } else if (foundation(side, depth)) {
                    for (int y = grade - 1; y >= Math.max(clip.minY(), grade - 8); y--) {
                        var old = level.getBlockState(cursor.set(x, y, z));
                        if (old.isSolidRender() || old.hasBlockEntity()) break;
                        level.setBlock(cursor, Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
                    }
                }
            }
        }
    }

    private boolean foundation(int side, int depth) {
        if (kind == TombKind.CRYPT) return side <= (depth < 3 ? 5 : depth < 7 ? 7 : 8);
        return side <= 3 && depth <= 5 || side * side + (depth - 15) * (depth - 15) <= 132;
    }

    @Override
    public void postProcess(WorldGenLevel level, StructureManager manager, ChunkGenerator generator,
                            RandomSource random, BoundingBox clip, ChunkPos chunk, BlockPos reference) {
        var settings = new StructurePlaceSettings().setRotation(turn).setBoundingBox(clip)
                .addProcessor(JigsawReplacementProcessor.INSTANCE).setIgnoreEntities(true)
                .setKnownShape(true).setLiquidSettings(LiquidSettings.IGNORE_WATERLOGGING);
        template.placeInWorld(level, origin, reference, settings, random, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
    }
}
