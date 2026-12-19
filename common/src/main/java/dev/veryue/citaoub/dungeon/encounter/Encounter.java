package dev.veryue.citaoub.dungeon.encounter;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import dev.veryue.citaoub.worldgen.CastleTypes;
import java.util.Map;
import net.minecraft.core.Registry;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.RandomSource;
import net.minecraft.util.random.Weighted;
import net.minecraft.util.random.WeightedList;

public record Encounter(Map<Identifier, WeightedList<EncounterParty>> pools) {
    public static final ResourceKey<Registry<Encounter>> REGISTRY =
            ResourceKey.createRegistryKey(CastleTypes.id("encounters"));
    private static final Codec<WeightedList<EncounterParty>> POOL = Weighted.codec(EncounterParty.CODEC).listOf()
            .validate(entries -> {
                long total = entries.stream().mapToLong(Weighted::weight).sum();
                return total > 0 && total <= Integer.MAX_VALUE ? DataResult.success(entries)
                        : DataResult.error(() -> "Encounter pool weight must total 1 to " + Integer.MAX_VALUE);
            }).xmap(WeightedList::of, WeightedList::unwrap);
    public static final Codec<Encounter> CODEC = Codec.unboundedMap(Identifier.CODEC, POOL)
            .fieldOf("pools").codec().xmap(Encounter::new, Encounter::pools);

    public EncounterParty roll(Identifier pool, RandomSource random) {
        var choices = pools.get(pool);
        if (choices == null) throw new IllegalArgumentException("Missing encounter pool " + pool);
        return choices.getRandomOrThrow(random);
    }

    public long requiredMarkers() {
        return pools.values().stream().flatMap(pool -> pool.unwrap().stream())
                .mapToLong(entry -> entry.value().mobs().stream().mapToLong(EncounterMob::count).sum())
                .max().orElse(0);
    }
}
