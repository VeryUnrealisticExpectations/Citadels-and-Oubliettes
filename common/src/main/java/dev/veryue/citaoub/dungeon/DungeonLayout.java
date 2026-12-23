package dev.veryue.citaoub.dungeon;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.veryue.citaoub.worldgen.CastleTypes;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.Registry;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.RandomSource;

public record DungeonLayout(Map<String, List<Identifier>> pools, List<DungeonStage> route,
                            List<Identifier> closures, List<Integer> opening, Optional<FloorScatter> scatter,
                            List<DungeonDecay> decay) {
    // Limit recursion on malformed or excessively large route definitions.
    private static final int MAX_ROOMS = 128;
    public static final ResourceKey<Registry<DungeonLayout>> REGISTRY =
            ResourceKey.createRegistryKey(CastleTypes.id("dungeon_layouts"));
    public static final Codec<DungeonLayout> CODEC = RecordCodecBuilder.<DungeonLayout>create(i -> i.group(
            Codec.unboundedMap(Codec.STRING, Identifier.CODEC.listOf(1, Integer.MAX_VALUE)).fieldOf("pools")
                    .forGetter(DungeonLayout::pools),
            DungeonStage.CODEC.listOf(2, MAX_ROOMS).fieldOf("route").forGetter(DungeonLayout::route),
            Identifier.CODEC.listOf().optionalFieldOf("closures", List.of()).forGetter(DungeonLayout::closures),
            Codec.intRange(1, Integer.MAX_VALUE).listOf(1, Integer.MAX_VALUE).fieldOf("opening")
                    .forGetter(DungeonLayout::opening),
            FloorScatter.CODEC.optionalFieldOf("scatter").forGetter(DungeonLayout::scatter),
            DungeonDecay.CODEC.listOf(0, 64).optionalFieldOf("decay", List.of()).forGetter(DungeonLayout::decay)
    ).apply(i, DungeonLayout::new)).validate(DungeonLayout::validate);

    public int rollDecay(RandomSource random) {
        if (decay.isEmpty()) return 0;
        int roll = random.nextInt(decay.stream().mapToInt(DungeonDecay::weight).sum());
        for (int i = 0; i < decay.size(); i++) {
            roll -= decay.get(i).weight();
            if (roll < 0) return i;
        }
        throw new IllegalStateException("Invalid decay weights");
    }

    public Optional<FloorScatter> scatterAt(int tier) {
        return decay.isEmpty() ? scatter : scatter.map(base -> base.scaled(decay.get(tier)));
    }

    private DataResult<DungeonLayout> validate() {
        if (opening.size() % 2 == 0) return DataResult.error(() -> "The opening must have a center column");
        long length = 0;
        for (var stage : route) {
            if (!pools.containsKey(stage.pool())) return DataResult.error(() -> "Missing room pool " + stage.pool());
            if (stage.min() > stage.max()) return DataResult.error(() -> "Inverted range for " + stage.pool());
            length += stage.max();
        }
        if (length > MAX_ROOMS) return DataResult.error(() -> "Dungeon route exceeds " + MAX_ROOMS + " rooms");
        for (var end : List.of(route.getFirst(), route.getLast())) {
            if (end.min() != 1 || end.max() != 1) return DataResult.error(() -> "Expected one room at each endpoint");
        }
        return DataResult.success(this);
    }
}
