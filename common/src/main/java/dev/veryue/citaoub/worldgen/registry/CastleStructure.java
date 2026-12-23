package dev.veryue.citaoub.worldgen.registry;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.veryue.citaoub.discovery.Discoverable;
import dev.veryue.citaoub.discovery.DiscoveryNamePool;
import dev.veryue.citaoub.plan.CastlePlanner;
import dev.veryue.citaoub.plan.Module;
import dev.veryue.citaoub.plan.Plan;
import dev.veryue.citaoub.terrain.CastleTerrain;
import dev.veryue.citaoub.terrain.GroundPiece;
import dev.veryue.citaoub.worldgen.CastleTypes;
import dev.veryue.citaoub.worldgen.ModulePiece;

import java.util.Optional;
import java.util.SplittableRandom;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.PiecesContainer;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePiecesBuilder;

public class CastleStructure extends Structure implements Discoverable {
    public static final MapCodec<CastleStructure> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            settingsCodec(i),
            CastleRules.CODEC.fieldOf("rules").forGetter(castle -> castle.rules)
    ).apply(i, CastleStructure::new));

    private final CastleRules rules;

    public CastleStructure(StructureSettings settings, CastleRules rules) {
        super(settings);
        this.rules = rules;
    }

    public CastleRules rules() {
        return rules;
    }

    @Override
    public boolean isDiscoveryHit(StructurePiece piece, BlockPos hit) {
        return piece instanceof ModulePiece && piece.getBoundingBox().isInside(hit);
    }

    @Override
    public StructureType<?> type() {
        return CastleTypes.CASTLE;
    }

    @Override
    public Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
        if (!selected(context.registryAccess(), context.chunkPos(), context.seed())) return Optional.empty();
        int x = context.chunkPos().getMinBlockX() + 8;
        int z = context.chunkPos().getMinBlockZ() + 8;
        var biome = context.biomeSource().getNoiseBiome(x >> 2, (context.chunkGenerator().getSeaLevel() + 8) >> 2,
                z >> 2, context.randomState().sampler());
        if (!context.validBiome().test(biome)) return Optional.empty();
        var terrain = new CastleTerrain(context, x, z);
        var grade = terrain.sample();
        if (grade.isEmpty()) return Optional.empty();
        var center = new BlockPos(x, grade.getAsInt(), z);
        // Locate probes only inspect the position. Build the layout once Minecraft commits a start.
        return Optional.of(new GenerationStub(center, builder -> {
            var library = ModuleLibrary.load(context.structureTemplateManager(), context.registryAccess());
            var plan = layout(library.planner(context.registryAccess(), this), context.seed(), x, z);
            if (plan.isPresent()) {
                int approach = terrain.approach(plan.get(), center.getY());
                assemble(library, center, plan.get(), approach, builder, context);
            }
        }));
    }

    // StructureCheck probes the requested tier alone. Match the vanilla first draw before surveying
    // a new chunk. Saved starts are checked by Minecraft before this method is reached.
    public boolean selected(RegistryAccess access, ChunkPos pos, long seed) {
        var registry = access.lookup(Registries.STRUCTURE_SET);
        if (registry.isEmpty()) return true;
        var set = registry.get().getValue(CastleTypes.CASTLES_ID);
        if (set == null || !(set.placement() instanceof RandomSpreadStructurePlacement placement)) return true;
        if (!placement.getPotentialStructureChunk(seed, pos.x(), pos.z()).equals(pos)) return true;
        var choices = set.structures();
        if (choices.size() != 4) return true;
        boolean member = false;
        for (var entry : choices) {
            var structure = entry.structure().value();
            if (!(structure instanceof CastleStructure) || entry.weight() != 1 || !biomes().equals(structure.biomes()))
                return true;
            if (structure == this) member = true;
        }
        if (!member) return true;
        var random = new WorldgenRandom(new LegacyRandomSource(0L));
        random.setLargeFeatureSeed(seed, pos.x(), pos.z());
        return choices.get(random.nextInt(choices.size())).structure().value() == this;
    }

    private Optional<Plan> layout(CastlePlanner planner, long seed, int x, int z) {
        var random = new SplittableRandom(seed ^ 0x47617465486f7573L
                ^ (x * 0x9e3779b97f4a7c15L) ^ (z * 0x94d049bb133111ebL));
        int minimum = planner.minimumSpan(rules.minSize());
        if (minimum > rules.maxSize()) return Optional.empty();
        int size = random.nextInt(minimum, rules.maxSize() + 1);
        int rise = random.nextInt(rules.minRise(), rules.maxRise() + 1);
        var wing = planner.outerWing(seed, x, z, rules.weights());
        for (int attempt = 0; attempt < 4; attempt++) {
            var plan = planner.plan(seed, x, z, size, rise, rules.weights(), minimum, rules.hasKeep(), rules.lampSpacing(), wing);
            if (plan.isPresent()) return plan;
            size = random.nextInt(minimum, rules.maxSize() + 1);
            seed = random.nextLong();
        }
        return Optional.empty();
    }

    @Override
    public void afterPlace(WorldGenLevel level, StructureManager manager, ChunkGenerator generator, RandomSource random,
                           BoundingBox clip, ChunkPos chunk, PiecesContainer pieces) {
        if (!(level instanceof WorldGenRegion region) || !region.getCenter().equals(chunk)) return;
        var first = pieces.pieces().getFirst().getBoundingBox();
        var reference = new BlockPos(first.getCenter().getX(), first.minY(), first.getCenter().getZ());
        for (var piece : pieces.pieces()) {
            if (!(piece instanceof GroundPiece tile)) continue;
            var damage = tile.finishBorder(region, chunk);
            if (damage == null) continue;
            for (var child : pieces.pieces()) {
                if (child instanceof ModulePiece module && child.getBoundingBox().intersects(damage))
                    module.place(region, random, damage, reference, true);
            }
        }
    }

    private void assemble(ModuleLibrary library, BlockPos center, Plan plan, int approach,
                          StructurePiecesBuilder builder, GenerationContext context) {
        GroundPiece.addPieces(builder, plan, approach, center.getX(), center.getY(), center.getZ());
        boolean first = true;
        for (Module module : plan.modules()) {
            var asset = library.assets().get(module.id());
            var piece = new ModulePiece(asset, center, module, rules.villagerChance(), context.seed());
            if (first) {
                piece.assignDiscoveryName(DiscoveryNamePool.generate(context, this));
                first = false;
            }
            builder.addPiece(piece);
        }
    }
}
