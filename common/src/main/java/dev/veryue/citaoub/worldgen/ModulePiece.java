package dev.veryue.citaoub.worldgen;

import dev.veryue.citaoub.discovery.DiscoveryNameHolder;
import dev.veryue.citaoub.plan.Module;
import dev.veryue.citaoub.plan.Role;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorList;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CrossCollisionBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.levelgen.structure.templatesystem.JigsawReplacementProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.LiquidSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import org.jspecify.annotations.Nullable;

public class ModulePiece extends StructurePiece implements DiscoveryNameHolder {
    private static final Rotation[] TURNS = Rotation.values();
    private final String name;
    private final String moduleId;
    private final boolean pathLight;
    private final StructureProcessorList processors;
    private final BlockPos pivot;
    private final StructureTemplate template;
    private @Nullable String discoveryName;
    private final Rotation turn;
    private final Mirror mirror;
    private final VillagerSpawn villager;

    public ModulePiece(ModuleAsset asset, BlockPos center, Module module,
                       float villagerChance, long seed) {
        var footprint = asset.shape();
        var template = asset.template();
        var anchor = footprint.anchor();
        var pivot = center.offset(module.worldX(-anchor.x(), -anchor.z()), module.y() - anchor.y(),
                module.worldZ(-anchor.x(), -anchor.z()));
        var turn = TURNS[module.turn()];
        var mirror = module.mirror() ? Mirror.LEFT_RIGHT : Mirror.NONE;
        super(CastleTypes.MODULE, 0, template.getBoundingBox(pivot, turn, BlockPos.ZERO, mirror));
        name = CastleTypes.key(asset.location());
        moduleId = CastleTypes.moduleKey(asset.module());
        pathLight = footprint.role() == Role.LAMP;
        processors = asset.processors();
        this.template = template;
        this.pivot = pivot;
        this.turn = turn;
        this.mirror = mirror;
        villager = VillagerSpawn.choose(center, module, footprint.villager(), asset.villagerChance().orElse(villagerChance), seed);
    }

    public ModulePiece(StructurePieceSerializationContext context, CompoundTag tag) {
        super(CastleTypes.MODULE, tag);
        discoveryName = tag.getString("DiscoveryName").orElse(null);
        name = tag.getString("Template").orElseThrow();
        moduleId = tag.getStringOr("Module", name);
        processors = ModuleOptions.read(context.registryAccess(), tag);
        pivot = new BlockPos(tag.getInt("X").orElseThrow(), tag.getInt("Y").orElseThrow(), tag.getInt("Z").orElseThrow());
        turn = TURNS[tag.getInt("Turn").orElseThrow()];
        mirror = tag.getBoolean("Mirror").orElseThrow() ? Mirror.LEFT_RIGHT : Mirror.NONE;
        template = load(context.structureTemplateManager(), name);
        pathLight = tag.getBoolean("PathLight").orElseGet(() -> template.getSize().getX() == 1
                && template.getJigsaws(BlockPos.ZERO, Rotation.NONE).stream()
                .anyMatch(j -> j.name().equals(CastleTypes.id("light/main"))));
        villager = VillagerSpawn.load(tag);
    }

    public static StructureTemplate load(StructureTemplateManager manager, String name) {
        return manager.get(CastleTypes.resolve(name)).orElseThrow(() -> new IllegalStateException("Missing template " + name));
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
        tag.putString("Template", name);
        if (!name.equals(moduleId)) tag.putString("Module", moduleId);
        if (pathLight) tag.putBoolean("PathLight", true);
        ModuleOptions.save(context.registryAccess(), tag, processors);
        tag.putInt("X", pivot.getX());
        tag.putInt("Y", pivot.getY());
        tag.putInt("Z", pivot.getZ());
        tag.putInt("Turn", turn.ordinal());
        tag.putBoolean("Mirror", mirror == Mirror.LEFT_RIGHT);
        if (villager != null) villager.save(tag);
    }

    @Override
    public boolean isCloseToChunk(ChunkPos chunk, int radius) {
        // Path lights must not reshape terrain through the vanilla beardifier.
        return !pathLight && super.isCloseToChunk(chunk, radius);
    }

    @Override
    public void postProcess(WorldGenLevel level, StructureManager structures, ChunkGenerator generator,
                            RandomSource random, BoundingBox clip, ChunkPos chunk, BlockPos reference) {
        place(level, random, clip, reference, false);
        if (villager != null) villager.spawn(level, clip);
    }

    public void place(WorldGenLevel level, RandomSource random, BoundingBox clip, BlockPos reference, boolean blocksOnly) {
        // Each invocation owns its clip. The template is shared across worldgen workers.
        var placement = new StructurePlaceSettings().setMirror(mirror).setRotation(turn)
                .addProcessor(JigsawReplacementProcessor.INSTANCE)
                .setBoundingBox(clip).setIgnoreEntities(blocksOnly).setKnownShape(true).setLiquidSettings(LiquidSettings.IGNORE_WATERLOGGING);
        processors.list().forEach(placement::addProcessor);
        template.placeInWorld(level, pivot, reference, placement, random, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        // Neighbor updates can sever connections before the adjacent chunk exists. Recheck the
        // seam once both chunks are present.
        int x0 = Math.max(clip.minX(), boundingBox.minX()), x1 = Math.min(clip.maxX(), boundingBox.maxX());
        int y0 = Math.max(clip.minY(), boundingBox.minY()), y1 = Math.min(clip.maxY(), boundingBox.maxY());
        int z0 = Math.max(clip.minZ(), boundingBox.minZ()), z1 = Math.min(clip.maxZ(), boundingBox.maxZ());
        if (x0 > x1 || y0 > y1 || z0 > z1) return;
        if ((x0 & 15) > 0 && (x1 & 15) < 15 && (z0 & 15) > 0 && (z1 & 15) < 15) return;
        var chunk = level.getChunk(x0 >> 4, z0 >> 4);
        var pos = new BlockPos.MutableBlockPos();
        for (int z = z0; z <= z1; z++) {
            for (int x = x0; x <= x1; x++) {
                if ((x & 15) != 0 && (x & 15) != 15 && (z & 15) != 0 && (z & 15) != 15) continue;
                for (int y = y0; y <= y1; y++) {
                    var state = chunk.getBlockState(pos.set(x, y, z));
                    if (state.getBlock() instanceof CrossCollisionBlock) chunk.markPosForPostprocessing(pos);
                    if (!blocksOnly && state.getBlock() instanceof BedBlock) {
                        // A neighbor update can drop the first half while the other chunk is still empty.
                        var peer = pos.relative(BedBlock.getConnectedDirection(state));
                        if (clip.isInside(peer) || !boundingBox.isInside(peer)) continue;
                        var adjacent = level.getChunk(peer.getX() >> 4, peer.getZ() >> 4);
                        var status = adjacent.getPersistedStatus();
                        if ((status == ChunkStatus.FEATURES || status == ChunkStatus.INITIALIZE_LIGHT)
                                && adjacent.getBlockState(peer).isAir())
                            place(level, random, new BoundingBox(peer), reference, true);
                    }
                }
            }
        }
    }
}
