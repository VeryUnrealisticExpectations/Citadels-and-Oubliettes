package dev.veryue.citaoub.dungeon;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Optional;
import net.minecraft.resources.Identifier;

public record RoomElement(Identifier template, Optional<Identifier> encounter, List<Identifier> decayVariants) {
    public static final MapCodec<RoomElement> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Identifier.CODEC.fieldOf("template").forGetter(RoomElement::template),
            Identifier.CODEC.optionalFieldOf("encounter").forGetter(RoomElement::encounter),
            Identifier.CODEC.listOf().optionalFieldOf("decay_variants", List.of()).forGetter(RoomElement::decayVariants)
    ).apply(i, RoomElement::new));

    public Identifier templateAt(int tier) {
        return tier == 0 || decayVariants.isEmpty() ? template
                : decayVariants.get(Math.min(tier, decayVariants.size()) - 1);
    }
}
