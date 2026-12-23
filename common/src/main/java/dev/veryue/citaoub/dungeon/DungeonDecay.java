package dev.veryue.citaoub.dungeon;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

public record DungeonDecay(int weight, float scatterScale, float pileChance, int fragmentLimit, int pileLimit) {
    public static final Codec<DungeonDecay> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.intRange(1, 10000).fieldOf("weight").forGetter(DungeonDecay::weight),
            Codec.floatRange(0, 10).fieldOf("scatter_scale").forGetter(DungeonDecay::scatterScale),
            Codec.floatRange(0, 1).fieldOf("pile_chance").forGetter(DungeonDecay::pileChance),
            Codec.intRange(1, Integer.MAX_VALUE).fieldOf("fragment_limit").forGetter(DungeonDecay::fragmentLimit),
            Codec.intRange(1, Integer.MAX_VALUE).fieldOf("pile_limit").forGetter(DungeonDecay::pileLimit)
    ).apply(i, DungeonDecay::new));
}
