package dev.veryue.citaoub.dungeon;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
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

public record RoomSocket(String name, RoomElement primary, List<RoomElement> alternatives,
                         Optional<Identifier> fallback, boolean allSites) {
    public static final Codec<RoomSocket> CODEC = RecordCodecBuilder.<RoomSocket>create(i -> i.group(
            Codec.STRING.fieldOf("name").forGetter(RoomSocket::name),
            RoomElement.CODEC.forGetter(RoomSocket::primary),
            RoomElement.CODEC.codec().listOf().optionalFieldOf("alternatives", List.of()).forGetter(RoomSocket::alternatives),
            Identifier.CODEC.optionalFieldOf("fallback").forGetter(RoomSocket::fallback),
            Codec.BOOL.optionalFieldOf("all_sites", false).forGetter(RoomSocket::allSites)
    ).apply(i, RoomSocket::new)).validate(socket -> socket.allSites && socket.fallback.isPresent()
            ? DataResult.error(() -> "Socket " + socket.name + " cannot use a fallback with all_sites")
            : DataResult.success(socket));

    public void select(List<JigsawBlockInfo> markers, Set<String> usedFloors, RandomSource random,
                       BiConsumer<RoomElement, StructureBlockInfo> attach) {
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
        if (allSites) {
            if (sites.isEmpty()) throw new IllegalArgumentException("No sites for " + prefix);
            for (var site : sites.values()) attach.accept(choose(random), site);
            return;
        }
        var available = sites.keySet().stream().filter(floor -> !usedFloors.contains(floor)).toList();
        if (available.isEmpty()) throw new IllegalArgumentException("No free floor for " + prefix);
        var selected = available.size() == 1 ? available.getFirst() : available.get(random.nextInt(available.size()));
        usedFloors.add(selected);
        attach.accept(choose(random), sites.remove(selected));
        fallback.ifPresent(wall -> sites.values().forEach(site ->
                attach.accept(new RoomElement(wall, Optional.empty(), List.of()), site)));
    }

    private RoomElement choose(RandomSource random) {
        int choice = alternatives.isEmpty() ? 0 : random.nextInt(alternatives.size() + 1);
        return choice == 0 ? primary : alternatives.get(choice - 1);
    }
}
