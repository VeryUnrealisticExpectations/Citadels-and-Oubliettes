package dev.veryue.citaoub.worldgen.registry;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.veryue.citaoub.plan.CastlePlanner;
import dev.veryue.citaoub.worldgen.CastleTypes;

import java.util.HashMap;
import java.util.Map;

public record CastleRules(int minSize, int maxSize, boolean hasKeep,
                          int minRise, int maxRise, Map<String, Integer> weights,
                          int lampSpacing, float villagerChance) {
    public CastleRules {
        var normalized = new HashMap<String, Integer>();
        weights.forEach((name, chance) -> {
            String key = CastleTypes.moduleKey(CastleTypes.resolve(name));
            if (normalized.put(key, chance) != null) throw new IllegalArgumentException("Duplicate override " + key);
        });
        weights = Map.copyOf(normalized);
    }

    public CastleRules(int minSize, int maxSize, boolean hasKeep, int minRise, int maxRise, Map<String, Integer> weights) {
        this(minSize, maxSize, hasKeep, minRise, maxRise, weights, CastlePlanner.LAMP_SPACING, 0.4F);
    }

    public static final Codec<CastleRules> CODEC = RecordCodecBuilder.<CastleRules>create(i -> i.group(
            Codec.intRange(120, 240).fieldOf("min_size").forGetter(CastleRules::minSize),
            Codec.intRange(120, 240).fieldOf("max_size").forGetter(CastleRules::maxSize),
            Codec.BOOL.fieldOf("has_keep").forGetter(CastleRules::hasKeep),
            Codec.intRange(1, 8).fieldOf("min_rise").forGetter(CastleRules::minRise),
            Codec.intRange(1, 8).fieldOf("max_rise").forGetter(CastleRules::maxRise),
            Codec.unboundedMap(Codec.STRING, Codec.intRange(0, 100)).optionalFieldOf("weights", Map.of())
                    .forGetter(CastleRules::weights),
            Codec.intRange(0, 64).optionalFieldOf("lamp_spacing", CastlePlanner.LAMP_SPACING).forGetter(CastleRules::lampSpacing),
            Codec.floatRange(0, 1).optionalFieldOf("villager_chance", 0.4F).forGetter(CastleRules::villagerChance)
    ).apply(i, CastleRules::new)).validate(rules -> {
        if (rules.minSize > rules.maxSize || rules.minRise > rules.maxRise) {
            return DataResult.error(() -> "Expected min_size <= max_size and min_rise <= max_rise");
        }
        return DataResult.success(rules);
    });
}
