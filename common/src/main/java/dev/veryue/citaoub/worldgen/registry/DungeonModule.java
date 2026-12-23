package dev.veryue.citaoub.worldgen.registry;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.veryue.citaoub.dungeon.RoomDecoration;
import dev.veryue.citaoub.dungeon.RoomSocket;
import java.util.List;
import java.util.Optional;
import net.minecraft.resources.Identifier;

public record DungeonModule(Identifier template, int weight, int minDepth, Optional<Integer> maxDepth,
                            Optional<Integer> maxPerDungeon, Optional<Identifier> encounter,
                            boolean scatter, List<RoomDecoration> decorations, List<Integer> decayWeights,
                            List<String> cappedConnections, List<Integer> scatterLevels, List<RoomSocket> sockets)
        implements ModuleDefinition {
    public static final MapCodec<DungeonModule> CODEC = RecordCodecBuilder.<DungeonModule>mapCodec(i -> i.group(
            Identifier.CODEC.fieldOf("template").forGetter(DungeonModule::template),
            Codec.intRange(1, 10000).optionalFieldOf("weight", 1).forGetter(DungeonModule::weight),
            Codec.intRange(0, Integer.MAX_VALUE).optionalFieldOf("min_depth", 0).forGetter(DungeonModule::minDepth),
            Codec.intRange(0, Integer.MAX_VALUE).optionalFieldOf("max_depth").forGetter(DungeonModule::maxDepth),
            Codec.intRange(1, Integer.MAX_VALUE).optionalFieldOf("max_per_dungeon").forGetter(DungeonModule::maxPerDungeon),
            Identifier.CODEC.optionalFieldOf("encounter").forGetter(DungeonModule::encounter),
            Codec.BOOL.optionalFieldOf("scatter", false).forGetter(DungeonModule::scatter),
            RoomDecoration.CODEC.listOf().optionalFieldOf("decorations", List.of()).forGetter(DungeonModule::decorations),
            Codec.intRange(0, 10000).listOf(0, 64).optionalFieldOf("decay_weights", List.of()).forGetter(DungeonModule::decayWeights),
            Codec.STRING.listOf().optionalFieldOf("capped_connections", List.of()).forGetter(DungeonModule::cappedConnections),
            Codec.INT.listOf().optionalFieldOf("scatter_levels", List.of()).forGetter(DungeonModule::scatterLevels),
            RoomSocket.CODEC.listOf().optionalFieldOf("sockets", List.of()).forGetter(DungeonModule::sockets)
    ).apply(i, DungeonModule::new)).validate(module -> module.minDepth > module.maxDepth.orElse(Integer.MAX_VALUE)
            ? DataResult.error(() -> module.template + " min_depth exceeds max_depth") : DataResult.success(module));

    public int weightAt(int tier) {
        return tier < decayWeights.size() ? decayWeights.get(tier) : weight;
    }

    @Override
    public String type() {
        return "dungeon";
    }
}
