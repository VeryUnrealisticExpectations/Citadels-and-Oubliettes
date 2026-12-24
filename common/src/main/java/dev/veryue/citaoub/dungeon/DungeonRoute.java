package dev.veryue.citaoub.dungeon;

import dev.veryue.citaoub.worldgen.registry.DungeonModule;
import dev.veryue.citaoub.worldgen.registry.ModuleDefinition;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.util.Util;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate.StructureBlockInfo;
import org.jspecify.annotations.Nullable;

public class DungeonRoute {
    // Bound the search on the server thread even for an impossible datapack.
    private static final int MAX_ATTEMPTS = 4096;
    private int attempts;
    private final ServerLevel level;
    private final RandomSource random;
    private final DungeonLayout layout;
    private final int tier;
    private final List<DungeonRoom> rooms = new ArrayList<>();

    private DungeonRoute(ServerLevel level, RandomSource random, DungeonLayout layout, int tier) {
        this.level = level;
        this.random = random;
        this.layout = layout;
        this.tier = tier;
    }

    public static List<DungeonRoom> plan(ServerLevel level, RandomSource random, DungeonLayout layout) {
        return plan(level, random, layout, layout.rollDecay(random));
    }

    public static List<DungeonRoom> plan(ServerLevel level, RandomSource random, DungeonLayout layout, int tier) {
        var route = new DungeonRoute(level, random, layout, tier);
        if (!route.startStage(0, 0, null)) {
            throw new IllegalArgumentException("No connected route through " + layout.route());
        }
        return List.copyOf(route.rooms);
    }

    private boolean startStage(int index, int depth, @Nullable StructureBlockInfo door) {
        var stage = layout.route().get(index);
        int range = stage.max() - stage.min() + 1;
        int first = range == 1 ? 0 : random.nextInt(range);
        for (int i = 0; i < range; i++) {
            int count = stage.min() + (first + i) % range;
            if (extend(index, count, depth, door)) return true;
        }
        return false;
    }

    private boolean extend(int index, int remaining, int depth, @Nullable StructureBlockInfo door) {
        if (remaining == 0) return startStage(index + 1, depth, door);
        var pool = layout.pools().get(layout.route().get(index).pool());
        return tryRoom(pool, depth, door, room -> {
            var exits = new ArrayList<>(room.doors());
            if (door == null) {
                if (exits.size() != 1) throw new IllegalArgumentException("Expected one entrance arch in " + room.id());
            } else {
                exits.remove(room.marker("connection/in"));
            }
            if (index == layout.route().size() - 1) return exits.isEmpty();
            // Keep sealed doors in the unused set so their caps participate in collision checks and backtracking.
            var capped = room.module().cappedConnections().stream().map(key -> room.marker("connection/" + key)).toList();
            Util.shuffle(exits, random);
            for (var next : exits) {
                if (capped.contains(next)) continue;
                var unused = new ArrayList<>(exits);
                unused.remove(next);
                if (blockEntrance(unused, depth + 1, () -> extend(index, remaining - 1, depth + 1, next))) return true;
            }
            return false;
        });
    }

    private boolean blockEntrance(List<StructureBlockInfo> unused, int depth, BooleanSupplier onward) {
        if (unused.isEmpty()) return onward.getAsBoolean();
        return tryRoom(layout.closures(), depth, unused.getFirst(), cap -> {
            if (cap.doors().size() != 1) throw new IllegalArgumentException("Unsealed closure " + cap.id());
            return blockEntrance(unused.subList(1, unused.size()), depth, onward);
        });
    }

    private boolean tryRoom(List<Identifier> pool, int depth, @Nullable StructureBlockInfo door,
                            Predicate<DungeonRoom> onward) {
        var registry = level.registryAccess().lookupOrThrow(ModuleDefinition.REGISTRY);
        var choices = new ArrayList<Map.Entry<Identifier, DungeonModule>>();
        int weight = 0;
        for (var id : pool) {
            if (!(registry.getValue(id) instanceof DungeonModule module)) {
                throw new IllegalArgumentException("Missing dungeon module " + id);
            }
            if (depth < module.minDepth() || depth > module.maxDepth().orElse(Integer.MAX_VALUE)) continue;
            if (module.maxPerDungeon().isPresent()) {
                long used = rooms.stream().filter(r -> r.id().equals(id)).count();
                if (used >= module.maxPerDungeon().get()) continue;
            }
            int chance = weight(module);
            if (chance == 0) continue;
            choices.add(Map.entry(id, module));
            weight = Math.addExact(weight, chance);
        }

        // Draw without replacement. A failed continuation unwinds its own rooms, including any caps.
        while (!choices.isEmpty()) {
            if (++attempts > MAX_ATTEMPTS) {
                throw new IllegalArgumentException("Dungeon search exhausted at depth " + depth + " in " + layout.route());
            }
            int roll = random.nextInt(weight);
            int pick = 0;
            while (roll >= weight(choices.get(pick).getValue())) {
                roll -= weight(choices.get(pick).getValue());
                pick++;
            }
            var choice = choices.remove(pick);
            weight -= weight(choice.getValue());
            var room = DungeonRoom.align(level, choice.getKey(), choice.getValue(), door, random, tier);
            if (room.bounds().minY() < level.getMinY() || room.bounds().maxY() > level.getMaxY()) continue;
            if (rooms.stream().anyMatch(prior -> prior.bounds().intersects(room.bounds()))) continue;
            rooms.add(room);
            if (onward.test(room)) return true;
            rooms.removeLast();
        }
        return false;
    }

    private int weight(DungeonModule module) {
        return layout.decay().isEmpty() ? module.weight() : module.weightAt(tier);
    }
}
