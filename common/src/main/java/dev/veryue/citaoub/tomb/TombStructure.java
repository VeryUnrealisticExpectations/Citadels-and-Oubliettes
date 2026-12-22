package dev.veryue.citaoub.tomb;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.veryue.citaoub.discovery.Discoverable;
import dev.veryue.citaoub.discovery.DiscoveryNamePool;
import dev.veryue.citaoub.trail.TrailPlanner;
import dev.veryue.citaoub.trail.TrailStructure;
import dev.veryue.citaoub.trail.TrailSurvey;
import dev.veryue.citaoub.worldgen.CastleTypes;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;

public class TombStructure extends Structure implements Discoverable {
    public static final Identifier ID = CastleTypes.id("mountain_tomb");
    public static final Identifier PIECE_ID = CastleTypes.id("tomb");
    public static final MapCodec<TombStructure> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            settingsCodec(i),
            StringRepresentable.fromEnum(TombKind::values).fieldOf("tomb").forGetter(s -> s.kind),
            Identifier.CODEC.fieldOf("dungeon").forGetter(s -> s.dungeon),
            Codec.intRange(0, 256).fieldOf("min_above_sea_level").forGetter(s -> s.elevation),
            Codec.intRange(1, 16).optionalFieldOf("min_roof_cover", 1).forGetter(s -> s.cover),
            Codec.intRange(0, 8).optionalFieldOf("max_relief", 5).forGetter(s -> s.relief)
    ).apply(i, TombStructure::new));
    public static final StructureType<TombStructure> TYPE = () -> CODEC;
    public static final StructurePieceType PIECE = TombPiece::new;

    private final TombKind kind;
    private final Identifier dungeon;
    private final int elevation;
    private final int cover;
    private final int relief;

    public TombStructure(StructureSettings settings, TombKind kind, Identifier dungeon, int elevation, int cover, int relief) {
        super(settings);
        this.kind = kind;
        this.dungeon = dungeon;
        this.elevation = elevation;
        this.cover = cover;
        this.relief = relief;
    }

    public Identifier dungeon() {
        return dungeon;
    }

    public TombKind kind() {
        return kind;
    }

    @Override
    public boolean isDiscoveryHit(StructurePiece piece, BlockPos hit) {
        return piece instanceof TombPiece tomb && tomb.buildingBounds().isInside(hit);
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
        var generator = context.chunkGenerator();
        int minimumY = generator.getSeaLevel() + elevation;
        if (!context.validBiome().test(context.biomeSource().getNoiseBiome(x >> 2, minimumY >> 2, z >> 2, sampler)))
            return Optional.empty();
        var survey = new TombSurvey((u, v) -> generator.getFirstOccupiedHeight(u, v, Heightmap.Types.OCEAN_FLOOR_WG,
                context.heightAccessor(), context.randomState()), x, z);
        var location = kind == TombKind.CAIRN ? survey.cairn(minimumY, relief) : survey.vault(minimumY, cover);
        return location.filter(site -> site.entrance().getY() + 12 <= context.heightAccessor().getMaxY())
                .map(site -> new GenerationStub(site.entrance(), builder -> {
                    var templates = context.structureTemplateManager();
                    var tomb = new TombPiece(templates, kind, site);
                    tomb.assignDiscoveryName(DiscoveryNamePool.generate(context, this));
                    builder.addPiece(tomb);
                    long seed = context.seed() ^ pos.pack() * 0x9E3779B97F4A7C15L;
                    var landing = site.landing();
                    var ground = new TrailSurvey(context, landing.getX(), landing.getZ(), site.outward());
                    TrailPlanner.plan(seed, TrailPlanner.widthForEntrance(5), landing.getY(), ground, ground::surface, ground::exposed)
                            .ifPresent(plan -> TrailStructure.assemble(builder, templates, landing, site.outward(), seed, plan));
                }));
    }
}
