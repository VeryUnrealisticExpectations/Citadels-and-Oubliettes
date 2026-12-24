package dev.veryue.citaoub.dungeon;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;
import net.minecraft.resources.Identifier;

public record RoomElement(Identifier template, Optional<Identifier> encounter) {
    public static final MapCodec<RoomElement> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Identifier.CODEC.fieldOf("template").forGetter(RoomElement::template),
            Identifier.CODEC.optionalFieldOf("encounter").forGetter(RoomElement::encounter)
    ).apply(i, RoomElement::new));
}
