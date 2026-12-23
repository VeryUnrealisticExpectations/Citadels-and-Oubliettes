package dev.veryue.citaoub.dungeon;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.veryue.citaoub.worldgen.CastleTypes;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.BiConsumer;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate.JigsawBlockInfo;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate.StructureBlockInfo;

public record RoomSocket(String name, Identifier template, Optional<Identifier> fallback) {
    public static final Codec<RoomSocket> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.fieldOf("name").forGetter(RoomSocket::name),
            Identifier.CODEC.fieldOf("template").forGetter(RoomSocket::template),
            Identifier.CODEC.optionalFieldOf("fallback").forGetter(RoomSocket::fallback)
    ).apply(i, RoomSocket::new));

    public void select(List<JigsawBlockInfo> markers, Set<String> usedFloors, RandomSource random,
                       BiConsumer<Identifier, StructureBlockInfo> attach) {
        // Sockets can align to different details of the arch, so the suffix identifies the floor.
        var prefix = CastleTypes.id("socket/" + name + "/");
        var sites = new TreeMap<String, StructureBlockInfo>();
        for (var marker : markers) {
            var key = marker.name();
            if (!key.getNamespace().equals(prefix.getNamespace()) || !key.getPath().startsWith(prefix.getPath())) continue;
            var floor = key.getPath().substring(prefix.getPath().length());
            if (floor.isEmpty() || sites.put(floor, marker.info()) != null) {
                throw new IllegalArgumentException("Invalid room socket " + key);
            }
        }
        var available = sites.keySet().stream().filter(floor -> !usedFloors.contains(floor)).toList();
        if (available.isEmpty()) throw new IllegalArgumentException("No free floor for " + prefix);
        var selected = available.get(random.nextInt(available.size()));
        usedFloors.add(selected);
        attach.accept(template, sites.remove(selected));
        fallback.ifPresent(wall -> sites.values().forEach(site -> attach.accept(wall, site)));
    }
}
