package dev.veryue.citaoub.dungeon;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

public record DungeonStage(String pool, int min, int max) {
    public static final Codec<DungeonStage> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.fieldOf("pool").forGetter(DungeonStage::pool),
            Codec.intRange(0, Integer.MAX_VALUE).optionalFieldOf("min", 1).forGetter(DungeonStage::min),
            Codec.intRange(0, Integer.MAX_VALUE).optionalFieldOf("max", 1).forGetter(DungeonStage::max)
    ).apply(i, DungeonStage::new));
}
